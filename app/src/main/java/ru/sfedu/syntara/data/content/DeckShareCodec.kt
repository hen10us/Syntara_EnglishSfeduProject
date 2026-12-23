package ru.sfedu.syntara.data.content

import ru.sfedu.syntara.data.local.SeedDeckBundle
import ru.sfedu.syntara.data.local.entity.WordCardEntity
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.WordCard
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.Inflater

/** Legacy single-link encoding result including card inclusion counts and truncation status. */
data class ShareLinkResult(
    val deepLink: String,
    val includedCards: Int,
    val totalCards: Int,
    val isTruncatedForQr: Boolean,
    val payloadLength: Int
)

/** Single scannable QR code segment belonging to a full or multi-part deck share package. */
data class QrShareChunk(
    val partIndex: Int,
    val totalParts: Int,
    val shareId: String,
    val deepLink: String,
    val cardRangeStart: Int,
    val cardRangeEnd: Int,
    val cardsCount: Int,
    val payloadLength: Int
)

/** Complete QR sharing bundle containing the full deep link, QR chunks, and an optional compact single QR link. */
data class QrSharePackage(
    val fullDeepLink: String,
    val chunks: List<QrShareChunk>,
    val compactSingleQrLink: String?,
    val totalCards: Int,
    val hasExamples: Boolean
) {
    val isMultiPart: Boolean get() = chunks.size > 1
}

/** Decoded representation of a `syntara://import` deep link payload. */
sealed interface DecodedShareLink {
    /** Complete self-contained content pack decoded directly from a single link or QR code. */
    data class InlinePack(
        val pack: ParsedContentPack,
        val rawPackJson: String
    ) : DecodedShareLink

    /** One indexed fragment of a multi-part QR deck transfer awaiting assembly. */
    data class PartialPack(
        val shareId: String,
        val partIndex: Int,
        val totalParts: Int,
        val pack: ParsedContentPack,
        val rawPackJson: String
    ) : DecodedShareLink

    /** Reference to an external HTTPS content pack URL to download and import. */
    data class RemotePackUrl(
        val url: String
    ) : DecodedShareLink
}

/** Progress snapshot of a multi-part QR deck import, including received/missing part indices and merged cards. */
data class MultiPartCollectSnapshot(
    val shareId: String,
    val deckTitle: String,
    val totalParts: Int,
    val receivedParts: Set<Int>,
    val mergedPack: ParsedContentPack
) {
    val isComplete: Boolean get() = receivedParts.size >= totalParts
    val missingParts: List<Int> get() = (1..totalParts).filter { it !in receivedParts }
    val totalCollectedCards: Int get() = mergedPack.decks.sumOf { it.cards.size }
}

/**
 * Accumulates multi-part QR scans in any order and merges them deterministically into a single pack.
 */
class MultiPartShareAssembler {
    private var activeShareId: String? = null
    private var expectedTotalParts: Int = 0
    private val partsByIndex = LinkedHashMap<Int, ParsedContentPack>()

    /** Records a scanned partial chunk, resetting previous state if a different share session starts. */
    fun accept(part: DecodedShareLink.PartialPack): MultiPartCollectSnapshot {
        if (activeShareId != part.shareId || expectedTotalParts != part.totalParts) {
            activeShareId = part.shareId
            expectedTotalParts = part.totalParts
            partsByIndex.clear()
        }
        partsByIndex[part.partIndex] = part.pack
        return buildSnapshot()
    }

    /** Returns the current merged progress snapshot, or `null` if no parts have been collected yet. */
    fun currentSnapshot(): MultiPartCollectSnapshot? {
        if (activeShareId == null || partsByIndex.isEmpty()) return null
        return buildSnapshot()
    }

    /** Clears all accumulated partial QR scan state. */
    fun reset() {
        activeShareId = null
        expectedTotalParts = 0
        partsByIndex.clear()
    }

    private fun buildSnapshot(): MultiPartCollectSnapshot {
        val orderedPacks = partsByIndex.entries
            .sortedBy { it.key }
            .map { it.value }
        val firstDeck = orderedPacks.first().decks.first()
        val seenWords = HashSet<String>()
        val mergedCards = ArrayList<WordCardEntity>()

        for (pack in orderedPacks) {
            val deckBundle = pack.decks.firstOrNull() ?: continue
            for (card in deckBundle.cards) {
                val key = card.english.trim().lowercase()
                if (key.isNotEmpty() && seenWords.add(key)) {
                    mergedCards.add(card)
                }
            }
        }

        val mergedPack = ParsedContentPack(
            packVersion = 2,
            decks = listOf(
                SeedDeckBundle(
                    deck = firstDeck.deck,
                    cards = mergedCards
                )
            ),
            grammarTopics = emptyList()
        )
        return MultiPartCollectSnapshot(
            shareId = activeShareId.orEmpty(),
            deckTitle = firstDeck.deck.title,
            totalParts = expectedTotalParts,
            receivedParts = partsByIndex.keys.toSortedSet(),
            mergedPack = mergedPack
        )
    }
}

/**
 * Encodes and decodes shareable `syntara://import` deep links for QR codes and messengers.
 *
 * Formats supported:
 * - v2 compact lossless (`syntara://import?p=<deflate-raw-base64url>` and multi-part `&sid=...&part=1&of=N`)
 * - v1 legacy (`syntara://import?pack=<gzip-json-base64url>`)
 * - Remote HTTPS pack (`syntara://import?url=<encoded-https-url>`)
 */
object DeckShareCodec {

    const val SCHEME = "syntara"
    const val HOST_IMPORT = "import"
    const val DEFAULT_MAX_QR_CHARS = 2_200
    const val DEFAULT_QR_CHUNK_CHARS = 900
    const val MAX_COMPACT_SINGLE_QR_CHARS = 1_450
    private const val MAX_MULTIPART_COUNT = 32
    private const val MAX_DECOMPRESSED_BYTES = 256 * 1024 // 256 KB zip-bomb safety cap

    private val SYNTARA_LINK_REGEX = Regex("""syntara://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val HTTPS_LINK_REGEX = Regex("""https://[^\s<>"]+""", RegexOption.IGNORE_CASE)

    /**
     * Extracts a `syntara://` or `https://` link from pasted text (e.g. a full messenger share message).
     */
    fun extractShareLink(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val syntaraMatch = SYNTARA_LINK_REGEX.find(trimmed)?.value?.trimEnd('.', ',', ';', ')', ']')
        if (!syntaraMatch.isNullOrBlank()) return syntaraMatch
        val httpsMatch = HTTPS_LINK_REGEX.find(trimmed)?.value?.trimEnd('.', ',', ';', ')', ']')
        if (!httpsMatch.isNullOrBlank()) return httpsMatch
        return null
    }

    /**
     * Encodes 100% of the deck (every card and example, never truncated) into a compact v2 deep link.
     */
    fun encodeFullDeckToDeepLink(deck: Deck, cards: List<WordCard>): String =
        buildV2Uri(deck = deck, cards = cards, includeExamples = true)

    /**
     * Encodes 100% of the deck into crisp, scannable QR code chunks without truncating any cards.
     * - Small decks fit into 1 QR code with full examples.
     * - Larger decks split cleanly into N scannable QR parts (100% lossless with all examples),
     *   plus an optional single-QR compact code containing 100% of all words (without examples)
     *   whenever it fits cleanly within a scannable single QR budget.
     */
    fun encodeDeckToQrPackage(
        deck: Deck,
        cards: List<WordCard>,
        maxChunkChars: Int = DEFAULT_QR_CHUNK_CHARS
    ): QrSharePackage {
        val safeCap = maxChunkChars.coerceAtLeast(350)
        val fullLink = buildV2Uri(deck = deck, cards = cards, includeExamples = true)
        val hasExamples = cards.any { it.exampleEn.isNotBlank() || it.exampleRu.isNotBlank() }
        val shareId = computeShareId(deck, cards)

        if (cards.isEmpty() || fullLink.length <= safeCap) {
            return QrSharePackage(
                fullDeepLink = fullLink,
                chunks = listOf(
                    QrShareChunk(
                        partIndex = 1,
                        totalParts = 1,
                        shareId = shareId,
                        deepLink = fullLink,
                        cardRangeStart = if (cards.isEmpty()) 0 else 1,
                        cardRangeEnd = cards.size,
                        cardsCount = cards.size,
                        payloadLength = fullLink.length
                    )
                ),
                compactSingleQrLink = null,
                totalCards = cards.size,
                hasExamples = hasExamples
            )
        }

        // Partition all cards greedily so every chunk fits cleanly inside safeCap with metadata overhead
        val slices = ArrayList<Pair<Int, List<WordCard>>>()
        var cursor = 0
        while (cursor < cards.size) {
            val remaining = cards.size - cursor
            // Reserve 28 chars for "&sid=12345678&part=10&of=10"
            val effectiveCap = (safeCap - 28).coerceAtLeast(250)
            var low = 1
            var high = remaining
            var bestTake = 1
            while (low <= high) {
                val mid = (low + high) / 2
                val candidate = buildV2Uri(
                    deck = deck,
                    cards = cards.subList(cursor, cursor + mid),
                    includeExamples = true
                )
                if (candidate.length <= effectiveCap) {
                    bestTake = mid
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }
            slices.add(cursor to cards.subList(cursor, cursor + bestTake))
            cursor += bestTake
        }

        val totalParts = slices.size
        val chunks = slices.mapIndexed { idx, (startOffset, sliceCards) ->
            val partNum = idx + 1
            val link = if (totalParts == 1) {
                buildV2Uri(deck = deck, cards = sliceCards, includeExamples = true)
            } else {
                buildV2Uri(
                    deck = deck,
                    cards = sliceCards,
                    includeExamples = true,
                    shareId = shareId,
                    partIndex = partNum,
                    totalParts = totalParts
                )
            }
            QrShareChunk(
                partIndex = partNum,
                totalParts = totalParts,
                shareId = shareId,
                deepLink = link,
                cardRangeStart = startOffset + 1,
                cardRangeEnd = startOffset + sliceCards.size,
                cardsCount = sliceCards.size,
                payloadLength = link.length
            )
        }

        val compactSingle = if (chunks.size > 1 && hasExamples) {
            val noExLink = buildV2Uri(deck = deck, cards = cards, includeExamples = false)
            if (noExLink.length <= MAX_COMPACT_SINGLE_QR_CHARS) noExLink else null
        } else {
            null
        }

        return QrSharePackage(
            fullDeepLink = fullLink,
            chunks = chunks,
            compactSingleQrLink = compactSingle,
            totalCards = cards.size,
            hasExamples = hasExamples
        )
    }

    /**
     * Legacy v1 single-link encoder kept for backward compatibility.
     */
    fun encodeDeckToDeepLink(
        deck: Deck,
        cards: List<WordCard>,
        maxQrChars: Int = DEFAULT_MAX_QR_CHARS
    ): ShareLinkResult {
        val total = cards.size
        if (total == 0) {
            val link = buildCompressedUri(deck, emptyList())
            return ShareLinkResult(
                deepLink = link,
                includedCards = 0,
                totalCards = 0,
                isTruncatedForQr = false,
                payloadLength = link.length
            )
        }

        val fullLink = buildCompressedUri(deck, cards)
        if (fullLink.length <= maxQrChars) {
            return ShareLinkResult(
                deepLink = fullLink,
                includedCards = total,
                totalCards = total,
                isTruncatedForQr = false,
                payloadLength = fullLink.length
            )
        }

        var low = 1
        var high = total - 1
        var bestCount = 0
        var bestLink = buildCompressedUri(deck, cards.take(1))
        while (low <= high) {
            val mid = (low + high) / 2
            val candidate = buildCompressedUri(deck, cards.take(mid))
            if (candidate.length <= maxQrChars) {
                bestCount = mid
                bestLink = candidate
                low = mid + 1
            } else {
                high = mid - 1
            }
        }

        val finalCount = if (bestCount > 0) bestCount else 1
        return ShareLinkResult(
            deepLink = bestLink,
            includedCards = finalCount,
            totalCards = total,
            isTruncatedForQr = finalCount < total,
            payloadLength = bestLink.length
        )
    }

    /** Wraps a validated HTTPS pack URL into a `syntara://import?url=...` deep link. */
    fun encodeRemotePackLink(httpsUrl: String): String {
        val cleanUrl = httpsUrl.trim()
        val uri = runCatching { URI(cleanUrl) }.getOrNull()
            ?: throw IllegalArgumentException("Некорректный URL пакета")
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw IllegalArgumentException("Ссылка на пакет должна использовать HTTPS")
        }
        val encoded = URLEncoder.encode(cleanUrl, "UTF-8")
        return "$SCHEME://$HOST_IMPORT?url=$encoded"
    }

    /** Decodes a v2 inline/multi-part, legacy v1 gzip, or remote HTTPS `syntara://import` deep link. */
    fun decodeDeepLink(uriString: String): DecodedShareLink {
        val trimmed = extractShareLink(uriString) ?: uriString.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: throw IllegalArgumentException("Некорректный формат ссылки")

        if (!uri.scheme.equals(SCHEME, ignoreCase = true) ||
            !uri.host.equals(HOST_IMPORT, ignoreCase = true)
        ) {
            throw IllegalArgumentException("Ожидается ссылка формата syntara://import?...")
        }

        val params = parseQueryParams(uri.rawQuery.orEmpty())
        val v2Param = params["p"]?.takeIf { it.isNotBlank() }
        val packParam = params["pack"]?.takeIf { it.isNotBlank() }
        val urlParam = params["url"]?.takeIf { it.isNotBlank() }

        return when {
            v2Param != null -> {
                val compressed = decodeBase64UrlSafe(v2Param)
                val tsv = inflateRawWithLimit(compressed)
                val standardPackJson = convertV2TsvToPackJson(tsv)
                val parsed = ContentPackManager.parsePack(standardPackJson, markDecksBuiltIn = false)
                if (parsed.decks.isEmpty()) {
                    throw IllegalArgumentException("Ссылка не содержит валидной колоды")
                }

                val partIdx = params["part"]?.toIntOrNull()
                val totalParts = params["of"]?.toIntOrNull()
                val shareId = params["sid"]?.takeIf { it.isNotBlank() }

                if (partIdx != null && totalParts != null && totalParts > 1) {
                    if (totalParts > MAX_MULTIPART_COUNT || partIdx !in 1..totalParts) {
                        throw IllegalArgumentException("Некорректный номер части QR-кода ($partIdx/$totalParts)")
                    }
                    DecodedShareLink.PartialPack(
                        shareId = shareId ?: parsed.decks.first().deck.title.lowercase(),
                        partIndex = partIdx,
                        totalParts = totalParts,
                        pack = parsed,
                        rawPackJson = standardPackJson
                    )
                } else {
                    DecodedShareLink.InlinePack(pack = parsed, rawPackJson = standardPackJson)
                }
            }
            packParam != null -> {
                val compressed = decodeBase64UrlSafe(packParam)
                val compactJson = gunzipWithLimit(compressed)
                val standardPackJson = convertCompactJsonToPackJson(compactJson)
                val parsed = ContentPackManager.parsePack(standardPackJson, markDecksBuiltIn = false)
                if (parsed.decks.isEmpty()) {
                    throw IllegalArgumentException("Ссылка не содержит валидной колоды")
                }
                DecodedShareLink.InlinePack(pack = parsed, rawPackJson = standardPackJson)
            }
            urlParam != null -> {
                val targetUri = runCatching { URI(urlParam) }.getOrNull()
                    ?: throw IllegalArgumentException("Некорректная HTTPS-ссылка внутри QR")
                if (!targetUri.scheme.equals("https", ignoreCase = true)) {
                    throw IllegalArgumentException("Внешний пакет должен загружаться только по HTTPS")
                }
                DecodedShareLink.RemotePackUrl(url = urlParam)
            }
            else -> throw IllegalArgumentException("В ссылке отсутствуют параметры p, pack или url")
        }
    }

    private fun buildV2Uri(
        deck: Deck,
        cards: List<WordCard>,
        includeExamples: Boolean,
        shareId: String? = null,
        partIndex: Int? = null,
        totalParts: Int? = null
    ): String {
        val sb = StringBuilder()
        sb.append("2\t")
        sb.append(escapeTsv(deck.title)).append('\t')
        sb.append(escapeTsv(deck.description)).append('\t')
        sb.append(escapeTsv(deck.levelTag)).append('\t')
        sb.append(escapeTsv(deck.iconKey)).append('\t')
        sb.append(deck.accentHex.toString(16))

        for (card in cards) {
            sb.append('\n')
            sb.append(escapeTsv(card.english)).append('\t')
            sb.append(escapeTsv(card.transcription)).append('\t')
            sb.append(escapeTsv(card.russian)).append('\t')
            sb.append(if (includeExamples) escapeTsv(card.exampleEn) else "").append('\t')
            sb.append(if (includeExamples) escapeTsv(card.exampleRu) else "").append('\t')
            sb.append(escapeTsv(card.partOfSpeech)).append('\t')
            val lvl = if (card.cefrLevel.equals(deck.levelTag, ignoreCase = true)) "" else card.cefrLevel
            sb.append(escapeTsv(lvl))
        }

        val compressed = deflateRaw(sb.toString().toByteArray(Charsets.UTF_8))
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed)
        return buildString {
            append("$SCHEME://$HOST_IMPORT?p=$encoded")
            if (!shareId.isNullOrBlank() && partIndex != null && totalParts != null && totalParts > 1) {
                append("&sid=$shareId&part=$partIndex&of=$totalParts")
            }
        }
    }

    private fun convertV2TsvToPackJson(tsv: String): String {
        val lines = tsv.split('\n')
        if (lines.isEmpty()) throw IllegalArgumentException("Пустые данные колоды")
        val header = lines.first().split('\t')
        if (header.size < 6 || header[0] != "2") {
            throw IllegalArgumentException("Некорректный заголовок формата v2")
        }
        val title = unescapeTsv(header[1])
        val description = unescapeTsv(header[2])
        val levelTag = unescapeTsv(header[3]).ifEmpty { "A1" }
        val iconKey = unescapeTsv(header[4]).ifEmpty { "basics" }
        val accentHex = header[5].trim().toLongOrNull(16) ?: 0xFF0D7377L

        val cardsList = lines.drop(1).mapNotNull { line ->
            if (line.isEmpty()) return@mapNotNull null
            val cols = line.split('\t')
            if (cols.size < 3) return@mapNotNull null
            linkedMapOf<String, Any?>(
                "english" to unescapeTsv(cols.getOrNull(0).orEmpty()),
                "transcription" to unescapeTsv(cols.getOrNull(1).orEmpty()),
                "russian" to unescapeTsv(cols.getOrNull(2).orEmpty()),
                "exampleEn" to unescapeTsv(cols.getOrNull(3).orEmpty()),
                "exampleRu" to unescapeTsv(cols.getOrNull(4).orEmpty()),
                "partOfSpeech" to unescapeTsv(cols.getOrNull(5).orEmpty()).ifEmpty { "word" },
                "cefrLevel" to unescapeTsv(cols.getOrNull(6).orEmpty()).ifEmpty { levelTag }
            )
        }

        val packObj = linkedMapOf<String, Any?>(
            "packVersion" to 2,
            "decks" to listOf(
                linkedMapOf<String, Any?>(
                    "title" to title,
                    "description" to description,
                    "levelTag" to levelTag,
                    "iconKey" to iconKey,
                    "accentHex" to accentHex,
                    "cards" to cardsList
                )
            ),
            "grammarTopics" to emptyList<Any>()
        )
        return MiniJson.stringify(packObj, indent = 0)
    }

    private fun buildCompressedUri(deck: Deck, cards: List<WordCard>): String {
        val compact = linkedMapOf<String, Any?>(
            "v" to 1,
            "t" to deck.title,
            "d" to deck.description,
            "l" to deck.levelTag,
            "i" to deck.iconKey,
            "a" to deck.accentHex,
            "c" to cards.map { card ->
                listOf(
                    card.english,
                    card.transcription,
                    card.russian,
                    card.exampleEn,
                    card.exampleRu,
                    card.partOfSpeech,
                    card.cefrLevel
                )
            }
        )
        val jsonBytes = MiniJson.stringify(compact, indent = 0).toByteArray(Charsets.UTF_8)
        val compressed = gzip(jsonBytes)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed)
        return "$SCHEME://$HOST_IMPORT?pack=$encoded"
    }

    private fun convertCompactJsonToPackJson(compactJson: String): String {
        val root = MiniJson.parse(compactJson) as? Map<*, *>
            ?: throw IllegalArgumentException("Некорректный формат сжатой колоды")
        val title = root["t"]?.toString().orEmpty()
        val description = root["d"]?.toString().orEmpty()
        val levelTag = root["l"]?.toString().orEmpty().ifEmpty { "A1" }
        val iconKey = root["i"]?.toString().orEmpty().ifEmpty { "basics" }
        val accentHex = root["a"] ?: 0xFF0D7377L

        val rawCards = root["c"] as? List<*> ?: emptyList<Any?>()
        val cardsList = rawCards.mapNotNull { entry ->
            val arr = entry as? List<*> ?: return@mapNotNull null
            if (arr.size < 3) return@mapNotNull null
            linkedMapOf<String, Any?>(
                "english" to arr.getOrNull(0)?.toString().orEmpty(),
                "transcription" to arr.getOrNull(1)?.toString().orEmpty(),
                "russian" to arr.getOrNull(2)?.toString().orEmpty(),
                "exampleEn" to arr.getOrNull(3)?.toString().orEmpty(),
                "exampleRu" to arr.getOrNull(4)?.toString().orEmpty(),
                "partOfSpeech" to arr.getOrNull(5)?.toString().orEmpty().ifEmpty { "word" },
                "cefrLevel" to arr.getOrNull(6)?.toString().orEmpty().ifEmpty { levelTag }
            )
        }

        val packObj = linkedMapOf<String, Any?>(
            "packVersion" to 2,
            "decks" to listOf(
                linkedMapOf<String, Any?>(
                    "title" to title,
                    "description" to description,
                    "levelTag" to levelTag,
                    "iconKey" to iconKey,
                    "accentHex" to accentHex,
                    "cards" to cardsList
                )
            ),
            "grammarTopics" to emptyList<Any>()
        )
        return MiniJson.stringify(packObj, indent = 0)
    }

    private fun computeShareId(deck: Deck, cards: List<WordCard>): String {
        val crc = CRC32()
        val sig = "${deck.title}|${deck.levelTag}|${cards.size}|${cards.firstOrNull()?.english}|${cards.lastOrNull()?.english}"
        crc.update(sig.toByteArray(Charsets.UTF_8))
        return crc.value.toString(16).padStart(8, '0').takeLast(8)
    }

    private fun escapeTsv(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '\t' -> sb.append("\\t")
                '\n' -> sb.append("\\n")
                '\r' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun unescapeTsv(raw: String): String {
        if (!raw.contains('\\')) return raw
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    '\\' -> sb.append('\\')
                    else -> sb.append(next)
                }
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    private fun decodeBase64UrlSafe(raw: String): ByteArray {
        val cleaned = raw.trim().replace(' ', '+')
        return runCatching { Base64.getUrlDecoder().decode(cleaned) }
            .recoverCatching { Base64.getDecoder().decode(cleaned) }
            .getOrElse {
                throw IllegalArgumentException("Повреждённые данные колоды в ссылке/QR")
            }
    }

    private fun deflateRaw(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size)
            val buf = ByteArray(4096)
            while (!deflater.finished()) {
                val count = deflater.deflate(buf)
                if (count > 0) out.write(buf, 0, count)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflateRawWithLimit(compressed: ByteArray): String {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(compressed)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    total += count
                    if (total > MAX_DECOMPRESSED_BYTES) {
                        throw IllegalArgumentException("Распакованный пакет превышает допустимый лимит (256 КБ)")
                    }
                    out.write(buf, 0, count)
                }
            }
            out.toString(Charsets.UTF_8.name())
        } catch (err: IllegalArgumentException) {
            throw err
        } catch (_: Throwable) {
            throw IllegalArgumentException("Повреждённые сжатые данные в QR-коде или ссылке")
        } finally {
            inflater.end()
        }
    }

    private fun gzip(input: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(input) }
        return baos.toByteArray()
    }

    private fun gunzipWithLimit(compressed: ByteArray): String {
        val baos = ByteArrayOutputStream()
        try {
            GZIPInputStream(ByteArrayInputStream(compressed)).use { gzipIn ->
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = gzipIn.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > MAX_DECOMPRESSED_BYTES) {
                        throw IllegalArgumentException("Распакованный пакет превышает допустимый лимит (256 КБ)")
                    }
                    baos.write(buf, 0, read)
                }
            }
        } catch (err: IllegalArgumentException) {
            throw err
        } catch (_: Throwable) {
            throw IllegalArgumentException("Повреждённые сжатые данные колоды")
        }
        return baos.toString(Charsets.UTF_8.name())
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        return rawQuery.split("&")
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) return@mapNotNull null
                val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                key to value
            }
            .toMap()
    }
}

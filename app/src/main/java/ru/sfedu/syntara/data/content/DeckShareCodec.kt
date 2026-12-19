package ru.sfedu.syntara.data.content

import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.WordCard
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class ShareLinkResult(
    val deepLink: String,
    val includedCards: Int,
    val totalCards: Int,
    val isTruncatedForQr: Boolean,
    val payloadLength: Int
)

sealed interface DecodedShareLink {
    data class InlinePack(
        val pack: ParsedContentPack,
        val rawPackJson: String
    ) : DecodedShareLink

    data class RemotePackUrl(
        val url: String
    ) : DecodedShareLink
}

/**
 * Encodes and decodes compact shareable `syntara://import` deep links for QR codes and messengers.
 * Uses GZIP + URL-safe Base64 without padding and enforces a strict decompressed size cap.
 */
object DeckShareCodec {

    const val SCHEME = "syntara"
    const val HOST_IMPORT = "import"
    const val DEFAULT_MAX_QR_CHARS = 2_200
    private const val MAX_DECOMPRESSED_BYTES = 256 * 1024 // 256 KB zip-bomb safety cap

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

        // Binary search the maximum number of cards that fit cleanly into a scannable QR code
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

    fun decodeDeepLink(uriString: String): DecodedShareLink {
        val trimmed = uriString.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: throw IllegalArgumentException("Некорректный формат ссылки")

        if (!uri.scheme.equals(SCHEME, ignoreCase = true) ||
            !uri.host.equals(HOST_IMPORT, ignoreCase = true)
        ) {
            throw IllegalArgumentException("Ожидается ссылка формата syntara://import?...")
        }

        val params = parseQueryParams(uri.rawQuery.orEmpty())
        val packParam = params["pack"]?.takeIf { it.isNotBlank() }
        val urlParam = params["url"]?.takeIf { it.isNotBlank() }

        return when {
            packParam != null -> {
                val compressed = runCatching {
                    Base64.getUrlDecoder().decode(packParam)
                }.getOrElse {
                    throw IllegalArgumentException("Повреждённые данные колоды в ссылке/QR")
                }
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
            else -> throw IllegalArgumentException("В ссылке отсутствуют параметры pack или url")
        }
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
        return MiniJson.stringify(packObj)
    }

    private fun gzip(input: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(input) }
        return baos.toByteArray()
    }

    private fun gunzipWithLimit(compressed: ByteArray): String {
        val baos = ByteArrayOutputStream()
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

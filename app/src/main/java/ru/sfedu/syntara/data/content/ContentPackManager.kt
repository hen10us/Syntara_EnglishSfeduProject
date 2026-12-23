package ru.sfedu.syntara.data.content

import ru.sfedu.syntara.data.local.SeedDeckBundle
import ru.sfedu.syntara.data.local.entity.DeckEntity
import ru.sfedu.syntara.data.local.entity.WordCardEntity
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.GrammarExample
import ru.sfedu.syntara.domain.model.GrammarTopic
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.domain.validation.CardValidator
import ru.sfedu.syntara.domain.validation.ValidationResult
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI

/** Validated decks and grammar topics extracted from a Syntara JSON content pack. */
data class ParsedContentPack(
    val packVersion: Int,
    val decks: List<SeedDeckBundle>,
    val grammarTopics: List<GrammarTopic>
)

/** Counts of decks, word cards, and grammar topics imported from a content pack. */
data class ImportSummary(
    val decksImported: Int,
    val cardsImported: Int,
    val grammarTopicsImported: Int
)

/**
 * Parses, validates, exports, and downloads JSON vocabulary & grammar content packs.
 */
object ContentPackManager {

    private const val MAX_PACK_BYTES = 2 * 1024 * 1024 // 2 MB safety cap
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000

    /** Parses and validates a Syntara JSON content pack into deck bundles and grammar topics. */
    fun parsePack(jsonText: String, markDecksBuiltIn: Boolean = false): ParsedContentPack {
        require(jsonText.isNotBlank()) { "Пустой JSON-файл пакета" }
        require(jsonText.length <= MAX_PACK_BYTES) { "Размер пакета превышает допустимый лимит (2 МБ)" }

        val root = MiniJson.parse(jsonText) as? Map<*, *>
            ?: throw IllegalArgumentException("Корень JSON должен быть объектом")

        val version = (root["packVersion"] as? Number)?.toInt() ?: 1
        val rawDecks = root["decks"] as? List<*> ?: emptyList<Any?>()
        val rawTopics = root["grammarTopics"] as? List<*> ?: emptyList<Any?>()

        val parsedDecks = rawDecks.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val title = map["title"]?.toString()?.trim().orEmpty()
            val description = map["description"]?.toString()?.trim().orEmpty()
            if (CardValidator.validateDeck(title, description) !is ValidationResult.Valid) {
                return@mapNotNull null
            }
            val levelTag = CefrLevel.fromCode(map["levelTag"]?.toString()).code
            val iconKey = map["iconKey"]?.toString()?.trim().orEmpty().ifEmpty { "basics" }
            val accentHex = parseHexColor(map["accentHex"], defaultHex = 0xFF0D7377L)

            val rawCards = map["cards"] as? List<*> ?: emptyList<Any?>()
            val validCards = rawCards.mapNotNull { cItem ->
                val cMap = cItem as? Map<*, *> ?: return@mapNotNull null
                val english = cMap["english"]?.toString()?.trim().orEmpty()
                val russian = cMap["russian"]?.toString()?.trim().orEmpty()
                val transcription = cMap["transcription"]?.toString()?.trim().orEmpty()
                val exampleEn = cMap["exampleEn"]?.toString()?.trim().orEmpty()
                val exampleRu = cMap["exampleRu"]?.toString()?.trim().orEmpty()
                val pos = cMap["partOfSpeech"]?.toString()?.trim().orEmpty().ifEmpty { "word" }
                val cardLevel = cMap["cefrLevel"]?.toString()?.let { CefrLevel.fromCode(it).code } ?: levelTag

                if (CardValidator.validateCard(english, russian, transcription, exampleEn, exampleRu) is ValidationResult.Valid) {
                    WordCardEntity(
                        deckId = 0L,
                        english = english,
                        transcription = transcription,
                        russian = russian,
                        exampleEn = exampleEn,
                        exampleRu = exampleRu,
                        partOfSpeech = pos,
                        cefrLevel = cardLevel
                    )
                } else null
            }

            SeedDeckBundle(
                deck = DeckEntity(
                    title = title,
                    description = description,
                    levelTag = levelTag,
                    iconKey = iconKey,
                    accentHex = accentHex,
                    isBuiltIn = markDecksBuiltIn
                ),
                cards = validCards
            )
        }

        val parsedGrammar = rawTopics.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val id = map["id"]?.toString()?.trim().orEmpty()
            val title = map["title"]?.toString()?.trim().orEmpty()
            val category = map["category"]?.toString()?.trim().orEmpty().ifEmpty { "Конструкции" }
            val level = CefrLevel.fromCode(map["level"]?.toString()).code
            val summary = map["summary"]?.toString()?.trim().orEmpty()
            val formula = map["formula"]?.toString()?.trim().orEmpty()
            val explanation = map["explanation"]?.toString()?.trim().orEmpty()
            val mistake = map["commonMistake"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }

            val rules = (map["keyRules"] as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()

            val examples = (map["examples"] as? List<*>)
                ?.mapNotNull { ex ->
                    val exMap = ex as? Map<*, *> ?: return@mapNotNull null
                    val en = exMap["english"]?.toString()?.trim().orEmpty()
                    val ru = exMap["russian"]?.toString()?.trim().orEmpty()
                    if (en.isNotEmpty() && ru.isNotEmpty()) GrammarExample(en, ru) else null
                }
                .orEmpty()

            if (id.isNotEmpty() && title.isNotEmpty() && formula.isNotEmpty() && rules.isNotEmpty()) {
                GrammarTopic(
                    id = id,
                    category = category,
                    level = level,
                    title = title,
                    summary = summary.ifEmpty { explanation.take(90) },
                    formula = formula,
                    explanation = explanation,
                    keyRules = rules,
                    examples = examples,
                    commonMistake = mistake
                )
            } else null
        }

        return ParsedContentPack(
            packVersion = version,
            decks = parsedDecks,
            grammarTopics = parsedGrammar
        )
    }

    /** Serializes a single [deck] and its [cards] into a version-2 Syntara JSON content pack. */
    fun exportDeckToJson(deck: Deck, cards: List<WordCard>): String {
        val deckMap = linkedMapOf<String, Any?>(
            "title" to deck.title,
            "description" to deck.description,
            "levelTag" to deck.levelTag,
            "iconKey" to deck.iconKey,
            "accentHex" to "0x${deck.accentHex.toString(16).uppercase()}",
            "cards" to cards.map { card ->
                linkedMapOf(
                    "english" to card.english,
                    "transcription" to card.transcription,
                    "russian" to card.russian,
                    "exampleEn" to card.exampleEn,
                    "exampleRu" to card.exampleRu,
                    "partOfSpeech" to card.partOfSpeech,
                    "cefrLevel" to card.cefrLevel
                )
            }
        )
        val root = linkedMapOf<String, Any?>(
            "packVersion" to 2,
            "decks" to listOf(deckMap),
            "grammarTopics" to emptyList<Any>()
        )
        return MiniJson.stringify(root)
    }

    /**
     * Fetches a remote JSON pack strictly over HTTPS with timeouts and size limits.
     */
    fun downloadJsonOverHttps(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: throw IllegalArgumentException("Некорректный формат URL")
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw IllegalArgumentException("Разрешена загрузка только по защищённому протоколу HTTPS")
        }
        val conn = (uri.toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Сервер вернул код ответа HTTP $code")
            }
            val sb = StringBuilder()
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                val buf = CharArray(4096)
                var total = 0
                while (true) {
                    val read = reader.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > MAX_PACK_BYTES) {
                        throw IllegalArgumentException("Файл превышает лимит 2 МБ")
                    }
                    sb.append(buf, 0, read)
                }
            }
            return sb.toString()
        } finally {
            conn.disconnect()
        }
    }

    private fun parseHexColor(raw: Any?, defaultHex: Long): Long {
        return when (raw) {
            is Number -> raw.toLong()
            is String -> {
                val cleaned = raw.trim().removePrefix("0x").removePrefix("0X").removePrefix("#")
                cleaned.toLongOrNull(16)?.let {
                    if (cleaned.length == 6) it or 0xFF000000L else it
                } ?: defaultHex
            }
            else -> defaultHex
        }
    }
}

package ru.sfedu.syntara.data.ai

import ru.sfedu.syntara.data.content.ContentPackManager
import ru.sfedu.syntara.data.content.MiniJson
import ru.sfedu.syntara.data.content.ParsedContentPack
import ru.sfedu.syntara.domain.model.AiProvider
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.validation.CardValidator
import ru.sfedu.syntara.domain.validation.ValidationResult
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/** Input parameters describing a vocabulary deck to generate with AI or open lexical APIs. */
data class AiDeckRequest(
    val topic: String,
    val level: CefrLevel,
    val cardCount: Int,
    val provider: AiProvider = AiProvider.FREE_AUTO
)

/** Result of a successful deck generation, including parsed pack data, raw JSON, and model attribution. */
data class AiGeneratedDeckResult(
    val pack: ParsedContentPack,
    val rawPackJson: String,
    val modelUsed: String
)

/** Candidate English word parsed from a Datamuse API response. */
data class DatamuseCandidate(
    val word: String,
    val partOfSpeech: String,
    val definition: String
)

/**
 * Generates validated Syntara vocabulary decks on any topic.
 *
 * Default mode ([AiProvider.FREE_AUTO]) requires NO API key: it tries Pollinations AI first
 * and seamlessly falls back to open, key-free APIs (Datamuse + Free Dictionary API + MyMemory).
 * Users can also optionally connect OpenRouter (:free DeepSeek/Qwen), Groq, DeepSeek, or Qwen
 * using their own API key stored locally on device.
 */
object AiDeckGenerator {

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val FAST_GET_TIMEOUT_MS = 7_000
    private const val MAX_RESPONSE_BYTES = 512 * 1024

    private const val POLLINATIONS_ENDPOINT = "https://text.pollinations.ai/openai"
    private const val OPENROUTER_ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
    private const val GROQ_ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"
    private const val DEEPSEEK_ENDPOINT = "https://api.deepseek.com/chat/completions"
    private const val QWEN_ENDPOINT = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1/chat/completions"

    private const val DATAMUSE_BASE = "https://api.datamuse.com/words"
    private const val FREE_DICT_BASE = "https://api.dictionaryapi.dev/api/v2/entries/en"
    private const val MYMEMORY_BASE = "https://api.mymemory.translated.net/get"

    private const val APP_REFERER = "https://github.com/hen10us/Syntara_EnglishSfeduProject"

    private val CYRILLIC_REGEX = Regex("[\\u0400-\\u04FF]")
    private val LATIN_WORD_REGEX = Regex("^[a-zA-Z][a-zA-Z\\s\\-]{1,28}$")
    private val THINK_BLOCK_REGEX = Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE)

    /** Builds the structured JSON-only instruction prompt for the requested topic, level, and card count. */
    fun buildPrompt(request: AiDeckRequest): String {
        val count = request.cardCount.coerceIn(5, 20)
        val safeTopic = request.topic.trim().replace("\n", " ")
        return """
            You are an expert English-Russian linguist and curriculum designer.
            Create a compact, accurate vocabulary deck for a Russian-speaking learner.
            Topic: "$safeTopic"
            Target CEFR level: ${request.level.code}
            Exact number of unique words/phrases: $count

            Respond with STRICT raw JSON only (no markdown fences, no commentary, no trailing commas) matching this exact schema:
            {
              "packVersion": 2,
              "decks": [
                {
                  "title": "Short Russian title (<= 40 chars)",
                  "description": "One concise Russian sentence describing the deck",
                  "levelTag": "${request.level.code}",
                  "iconKey": "basics",
                  "accentHex": "0xFF0D7377",
                  "cards": [
                    {
                      "english": "word or short phrase",
                      "transcription": "/IPA/",
                      "russian": "точный русский перевод (1-3 слова)",
                      "exampleEn": "Natural short English example sentence.",
                      "exampleRu": "Естественный перевод примера на русский.",
                      "partOfSpeech": "noun|verb|adj|adv|phrase",
                      "cefrLevel": "${request.level.code}"
                    }
                  ]
                }
              ],
              "grammarTopics": []
            }

            Allowed iconKey values: basics, travel, tech, business, phrases, academic.
            Allowed accentHex values: 0xFF0D7377, 0xFFD95D39, 0xFF0369A1, 0xFFB57B00, 0xFF15803D, 0xFF334155.
            Ensure every card has real IPA transcription, accurate Russian translation, and a clean example sentence.
        """.trimIndent()
    }

    /** Serializes an OpenAI-compatible chat completions request body as compact JSON. */
    fun buildOpenAiRequestBody(
        model: String,
        prompt: String,
        useJsonObjectFormat: Boolean = false,
        includeTemperature: Boolean = true
    ): String {
        val body = linkedMapOf<String, Any?>(
            "model" to model,
            "messages" to listOf(
                linkedMapOf("role" to "user", "content" to prompt)
            )
        )
        if (includeTemperature) {
            body["temperature"] = 0.4
        }
        if (useJsonObjectFormat) {
            body["response_format"] = linkedMapOf("type" to "json_object")
        }
        return MiniJson.stringify(body, indent = 0)
    }

    /** Extracts the assistant message content from an OpenAI-compatible JSON response, throwing on API errors. */
    fun parseOpenAiResponseText(apiResponseJson: String): String {
        val root = MiniJson.parse(apiResponseJson) as? Map<*, *>
            ?: throw IllegalStateException("Пустой или некорректный ответ от сервера")

        val errorObj = root["error"] as? Map<*, *>
        if (errorObj != null) {
            val msg = errorObj["message"]?.toString()?.trim().orEmpty()
                .ifEmpty { "Ошибка API провайдера" }
            throw IllegalStateException(msg)
        }

        val choices = root["choices"] as? List<*>
            ?: throw IllegalStateException("Ответ модели не содержит choices")
        val first = choices.firstOrNull() as? Map<*, *>
            ?: throw IllegalStateException("Ответ модели не содержит choices[0]")
        val message = first["message"] as? Map<*, *>
            ?: throw IllegalStateException("Ответ модели не содержит message")

        val content = message["content"]?.toString()?.trim().orEmpty()
        if (content.isEmpty()) {
            throw IllegalStateException("Модель вернула пустой ответ")
        }
        return content
    }

    /** Strips thinking blocks and markdown fences to isolate the outermost JSON object from raw model output. */
    fun extractJsonFromModelResponse(rawText: String): String {
        var cleaned = rawText.replace(THINK_BLOCK_REGEX, "").trim()
        if (cleaned.contains("```")) {
            val fenceStart = cleaned.indexOf("```")
            val afterOpening = cleaned.indexOf('\n', fenceStart)
            if (afterOpening != -1) {
                val closingFence = cleaned.indexOf("```", afterOpening + 1)
                if (closingFence != -1) {
                    cleaned = cleaned.substring(afterOpening + 1, closingFence).trim()
                }
            }
        }
        val firstBrace = cleaned.indexOf('{')
        val lastBrace = cleaned.lastIndexOf('}')
        if (firstBrace == -1 || lastBrace <= firstBrace) {
            throw IllegalArgumentException("Ответ ИИ не содержит валидного JSON-объекта")
        }
        return cleaned.substring(firstBrace, lastBrace + 1)
    }

    /** Parses a Datamuse JSON array into filtered English lexical candidates with parts of speech and definitions. */
    fun parseDatamuseWords(jsonText: String): List<DatamuseCandidate> {
        val root = runCatching { MiniJson.parse(jsonText) as? List<*> }.getOrNull() ?: return emptyList()
        return root.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val word = map["word"]?.toString()?.trim()?.lowercase().orEmpty()
            if (word.length !in 3..24 || !LATIN_WORD_REGEX.matches(word)) return@mapNotNull null

            val tags = (map["tags"] as? List<*>)?.mapNotNull { it?.toString()?.lowercase() }.orEmpty()
            if ("prop" in tags) return@mapNotNull null

            val pos = when {
                "v" in tags -> "verb"
                "adj" in tags -> "adj"
                "adv" in tags -> "adv"
                "n" in tags -> "noun"
                word.contains(' ') -> "phrase"
                else -> "word"
            }
            val rawDef = (map["defs"] as? List<*>)?.firstOrNull()?.toString().orEmpty()
            val cleanedDef = rawDef.substringAfter('\t', rawDef)
                .replace(Regex("^\\([^)]*\\)\\s*"), "")
                .trim()
                .take(120)

            DatamuseCandidate(
                word = word,
                partOfSpeech = pos,
                definition = cleanedDef
            )
        }
    }

    /** Extracts the first available IPA phonetic transcription and example sentence from a Free Dictionary API payload. */
    fun parseFreeDictionaryEntry(jsonText: String): Pair<String, String?> {
        val root = runCatching { MiniJson.parse(jsonText) as? List<*> }.getOrNull() ?: return "" to null
        val first = root.firstOrNull() as? Map<*, *> ?: return "" to null

        var ipa = first["phonetic"]?.toString()?.trim().orEmpty()
        if (ipa.isEmpty()) {
            val phonetics = first["phonetics"] as? List<*> ?: emptyList<Any?>()
            ipa = phonetics.mapNotNull { (it as? Map<*, *>)?.get("text")?.toString()?.trim() }
                .firstOrNull { it.isNotEmpty() }
                .orEmpty()
        }

        var example: String? = null
        val meanings = first["meanings"] as? List<*> ?: emptyList<Any?>()
        outer@ for (m in meanings) {
            val defs = (m as? Map<*, *>)?.get("definitions") as? List<*> ?: continue
            for (d in defs) {
                val ex = (d as? Map<*, *>)?.get("example")?.toString()?.trim()
                if (!ex.isNullOrBlank() && ex.length <= 140) {
                    example = ex
                    break@outer
                }
            }
        }
        return ipa to example
    }

    /** Extracts the translated text from a MyMemory API JSON response, or returns `null` on warnings or empty output. */
    fun parseMyMemoryTranslation(jsonText: String): String? {
        val root = runCatching { MiniJson.parse(jsonText) as? Map<*, *> }.getOrNull() ?: return null
        val data = root["responseData"] as? Map<*, *> ?: return null
        val translated = data["translatedText"]?.toString()?.trim().orEmpty()
        if (translated.isEmpty() || translated.startsWith("MYMEMORY WARNING", ignoreCase = true)) {
            return null
        }
        return translated
    }

    /**
     * Validates the request and generates a vocabulary deck using the selected AI provider
     * or the key-free fallback pipeline.
     */
    fun generateDeckPack(request: AiDeckRequest, apiKey: String = ""): AiGeneratedDeckResult {
        val cleanTopic = request.topic.trim()
        val topicValidation = CardValidator.validateAiTopic(cleanTopic)
        if (topicValidation is ValidationResult.Invalid) {
            throw IllegalArgumentException(topicValidation.messageRu)
        }
        val cleanKey = apiKey.trim()
        if (request.provider.requiresKey && cleanKey.isEmpty()) {
            throw IllegalArgumentException(
                "Для провайдера «${request.provider.titleRu}» требуется API-ключ. Введите его ниже или выберите бесплатный режим без ключа."
            )
        }

        val normalizedRequest = request.copy(
            topic = cleanTopic,
            cardCount = request.cardCount.coerceIn(5, 20)
        )

        return when (normalizedRequest.provider) {
            AiProvider.FREE_AUTO -> generateFreeAuto(normalizedRequest)
            AiProvider.OPENROUTER_FREE -> generateOpenAiCompatible(
                request = normalizedRequest,
                endpoint = OPENROUTER_ENDPOINT,
                models = listOf(
                    "openrouter/free",
                    "deepseek/deepseek-r1-0528:free",
                    "qwen/qwen3-235b-a22b:free"
                ),
                apiKey = cleanKey,
                useJsonObjectFormat = false,
                extraHeaders = mapOf(
                    "HTTP-Referer" to APP_REFERER,
                    "X-Title" to "Syntara"
                ),
                providerLabel = "OpenRouter"
            )
            AiProvider.GROQ_FREE -> generateOpenAiCompatible(
                request = normalizedRequest,
                endpoint = GROQ_ENDPOINT,
                models = listOf("qwen/qwen3-32b", "llama-3.3-70b-versatile"),
                apiKey = cleanKey,
                useJsonObjectFormat = false,
                extraHeaders = emptyMap(),
                providerLabel = "Groq"
            )
            AiProvider.DEEPSEEK -> generateOpenAiCompatible(
                request = normalizedRequest,
                endpoint = DEEPSEEK_ENDPOINT,
                models = listOf("deepseek-chat"),
                apiKey = cleanKey,
                useJsonObjectFormat = true,
                extraHeaders = emptyMap(),
                providerLabel = "DeepSeek"
            )
            AiProvider.QWEN -> generateOpenAiCompatible(
                request = normalizedRequest,
                endpoint = QWEN_ENDPOINT,
                models = listOf("qwen-plus", "qwen-turbo"),
                apiKey = cleanKey,
                useJsonObjectFormat = true,
                extraHeaders = emptyMap(),
                providerLabel = "Qwen"
            )
        }
    }

    private fun generateFreeAuto(request: AiDeckRequest): AiGeneratedDeckResult {
        // Primary: Pollinations AI anonymous OpenAI-compatible endpoint
        val pollinationsError = try {
            val prompt = buildPrompt(request)
            val body = buildOpenAiRequestBody(
                model = "openai",
                prompt = prompt,
                useJsonObjectFormat = false,
                includeTemperature = false
            )
            val responseJson = postJsonHttps(
                fullUrl = POLLINATIONS_ENDPOINT,
                jsonBody = body,
                apiKey = "",
                extraHeaders = emptyMap(),
                readTimeoutMs = 20_000
            )
            val modelText = parseOpenAiResponseText(responseJson)
            val packJson = extractJsonFromModelResponse(modelText)
            val parsed = ContentPackManager.parsePack(packJson, markDecksBuiltIn = false)
            if (parsed.decks.isNotEmpty() && parsed.decks.sumOf { it.cards.size } > 0) {
                return AiGeneratedDeckResult(
                    pack = parsed,
                    rawPackJson = packJson,
                    modelUsed = "Pollinations AI (бесплатно)"
                )
            }
            "пустой список карточек"
        } catch (err: Throwable) {
            err.message ?: "недоступен"
        }

        // Fallback: Open key-free lexical APIs (Datamuse + Free Dictionary API + MyMemory)
        return try {
            buildDeckFromFreeOpenApis(request)
        } catch (fallbackErr: Throwable) {
            throw IllegalStateException(
                "Бесплатный генератор временно недоступен. Проверьте интернет или выберите DeepSeek / Qwen / OpenRouter с ключом.\n" +
                    "Pollinations: $pollinationsError\n" +
                    "Открытые словари: ${fallbackErr.message}"
            )
        }
    }

    private fun buildDeckFromFreeOpenApis(request: AiDeckRequest): AiGeneratedDeckResult {
        val rawTopic = request.topic.trim()
        val englishTopic = if (CYRILLIC_REGEX.containsMatchIn(rawTopic)) {
            translateText(rawTopic, "ru|en")?.lowercase()?.trim() ?: rawTopic
        } else {
            rawTopic.lowercase()
        }

        val encodedTopic = URLEncoder.encode(englishTopic, "UTF-8")
        val collected = LinkedHashMap<String, DatamuseCandidate>()

        runCatching {
            val trgJson = getTextHttps("$DATAMUSE_BASE?rel_trg=$encodedTopic&md=dp&max=30")
            parseDatamuseWords(trgJson).forEach { collected.putIfAbsent(it.word, it) }
        }
        if (collected.size < request.cardCount) {
            runCatching {
                val mlJson = getTextHttps("$DATAMUSE_BASE?ml=$encodedTopic&md=dp&max=30")
                parseDatamuseWords(mlJson).forEach { collected.putIfAbsent(it.word, it) }
            }
        }

        val selected = collected.values
            .filter { !it.word.equals(englishTopic, ignoreCase = true) }
            .ifEmpty { collected.values.toList() }
            .take(request.cardCount)

        if (selected.isEmpty()) {
            throw IllegalStateException("Не удалось подобрать слова по теме «$rawTopic». Попробуйте формулировку на английском (например: medicine, startups, cinema).")
        }

        val cardsList = mutableListOf<Map<String, Any?>>()
        for (candidate in selected) {
            val encodedWord = URLEncoder.encode(candidate.word, "UTF-8")
            val (ipa, dictExample) = runCatching {
                val dictJson = getTextHttps("$FREE_DICT_BASE/$encodedWord")
                parseFreeDictionaryEntry(dictJson)
            }.getOrDefault("" to null)

            val russianTranslation = translateText(candidate.word, "en|ru")
                ?.replaceFirstChar { it.lowercase() }
                ?.take(60)
                ?: continue

            val exampleEn = dictExample
                ?: candidate.definition.takeIf { it.isNotBlank() }?.let {
                    "${candidate.word.replaceFirstChar { c -> c.uppercase() }}: $it."
                }
                ?: "We use the word \"${candidate.word}\" in everyday context."

            val exampleRu = if (dictExample != null) {
                translateText(dictExample, "en|ru").orEmpty()
                    .ifBlank { "Пример употребления слова «$russianTranslation»." }
            } else {
                "Слово «$russianTranslation» по теме «$rawTopic»."
            }

            cardsList.add(
                linkedMapOf(
                    "english" to candidate.word,
                    "transcription" to ipa,
                    "russian" to russianTranslation,
                    "exampleEn" to exampleEn.take(160),
                    "exampleRu" to exampleRu.take(160),
                    "partOfSpeech" to candidate.partOfSpeech,
                    "cefrLevel" to request.level.code
                )
            )
        }

        if (cardsList.isEmpty()) {
            throw IllegalStateException("Словарные API не вернули валидных переводов для темы «$rawTopic»")
        }

        val deckTitle = rawTopic.replaceFirstChar { it.uppercase() }.take(40)
        val packObj = linkedMapOf<String, Any?>(
            "packVersion" to 2,
            "decks" to listOf(
                linkedMapOf(
                    "title" to deckTitle,
                    "description" to "Подборка слов по теме «$rawTopic» (${request.level.code}), собранная из открытых словарей.",
                    "levelTag" to request.level.code,
                    "iconKey" to "basics",
                    "accentHex" to "0xFF0D7377",
                    "cards" to cardsList
                )
            ),
            "grammarTopics" to emptyList<Any>()
        )
        val packJson = MiniJson.stringify(packObj)
        val parsed = ContentPackManager.parsePack(packJson, markDecksBuiltIn = false)
        if (parsed.decks.isEmpty() || parsed.decks.sumOf { it.cards.size } == 0) {
            throw IllegalStateException("Не удалось сформировать валидные карточки")
        }
        return AiGeneratedDeckResult(
            pack = parsed,
            rawPackJson = packJson,
            modelUsed = "Открытые словари (Datamuse + Dictionary API + MyMemory)"
        )
    }

    private fun translateText(text: String, langPair: String): String? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val encodedPair = URLEncoder.encode(langPair, "UTF-8")
        return runCatching {
            val json = getTextHttps("$MYMEMORY_BASE?q=$encoded&langpair=$encodedPair")
            parseMyMemoryTranslation(json)
        }.getOrNull()
    }

    private fun generateOpenAiCompatible(
        request: AiDeckRequest,
        endpoint: String,
        models: List<String>,
        apiKey: String,
        useJsonObjectFormat: Boolean,
        extraHeaders: Map<String, String>,
        providerLabel: String
    ): AiGeneratedDeckResult {
        val prompt = buildPrompt(request)
        val errors = mutableListOf<String>()

        for (model in models) {
            try {
                val payload = buildOpenAiRequestBody(
                    model = model,
                    prompt = prompt,
                    useJsonObjectFormat = useJsonObjectFormat,
                    includeTemperature = true
                )
                val rawResponse = postJsonHttps(
                    fullUrl = endpoint,
                    jsonBody = payload,
                    apiKey = apiKey,
                    extraHeaders = extraHeaders,
                    readTimeoutMs = READ_TIMEOUT_MS
                )
                val modelText = parseOpenAiResponseText(rawResponse)
                val packJson = extractJsonFromModelResponse(modelText)
                val parsed = ContentPackManager.parsePack(packJson, markDecksBuiltIn = false)
                if (parsed.decks.isEmpty() || parsed.decks.sumOf { it.cards.size } == 0) {
                    throw IllegalStateException("Модель не вернула ни одной валидной карточки")
                }
                return AiGeneratedDeckResult(
                    pack = parsed,
                    rawPackJson = packJson,
                    modelUsed = "$providerLabel ($model)"
                )
            } catch (err: Throwable) {
                val safeMsg = redactKey(err.message ?: "Сетевая ошибка", apiKey)
                errors.add("$model: $safeMsg")
            }
        }

        throw IllegalStateException(
            "Не удалось сгенерировать колоду через $providerLabel. Проверьте ключ и интернет.\n" +
                errors.joinToString("\n")
        )
    }

    private fun getTextHttps(fullUrl: String): String {
        val uri = URI(fullUrl)
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw IllegalArgumentException("Разрешены только HTTPS-запросы")
        }
        val conn = (uri.toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = FAST_GET_TIMEOUT_MS
            readTimeout = FAST_GET_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SyntaraAndroid/1.2")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            return readStreamLimited(conn.inputStream)
        } finally {
            conn.disconnect()
        }
    }

    private fun postJsonHttps(
        fullUrl: String,
        jsonBody: String,
        apiKey: String,
        extraHeaders: Map<String, String>,
        readTimeoutMs: Int
    ): String {
        val uri = URI(fullUrl)
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw IllegalArgumentException("Разрешены только HTTPS-запросы")
        }
        val conn = (uri.toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = readTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            if (apiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { readStreamLimited(it) }.orEmpty()

            if (code !in 200..299) {
                val detail = runCatching {
                    val map = MiniJson.parse(body) as? Map<*, *>
                    (map?.get("error") as? Map<*, *>)?.get("message")?.toString()
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP $code"
                throw IllegalStateException("HTTP $code: ${redactKey(detail, apiKey)}")
            }
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun readStreamLimited(input: java.io.InputStream): String {
        val sb = StringBuilder()
        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
            val buf = CharArray(4096)
            var total = 0
            while (true) {
                val read = reader.read(buf)
                if (read == -1) break
                total += read
                if (total > MAX_RESPONSE_BYTES) {
                    throw IllegalStateException("Ответ сервера превысил лимит 512 КБ")
                }
                sb.append(buf, 0, read)
            }
        }
        return sb.toString()
    }

    private fun redactKey(text: String, secret: String): String {
        if (secret.isEmpty()) return text
        return text.replace(secret, "***REDACTED***")
    }
}

package ru.sfedu.syntara.data.ai

import ru.sfedu.syntara.data.content.ContentPackManager
import ru.sfedu.syntara.data.content.MiniJson
import ru.sfedu.syntara.data.content.ParsedContentPack
import ru.sfedu.syntara.domain.model.CefrLevel
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

data class AiDeckRequest(
    val topic: String,
    val level: CefrLevel,
    val cardCount: Int
)

data class AiGeneratedDeckResult(
    val pack: ParsedContentPack,
    val rawPackJson: String,
    val modelUsed: String
)

/**
 * Generates validated Syntara vocabulary decks on any topic via Google Gemini HTTPS API.
 * Supports both AI Studio keys ("AIza...") and Vertex AI Express keys ("AQ....") with
 * automatic fallback and strict secret redaction in all error diagnostics.
 */
object GeminiDeckGenerator {

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_RESPONSE_BYTES = 512 * 1024

    private data class EndpointCandidate(val name: String, val baseUrl: String)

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

    fun buildRequestBody(prompt: String): String {
        val body = linkedMapOf<String, Any?>(
            "contents" to listOf(
                linkedMapOf(
                    "role" to "user",
                    "parts" to listOf(linkedMapOf("text" to prompt))
                )
            ),
            "generationConfig" to linkedMapOf(
                "temperature" to 0.4,
                "responseMimeType" to "application/json"
            )
        )
        return MiniJson.stringify(body, indent = 0)
    }

    fun parseGeminiResponseText(apiResponseJson: String): String {
        val root = MiniJson.parse(apiResponseJson) as? Map<*, *>
            ?: throw IllegalStateException("Пустой или некорректный ответ от Gemini API")

        val errorObj = root["error"] as? Map<*, *>
        if (errorObj != null) {
            val msg = errorObj["message"]?.toString()?.trim().orEmpty()
                .ifEmpty { "Ошибка Gemini API" }
            throw IllegalStateException(msg)
        }

        val candidates = root["candidates"] as? List<*>
            ?: throw IllegalStateException("Модель не вернула вариантов ответа")
        val first = candidates.firstOrNull() as? Map<*, *>
            ?: throw IllegalStateException("Ответ модели не содержит candidates[0]")
        val content = first["content"] as? Map<*, *>
            ?: throw IllegalStateException("Ответ модели не содержит content")
        val parts = content["parts"] as? List<*>
            ?: throw IllegalStateException("Ответ модели не содержит parts")

        val text = parts.mapNotNull { (it as? Map<*, *>)?.get("text")?.toString() }
            .joinToString("\n")
            .trim()
        if (text.isEmpty()) {
            throw IllegalStateException("Модель вернула пустой текст")
        }
        return text
    }

    fun extractJsonFromModelResponse(rawText: String): String {
        var cleaned = rawText.trim()
        if (cleaned.startsWith("```")) {
            val firstNewline = cleaned.indexOf('\n')
            if (firstNewline != -1) {
                cleaned = cleaned.substring(firstNewline + 1)
            }
            val closingFence = cleaned.lastIndexOf("```")
            if (closingFence != -1) {
                cleaned = cleaned.substring(0, closingFence)
            }
            cleaned = cleaned.trim()
        }
        val firstBrace = cleaned.indexOf('{')
        val lastBrace = cleaned.lastIndexOf('}')
        if (firstBrace == -1 || lastBrace <= firstBrace) {
            throw IllegalArgumentException("Ответ ИИ не содержит валидного JSON-объекта")
        }
        return cleaned.substring(firstBrace, lastBrace + 1)
    }

    fun generateDeckPack(request: AiDeckRequest, apiKey: String): AiGeneratedDeckResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw IllegalArgumentException(
                "API-ключ Google Gemini не задан. Добавьте его в настройках Профиля или в local.properties."
            )
        }
        if (request.topic.trim().length < 2) {
            throw IllegalArgumentException("Введите тему колоды (минимум 2 символа)")
        }

        val candidates = if (cleanKey.startsWith("AQ.")) {
            listOf(
                EndpointCandidate(
                    "Vertex AI Express (gemini-2.5-flash)",
                    "https://aiplatform.googleapis.com/v1/publishers/google/models/gemini-2.5-flash:generateContent"
                ),
                EndpointCandidate(
                    "AI Studio (gemini-2.5-flash)",
                    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
                ),
                EndpointCandidate(
                    "AI Studio (gemini-2.0-flash)",
                    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent"
                )
            )
        } else {
            listOf(
                EndpointCandidate(
                    "AI Studio (gemini-2.5-flash)",
                    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
                ),
                EndpointCandidate(
                    "AI Studio (gemini-2.0-flash)",
                    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent"
                ),
                EndpointCandidate(
                    "Vertex AI Express (gemini-2.5-flash)",
                    "https://aiplatform.googleapis.com/v1/publishers/google/models/gemini-2.5-flash:generateContent"
                )
            )
        }

        val payloadJson = buildRequestBody(buildPrompt(request))
        val encodedKey = URLEncoder.encode(cleanKey, "UTF-8")
        val errors = mutableListOf<String>()

        for (candidate in candidates) {
            try {
                val rawResponse = postJsonHttps("${candidate.baseUrl}?key=$encodedKey", payloadJson, cleanKey)
                val modelText = parseGeminiResponseText(rawResponse)
                val packJson = extractJsonFromModelResponse(modelText)
                val parsed = ContentPackManager.parsePack(packJson, markDecksBuiltIn = false)
                val validCardsCount = parsed.decks.sumOf { it.cards.size }
                if (parsed.decks.isEmpty() || validCardsCount == 0) {
                    throw IllegalStateException("ИИ не вернул ни одной валидной карточки")
                }
                return AiGeneratedDeckResult(
                    pack = parsed,
                    rawPackJson = packJson,
                    modelUsed = candidate.name
                )
            } catch (err: Throwable) {
                val safeMsg = redactKey(err.message ?: "Сетевая ошибка", cleanKey)
                errors.add("${candidate.name}: $safeMsg")
            }
        }

        throw IllegalStateException(
            "Не удалось сгенерировать колоду через Gemini API. Проверьте ключ, регион и интернет.\n" +
                errors.joinToString("\n")
        )
    }

    private fun postJsonHttps(fullUrl: String, jsonBody: String, secretToRedact: String): String {
        val uri = URI(fullUrl)
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw IllegalArgumentException("Разрешены только HTTPS-запросы")
        }
        val conn = (uri.toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { input ->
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
                sb.toString()
            }.orEmpty()

            if (code !in 200..299) {
                val detail = runCatching {
                    val map = MiniJson.parse(body) as? Map<*, *>
                    (map?.get("error") as? Map<*, *>)?.get("message")?.toString()
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP $code"
                throw IllegalStateException("HTTP $code: ${redactKey(detail, secretToRedact)}")
            }
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun redactKey(text: String, secret: String): String {
        if (secret.isEmpty()) return text
        return text.replace(secret, "***REDACTED***")
    }
}

package ru.sfedu.syntara.data.content

import androidx.compose.runtime.Immutable

/** Metadata describing a downloadable vocabulary or grammar pack in the remote content catalog. */
@Immutable
data class RemotePackItem(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val levelTag: String,
    val version: Int,
    val cardsCount: Int,
    val grammarCount: Int,
    val sizeKb: Int,
    val relativePath: String,
    val downloadUrl: String
)

/** Parsed remote content catalog manifest listing available downloadable packs. */
@Immutable
data class RemoteCatalog(
    val catalogVersion: Int,
    val updatedAt: String,
    val packs: List<RemotePackItem>
)

/**
 * Loads the cloud catalog manifest and downloads vocabulary/grammar packs from the public
 * GitHub Content Hub over HTTPS with automatic fallback to the week-10 branch before merge.
 */
object RemoteCatalogManager {

    const val PRIMARY_MANIFEST_URL =
        "https://raw.githubusercontent.com/hen10us/Syntara_EnglishSfeduProject/main/content-hub/manifest.json"
    const val FALLBACK_BRANCH_BASE_URL =
        "https://raw.githubusercontent.com/hen10us/Syntara_EnglishSfeduProject/week-10/cloud-hub-audio-ai-qr-widget/content-hub/"

    /** Parses raw `manifest.json` text into a [RemoteCatalog] with validated pack entries. */
    fun parseManifest(jsonText: String): RemoteCatalog {
        require(jsonText.isNotBlank()) { "Пустой manifest облачного каталога" }
        val root = MiniJson.parse(jsonText) as? Map<*, *>
            ?: throw IllegalArgumentException("Некорректный формат manifest.json")

        val catalogVersion = (root["catalogVersion"] as? Number)?.toInt() ?: 1
        val updatedAt = root["updatedAt"]?.toString()?.trim().orEmpty()
        val rawPacks = root["packs"] as? List<*> ?: emptyList<Any?>()

        val packs = rawPacks.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val id = map["id"]?.toString()?.trim().orEmpty()
            val title = map["title"]?.toString()?.trim().orEmpty()
            val downloadUrl = map["downloadUrl"]?.toString()?.trim().orEmpty()
            if (id.isEmpty() || title.isEmpty() || downloadUrl.isEmpty()) return@mapNotNull null

            RemotePackItem(
                id = id,
                title = title,
                description = map["description"]?.toString()?.trim().orEmpty(),
                category = map["category"]?.toString()?.trim().orEmpty().ifEmpty { "vocabulary" },
                levelTag = map["levelTag"]?.toString()?.trim().orEmpty().ifEmpty { "A1" },
                version = (map["version"] as? Number)?.toInt() ?: 1,
                cardsCount = (map["cardsCount"] as? Number)?.toInt() ?: 0,
                grammarCount = (map["grammarCount"] as? Number)?.toInt() ?: 0,
                sizeKb = (map["sizeKb"] as? Number)?.toInt() ?: 1,
                relativePath = map["relativePath"]?.toString()?.trim().orEmpty(),
                downloadUrl = downloadUrl
            )
        }

        return RemoteCatalog(
            catalogVersion = catalogVersion,
            updatedAt = updatedAt,
            packs = packs
        )
    }

    /** Downloads and parses the remote catalog manifest over HTTPS with fallback branch support on HTTP 404. */
    fun fetchManifest(): RemoteCatalog {
        val json = try {
            ContentPackManager.downloadJsonOverHttps(PRIMARY_MANIFEST_URL)
        } catch (err: IllegalStateException) {
            if (err.message?.contains("HTTP 404") == true) {
                ContentPackManager.downloadJsonOverHttps("${FALLBACK_BRANCH_BASE_URL}manifest.json")
            } else {
                throw err
            }
        }
        return parseManifest(json)
    }

    /** Downloads raw JSON for a [RemotePackItem] over HTTPS, falling back to the secondary branch on HTTP 404. */
    fun downloadPackJson(item: RemotePackItem): String {
        return try {
            ContentPackManager.downloadJsonOverHttps(item.downloadUrl)
        } catch (err: IllegalStateException) {
            if (err.message?.contains("HTTP 404") == true && item.relativePath.isNotBlank()) {
                val safeRel = item.relativePath.trimStart('/')
                ContentPackManager.downloadJsonOverHttps("$FALLBACK_BRANCH_BASE_URL$safeRel")
            } else {
                throw err
            }
        }
    }
}

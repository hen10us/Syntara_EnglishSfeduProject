package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.data.content.ContentPackManager
import ru.sfedu.syntara.data.content.RemoteCatalogManager
import ru.sfedu.syntara.domain.validation.CardValidator
import ru.sfedu.syntara.domain.validation.ValidationResult
import java.io.File

class RemoteCatalogIntegrityTest {

    private fun resolveProjectFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("../$relativePath")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("File not found: $relativePath")
    }

    @Test
    fun `content-hub manifest matches bundled asset manifest and all packs are valid`() {
        val hubManifestText = resolveProjectFile("content-hub/manifest.json").readText(Charsets.UTF_8)
        val assetManifestText = resolveProjectFile("app/src/main/assets/content/catalog_manifest.json")
            .readText(Charsets.UTF_8)
        assertEquals("Asset catalog_manifest.json must match content-hub/manifest.json", hubManifestText, assetManifestText)

        val builtinGrammarText = resolveProjectFile("app/src/main/assets/content/grammar_topics.json")
            .readText(Charsets.UTF_8)
        val builtinGrammarIds = ContentPackManager.parsePack(builtinGrammarText).grammarTopics.map { it.id }.toSet()

        val catalog = RemoteCatalogManager.parseManifest(hubManifestText)
        assertEquals(10, catalog.packs.size)

        var totalCards = 0
        var totalGrammar = 0
        val seenGrammarIds = mutableSetOf<String>()

        catalog.packs.forEach { item ->
            assertTrue("Pack downloadUrl must be HTTPS: ${item.id}", item.downloadUrl.startsWith("https://"))
            val packFile = resolveProjectFile("content-hub/${item.relativePath}")
            val packJson = packFile.readText(Charsets.UTF_8)
            val parsed = ContentPackManager.parsePack(packJson, markDecksBuiltIn = false)

            val cardsInPack = parsed.decks.flatMap { it.cards }
            assertEquals("Card count mismatch in ${item.id}", item.cardsCount, cardsInPack.size)
            assertEquals("Grammar count mismatch in ${item.id}", item.grammarCount, parsed.grammarTopics.size)

            parsed.decks.forEach { bundle ->
                val deckValidation = CardValidator.validateDeck(bundle.deck.title, bundle.deck.description)
                assertTrue("Invalid deck in ${item.id}: $deckValidation", deckValidation is ValidationResult.Valid)

                val uniqueWords = mutableSetOf<String>()
                bundle.cards.forEach { card ->
                    val key = card.english.trim().lowercase()
                    assertTrue("Duplicate word '${card.english}' in ${item.id}", uniqueWords.add(key))
                    val cardValidation = CardValidator.validateCard(
                        english = card.english,
                        russian = card.russian,
                        transcription = card.transcription,
                        exampleEn = card.exampleEn,
                        exampleRu = card.exampleRu
                    )
                    assertTrue("Invalid card '${card.english}' in ${item.id}: $cardValidation", cardValidation is ValidationResult.Valid)
                }
            }

            parsed.grammarTopics.forEach { topic ->
                assertTrue("Grammar ID collision with built-in: ${topic.id}", topic.id !in builtinGrammarIds)
                assertTrue("Duplicate remote grammar ID: ${topic.id}", seenGrammarIds.add(topic.id))
            }

            totalCards += cardsInPack.size
            totalGrammar += parsed.grammarTopics.size
        }

        assertTrue("Expected >= 350 remote cards, got $totalCards", totalCards >= 350)
        assertTrue("Expected >= 16 remote grammar topics, got $totalGrammar", totalGrammar >= 16)
    }
}

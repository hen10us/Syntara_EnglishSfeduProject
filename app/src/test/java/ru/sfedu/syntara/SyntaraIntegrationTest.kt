package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.data.ai.AiDeckGenerator
import ru.sfedu.syntara.data.content.ContentPackManager
import ru.sfedu.syntara.data.content.DeckShareCodec
import ru.sfedu.syntara.data.content.DecodedShareLink
import ru.sfedu.syntara.data.content.RemoteCatalogManager
import ru.sfedu.syntara.data.local.entity.toDomain
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.engine.ControlTestEngine
import ru.sfedu.syntara.domain.engine.PlacementTestEngine
import ru.sfedu.syntara.domain.engine.ReviewOutcome
import ru.sfedu.syntara.domain.engine.SpacedRepetitionEngine
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.domain.validation.CardValidator
import ru.sfedu.syntara.domain.validation.ValidationResult
import ru.sfedu.syntara.ui.screens.training.TrainingDeckPickerViewModel
import java.io.File
import java.time.LocalDate

/**
 * Cross-module integration test suite verifying end-to-end data flows between
 * engines, validators, JSON codecs, AI response parsing, remote catalog, and deck picker.
 */
class SyntaraIntegrationTest {

    private fun resolveProjectFile(relativePath: String): File {
        val candidates = listOf(File(relativePath), File("../$relativePath"))
        return candidates.firstOrNull { it.exists() }
            ?: error("Project file not found: $relativePath")
    }

    @Test
    fun `placement test drives deck picker filtering and spaced repetition progression`() {
        val answers = PlacementTestEngine.questions.associate { q ->
            q.id to if (q.level.order <= 3) q.correctOption else "wrong"
        }
        val placement = PlacementTestEngine.evaluate(answers)
        assertEquals(CefrLevel.B1, placement.detectedLevel)

        val vocabJson = resolveProjectFile("app/src/main/assets/content/vocabulary_packs.json")
            .readText(Charsets.UTF_8)
        val pack = ContentPackManager.parsePack(vocabJson, markDecksBuiltIn = true)

        val decksWithStats = pack.decks.mapIndexed { idx, bundle ->
            val id = idx + 1L
            DeckWithStats(
                deck = bundle.deck.toDomain().copy(id = id),
                totalCards = bundle.cards.size,
                learnedCards = 0,
                learningCards = 0,
                newCards = bundle.cards.size,
                dueCards = bundle.cards.size
            )
        }

        val b1Decks = TrainingDeckPickerViewModel.filterDecksByLevel(decksWithStats, placement.detectedLevel.code)
        assertTrue(b1Decks.isNotEmpty())

        val selectedId = TrainingDeckPickerViewModel.resolveSelectedDeckId(
            visibleDecks = b1Decks,
            currentSelectedId = null,
            mode = TrainingMode.FLASHCARDS
        )
        assertNotNull(selectedId)

        val selectedBundle = pack.decks[selectedId!!.toInt() - 1]
        val cards = selectedBundle.cards.mapIndexed { idx, entity ->
            WordCard(
                id = idx + 1L,
                deckId = selectedId,
                english = entity.english,
                transcription = entity.transcription,
                russian = entity.russian,
                exampleEn = entity.exampleEn,
                exampleRu = entity.exampleRu,
                partOfSpeech = entity.partOfSpeech,
                cefrLevel = entity.cefrLevel
            )
        }

        val now = 1_700_000_000_000L
        val session = SpacedRepetitionEngine.prioritizeForSession(cards, maxCount = 5, nowMillis = now)
        assertEquals(5, session.size)

        val promoted = SpacedRepetitionEngine.applyReview(
            SpacedRepetitionEngine.applyReview(session[0], ReviewOutcome.GOOD, now),
            ReviewOutcome.GOOD,
            now
        )
        assertEquals(LearningStatus.LEARNED, promoted.status)

        val demoted = SpacedRepetitionEngine.applyReview(promoted, ReviewOutcome.AGAIN, now)
        assertEquals(LearningStatus.LEARNING, demoted.status)
    }

    @Test
    fun `asset pack validation flows into control test generation and evaluation`() {
        val vocabJson = resolveProjectFile("app/src/main/assets/content/vocabulary_packs.json")
            .readText(Charsets.UTF_8)
        val pack = ContentPackManager.parsePack(vocabJson, markDecksBuiltIn = true)
        val bundle = pack.decks.first()

        val cards = bundle.cards.mapIndexed { idx, entity ->
            val validation = CardValidator.validateCard(
                english = entity.english,
                russian = entity.russian,
                transcription = entity.transcription,
                exampleEn = entity.exampleEn,
                exampleRu = entity.exampleRu
            )
            assertTrue(validation is ValidationResult.Valid)
            WordCard(
                id = idx + 1L,
                deckId = 1L,
                english = entity.english,
                transcription = entity.transcription,
                russian = entity.russian,
                exampleEn = entity.exampleEn,
                exampleRu = entity.exampleRu,
                partOfSpeech = entity.partOfSpeech,
                cefrLevel = entity.cefrLevel
            )
        }

        val questions = ControlTestEngine.generateQuestions(cards, cards, maxQuestions = 6)
        assertEquals(6, questions.size)

        val answers = questions.associate { q ->
            if (q.type == ru.sfedu.syntara.domain.engine.TestQuestionType.TYPED_RU_TO_EN) {
                q.id to "  ${q.expectedAnswer.uppercase()}!  "
            } else {
                q.id to "  ${q.expectedAnswer.uppercase()}  "
            }
        }
        val summary = ControlTestEngine.evaluateTest(questions, answers)
        assertEquals(6, summary.correctAnswers)
        assertEquals(100, summary.scorePercent)
        assertEquals(5, summary.gradeNumeric)
        assertTrue(summary.updatedCards.all { it.status == LearningStatus.LEARNED })
    }

    @Test
    fun `ai response extraction validates and round-trips through qr deep link codec`() {
        val rawModelOutput = """
            <think>Generating compact B2 deck for integration verification.</think>
            ```json
            {
              "packVersion": 2,
              "decks": [
                {
                  "title": "Интеграционный тест",
                  "description": "Проверка цепочки ИИ -> JSON -> QR.",
                  "levelTag": "B2",
                  "iconKey": "tech",
                  "accentHex": "0xFF0D7377",
                  "cards": [
                    {
                      "english": "benchmark",
                      "transcription": "/ˈbentʃ.mɑːk/",
                      "russian": "эталонный тест",
                      "exampleEn": "Run the benchmark before releasing.",
                      "exampleRu": "Запустите эталонный тест перед релизом.",
                      "partOfSpeech": "noun",
                      "cefrLevel": "B2"
                    }
                  ]
                }
              ],
              "grammarTopics": []
            }
            ```
        """.trimIndent()

        val jsonText = AiDeckGenerator.extractJsonFromModelResponse(rawModelOutput)
        val parsed = ContentPackManager.parsePack(jsonText, markDecksBuiltIn = false)
        val bundle = parsed.decks.single()

        assertTrue(CardValidator.validateDeck(bundle.deck.title, bundle.deck.description) is ValidationResult.Valid)

        val domainDeck = ru.sfedu.syntara.domain.model.Deck(
            id = 10L,
            title = bundle.deck.title,
            description = bundle.deck.description,
            levelTag = bundle.deck.levelTag,
            iconKey = bundle.deck.iconKey,
            accentHex = bundle.deck.accentHex
        )
        val domainCards = bundle.cards.mapIndexed { idx, c ->
            WordCard(
                id = idx + 1L,
                deckId = 10L,
                english = c.english,
                transcription = c.transcription,
                russian = c.russian,
                exampleEn = c.exampleEn,
                exampleRu = c.exampleRu,
                partOfSpeech = c.partOfSpeech,
                cefrLevel = c.cefrLevel
            )
        }

        val shareLink = DeckShareCodec.encodeDeckToDeepLink(domainDeck, domainCards)
        val decoded = DeckShareCodec.decodeDeepLink(shareLink.deepLink) as DecodedShareLink.InlinePack
        val restored = decoded.pack.decks.single()

        assertEquals("Интеграционный тест", restored.deck.title)
        assertEquals("benchmark", restored.cards.single().english)
        assertEquals("эталонный тест", restored.cards.single().russian)
    }

    @Test
    fun `remote catalog pack satisfies deck picker eligibility for all interactive modes`() {
        val manifestText = resolveProjectFile("content-hub/manifest.json").readText(Charsets.UTF_8)
        val catalog = RemoteCatalogManager.parseManifest(manifestText)
        val firstVocabItem = catalog.packs.first { it.cardsCount >= 10 }
        val packJson = resolveProjectFile("content-hub/${firstVocabItem.relativePath}").readText(Charsets.UTF_8)
        val parsed = ContentPackManager.parsePack(packJson, markDecksBuiltIn = false)

        val bundle = parsed.decks.first()
        val deckStats = DeckWithStats(
            deck = bundle.deck.toDomain().copy(id = 77L),
            totalCards = bundle.cards.size,
            learnedCards = 0,
            learningCards = 0,
            newCards = bundle.cards.size,
            dueCards = bundle.cards.size
        )

        listOf(
            TrainingMode.FLASHCARDS,
            TrainingMode.MULTIPLE_CHOICE,
            TrainingMode.WORD_BUILDER,
            TrainingMode.MATCH_PAIRS,
            TrainingMode.LISTENING
        ).forEach { mode ->
            assertTrue("Expected eligibility for $mode", TrainingDeckPickerViewModel.isDeckEligible(deckStats, mode))
            assertEquals(
                77L,
                TrainingDeckPickerViewModel.resolveSelectedDeckId(listOf(deckStats), null, mode)
            )
        }
    }

    @Test
    fun `spaced repetition schedule aligns with consecutive daily streak calculation`() {
        val startDate = LocalDate.of(2026, 12, 18)
        val activeDays = mutableSetOf<String>()
        var card = WordCard(
            id = 1L,
            deckId = 1L,
            english = "consistency",
            transcription = "/kənˈsɪs.tən.si/",
            russian = "последовательность",
            exampleEn = "Consistency wins.",
            exampleRu = "Последовательность побеждает.",
            partOfSpeech = "noun",
            cefrLevel = "B2"
        )
        val baseMillis = 1_700_000_000_000L

        for (dayOffset in 0..2) {
            val day = startDate.plusDays(dayOffset.toLong())
            activeDays.add(SyntaraRepository.todayDateKey(day))
            card = SpacedRepetitionEngine.applyReview(card, ReviewOutcome.GOOD, baseMillis + dayOffset * 86_400_000L)
        }

        val (currentStreak, bestStreak) = SyntaraRepository.calculateStreaks(activeDays, startDate.plusDays(2))
        assertEquals(3, currentStreak)
        assertEquals(3, bestStreak)
        assertEquals(LearningStatus.LEARNED, card.status)
        assertTrue(card.intervalDays >= 4)
    }
}

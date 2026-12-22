package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.data.content.ContentPackManager
import ru.sfedu.syntara.data.content.DeckShareCodec
import ru.sfedu.syntara.data.content.DecodedShareLink
import ru.sfedu.syntara.data.content.MiniJson
import ru.sfedu.syntara.data.content.MultiPartShareAssembler
import ru.sfedu.syntara.data.content.QrCodeHelper
import ru.sfedu.syntara.data.content.RemoteCatalogManager
import ru.sfedu.syntara.data.local.entity.toDomain
import ru.sfedu.syntara.domain.engine.ControlTestEngine
import ru.sfedu.syntara.domain.engine.PlacementTestEngine
import ru.sfedu.syntara.domain.engine.ReviewOutcome
import ru.sfedu.syntara.domain.engine.SpacedRepetitionEngine
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.domain.validation.CardValidator
import java.io.File

/**
 * Final pre-defense end-to-end smoke test suite.
 * Verifies real ZXing QR raster encoding & decoding on every built-in and cloud deck (100% lossless),
 * portrait phone screenshot QR detection, JSON compact serialization, dictation normalization,
 * and core learning engines.
 */
class PreDefenseSmokeTest {

    private fun resolveProjectFile(relativePath: String): File {
        val candidates = listOf(File(relativePath), File("../$relativePath"))
        return candidates.firstOrNull { it.exists() }
            ?: error("Project file not found: $relativePath")
    }

    @Test
    fun `smoke - all 10 built-in decks encode to real ZXing QR codes and decode 100 percent losslessly`() {
        val vocabJson = resolveProjectFile("app/src/main/assets/content/vocabulary_packs.json")
            .readText(Charsets.UTF_8)
        val parsed = ContentPackManager.parsePack(vocabJson, markDecksBuiltIn = true)
        assertEquals(10, parsed.decks.size)

        var totalVerifiedCards = 0
        parsed.decks.forEachIndexed { deckIdx, bundle ->
            val deck = bundle.deck.toDomain().copy(id = deckIdx + 1L)
            val cards = bundle.cards.mapIndexed { idx, c ->
                c.toDomain().copy(id = idx + 1L, deckId = deck.id)
            }
            verifyFullDeckQrRoundTrip(deck, cards)
            totalVerifiedCards += cards.size
        }
        assertTrue("Expected >= 160 built-in cards verified via ZXing QR", totalVerifiedCards >= 160)
    }

    @Test
    fun `smoke - all 9 cloud vocabulary decks encode to real ZXing QR codes and decode 100 percent losslessly`() {
        val manifestText = resolveProjectFile("content-hub/manifest.json").readText(Charsets.UTF_8)
        val catalog = RemoteCatalogManager.parseManifest(manifestText)
        val vocabPacks = catalog.packs.filter { it.cardsCount > 0 }
        assertEquals(9, vocabPacks.size)

        var totalCloudCards = 0
        vocabPacks.forEachIndexed { idx, item ->
            val packJson = resolveProjectFile("content-hub/${item.relativePath}").readText(Charsets.UTF_8)
            val parsed = ContentPackManager.parsePack(packJson, markDecksBuiltIn = false)
            val bundle = parsed.decks.single()
            val deck = bundle.deck.toDomain().copy(id = 100L + idx)
            val cards = bundle.cards.mapIndexed { cIdx, c ->
                c.toDomain().copy(id = cIdx + 1L, deckId = deck.id)
            }
            verifyFullDeckQrRoundTrip(deck, cards)
            totalCloudCards += cards.size
        }
        assertTrue("Expected >= 350 cloud cards verified via ZXing QR", totalCloudCards >= 350)
    }

    @Test
    fun `smoke - QR decoder reads Syntara QR embedded in simulated 1080x2400 dark-mode phone screenshot`() {
        val vocabJson = resolveProjectFile("app/src/main/assets/content/vocabulary_packs.json")
            .readText(Charsets.UTF_8)
        val bundle = ContentPackManager.parsePack(vocabJson, markDecksBuiltIn = true).decks.first()
        val deck = bundle.deck.toDomain().copy(id = 1L)
        val cards = bundle.cards.mapIndexed { idx, c -> c.toDomain().copy(id = idx + 1L, deckId = 1L) }

        val pkg = DeckShareCodec.encodeDeckToQrPackage(deck, cards)
        val qrPayload = pkg.chunks.first().deepLink
        val raster = QrCodeHelper.renderQrRaster(qrPayload, targetSizePx = 720)

        // Simulate a 1080x2400 dark-mode Android screenshot where the QR sits inside a white card
        val screenW = 1080
        val screenH = 2400
        val darkBg = 0xFF121619.toInt()
        val sheetBg = 0xFF1D2328.toInt()
        val whiteCard = 0xFFFFFFFF.toInt()
        val screenshot = IntArray(screenW * screenH) { darkBg }

        // Draw bottom sheet background (y = 500..2399)
        for (y in 500 until screenH) {
            val row = y * screenW
            for (x in 0 until screenW) screenshot[row + x] = sheetBg
        }

        // Draw white rounded card container around QR (centered horizontally, y = 860)
        val cardPad = 36
        val cardW = raster.width + cardPad * 2
        val cardH = raster.height + cardPad * 2
        val cardLeft = (screenW - cardW) / 2
        val cardTop = 860
        for (y in cardTop until (cardTop + cardH).coerceAtMost(screenH)) {
            val row = y * screenW
            for (x in cardLeft until (cardLeft + cardW).coerceAtMost(screenW)) {
                screenshot[row + x] = whiteCard
            }
        }

        // Blit QR raster onto screenshot
        val qrLeft = cardLeft + cardPad
        val qrTop = cardTop + cardPad
        for (y in 0 until raster.height) {
            val dstRow = (qrTop + y) * screenW + qrLeft
            val srcRow = y * raster.width
            System.arraycopy(raster.pixels, srcRow, screenshot, dstRow, raster.width)
        }

        val decodedText = QrCodeHelper.decodeQrFromPixels(screenshot, screenW, screenH)
        assertNotNull("Expected decoder to detect QR inside 1080x2400 dark screenshot", decodedText)
        assertEquals(qrPayload, decodedText)
    }

    @Test
    fun `smoke - JSON export and re-import round-trips deck without losing cards`() {
        val vocabJson = resolveProjectFile("app/src/main/assets/content/vocabulary_packs.json")
            .readText(Charsets.UTF_8)
        val bundle = ContentPackManager.parsePack(vocabJson, markDecksBuiltIn = true).decks.last()
        val deck = bundle.deck.toDomain().copy(id = 10L)
        val cards = bundle.cards.mapIndexed { idx, c -> c.toDomain().copy(id = idx + 1L, deckId = 10L) }

        val exportedJson = ContentPackManager.exportDeckToJson(deck, cards)
        val reimported = ContentPackManager.parsePack(exportedJson, markDecksBuiltIn = false)
        assertEquals(1, reimported.decks.size)
        assertEquals(deck.title, reimported.decks.single().deck.title)
        assertEquals(cards.size, reimported.decks.single().cards.size)
        assertEquals(cards.map { it.english }, reimported.decks.single().cards.map { it.english })
    }

    @Test
    fun `smoke - MiniJson compact mode emits single-line JSON and dictation normalization tolerates punctuation`() {
        val compact = MiniJson.stringify(
            linkedMapOf("a" to 1, "b" to listOf("x", "y"), "c" to linkedMapOf("k" to true)),
            indent = 0
        )
        assertFalse("Compact JSON must not contain newlines", compact.contains('\n'))
        assertEquals("""{"a":1,"b":["x","y"],"c":{"k":true}}""", compact)

        assertEquals(
            CardValidator.normalizeAnswer("  Architecture! "),
            CardValidator.normalizeAnswer("architecture")
        )
        assertEquals(
            CardValidator.normalizeAnswer("don't   worry."),
            CardValidator.normalizeAnswer("don't worry")
        )
    }

    @Test
    fun `smoke - placement, SRS, and control test engines produce consistent results`() {
        val allCorrect = PlacementTestEngine.questions.associate { it.id to it.correctOption }
        assertEquals(CefrLevel.C1, PlacementTestEngine.evaluate(allCorrect).detectedLevel)

        val allWrong = PlacementTestEngine.questions.associate { it.id to "invalid" }
        assertEquals(CefrLevel.A1, PlacementTestEngine.evaluate(allWrong).detectedLevel)

        val sampleCards = (1..6).map { idx ->
            WordCard(
                id = idx.toLong(),
                deckId = 1L,
                english = "word$idx",
                transcription = "/wɜːd/",
                russian = "слово $idx",
                exampleEn = "Sample $idx",
                exampleRu = "Пример $idx",
                partOfSpeech = "noun",
                cefrLevel = "A2"
            )
        }
        val mastered = SpacedRepetitionEngine.applyReview(sampleCards.first(), ReviewOutcome.MASTERED)
        assertEquals(LearningStatus.LEARNED, mastered.status)

        val questions = ControlTestEngine.generateQuestions(sampleCards, sampleCards, maxQuestions = 6)
        val answers = questions.associate { it.id to it.expectedAnswer }
        val eval = ControlTestEngine.evaluateTest(questions, answers)
        assertEquals(100, eval.scorePercent)
        assertEquals(5, eval.gradeNumeric)
    }

    private fun verifyFullDeckQrRoundTrip(deck: Deck, cards: List<WordCard>) {
        val pkg = DeckShareCodec.encodeDeckToQrPackage(deck, cards)
        assertEquals("Total cards mismatch for ${deck.title}", cards.size, pkg.totalCards)
        assertEquals("Chunk card sum mismatch for ${deck.title}", cards.size, pkg.chunks.sumOf { it.cardsCount })

        val assembler = MultiPartShareAssembler()
        var restoredCards = emptyList<ru.sfedu.syntara.data.local.entity.WordCardEntity>()

        for (chunk in pkg.chunks) {
            val raster = QrCodeHelper.renderQrRaster(chunk.deepLink, targetSizePx = 960)
            assertTrue("QR scale too small for ${deck.title} part ${chunk.partIndex}", raster.scale >= 4)

            val scannedText = QrCodeHelper.decodeQrFromPixels(raster.pixels, raster.width, raster.height)
            assertEquals(
                "ZXing failed to round-trip QR for ${deck.title} part ${chunk.partIndex}/${chunk.totalParts}",
                chunk.deepLink,
                scannedText
            )

            val decoded = DeckShareCodec.decodeDeepLink(scannedText!!)
            when (decoded) {
                is DecodedShareLink.InlinePack -> {
                    assertFalse(pkg.isMultiPart)
                    restoredCards = decoded.pack.decks.single().cards
                }
                is DecodedShareLink.PartialPack -> {
                    val snap = assembler.accept(decoded)
                    if (snap.isComplete) {
                        restoredCards = snap.mergedPack.decks.single().cards
                    }
                }
                is DecodedShareLink.RemotePackUrl -> error("Unexpected RemotePackUrl")
            }
        }

        assertEquals("Lost cards in full QR round-trip for ${deck.title}", cards.size, restoredCards.size)
        assertEquals(cards.map { it.english }, restoredCards.map { it.english })
        assertEquals(cards.map { it.russian }, restoredCards.map { it.russian })
        assertEquals(cards.map { it.exampleEn }, restoredCards.map { it.exampleEn })

        // Verify compact 1-QR option when generated
        pkg.compactSingleQrLink?.let { compactLink ->
            val compactRaster = QrCodeHelper.renderQrRaster(compactLink, targetSizePx = 960)
            val scannedCompact = QrCodeHelper.decodeQrFromPixels(
                compactRaster.pixels,
                compactRaster.width,
                compactRaster.height
            )
            assertEquals("ZXing failed to round-trip compact 1-QR for ${deck.title}", compactLink, scannedCompact)
            val compactDecoded = DeckShareCodec.decodeDeepLink(scannedCompact!!) as DecodedShareLink.InlinePack
            assertEquals(
                "Compact 1-QR must keep 100% of words for ${deck.title}",
                cards.size,
                compactDecoded.pack.decks.single().cards.size
            )
        }

        // Verify full deep link never truncates
        val fullDecoded = DeckShareCodec.decodeDeepLink(pkg.fullDeepLink) as DecodedShareLink.InlinePack
        assertEquals(cards.size, fullDecoded.pack.decks.single().cards.size)
    }
}

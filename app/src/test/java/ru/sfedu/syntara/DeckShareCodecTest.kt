package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.data.content.DeckShareCodec
import ru.sfedu.syntara.data.content.DecodedShareLink
import ru.sfedu.syntara.data.content.MultiPartShareAssembler
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.WordCard

class DeckShareCodecTest {

    @Test
    fun `encode and decode deep link preserves Cyrillic, IPA, and examples`() {
        val deck = Deck(
            id = 7L,
            title = "Защита диплома",
            description = "Термины для презентации проекта",
            levelTag = "B2",
            iconKey = "academic",
            accentHex = 0xFF0D7377L
        )
        val cards = listOf(
            WordCard(
                id = 1L,
                deckId = 7L,
                english = "resilience",
                transcription = "/rɪˈzɪl.jəns/",
                russian = "устойчивость к сбоям",
                exampleEn = "Offline caching improves resilience.",
                exampleRu = "Офлайн-кэш повышает устойчивость.",
                partOfSpeech = "noun",
                cefrLevel = "C1"
            ),
            WordCard(
                id = 2L,
                deckId = 7L,
                english = "deploy",
                transcription = "/dɪˈplɔɪ/",
                russian = "развёртывать",
                exampleEn = "We deploy after all tests pass.",
                exampleRu = "Мы выкатываем после прохождения всех тестов.",
                partOfSpeech = "verb",
                cefrLevel = "B1"
            )
        )

        val encoded = DeckShareCodec.encodeDeckToDeepLink(deck, cards)
        assertFalse(encoded.isTruncatedForQr)
        assertEquals(2, encoded.includedCards)
        assertTrue(encoded.deepLink.startsWith("syntara://import?pack="))

        val decoded = DeckShareCodec.decodeDeepLink(encoded.deepLink)
        assertTrue(decoded is DecodedShareLink.InlinePack)
        val pack = (decoded as DecodedShareLink.InlinePack).pack
        assertEquals(1, pack.decks.size)
        val importedDeck = pack.decks.first()
        assertEquals("Защита диплома", importedDeck.deck.title)
        assertEquals("B2", importedDeck.deck.levelTag)
        assertEquals(2, importedDeck.cards.size)
        assertEquals("resilience", importedDeck.cards[0].english)
        assertEquals("/rɪˈzɪl.jəns/", importedDeck.cards[0].transcription)
        assertEquals("устойчивость к сбоям", importedDeck.cards[0].russian)
        assertEquals("C1", importedDeck.cards[0].cefrLevel)
    }

    @Test
    fun `encodeDeckToDeepLink truncates oversized deck cleanly for QR scanning`() {
        val deck = Deck(
            id = 99L,
            title = "Big Deck",
            description = "Large test deck for QR cap",
            levelTag = "B1",
            iconKey = "tech",
            accentHex = 0xFF0369A1L
        )
        val manyCards = (1..80).map { idx ->
            WordCard(
                id = idx.toLong(),
                deckId = 99L,
                english = "concept$idx",
                transcription = "/ˈkɒn.sept/",
                russian = "концепция номер $idx для проверки сжатия",
                exampleEn = "This is a detailed English example sentence number $idx for testing QR truncation.",
                exampleRu = "Это подробный пример предложения номер $idx для проверки ограничения размера QR-кода.",
                partOfSpeech = "noun",
                cefrLevel = "B1"
            )
        }

        val result = DeckShareCodec.encodeDeckToDeepLink(deck, manyCards, maxQrChars = 1_500)
        assertTrue(result.isTruncatedForQr)
        assertTrue(result.includedCards in 1 until manyCards.size)
        assertTrue(result.deepLink.length <= 1_500)

        val decoded = DeckShareCodec.decodeDeepLink(result.deepLink) as DecodedShareLink.InlinePack
        assertEquals(result.includedCards, decoded.pack.decks.first().cards.size)
    }

    @Test
    fun `encodeDeckToQrPackage splits large deck losslessly and reassembles out of order`() {
        val deck = Deck(
            id = 55L,
            title = "Большая колода B2",
            description = "Проверка полного обмена без обрезки слов",
            levelTag = "B2",
            iconKey = "academic",
            accentHex = 0xFF0369A1L
        )
        val manyCards = (1..45).map { idx ->
            WordCard(
                id = idx.toLong(),
                deckId = 55L,
                english = "term$idx",
                transcription = "/tɜːm/",
                russian = "термин номер $idx",
                exampleEn = "Example sentence number $idx shows how term$idx is used in context.",
                exampleRu = "Пример предложения номер $idx показывает использование термина.",
                partOfSpeech = "noun",
                cefrLevel = if (idx % 2 == 0) "B2" else "C1"
            )
        }

        val pkg = DeckShareCodec.encodeDeckToQrPackage(deck, manyCards, maxChunkChars = 500)
        assertTrue(pkg.isMultiPart)
        assertEquals(45, pkg.totalCards)
        assertEquals(45, pkg.chunks.sumOf { it.cardsCount })
        assertTrue(pkg.chunks.all { it.payloadLength <= 500 })

        // Reassemble in reverse order to verify order independence
        val assembler = MultiPartShareAssembler()
        var lastSnapshot = null as ru.sfedu.syntara.data.content.MultiPartCollectSnapshot?
        pkg.chunks.reversed().forEach { chunk ->
            val decoded = DeckShareCodec.decodeDeepLink(chunk.deepLink)
            assertTrue("Expected PartialPack for multi-part chunk", decoded is DecodedShareLink.PartialPack)
            lastSnapshot = assembler.accept(decoded as DecodedShareLink.PartialPack)
        }

        assertNotNull(lastSnapshot)
        assertTrue(lastSnapshot!!.isComplete)
        assertEquals(emptyList<Int>(), lastSnapshot!!.missingParts)
        val restoredCards = lastSnapshot!!.mergedPack.decks.single().cards
        assertEquals(45, restoredCards.size)
        assertEquals(manyCards.map { it.english }, restoredCards.map { it.english })
        assertEquals(manyCards.map { it.exampleEn }, restoredCards.map { it.exampleEn })
        assertEquals(manyCards.map { it.cefrLevel }, restoredCards.map { it.cefrLevel })

        // Full link must never truncate
        val fullDecoded = DeckShareCodec.decodeDeepLink(pkg.fullDeepLink) as DecodedShareLink.InlinePack
        assertEquals(45, fullDecoded.pack.decks.single().cards.size)

        // Compact single QR must contain all 45 words
        assertNotNull(pkg.compactSingleQrLink)
        val compactDecoded = DeckShareCodec.decodeDeepLink(pkg.compactSingleQrLink!!) as DecodedShareLink.InlinePack
        assertEquals(45, compactDecoded.pack.decks.single().cards.size)
        assertEquals(manyCards.map { it.english }, compactDecoded.pack.decks.single().cards.map { it.english })
    }

    @Test
    fun `v2 codec escapes tabs backslashes and newlines losslessly`() {
        val deck = Deck(
            id = 12L,
            title = "Спецсимволы\\тест",
            description = "Описание\tс табом",
            levelTag = "C1",
            iconKey = "tech",
            accentHex = 0xFF15803DL
        )
        val cards = listOf(
            WordCard(
                id = 1L,
                deckId = 12L,
                english = "escape sequence",
                transcription = "/ɪˈskeɪp/",
                russian = "управляющая\\последовательность",
                exampleEn = "Line one\nLine two\twith tab",
                exampleRu = "Первая строка\nВторая строка",
                partOfSpeech = "phrase",
                cefrLevel = "C1"
            )
        )

        val link = DeckShareCodec.encodeFullDeckToDeepLink(deck, cards)
        val decoded = DeckShareCodec.decodeDeepLink(link) as DecodedShareLink.InlinePack
        val restoredDeck = decoded.pack.decks.single()
        assertEquals("Спецсимволы\\тест", restoredDeck.deck.title)
        assertEquals("Описание\tс табом", restoredDeck.deck.description)
        assertEquals("управляющая\\последовательность", restoredDeck.cards.single().russian)
        assertEquals("Line one\nLine two\twith tab", restoredDeck.cards.single().exampleEn)
    }

    @Test
    fun `extractShareLink pulls syntara link out of full messenger share text`() {
        val deck = Deck(
            id = 3L,
            title = "IT",
            description = "Test",
            levelTag = "B1",
            iconKey = "tech",
            accentHex = 0xFF0D7377L
        )
        val card = WordCard(
            id = 1L,
            deckId = 3L,
            english = "cache",
            transcription = "/kæʃ/",
            russian = "кэш",
            exampleEn = "Clear the cache.",
            exampleRu = "Очистите кэш.",
            partOfSpeech = "noun",
            cefrLevel = "B1"
        )
        val link = DeckShareCodec.encodeFullDeckToDeepLink(deck, listOf(card))
        val messengerText = "Колода «IT» (B1, 1 слов) для приложения Синтара:\n$link"

        assertEquals(link, DeckShareCodec.extractShareLink(messengerText))
        val decoded = DeckShareCodec.decodeDeepLink(messengerText) as DecodedShareLink.InlinePack
        assertEquals("cache", decoded.pack.decks.single().cards.single().english)
        assertNull(DeckShareCodec.extractShareLink("просто текст без ссылки"))
    }

    @Test
    fun `remote pack HTTPS link round-trips cleanly`() {
        val target = "https://raw.githubusercontent.com/hen10us/Syntara_EnglishSfeduProject/main/content-hub/packs/oxford_a1_core.json"
        val deepLink = DeckShareCodec.encodeRemotePackLink(target)
        val decoded = DeckShareCodec.decodeDeepLink(deepLink)
        assertTrue(decoded is DecodedShareLink.RemotePackUrl)
        assertEquals(target, (decoded as DecodedShareLink.RemotePackUrl).url)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `decodeDeepLink rejects non-syntara scheme`() {
        DeckShareCodec.decodeDeepLink("https://evil.example.com/import?pack=abc")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `decodeDeepLink rejects HTTP remote pack URL`() {
        DeckShareCodec.decodeDeepLink("syntara://import?url=http%3A%2F%2Finsecure.example.com%2Fpack.json")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `decodeDeepLink rejects corrupted base64 payload`() {
        DeckShareCodec.decodeDeepLink("syntara://import?pack=%%%NOT_VALID_BASE64%%%")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `decodeDeepLink rejects invalid multipart bounds`() {
        val deck = Deck(id = 1L, title = "Test", description = "", levelTag = "A1", iconKey = "basics", accentHex = 0xFF0D7377L)
        val card = WordCard(id = 1L, deckId = 1L, english = "test", transcription = "", russian = "тест", exampleEn = "", exampleRu = "", partOfSpeech = "noun", cefrLevel = "A1")
        val base = DeckShareCodec.encodeFullDeckToDeepLink(deck, listOf(card))
        DeckShareCodec.decodeDeepLink("$base&sid=abcd1234&part=5&of=2")
    }
}

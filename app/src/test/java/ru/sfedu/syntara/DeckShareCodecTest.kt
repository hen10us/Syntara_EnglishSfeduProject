package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.data.content.DeckShareCodec
import ru.sfedu.syntara.data.content.DecodedShareLink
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
}

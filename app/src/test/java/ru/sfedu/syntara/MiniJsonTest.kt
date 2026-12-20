package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.data.content.MiniJson

class MiniJsonTest {

    @Test
    fun `parse handles nested objects arrays primitives and nulls`() {
        val raw = """
            {
              "name": "Syntara",
              "version": 2,
              "ratio": 0.75,
              "negative": -14,
              "scientific": 1.5e2,
              "active": true,
              "archived": false,
              "meta": null,
              "tags": ["A1", "B2"],
              "emptyObj": {},
              "emptyArr": []
            }
        """.trimIndent()

        @Suppress("UNCHECKED_CAST")
        val map = MiniJson.parse(raw) as Map<String, Any?>
        assertEquals("Syntara", map["name"])
        assertEquals(2L, map["version"])
        assertEquals(0.75, map["ratio"])
        assertEquals(-14L, map["negative"])
        assertEquals(150.0, map["scientific"])
        assertEquals(true, map["active"])
        assertFalse(map["archived"] as Boolean)
        assertNull(map["meta"])
        assertEquals(listOf("A1", "B2"), map["tags"])
        assertEquals(emptyMap<String, Any?>(), map["emptyObj"])
        assertEquals(emptyList<Any?>(), map["emptyArr"])
    }

    @Test
    fun `parse decodes escaped characters and unicode sequences`() {
        val raw = """{"text": "line1\nline2\t\"quoted\"\\slash\/end\u0020\u041f\u0440\u0438\u0432\u0435\u0442"}"""

        @Suppress("UNCHECKED_CAST")
        val map = MiniJson.parse(raw) as Map<String, Any?>
        assertEquals("line1\nline2\t\"quoted\"\\slash/end Привет", map["text"])
    }

    @Test
    fun `stringify round-trips nested structures and escapes strings`() {
        val original = linkedMapOf<String, Any?>(
            "title" to "Deck \"A1\"\nline\t2\\path",
            "count" to 3,
            "flag" to true,
            "missing" to null,
            "items" to listOf("one", "two"),
            "emptyMap" to emptyMap<String, Any?>(),
            "emptyList" to emptyList<Any?>()
        )

        val serialized = MiniJson.stringify(original, indent = 2)
        @Suppress("UNCHECKED_CAST")
        val parsed = MiniJson.parse(serialized) as Map<String, Any?>

        assertEquals(original["title"], parsed["title"])
        assertEquals(3L, parsed["count"])
        assertEquals(true, parsed["flag"])
        assertNull(parsed["missing"])
        assertEquals(listOf("one", "two"), parsed["items"])
        assertEquals(emptyMap<String, Any?>(), parsed["emptyMap"])
        assertEquals(emptyList<Any?>(), parsed["emptyList"])
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects empty input`() {
        MiniJson.parse("   ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects trailing characters`() {
        MiniJson.parse("""{"ok": true} trailing""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects invalid token`() {
        MiniJson.parse("""{"bad": undefined}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects unterminated string literal`() {
        MiniJson.parse("""{"text": "unclosed}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects invalid unicode escape`() {
        MiniJson.parse("""{"u": "\u12"}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects malformed object separator`() {
        MiniJson.parse("""{"a": 1 "b": 2}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects malformed array separator`() {
        MiniJson.parse("""[1 2]""")
    }
}

package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.sfedu.syntara.domain.engine.PlacementTestEngine
import ru.sfedu.syntara.domain.model.CefrLevel

class PlacementTestEngineTest {

    @Test
    fun `all correct answers classify user as C1`() {
        val answers = PlacementTestEngine.questions.associate { it.id to it.correctOption }
        val result = PlacementTestEngine.evaluate(answers)
        assertEquals(CefrLevel.C1, result.detectedLevel)
        assertEquals(10, result.correctCount)
    }

    @Test
    fun `only A1 and A2 answers classify user as A2`() {
        val answers = PlacementTestEngine.questions.associate { q ->
            q.id to if (q.level.order <= 2) q.correctOption else "wrong"
        }
        val result = PlacementTestEngine.evaluate(answers)
        assertEquals(4, result.correctCount)
        assertEquals(CefrLevel.A2, result.detectedLevel)
    }

    @Test
    fun `zero correct answers classify user as A1`() {
        val result = PlacementTestEngine.evaluate(emptyMap())
        assertEquals(CefrLevel.A1, result.detectedLevel)
        assertEquals(0, result.correctCount)
    }
}

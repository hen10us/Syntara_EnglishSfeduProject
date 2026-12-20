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

    @Test
    fun `weighted score thresholds classify B1 and B2 accurately`() {
        // A1(1+1=2) + A2(2+2=4) + B1(3+3=6) => 12 => B1
        val b1Answers = PlacementTestEngine.questions.associate { q ->
            q.id to if (q.level.order <= 3) q.correctOption else "wrong"
        }
        val b1Result = PlacementTestEngine.evaluate(b1Answers)
        assertEquals(12, b1Result.weightedScore)
        assertEquals(CefrLevel.B1, b1Result.detectedLevel)

        // A1..B2 => 2+4+6+8 = 20 => B2
        val b2Answers = PlacementTestEngine.questions.associate { q ->
            q.id to if (q.level.order <= 4) q.correctOption else "wrong"
        }
        val b2Result = PlacementTestEngine.evaluate(b2Answers)
        assertEquals(20, b2Result.weightedScore)
        assertEquals(CefrLevel.B2, b2Result.detectedLevel)
    }

    @Test
    fun `question bank has 10 valid items covering every CEFR level evenly`() {
        val questions = PlacementTestEngine.questions
        assertEquals(10, questions.size)
        assertEquals(10, questions.map { it.id }.distinct().size)
        CefrLevel.entries.forEach { level ->
            assertEquals(2, questions.count { it.level == level })
        }
        questions.forEach { q ->
            assertEquals(4, q.options.size)
            assertEquals(true, q.correctOption in q.options)
        }
        val result = PlacementTestEngine.evaluate(emptyMap())
        assertEquals(30, result.maxWeightedScore)
    }
}

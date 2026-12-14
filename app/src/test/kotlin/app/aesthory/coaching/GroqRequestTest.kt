package app.aesthory.coaching

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GroqRequestTest {
    @Test fun previousExchangeIsScopedAndNeverIncludedInVision() {
        val prior = Exchange(CoachMode.SKIN, "What first?", "Try one step.")
        val note = prior.note(java.time.LocalDate.of(2026, 12, 14))
        assertEquals(prior, note.exchange(CoachMode.SKIN))
        assertNull(note.exchange(CoachMode.HAIR))
        assertNull(note.copy(archived = true).exchange(CoachMode.SKIN))
        val text = ModelRoute.Selected(GroqModel.QUICK_TEXT, 1024)
        val messages = coachBody(text, "policy", "Why?", null, prior).getJSONArray("messages")
        assertEquals("assistant", messages.getJSONObject(2).getString("role"))
        assertEquals("Why?", messages.getJSONObject(3).getString("content"))
        assertEquals(2, coachBody(text, "policy", "Why?", null).getJSONArray("messages").length())
        assertThrows(IllegalArgumentException::class.java) {
            coachBody(ModelRoute.Selected(GroqModel.PREVIEW_VISION, 1024), "policy", "q", "jpeg", prior)
        }
    }

    @Test fun plansRespectDailyBudgetEndDateAndWeeklyReviewAcrossYearBoundary() {
        val start = java.time.LocalDate.of(2026, 12, 29)
        for (days in listOf(30, 60, 90)) for (budget in listOf(5, 10, 15)) {
            val plan = transformationPlan(start, days, budget, CoachMode.entries.toSet())
            assertTrue(plan.habits.sumOf { it.minutes ?: 0 } in 1..budget)
            assertTrue(plan.habits.first().schedule.isDueOn(start.plusDays(days - 1L)))
            assertFalse(plan.habits.any { it.schedule.isDueOn(start.plusDays(days.toLong())) })
            assertEquals(days / 7, (0 until days).count { plan.habits.last().schedule.isDueOn(start.plusDays(it.toLong())) })
            assertEquals(plan.fingerprint, transformationPlan(start, days, budget, CoachMode.entries.toSet()).fingerprint)
        }
    }
    @Test fun separateTextAndPhotoPayloads() {
        val text = ModelRoute.Selected(GroqModel.QUICK_TEXT, 1024)
        val photo = ModelRoute.Selected(GroqModel.PREVIEW_VISION, 1024)
        val messages = coachBody(text, "policy", "question", null).getJSONArray("messages")
        assertEquals("question", messages.getJSONObject(1).getString("content"))
        assertThrows(IllegalArgumentException::class.java) { coachBody(text, "policy", "q", "jpeg") }
        assertThrows(IllegalArgumentException::class.java) { coachBody(photo, "policy", "q", null) }
        val parts = coachBody(photo, "policy", "q", "jpeg").getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        assertEquals("data:image/jpeg;base64,jpeg", parts.getJSONObject(1).getJSONObject("image_url").getString("url"))
    }

    @Test fun rejectIncompleteOrMissingAnswers() {
        val result = JSONObject("""{"choices":[{"finish_reason":"stop","message":{"content":" answer "}}]}""")
        assertEquals("answer", parseAnswer(result))
        val choice = result.getJSONArray("choices").getJSONObject(0)
        choice.put("finish_reason", "length")
        assertThrows(GroqError::class.java) { parseAnswer(result) }
        choice.put("finish_reason", "stop").getJSONObject("message").put("content", JSONObject.NULL)
        assertThrows(GroqError::class.java) { parseAnswer(result) }
    }
}

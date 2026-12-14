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

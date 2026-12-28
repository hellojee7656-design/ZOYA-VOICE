package com.example

import com.example.data.db.ChatMessageEntity
import com.example.model.EmotionMood
import com.example.network.GeminiClient
import com.example.network.LocalBrainEngine
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiClientAndMoodTest {

    private val client = GeminiClient()

    @Test
    fun buildSanitizedContents_stripsDuplicateTrailingUserAndLeadingModel() {
        val history = listOf(
            ChatMessageEntity(id = 1, isUser = false, text = "Salam! Main Zoya hoon."),
            ChatMessageEntity(id = 2, isUser = true, text = "   "),
            ChatMessageEntity(id = 3, isUser = true, text = "Kya haal hai?"),
            ChatMessageEntity(id = 4, isUser = false, text = "Main bilkul theek hoon!"),
            ChatMessageEntity(id = 5, isUser = true, text = "Time batao")
        )

        val result = client.buildSanitizedContents(history, "Time batao", historyLimit = 8)
        assertEquals(3, result.length())
        assertEquals("user", result.getJSONObject(0).getString("role"))
        assertEquals("Kya haal hai?", result.getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("model", result.getJSONObject(1).getString("role"))
        assertEquals("user", result.getJSONObject(2).getString("role"))
        assertEquals("Time batao", result.getJSONObject(2).getJSONArray("parts").getJSONObject(0).getString("text"))
    }

    @Test
    fun buildSanitizedContents_mergesConsecutiveSameRoleMessages() {
        val history = listOf(
            ChatMessageEntity(id = 1, isUser = true, text = "Hello"),
            ChatMessageEntity(id = 2, isUser = true, text = "Zoya"),
            ChatMessageEntity(id = 3, isUser = false, text = "Ji!"),
            ChatMessageEntity(id = 4, isUser = false, text = "Bolo?")
        )

        val result = client.buildSanitizedContents(history, "Aaj ka din kaisa hai?", historyLimit = 8)
        assertEquals(3, result.length())
        assertEquals("user", result.getJSONObject(0).getString("role"))
        assertEquals("Hello\nZoya", result.getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("model", result.getJSONObject(1).getString("role"))
        assertEquals("Ji!\nBolo?", result.getJSONObject(1).getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("user", result.getJSONObject(2).getString("role"))
    }

    @Test
    fun extractApiErrorMessage_parsesHttp400BodyAccurately() {
        val body = """
            {
              "error": {
                "code": 400,
                "message": "API key not valid. Please pass a valid API key.",
                "status": "INVALID_ARGUMENT"
              }
            }
        """.trimIndent()

        val parsed = client.extractApiErrorMessage(body)
        assertEquals("API key not valid. Please pass a valid API key. (INVALID_ARGUMENT)", parsed)
    }

    @Test
    fun extractApiErrorMessage_handlesBlankAndMalformedBodies() {
        assertEquals("", client.extractApiErrorMessage(""))
        assertEquals("", client.extractApiErrorMessage("not json"))
        assertEquals("", client.extractApiErrorMessage("{}"))
    }

    @Test
    fun emotionMood_hasAll20UniqueMoodsAndLegacyAliases() {
        assertEquals(20, EmotionMood.entries.size)
        val uniqueIds = EmotionMood.entries.map { it.id }.toSet()
        assertEquals(20, uniqueIds.size)

        assertEquals(EmotionMood.AFFECTIONATE, EmotionMood.fromId("pyaar"))
        assertEquals(EmotionMood.ANGRY, EmotionMood.fromId("gussa"))
        assertEquals(EmotionMood.PLAYFUL, EmotionMood.fromId("nakhray"))
        assertEquals(EmotionMood.HAPPY, EmotionMood.fromId("khush"))
        assertEquals(EmotionMood.SAD, EmotionMood.fromId("udaas"))
        assertEquals(EmotionMood.CARING, EmotionMood.fromId("care"))
        assertEquals(EmotionMood.NAUGHTY, EmotionMood.fromId("mischievous"))
        assertEquals(EmotionMood.FRIENDLY, EmotionMood.fromId("unknown_mood"))
        assertEquals(EmotionMood.FRIENDLY, EmotionMood.fromId(null))
    }

    @Test
    fun localBrain_detectMoodShift_handlesContextAndDeEscalation() {
        assertEquals(EmotionMood.FUNNY, LocalBrainEngine.detectMoodShift("Tell me a joke haha", EmotionMood.FRIENDLY))
        assertEquals(EmotionMood.SERIOUS, LocalBrainEngine.detectMoodShift("This is a serious problem", EmotionMood.HAPPY))
        assertEquals(EmotionMood.SUPPORTIVE, LocalBrainEngine.detectMoodShift("I am stressed and need help", EmotionMood.FRIENDLY))
        assertEquals(EmotionMood.CALM, LocalBrainEngine.detectMoodShift("I am annoyed and angry right now", EmotionMood.PLAYFUL))
        assertEquals(EmotionMood.EXCITED, LocalBrainEngine.detectMoodShift("I won the match! Good news!", EmotionMood.FRIENDLY))
        assertEquals(EmotionMood.PROFESSIONAL, LocalBrainEngine.detectMoodShift("Draft a work office email", EmotionMood.FRIENDLY))
        assertEquals(EmotionMood.CONCERNED, LocalBrainEngine.detectMoodShift("I am feeling sick and tired", EmotionMood.FRIENDLY))

        // Natural recovery from negative states back to friendly
        assertEquals(EmotionMood.FRIENDLY, LocalBrainEngine.detectMoodShift("Okay what time is it", EmotionMood.ANGRY))
        assertEquals(EmotionMood.FRIENDLY, LocalBrainEngine.detectMoodShift("Let us continue", EmotionMood.ANNOYED))
        assertEquals(EmotionMood.RESPECTFUL, LocalBrainEngine.detectMoodShift("Thank you so much", EmotionMood.FRIENDLY))
        assertEquals(EmotionMood.FRIENDLY, LocalBrainEngine.detectMoodShift("Fine, let's talk normally", EmotionMood.SAD))
    }
}

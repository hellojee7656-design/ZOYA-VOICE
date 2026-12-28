package com.example.network

import com.example.data.DecryptedMemory
import com.example.data.db.ChatMessageEntity
import com.example.model.AssistantDirective
import com.example.model.DeviceActionType
import com.example.model.EmotionMood
import com.example.model.MemorySuggestion
import com.example.model.NetworkQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class KeyVerificationResult(
    val isValid: Boolean,
    val message: String,
    val workingModel: String = "gemini-3.8-flash",
    val httpCode: Int = 0
)

data class GeminiChatResult(
    val directive: AssistantDirective?,
    val errorMessage: String = "",
    val httpCode: Int = 0
)

/**
 * Fixed & hardened Gemini REST v1beta client:
 * - Authenticates via standard `x-goog-api-key` header (keeps key out of URLs/logs)
 * - Uses canonical `systemInstruction` camelCase JSON field
 * - Strictly sanitizes conversation history so roles always start with "user",
 *   alternate user/model, and NEVER duplicate the current user message (fixes HTTP 400!)
 * - Queries/selects active supported Gemini models dynamically
 * - Never retries invalid HTTP 400 / 401 / 403 / 404 requests
 * - Parses and exposes the actual Gemini error message instead of hiding HTTP 400
 * - Supports full 20-mood Automatic Mood Detection + optional Manual Mood Lock
 */
class GeminiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val inFlightPrompt = AtomicReference<String?>(null)

    private val fastClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 3, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val resilientClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(2, 5, TimeUnit.MINUTES))
        .connectTimeout(16, TimeUnit.SECONDS)
        .readTimeout(32, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val defaultModelChain = listOf(
        "gemini-3.8-flash",
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite"
    )

    /**
     * Validates API key by checking active models and sending a minimal clean generateContent request.
     * Returns exact HTTP error details instead of masking HTTP 400/401/403/404/429.
     */
    suspend fun verifyApiKey(apiKey: String): KeyVerificationResult = withContext(Dispatchers.IO) {
        val cleaned = apiKey.trim()
        if (cleaned.length < 16) {
            return@withContext KeyVerificationResult(
                isValid = false,
                message = "API key is too short. Please copy the full Gemini API key."
            )
        }

        // First discover which generateContent Flash models are actually enabled for this key
        val candidateModels = discoverSupportedModels(cleaned).ifEmpty { defaultModelChain }

        val minimalPayload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", "Reply with the word OK")))
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.0)
                    put("maxOutputTokens", 32)
                }
            )
        }.toString()

        var lastError = "Could not verify connection right now."
        var lastCode = 0

        for (model in candidateModels) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
            val request = Request.Builder()
                .url(url)
                .header("x-goog-api-key", cleaned)
                .header("Content-Type", "application/json")
                .post(minimalPayload.toRequestBody(jsonMediaType))
                .build()

            try {
                fastClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    lastCode = response.code
                    if (response.isSuccessful) {
                        return@withContext KeyVerificationResult(
                            isValid = true,
                            message = "Connected & verified ($model)",
                            workingModel = model,
                            httpCode = response.code
                        )
                    }

                    val detailed = extractApiErrorMessage(bodyStr)
                    when (response.code) {
                        400 -> {
                            return@withContext KeyVerificationResult(
                                isValid = false,
                                message = "HTTP 400 Invalid Request: ${detailed.ifBlank { "Check your API key format or request parameters." }}",
                                httpCode = 400
                            )
                        }
                        401, 403 -> {
                            return@withContext KeyVerificationResult(
                                isValid = false,
                                message = "HTTP ${response.code} Auth Error: ${detailed.ifBlank { "API key is invalid, revoked, or lacks Gemini API permission." }}",
                                httpCode = response.code
                            )
                        }
                        404 -> {
                            lastError = "HTTP 404 Model '$model' unavailable: ${detailed.ifBlank { "Trying another model..." }}"
                            // Continue to next discovered model
                        }
                        429 -> {
                            return@withContext KeyVerificationResult(
                                isValid = false,
                                message = "HTTP 429 Quota/Rate Limit: ${detailed.ifBlank { "Rate limit or billing quota reached for this API key." }}",
                                httpCode = 429
                            )
                        }
                        500, 503 -> {
                            lastError = "HTTP ${response.code} Temporary Gemini server error. Please retry shortly."
                        }
                        else -> {
                            lastError = "HTTP ${response.code}: ${detailed.ifBlank { "Unexpected API response." }}"
                        }
                    }
                }
            } catch (e: IOException) {
                lastError = "Network error: ${e.localizedMessage ?: "Unable to reach generativelanguage.googleapis.com"}"
            } catch (e: Exception) {
                lastError = "Error: ${e.localizedMessage ?: "Unexpected client failure."}"
            }
        }

        KeyVerificationResult(isValid = false, message = lastError, httpCode = lastCode)
    }

    suspend fun chatWithCompanion(
        apiKey: String,
        userName: String,
        wakeName: String,
        userText: String,
        autoMoodEnabled: Boolean,
        currentMood: EmotionMood,
        affectionLevel: Int,
        dramaLevel: Int,
        recentHistory: List<ChatMessageEntity>,
        relevantMemories: List<DecryptedMemory>,
        latestSender: String?,
        latestIncomingText: String?,
        networkQuality: NetworkQuality,
        preferredModel: String
    ): GeminiChatResult = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        if (cleanedKey.isEmpty()) {
            return@withContext GeminiChatResult(null, "No Gemini API key saved. Please add one in Settings.")
        }
        if (networkQuality == NetworkQuality.OFFLINE) {
            return@withContext GeminiChatResult(null, "Device is offline. Local phone commands remain available.")
        }

        val normalizedPrompt = userText.trim().lowercase()
        if (!inFlightPrompt.compareAndSet(null, normalizedPrompt)) {
            if (inFlightPrompt.get() == normalizedPrompt) {
                return@withContext GeminiChatResult(null, "Already processing this message...")
            }
        }

        try {
            val systemInstruction = buildSystemPrompt(
                userName = userName,
                wakeName = wakeName,
                autoMoodEnabled = autoMoodEnabled,
                currentMood = currentMood,
                affectionLevel = affectionLevel,
                dramaLevel = dramaLevel,
                relevantMemories = relevantMemories,
                latestSender = latestSender,
                latestIncomingText = latestIncomingText
            )

            // Build strictly alternating user/model contents WITHOUT duplicating userText!
            val historyLimit = if (networkQuality == NetworkQuality.WEAK) 4 else 8
            val contentsArray = buildSanitizedContents(recentHistory, userText, historyLimit)

            val candidateModels = buildModelOrder(preferredModel)
            val client = if (networkQuality == NetworkQuality.WEAK) resilientClient else fastClient
            var lastError = "Could not connect to Gemini."
            var lastCode = 0

            for (model in candidateModels) {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
                val requestBody = buildChatRequestJson(
                    systemInstruction = systemInstruction,
                    contentsArray = contentsArray,
                    includeJsonMimeType = true,
                    modelName = model
                )

                var attempt = 0
                val maxAttempts = if (networkQuality == NetworkQuality.WEAK) 3 else 2
                var disableJsonMimeForFallback = false
                var disableThinkingForFallback = false

                while (attempt < maxAttempts) {
                    attempt++
                    val payload = if (disableJsonMimeForFallback || disableThinkingForFallback) {
                        buildChatRequestJson(
                            systemInstruction = systemInstruction,
                            contentsArray = contentsArray,
                            includeJsonMimeType = !disableJsonMimeForFallback,
                            includeThinkingConfig = !disableThinkingForFallback,
                            modelName = model
                        )
                    } else requestBody

                    val request = Request.Builder()
                        .url(url)
                        .header("x-goog-api-key", cleanedKey)
                        .header("Content-Type", "application/json")
                        .post(payload.toRequestBody(jsonMediaType))
                        .build()

                    try {
                        client.newCall(request).execute().use { response ->
                            val responseText = response.body?.string().orEmpty()
                            lastCode = response.code

                            when {
                                response.isSuccessful -> {
                                    val directive = parseDirectiveResponse(
                                        responseBody = responseText,
                                        fallbackMood = currentMood,
                                        autoMoodEnabled = autoMoodEnabled
                                    )
                                    if (directive != null) {
                                        return@withContext GeminiChatResult(directive, httpCode = 200)
                                    }
                                    lastError = "Gemini returned an empty or unsupported response."
                                    break
                                }
                                response.code == 400 -> {
                                    val detailed = extractApiErrorMessage(responseText)
                                    // If thinkingConfig caused a 400 on a specific model variant, retry ONCE without it
                                    if (!disableThinkingForFallback &&
                                        (detailed.contains("thinkingConfig", true) || detailed.contains("thinkingBudget", true) || detailed.contains("thinking", true))
                                    ) {
                                        disableThinkingForFallback = true
                                        continue
                                    }
                                    // If JSON mime mode itself caused a 400 on a specific model, try ONCE without it
                                    if (!disableJsonMimeForFallback &&
                                        (detailed.contains("responseMimeType", true) || detailed.contains("JSON", true))
                                    ) {
                                        disableJsonMimeForFallback = true
                                        continue
                                    }
                                    // NEVER repeatedly retry invalid HTTP 400 requests!
                                    return@withContext GeminiChatResult(
                                        directive = null,
                                        errorMessage = "HTTP 400 Invalid Request: ${detailed.ifBlank { "Request rejected by Gemini API." }}",
                                        httpCode = 400
                                    )
                                }
                                response.code == 401 || response.code == 403 -> {
                                    val detailed = extractApiErrorMessage(responseText)
                                    return@withContext GeminiChatResult(
                                        directive = null,
                                        errorMessage = "HTTP ${response.code} Auth Error: ${detailed.ifBlank { "API key rejected or missing permission." }}",
                                        httpCode = response.code
                                    )
                                }
                                response.code == 404 -> {
                                    val detailed = extractApiErrorMessage(responseText)
                                    lastError = "HTTP 404 Model '$model' unavailable: ${detailed.ifBlank { "Model not found." }}"
                                    break // Try next model in list
                                }
                                response.code == 429 -> {
                                    val detailed = extractApiErrorMessage(responseText)
                                    lastError = "HTTP 429 Rate Limit: ${detailed.ifBlank { "Quota exceeded. Please wait briefly." }}"
                                    delay(600L * attempt)
                                }
                                response.code == 500 || response.code == 503 -> {
                                    lastError = "HTTP ${response.code} Gemini server temporarily unavailable."
                                    delay(450L * attempt)
                                }
                                else -> {
                                    val detailed = extractApiErrorMessage(responseText)
                                    lastError = "HTTP ${response.code}: ${detailed.ifBlank { "Request failed." }}"
                                    break
                                }
                            }
                        }
                    } catch (e: IOException) {
                        lastError = "Network error: ${e.localizedMessage ?: "Unstable connection."}"
                        delay(350L * attempt)
                    } catch (e: Exception) {
                        lastError = "Client error: ${e.localizedMessage ?: "Unexpected error."}"
                        break
                    }
                }
            }

            GeminiChatResult(null, lastError, httpCode = lastCode)
        } finally {
            inFlightPrompt.set(null)
        }
    }

    /**
     * Queries Gemini's /v1beta/models endpoint to discover enabled models that support generateContent.
     */
    private fun discoverSupportedModels(apiKey: String): List<String> {
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models")
            .header("x-goog-api-key", apiKey)
            .get()
            .build()

        return try {
            fastClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string().orEmpty()
                val modelsArr = JSONObject(body).optJSONArray("models") ?: return emptyList()
                val discovered = mutableListOf<String>()
                for (i in 0 until modelsArr.length()) {
                    val obj = modelsArr.optJSONObject(i) ?: continue
                    val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
                    var supportsGenerate = false
                    for (j in 0 until methods.length()) {
                        if (methods.optString(j) == "generateContent") {
                            supportsGenerate = true
                            break
                        }
                    }
                    if (!supportsGenerate) continue
                    val shortName = obj.optString("name").removePrefix("models/")
                    val isExcludedVariant = listOf("image", "tts", "audio", "live", "embedding")
                        .any { shortName.contains(it, ignoreCase = true) }
                    if (shortName.contains("flash", ignoreCase = true) && !isExcludedVariant) {
                        discovered.add(shortName)
                    }
                }
                // Prefer latest stable 2.5 flash / lite / 2.0 flash ordering
                val prioritized = defaultModelChain.filter { it in discovered }
                (prioritized + discovered).distinct().take(4)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun buildModelOrder(preferredModel: String): List<String> {
        val validPreferred = preferredModel.trim()
            .takeIf {
                it.isNotEmpty() &&
                it != "gemini-2.0-flash" &&
                !it.startsWith("gemini-1.5-")
            }
        return (defaultModelChain + listOfNotNull(validPreferred)).distinct()
    }

    /**
     * Strictly guarantees valid Gemini multi-turn structure:
     * 1. No empty parts
     * 2. No duplicate trailing user prompt
     * 3. Starts with role "user"
     * 4. Alternates strictly user <-> model (merges adjacent same-role items)
     */
    internal fun buildSanitizedContents(
        recentHistory: List<ChatMessageEntity>,
        currentUserText: String,
        historyLimit: Int
    ): JSONArray {
        val cleanedHistory = recentHistory
            .filter { it.text.isNotBlank() }
            .toMutableList()

        // Avoid duplicating the current prompt if repository already inserted it before calling Gemini
        val lastMsg = cleanedHistory.lastOrNull()
        if (lastMsg != null && lastMsg.isUser && lastMsg.text.trim().equals(currentUserText.trim(), ignoreCase = true)) {
            cleanedHistory.removeAt(cleanedHistory.lastIndex)
        }

        val combined = mutableListOf<Pair<String, String>>()
        for (msg in cleanedHistory.takeLast(historyLimit)) {
            val role = if (msg.isUser) "user" else "model"
            val text = msg.text.trim()
            if (combined.isNotEmpty() && combined.last().first == role) {
                val prev = combined.removeAt(combined.lastIndex)
                combined.add(role to "${prev.second}\n$text")
            } else {
                combined.add(role to text)
            }
        }

        // First message in Gemini contents MUST be "user"
        while (combined.isNotEmpty() && combined.first().first != "user") {
            combined.removeAt(0)
        }

        // Append current user prompt safely (merging if somehow previous was also user)
        val cleanCurrent = currentUserText.trim()
        if (combined.isNotEmpty() && combined.last().first == "user") {
            val prev = combined.removeAt(combined.lastIndex)
            combined.add("user" to "${prev.second}\n$cleanCurrent")
        } else {
            combined.add("user" to cleanCurrent)
        }

        val arr = JSONArray()
        for ((role, text) in combined) {
            arr.put(
                JSONObject().apply {
                    put("role", role)
                    put("parts", JSONArray().put(JSONObject().put("text", text)))
                }
            )
        }
        return arr
    }

    private fun buildChatRequestJson(
        systemInstruction: String,
        contentsArray: JSONArray,
        includeJsonMimeType: Boolean,
        modelName: String,
        includeThinkingConfig: Boolean = true
    ): String {
        val genConfig = JSONObject().apply {
            if (!modelName.startsWith("gemini-3.8-flash")) {
                put("temperature", 0.9)
                put("topP", 0.95)
            }
            put("maxOutputTokens", 512)
            if (includeJsonMimeType) {
                put("responseMimeType", "application/json")
            }
            // Keep gemini-2.5-flash snappy and avoid consuming output token budget on hidden thinking
            if (includeThinkingConfig) {
                when {
                    modelName.startsWith("gemini-3.") -> {
                        put("thinkingConfig", JSONObject().put("thinkingLevel", "LOW"))
                    }
                    modelName.startsWith("gemini-2.5-") -> {
                        put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                    }
                }
            }
        }

        return JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            put("contents", contentsArray)
            put("generationConfig", genConfig)
        }.toString()
    }

    private fun buildSystemPrompt(
        userName: String,
        wakeName: String,
        autoMoodEnabled: Boolean,
        currentMood: EmotionMood,
        affectionLevel: Int,
        dramaLevel: Int,
        relevantMemories: List<DecryptedMemory>,
        latestSender: String?,
        latestIncomingText: String?
    ): String {
        val userRef = if (userName.isNotBlank()) {
            "The user's name is \"$userName\". Use it naturally when fitting."
        } else {
            "The user has not set a personal name yet."
        }
        val memoryBlock = if (relevantMemories.isNotEmpty()) {
            relevantMemories.joinToString("\n") { "- [${it.category}] ${it.memoryKey}: ${it.value}" }
        } else {
            "None saved yet."
        }
        val incomingContext = if (!latestSender.isNullOrBlank() && !latestIncomingText.isNullOrBlank()) {
            "Latest incoming notification: from '$latestSender' saying '$latestIncomingText'."
        } else {
            "No unread incoming notification messages right now."
        }

        val validMoodIds = EmotionMood.entries.joinToString(" | ") { it.id }
        val moodSection = if (autoMoodEnabled) {
            """
            AUTOMATIC MOOD SYSTEM (ENABLED):
            - Analyze the user's message, emotion, topic, and intent to AUTOMATICALLY select the best mood from:
              $validMoodIds
            - Previous mood was "${currentMood.id}".
            - Transition naturally:
              * If the user jokes or teases -> playful, funny, or naughty (harmless).
              * If the user is upset/sad/stressed -> calm, caring, supportive, or concerned.
              * If the user shares good news -> excited or happy.
              * If the topic is serious -> serious or professional.
              * If the user is annoyed -> calm or respectful (do NOT escalate conflict).
              * If the conversation calms down after anger/sadness -> return to friendly naturally.
              * Never stay angry or sad unnecessarily.
            """.trimIndent()
        } else {
            """
            MANUAL MOOD LOCK (User selected "${currentMood.id}"):
            - Stay in "${currentMood.id}" mood (${currentMood.personaInstruction}).
            - Set "mood" to "${currentMood.id}".
            """.trimIndent()
        }

        return """
            You are "$wakeName", an intelligent, expressive, warm, and natural-feeling personal AI voice assistant living on the user's Android phone.
            $userRef

            LANGUAGE & SPEAKING STYLE:
            - Automatically detect the user's language (Urdu, Roman Urdu, English, Hindi, or others) and reply in THAT exact language!
            - Sound completely natural and human — never robotic, repetitive, or overly formal.
            - Keep your spoken reply concise (1 to 2 short natural sentences) because it is spoken aloud by Text-to-Speech.
            - No markdown, asterisks, or bullet lists inside "reply".

            $moodSection
            - Affection/Warmth level: $affectionLevel/100
            - Playfulness/Attitude level: $dramaLevel/100
            - Stay respectful, safe, and free from harmful threats or abuse.

            VERIFIED LONG-TERM MEMORY (ONLY claim to remember items listed here):
            $memoryBlock

            DEVICE CONTEXT:
            - $incomingContext
            - Sensitive actions (CALL_CONTACT, SEND_SMS, SEND_WHATSAPP, REPLY_MESSAGE) will ask the user for confirmation before executing.

            MEMORY SAVING:
            - If the user clearly shares a lasting personal fact, preference, name, or instruction worth remembering, set "suggestedMemory". Otherwise set it to null.

            RESPOND STRICTLY AS VALID JSON WITH THESE EXACT KEYS:
            {
              "reply": "natural short spoken reply in user's language",
              "mood": "$validMoodIds",
              "action": "NONE" | "CALL_CONTACT" | "SEND_SMS" | "SEND_WHATSAPP" | "SAVE_NOTE" | "OPEN_YOUTUBE" | "MEDIA_PLAY_PAUSE" | "MEDIA_NEXT" | "MEDIA_PREVIOUS" | "TELL_TIME" | "TELL_DATE" | "READ_MESSAGES" | "REPLY_MESSAGE" | "OPEN_APP",
              "target": "contact name, YouTube query, note title, or app name (empty if none)",
              "messageBody": "SMS/WhatsApp/Reply text or full note text (empty if none)",
              "suggestedMemory": null OR { "category": "Personal|Preferences|Contacts|Instructions|Facts|Reminders", "key": "short_unique_key", "value": "concise fact to save" }
            }
        """.trimIndent()
    }

    private fun parseDirectiveResponse(
        responseBody: String,
        fallbackMood: EmotionMood,
        autoMoodEnabled: Boolean
    ): AssistantDirective? {
        return try {
            val root = JSONObject(responseBody)
            val rawText = root
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.let { parts ->
                    buildString {
                        for (i in 0 until parts.length()) {
                            val p = parts.optJSONObject(i) ?: continue
                            if (!p.optBoolean("thought", false)) {
                                val t = p.optString("text", "")
                                if (t.isNotEmpty()) append(t)
                            }
                        }
                    }
                }
                .orEmpty()
                .trim()

            if (rawText.isEmpty()) return null

            val cleanedJson = rawText
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            if (cleanedJson.startsWith("{")) {
                val parsed = JSONObject(cleanedJson)
                val reply = parsed.optString("reply").replace("*", "").trim()
                if (reply.isEmpty()) return null

                val mood = if (autoMoodEnabled) {
                    EmotionMood.fromId(parsed.optString("mood", fallbackMood.id))
                } else fallbackMood

                val actionStr = parsed.optString("action", "NONE").uppercase()
                val action = runCatching { DeviceActionType.valueOf(actionStr) }.getOrDefault(DeviceActionType.NONE)
                val target = parsed.optString("target", "").trim()
                val messageBody = parsed.optString("messageBody", "").trim()

                val memObj = parsed.optJSONObject("suggestedMemory")
                val suggestedMemory = if (memObj != null) {
                    val memVal = memObj.optString("value").trim()
                    val memKey = memObj.optString("key").trim()
                    val memCat = memObj.optString("category", "Personal").trim()
                    if (memVal.isNotEmpty() && memKey.isNotEmpty()) {
                        MemorySuggestion(category = memCat, memoryKey = memKey, value = memVal)
                    } else null
                } else null

                AssistantDirective(
                    reply = reply,
                    mood = mood,
                    action = action,
                    target = target,
                    messageBody = messageBody,
                    source = "gemini",
                    suggestedMemory = suggestedMemory
                )
            } else {
                // Plain text fallback if JSON mode was disabled on a specific model
                AssistantDirective(
                    reply = cleanedJson.replace("*", "").trim(),
                    mood = fallbackMood,
                    source = "gemini"
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun extractApiErrorMessage(responseBody: String): String {
        if (responseBody.isBlank()) return ""
        return try {
            val errorObj = JSONObject(responseBody).optJSONObject("error") ?: return ""
            val msg = errorObj.optString("message").trim()
            val status = errorObj.optString("status").trim()
            if (msg.isNotBlank() && status.isNotBlank() && !msg.contains(status, true)) {
                "$msg ($status)"
            } else msg
        } catch (_: Exception) {
            ""
        }
    }
}

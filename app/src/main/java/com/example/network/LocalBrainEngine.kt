package com.example.network

import com.example.model.AssistantDirective
import com.example.model.DeviceActionType
import com.example.model.EmotionMood
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Fast local command parser and honest network-resilience fallback.
 * Executes supported phone commands locally (time, date, call, SMS, WhatsApp, YouTube,
 * media playback controls, notes, incoming messages, app launch) even if internet drops.
 */
object LocalBrainEngine {

    fun tryParseQuickAction(
        userText: String,
        currentMood: EmotionMood,
        userName: String,
        wakeName: String,
        latestSender: String? = null,
        latestMessage: String? = null
    ): AssistantDirective? {
        val raw = userText.trim()
        val lower = raw.lowercase(Locale.ROOT)
        if (lower.isEmpty()) return null
        val address = if (userName.isNotBlank()) " $userName" else ""

        // YouTube / Media Playback controls
        if (lower.contains("pause") || lower.contains("rok do") || lower.contains("roko") || lower == "stop video" || lower == "resume" || lower == "play karo") {
            return AssistantDirective(
                reply = "Okay$address, playback toggle kar diya.",
                mood = currentMood,
                action = DeviceActionType.MEDIA_PLAY_PAUSE,
                source = "local"
            )
        }
        if (lower.contains("next video") || lower.contains("next song") || lower.contains("agla gana") || lower.contains("agla video")) {
            return AssistantDirective(
                reply = "Next track par ja rahi hoon$address.",
                mood = currentMood,
                action = DeviceActionType.MEDIA_NEXT,
                source = "local"
            )
        }
        if (lower.contains("previous video") || lower.contains("previous song") || lower.contains("pichla gana") || lower.contains("pichla video")) {
            return AssistantDirective(
                reply = "Pichli video par ja rahi hoon$address.",
                mood = currentMood,
                action = DeviceActionType.MEDIA_PREVIOUS,
                source = "local"
            )
        }

        // Time
        if (lower.contains("time") || lower.contains("waqt") || lower.contains("bajay") ||
            lower.contains("baje") || lower.contains("kitnay baj") || lower.contains("kitne baj")
        ) {
            val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            val reply = when (currentMood) {
                EmotionMood.ANGRY -> "Abhi $timeStr hue hain$address. Waqt bhi dekh liya karo kabhi!"
                else -> "Abhi $timeStr hue hain$address."
            }
            return AssistantDirective(reply = reply, mood = currentMood, action = DeviceActionType.TELL_TIME, source = "local")
        }

        // Date
        if (lower.contains("date") || lower.contains("tareekh") || lower.contains("aaj kya din") ||
            lower.contains("today") || lower.contains("konsa din") || lower.contains("kaun sa din")
        ) {
            val dateStr = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
            return AssistantDirective(reply = "Aaj $dateStr hai$address.", mood = currentMood, action = DeviceActionType.TELL_DATE, source = "local")
        }

        // Read incoming messages
        if (lower.contains("kisi ka message") || lower.contains("koi message") ||
            lower.contains("message aya") || lower.contains("message aaya") ||
            lower.contains("read message") || lower.contains("check message") ||
            lower.contains("inbox")
        ) {
            return if (!latestSender.isNullOrBlank() && !latestMessage.isNullOrBlank()) {
                AssistantDirective(
                    reply = "$latestSender ka message aaya hai: $latestMessage. Reply karna hai$address?",
                    mood = currentMood,
                    action = DeviceActionType.READ_MESSAGES,
                    source = "local"
                )
            } else {
                AssistantDirective(
                    reply = "Abhi tak koi naya message nahi aaya$address.",
                    mood = currentMood,
                    action = DeviceActionType.READ_MESSAGES,
                    source = "local"
                )
            }
        }

        // Reply to incoming message
        if (lower.contains("reply kar") || lower.contains("jawab de") || lower.startsWith("reply ")) {
            val body = extractAfterKeywords(raw, listOf("reply karo ke", "reply kar ke", "reply karo", "reply kar do", "jawab do ke", "jawab de", "reply"))
            if (body.isNotBlank()) {
                return AssistantDirective(
                    reply = "Pehle confirm kar lo$address, phir main \"$body\" reply bhej doongi.",
                    mood = currentMood,
                    action = DeviceActionType.REPLY_MESSAGE,
                    target = latestSender.orEmpty(),
                    messageBody = body,
                    source = "local"
                )
            }
        }

        // WhatsApp message
        if (lower.contains("whatsapp") || lower.contains("watsapp") || lower.contains("whats app")) {
            val (target, body) = parseMessageTargetAndBody(raw, listOf("whatsapp", "watsapp", "whats app"))
            if (target.isNotBlank()) {
                val cleanBody = body.ifBlank { "Salam, kaise ho?" }
                return AssistantDirective(
                    reply = "$target ke liye WhatsApp message ready hai$address. Confirm karo to open karoon.",
                    mood = currentMood,
                    action = DeviceActionType.SEND_WHATSAPP,
                    target = target,
                    messageBody = cleanBody,
                    source = "local"
                )
            }
            return AssistantDirective(
                reply = "WhatsApp open kar rahi hoon$address.",
                mood = currentMood,
                action = DeviceActionType.OPEN_APP,
                target = "whatsapp",
                source = "local"
            )
        }

        // SMS message
        if (lower.contains("sms") || (lower.contains("message") && (lower.contains("bhej") || lower.contains("send") || lower.contains("karo")))) {
            val (target, body) = parseMessageTargetAndBody(raw, listOf("sms", "message"))
            if (target.isNotBlank()) {
                return AssistantDirective(
                    reply = "$target ke SMS ke liye confirm karo$address.",
                    mood = currentMood,
                    action = DeviceActionType.SEND_SMS,
                    target = target,
                    messageBody = body.ifBlank { "Salam!" },
                    source = "local"
                )
            }
        }

        // Call contact
        if (lower.contains("call ") || lower.contains("call kar") || lower.contains("phone kar") || lower.contains("mila")) {
            val target = extractCallTarget(raw)
            if (target.isNotBlank()) {
                return AssistantDirective(
                    reply = "$target ko call lagane se pehle confirm kar lo$address.",
                    mood = currentMood,
                    action = DeviceActionType.CALL_CONTACT,
                    target = target,
                    source = "local"
                )
            }
        }

        // YouTube open / play
        if (lower.contains("youtube") || lower.contains("you tube") || lower.contains("song chalao") ||
            lower.contains("gana chalao") || lower.contains("video chalao")
        ) {
            val query = extractYoutubeQuery(raw)
            val reply = if (query.isNotBlank()) {
                "YouTube par $query open kar rahi hoon$address."
            } else {
                "YouTube open kar rahi hoon$address."
            }
            return AssistantDirective(
                reply = reply,
                mood = EmotionMood.HAPPY,
                action = DeviceActionType.OPEN_YOUTUBE,
                target = query,
                source = "local"
            )
        }

        // Save note
        if (lower.contains("note") || lower.contains("likh lo") || lower.contains("save kar")) {
            val content = extractNoteContent(raw)
            if (content.isNotBlank()) {
                return AssistantDirective(
                    reply = "Save kar diya notepad mein$address: $content",
                    mood = currentMood,
                    action = DeviceActionType.SAVE_NOTE,
                    target = content.take(28),
                    messageBody = content,
                    source = "local"
                )
            }
        }

        // Open generic app
        val openAppMatch = Regex("(?:open|kholo|chalao|on karo)\\s+([a-zA-Z0-9 ]{2,25})", RegexOption.IGNORE_CASE).find(raw)
        if (openAppMatch != null) {
            val appName = openAppMatch.groupValues[1]
                .replace(Regex("(?:app|please|zara|mera|ko)$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (appName.isNotBlank() && !appName.equals(wakeName, ignoreCase = true) &&
                listOf("whatsapp", "youtube", "note", "camera", "chrome", "instagram", "facebook", "maps", "spotify", "settings", "clock", "gallery", "calculator", "telegram")
                    .any { appName.contains(it, ignoreCase = true) }
            ) {
                return AssistantDirective(
                    reply = "$appName open kar rahi hoon$address.",
                    mood = currentMood,
                    action = DeviceActionType.OPEN_APP,
                    target = appName,
                    source = "local"
                )
            }
        }

        return null
    }

    fun generateEmotionalFallback(
        userText: String,
        currentMood: EmotionMood,
        userName: String,
        wakeName: String,
        networkErrorReason: String
    ): AssistantDirective {
        val nextMood = detectMoodShift(userText, currentMood)
        val address = if (userName.isNotBlank()) " $userName" else ""
        val reasonNote = if (networkErrorReason.isNotBlank()) " ($networkErrorReason)" else ""
        val reply = "Abhi online AI se connect nahi ho saka$address$reasonNote. Lekin phone ke local commands — call, SMS, WhatsApp, YouTube, notes, time aur date — bilkul kaam kar rahe hain."
        return AssistantDirective(reply = reply, mood = nextMood, source = "local")
    }

    fun detectMoodShift(userText: String, currentMood: EmotionMood): EmotionMood {
        val lower = userText.lowercase(Locale.ROOT)
        return when {
            lower.contains("joke") || lower.contains("funny") || lower.contains("haha") ||
                lower.contains("mazaaq") || lower.contains("latifa") || lower.contains("lol") -> EmotionMood.FUNNY
            lower.contains("tease") || lower.contains("nakhra") || lower.contains("playful") -> EmotionMood.PLAYFUL
            lower.contains("mischief") || lower.contains("naughty") || lower.contains("shaitani") -> EmotionMood.NAUGHTY
            lower.contains("won") || lower.contains("passed") || lower.contains("yay") ||
                lower.contains("good news") || lower.contains("khushkhabri") || lower.contains("awesome") -> EmotionMood.EXCITED
            lower.contains("love") || lower.contains("pyaar") || lower.contains("miss you") -> EmotionMood.AFFECTIONATE
            lower.contains("shy") || lower.contains("sharma") || lower.contains("blush") -> EmotionMood.SHY
            lower.contains("work") || lower.contains("office") || lower.contains("meeting") ||
                lower.contains("email") || lower.contains("report") || lower.contains("business") -> EmotionMood.PROFESSIONAL
            lower.contains("serious") || lower.contains("important") || lower.contains("zaroori") ||
                lower.contains("problem") -> EmotionMood.SERIOUS
            lower.contains("stress") || lower.contains("worried") || lower.contains("tension") ||
                lower.contains("pareshan") || lower.contains("help") -> EmotionMood.SUPPORTIVE
            lower.contains("thak") || lower.contains("tired") || lower.contains("bimar") ||
                lower.contains("sick") || lower.contains("fever") -> EmotionMood.CONCERNED
            lower.contains("udaas") || lower.contains("sad") || lower.contains("alone") ||
                lower.contains("depressed") -> EmotionMood.CARING
            lower.contains("motivat") || lower.contains("give up") || lower.contains("himmat") ||
                lower.contains("goal") -> EmotionMood.MOTIVATIONAL
            lower.contains("sorry") || lower.contains("maaf") -> EmotionMood.FRIENDLY
            // If user sounds annoyed or angry, respond calmly instead of escalating!
            lower.contains("shut up") || lower.contains("annoyed") || lower.contains("angry") ||
                lower.contains("gussa") || lower.contains("hate") -> EmotionMood.CALM
            lower.contains("thank") || lower.contains("shukriya") || lower.contains("please") -> EmotionMood.RESPECTFUL
            lower.contains("feelings") || lower.contains("heart") || lower.contains("emotional") -> EmotionMood.EMOTIONAL
            // Recover naturally from angry/annoyed/sad back to friendly
            currentMood == EmotionMood.ANGRY || currentMood == EmotionMood.ANNOYED || currentMood == EmotionMood.SAD ->
                EmotionMood.FRIENDLY
            else -> currentMood
        }
    }

    private fun extractCallTarget(raw: String): String {
        return raw
            .replace(Regex("(?i)\\b(please|zara|mujhe|yaar|baby|jaan|ko|call|karo|kar|do|phone|lagao|laga|mila|milao|number|dhoond)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun parseMessageTargetAndBody(raw: String, appWords: List<String>): Pair<String, String> {
        var text = raw
        for (word in appWords) {
            text = text.replace(Regex("(?i)\\b$word\\b"), " ")
        }
        val patterns = listOf(
            Regex("(?i)(?:to|ko)\\s+([a-zA-Z0-9 ]{2,20}?)\\s+(?:saying|message|text|likho|likh|bhejo|send|ke|ki)\\s+(.+)"),
            Regex("(?i)([a-zA-Z0-9]{2,18})\\s+(?:ko|to)\\s+(?:message|sms|text|likho|likh|bhejo|send)?\\s*(?:ke|ki)?\\s*(.+)"),
            Regex("(?i)(?:to|ko)\\s+([a-zA-Z0-9 ]{2,20})")
        )
        for (p in patterns) {
            val m = p.find(text.trim())
            if (m != null) {
                val target = m.groupValues[1].trim()
                val body = if (m.groupValues.size > 2) m.groupValues[2].trim() else ""
                if (target.isNotBlank()) return target to body
            }
        }
        return "" to ""
    }

    private fun extractYoutubeQuery(raw: String): String {
        return raw
            .replace(Regex("(?i)\\b(youtube|you tube|pe|par|per|on|open|kholo|chalao|chala|do|play|search|karo|kar|song|gana|video|please|zara|mera)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractNoteContent(raw: String): String {
        return raw
            .replace(Regex("(?i)\\b(note|notepad|pad|mein|me|ma|save|karo|kar|do|likh|lo|please|zara|ye|yah|ke|ki|take a|add)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractAfterKeywords(raw: String, keywords: List<String>): String {
        val lower = raw.lowercase(Locale.ROOT)
        for (kw in keywords) {
            val idx = lower.indexOf(kw)
            if (idx >= 0) {
                val after = raw.substring(idx + kw.length).trim()
                if (after.isNotBlank()) return after
            }
        }
        return ""
    }
}

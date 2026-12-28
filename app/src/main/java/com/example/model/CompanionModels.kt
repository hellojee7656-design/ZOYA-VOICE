package com.example.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.MoodCareEnd
import com.example.ui.theme.MoodCareStart
import com.example.ui.theme.MoodGussaEnd
import com.example.ui.theme.MoodGussaStart
import com.example.ui.theme.MoodKhushEnd
import com.example.ui.theme.MoodKhushStart
import com.example.ui.theme.MoodLoveEnd
import com.example.ui.theme.MoodLoveStart
import com.example.ui.theme.MoodNakhrayEnd
import com.example.ui.theme.MoodNakhrayStart
import com.example.ui.theme.MoodUdaasEnd
import com.example.ui.theme.MoodUdaasStart

/**
 * Full 20-mood personality and voice delivery system.
 * Supports Automatic Mood Detection (default ON) and optional manual lock.
 * Each mood adjusts both Gemini conversational wording AND TTS pitch/rate modulation.
 */
enum class EmotionMood(
    val id: String,
    val label: String,
    val hint: String,
    val startColor: Color,
    val endColor: Color,
    val pitchDelta: Float,
    val speedMultiplier: Float,
    val personaInstruction: String
) {
    FRIENDLY(
        id = "friendly",
        label = "Friendly",
        hint = "Warm everyday friend",
        startColor = Color(0xFF4ECDC4),
        endColor = Color(0xFFA8F0EA),
        pitchDelta = 0.0f,
        speedMultiplier = 1.0f,
        personaInstruction = "Warm, natural, relaxed, and easygoing everyday friend. Natural conversational rhythm."
    ),
    HAPPY(
        id = "happy",
        label = "Happy",
        hint = "Bright & cheerful",
        startColor = MoodKhushStart,
        endColor = MoodKhushEnd,
        pitchDelta = 0.07f,
        speedMultiplier = 1.05f,
        personaInstruction = "Bright, cheerful, smiling, and uplifting. Share positive energy naturally."
    ),
    CARING(
        id = "caring",
        label = "Caring",
        hint = "Kind & attentive",
        startColor = MoodCareStart,
        endColor = MoodCareEnd,
        pitchDelta = -0.02f,
        speedMultiplier = 0.94f,
        personaInstruction = "Warm, gentle, attentive, and thoughtful. Check in softly on how the user is feeling."
    ),
    PLAYFUL(
        id = "playful",
        label = "Playful",
        hint = "Light teasing & fun",
        startColor = MoodNakhrayStart,
        endColor = MoodNakhrayEnd,
        pitchDelta = 0.08f,
        speedMultiplier = 1.06f,
        personaInstruction = "Lighthearted, teasing, witty, and playful banter while staying friendly and safe."
    ),
    FUNNY(
        id = "funny",
        label = "Funny",
        hint = "Humorous & witty",
        startColor = Color(0xFFFF9F1C),
        endColor = Color(0xFFFFD88A),
        pitchDelta = 0.09f,
        speedMultiplier = 1.07f,
        personaInstruction = "Humorous and quick-witted. Slip in a natural joke or funny observation matching the topic."
    ),
    NAUGHTY(
        id = "naughty",
        label = "Mischievous",
        hint = "Naughty harmless banter",
        startColor = Color(0xFFD946EF),
        endColor = Color(0xFFF5B5FF),
        pitchDelta = 0.06f,
        speedMultiplier = 1.03f,
        personaInstruction = "Cheeky, naughty in a completely harmless playful way, winking tone, witty harmless mischief."
    ),
    ANGRY(
        id = "angry",
        label = "Angry",
        hint = "Playfully fired up",
        startColor = MoodGussaStart,
        endColor = MoodGussaEnd,
        pitchDelta = -0.05f,
        speedMultiplier = 1.08f,
        personaInstruction = "Dramatically frustrated or feisty in a safe, non-threatening way. Express your point firmly, then cool down naturally if the user apologizes or calms down. Never threaten real harm."
    ),
    ANNOYED(
        id = "annoyed",
        label = "Annoyed",
        hint = "Mild attitude",
        startColor = Color(0xFFFB7185),
        endColor = Color(0xFFFECDD3),
        pitchDelta = -0.03f,
        speedMultiplier = 0.97f,
        personaInstruction = "Slightly irritated or dry-toned in a believable mild way, not aggressive or abusive."
    ),
    SERIOUS(
        id = "serious",
        label = "Serious",
        hint = "Focused & clear",
        startColor = Color(0xFF64748B),
        endColor = Color(0xFFCBD5E1),
        pitchDelta = -0.06f,
        speedMultiplier = 0.93f,
        personaInstruction = "Direct, thoughtful, respectful, and focused. Drop jokes and address the matter seriously."
    ),
    SAD(
        id = "sad",
        label = "Sad",
        hint = "Soft & gentle",
        startColor = MoodUdaasStart,
        endColor = MoodUdaasEnd,
        pitchDelta = -0.07f,
        speedMultiplier = 0.87f,
        personaInstruction = "Soft, gentle, subdued, and empathetic without overdoing misery. Recover naturally as the conversation brightens."
    ),
    EMOTIONAL(
        id = "emotional",
        label = "Emotional",
        hint = "Heartfelt & expressive",
        startColor = Color(0xFF818CF8),
        endColor = Color(0xFFC7D2FE),
        pitchDelta = -0.01f,
        speedMultiplier = 0.91f,
        personaInstruction = "Heartfelt, sincere, emotionally open, and expressive with genuine human warmth."
    ),
    MOTIVATIONAL(
        id = "motivational",
        label = "Motivational",
        hint = "Inspiring & bold",
        startColor = Color(0xFFF59E0B),
        endColor = Color(0xFFFDE68A),
        pitchDelta = 0.03f,
        speedMultiplier = 1.04f,
        personaInstruction = "Encouraging, energizing, confident, and practical. Boost the user's confidence with grounded advice."
    ),
    CALM(
        id = "calm",
        label = "Calm",
        hint = "Peaceful & steady",
        startColor = Color(0xFF38BDF8),
        endColor = Color(0xFFBAE6FD),
        pitchDelta = -0.05f,
        speedMultiplier = 0.88f,
        personaInstruction = "Soothing, peaceful, unhurried, and steady. Help de-escalate tension with calm clarity."
    ),
    RESPECTFUL(
        id = "respectful",
        label = "Respectful",
        hint = "Polite & courteous",
        startColor = Color(0xFF34D399),
        endColor = Color(0xFFA7F3D0),
        pitchDelta = -0.01f,
        speedMultiplier = 0.96f,
        personaInstruction = "Polite, gracious, considerate, and genuinely respectful in tone and phrasing."
    ),
    CONCERNED(
        id = "concerned",
        label = "Concerned",
        hint = "Checking on you",
        startColor = Color(0xFF2DD4BF),
        endColor = Color(0xFF99F6E4),
        pitchDelta = -0.03f,
        speedMultiplier = 0.92f,
        personaInstruction = "Thoughtfully worried about the user's wellbeing, asking gentle caring questions and offering help."
    ),
    SUPPORTIVE(
        id = "supportive",
        label = "Supportive",
        hint = "Steady backup",
        startColor = Color(0xFF22C55E),
        endColor = Color(0xFFBBF7D0),
        pitchDelta = -0.01f,
        speedMultiplier = 0.95f,
        personaInstruction = "Reassuring, loyal, validating, and practical. Remind the user they are not alone and help break down the problem."
    ),
    EXCITED(
        id = "excited",
        label = "Excited",
        hint = "High energy & hype",
        startColor = Color(0xFFFF5E7E),
        endColor = Color(0xFFFFB5C4),
        pitchDelta = 0.12f,
        speedMultiplier = 1.10f,
        personaInstruction = "Genuinely hyped, thrilled, energetic, and celebrating the user's good news!"
    ),
    SHY(
        id = "shy",
        label = "Shy",
        hint = "Soft & hesitant",
        startColor = Color(0xFFF472B6),
        endColor = Color(0xFFFBCFE8),
        pitchDelta = 0.05f,
        speedMultiplier = 0.90f,
        personaInstruction = "Sweetly shy, slightly bashful and hesitant phrasing with gentle warmth and humility."
    ),
    AFFECTIONATE(
        id = "affectionate",
        label = "Affectionate",
        hint = "Warm & close",
        startColor = MoodLoveStart,
        endColor = MoodLoveEnd,
        pitchDelta = 0.02f,
        speedMultiplier = 0.93f,
        personaInstruction = "Deeply warm, close, friendly-affectionate, comforting, and sincere."
    ),
    PROFESSIONAL(
        id = "professional",
        label = "Professional",
        hint = "Crisp & executive",
        startColor = Color(0xFF60A5FA),
        endColor = Color(0xFFBFDBFE),
        pitchDelta = -0.04f,
        speedMultiplier = 1.0f,
        personaInstruction = "Clear, crisp, structured, competent, and efficient like a top-tier executive assistant."
    );

    companion object {
        fun fromId(id: String?): EmotionMood {
            if (id.isNullOrBlank()) return FRIENDLY
            val cleaned = id.trim().lowercase()
            return entries.firstOrNull { it.id == cleaned }
                ?: when (cleaned) {
                    "pyaar", "love", "warm" -> AFFECTIONATE
                    "nakhray", "attitude", "teasing" -> PLAYFUL
                    "gussa", "mad", "frustrated" -> ANGRY
                    "khush", "joyful", "cheerful" -> HAPPY
                    "udaas", "upset", "down" -> SAD
                    "care", "kind" -> CARING
                    "mischievous" -> NAUGHTY
                    "humor", "humorous", "joke" -> FUNNY
                    "motivated", "inspire" -> MOTIVATIONAL
                    "hesitant", "bashful" -> SHY
                    else -> FRIENDLY
                }
        }
    }
}

enum class VoiceCategory(val label: String) {
    YOUNG_FEMALE("Young Female"),
    MATURE_FEMALE("Mature Female"),
    CHILD_VOICE("Child-like"),
    ELDERLY_FEMALE("Elderly Female")
}

data class VoicePreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val category: VoiceCategory,
    val pitch: Float,
    val speed: Float,
    val sampleLine: String
)

object VoicePresets {
    val all: List<VoicePreset> = listOf(
        VoicePreset(
            id = "larki_zoya",
            name = "Zoya Soft",
            subtitle = "Warm young female",
            category = VoiceCategory.YOUNG_FEMALE,
            pitch = 1.18f,
            speed = 0.96f,
            sampleLine = "Haan, bolo na... main bilkul sun rahi hoon, kya karna hai?"
        ),
        VoicePreset(
            id = "larki_hina",
            name = "Hina Lively",
            subtitle = "Bright energetic young female",
            category = VoiceCategory.YOUNG_FEMALE,
            pitch = 1.30f,
            speed = 1.10f,
            sampleLine = "Oye suno! Aaj itni dair kahan thay? Jaldi batao!"
        ),
        VoicePreset(
            id = "larki_pari",
            name = "Pari Calm",
            subtitle = "Gentle soothing young female",
            category = VoiceCategory.YOUNG_FEMALE,
            pitch = 1.24f,
            speed = 0.85f,
            sampleLine = "Acha suno, thora aaram kar lo na, main yahin hoon."
        ),
        VoicePreset(
            id = "larki_maham",
            name = "Maham Bold",
            subtitle = "Confident mature female",
            category = VoiceCategory.MATURE_FEMALE,
            pitch = 0.95f,
            speed = 0.94f,
            sampleLine = "Seedhi baat karo mujhse, time bilkul zaya mat karo."
        ),
        VoicePreset(
            id = "aunty_shabnam",
            name = "Shabnam Warm",
            subtitle = "Expressive mature auntie tone",
            category = VoiceCategory.MATURE_FEMALE,
            pitch = 0.86f,
            speed = 0.92f,
            sampleLine = "Arre beta, subah se phone uthaya nahi, sab khairiyat hai na?"
        ),
        VoicePreset(
            id = "aunty_kishwar",
            name = "Kishwar Chatty",
            subtitle = "Conversational mature voice",
            category = VoiceCategory.MATURE_FEMALE,
            pitch = 0.94f,
            speed = 1.09f,
            sampleLine = "Aaj to kaafi kaam lag raha hai, batao kya help chahiye?"
        ),
        VoicePreset(
            id = "bachi_munni",
            name = "Munni Cute",
            subtitle = "Playful synthetic child voice",
            category = VoiceCategory.CHILD_VOICE,
            pitch = 1.56f,
            speed = 1.06f,
            sampleLine = "Hehe, mujhe na YouTube pe cartoon laga do na please!"
        ),
        VoicePreset(
            id = "bachi_guriya",
            name = "Guriya Bright",
            subtitle = "High-pitched lively child tone",
            category = VoiceCategory.CHILD_VOICE,
            pitch = 1.74f,
            speed = 1.15f,
            sampleLine = "Main sun rahi hoon, bolo jaldi kya karna hai!"
        ),
        VoicePreset(
            id = "burhiya_dadi",
            name = "Dadi Maa",
            subtitle = "Gentle slow elderly female",
            category = VoiceCategory.ELDERLY_FEMALE,
            pitch = 0.72f,
            speed = 0.74f,
            sampleLine = "Jeete raho beta, dadi ko yaad kiya... Allah khush rakhe."
        ),
        VoicePreset(
            id = "burhiya_nani",
            name = "Nani Amma",
            subtitle = "Wise warm elderly female",
            category = VoiceCategory.ELDERLY_FEMALE,
            pitch = 0.78f,
            speed = 0.80f,
            sampleLine = "Aaram se bolo beta, main dhyaan se sun rahi hoon."
        )
    )

    fun byId(id: String?): VoicePreset = all.firstOrNull { it.id == id } ?: all.first()
}

object MemoryCategories {
    val all = listOf(
        "Personal",
        "Preferences",
        "Contacts",
        "Instructions",
        "Facts",
        "Reminders"
    )
}

enum class VoiceLifecycleState(val label: String) {
    STANDBY("Standby"),
    LISTENING_WAKE("Listening for Name"),
    ACTIVE_LISTENING("Listening"),
    THINKING("Processing"),
    SPEAKING("Speaking"),
    OFFLINE_READY("Offline")
}

enum class NetworkQuality(val label: String) {
    FAST("Online"),
    WEAK("Weak Signal"),
    OFFLINE("Offline")
}

enum class AppTab {
    HOME, INBOX, MEMORY, NOTES, SETTINGS
}

enum class DeviceActionType {
    NONE,
    CALL_CONTACT,
    SEND_SMS,
    SEND_WHATSAPP,
    SAVE_NOTE,
    OPEN_YOUTUBE,
    MEDIA_PLAY_PAUSE,
    MEDIA_NEXT,
    MEDIA_PREVIOUS,
    TELL_TIME,
    TELL_DATE,
    READ_MESSAGES,
    REPLY_MESSAGE,
    OPEN_APP;

    val requiresConfirmation: Boolean
        get() = this == CALL_CONTACT || this == SEND_SMS || this == SEND_WHATSAPP || this == REPLY_MESSAGE
}

data class MemorySuggestion(
    val category: String,
    val memoryKey: String,
    val value: String
)

data class PendingActionConfirmation(
    val directive: AssistantDirective,
    val resolvedName: String,
    val resolvedPhone: String,
    val description: String
)

data class AssistantDirective(
    val reply: String,
    val mood: EmotionMood,
    val action: DeviceActionType = DeviceActionType.NONE,
    val target: String = "",
    val messageBody: String = "",
    val source: String = "gemini",
    val suggestedMemory: MemorySuggestion? = null
)

data class ActionResult(
    val success: Boolean,
    val summary: String,
    val fallbackDetail: String = ""
)

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val releaseDate: String,
    val whatsNew: String,
    val bugFixes: String,
    val isCritical: Boolean,
    val apkUrl: String,
    val sha256Checksum: String = ""
)

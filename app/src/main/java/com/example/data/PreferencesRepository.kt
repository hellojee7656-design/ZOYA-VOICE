package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.EmotionMood
import com.example.model.VoicePresets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "zoya_settings")

data class CompanionPreferences(
    val setupCompleted: Boolean = false,
    val userName: String = "",
    val wakeName: String = "Zoya",
    val continuousWakeEnabled: Boolean = false,
    val autoSleepAfterReply: Boolean = true,
    val speakRepliesAloud: Boolean = true,
    val announceIncomingMessages: Boolean = true,
    val voicePresetId: String = VoicePresets.all.first().id,
    val ttsPitch: Float = VoicePresets.all.first().pitch,
    val ttsSpeed: Float = VoicePresets.all.first().speed,
    val preferredTtsVoiceName: String = "",
    val currentMood: EmotionMood = EmotionMood.FRIENDLY,
    val autoMoodEnabled: Boolean = true,
    val affectionLevel: Int = 78,
    val dramaLevel: Int = 65,
    val preferredModel: String = "gemini-3.8-flash",
    val updateServerUrl: String = "",
    val dismissedUpdateVersionCode: Int = 0
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val USER_NAME = stringPreferencesKey("user_name")
        val WAKE_NAME = stringPreferencesKey("wake_name")
        val CONTINUOUS_WAKE = booleanPreferencesKey("continuous_wake")
        val AUTO_SLEEP = booleanPreferencesKey("auto_sleep")
        val SPEAK_REPLIES = booleanPreferencesKey("speak_replies")
        val ANNOUNCE_MESSAGES = booleanPreferencesKey("announce_messages")
        val VOICE_PRESET_ID = stringPreferencesKey("voice_preset_id")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val TTS_SPEED = floatPreferencesKey("tts_speed")
        val PREFERRED_VOICE = stringPreferencesKey("preferred_tts_voice")
        val CURRENT_MOOD = stringPreferencesKey("current_mood")
        val AUTO_MOOD_ENABLED = booleanPreferencesKey("auto_mood_enabled")
        val AFFECTION_LEVEL = intPreferencesKey("affection_level")
        val DRAMA_LEVEL = intPreferencesKey("drama_level")
        val PREFERRED_MODEL = stringPreferencesKey("preferred_model")
        val UPDATE_SERVER_URL = stringPreferencesKey("update_server_url")
        val DISMISSED_UPDATE_CODE = intPreferencesKey("dismissed_update_version_code")
    }

    val preferencesFlow: Flow<CompanionPreferences> = context.settingsDataStore.data.map { prefs ->
        CompanionPreferences(
            setupCompleted = prefs[Keys.SETUP_COMPLETED] ?: false,
            userName = prefs[Keys.USER_NAME].orEmpty(),
            wakeName = prefs[Keys.WAKE_NAME]?.takeIf { it.isNotBlank() } ?: "Zoya",
            continuousWakeEnabled = prefs[Keys.CONTINUOUS_WAKE] ?: false,
            autoSleepAfterReply = prefs[Keys.AUTO_SLEEP] ?: true,
            speakRepliesAloud = prefs[Keys.SPEAK_REPLIES] ?: true,
            announceIncomingMessages = prefs[Keys.ANNOUNCE_MESSAGES] ?: true,
            voicePresetId = prefs[Keys.VOICE_PRESET_ID] ?: VoicePresets.all.first().id,
            ttsPitch = prefs[Keys.TTS_PITCH] ?: VoicePresets.all.first().pitch,
            ttsSpeed = prefs[Keys.TTS_SPEED] ?: VoicePresets.all.first().speed,
            preferredTtsVoiceName = prefs[Keys.PREFERRED_VOICE] ?: "",
            currentMood = EmotionMood.fromId(prefs[Keys.CURRENT_MOOD]),
            autoMoodEnabled = prefs[Keys.AUTO_MOOD_ENABLED] ?: true,
            affectionLevel = prefs[Keys.AFFECTION_LEVEL] ?: 78,
            dramaLevel = prefs[Keys.DRAMA_LEVEL] ?: 65,
            preferredModel = prefs[Keys.PREFERRED_MODEL] ?: "gemini-3.8-flash",
            updateServerUrl = prefs[Keys.UPDATE_SERVER_URL].orEmpty(),
            dismissedUpdateVersionCode = prefs[Keys.DISMISSED_UPDATE_CODE] ?: 0
        )
    }

    suspend fun setSetupCompleted(completed: Boolean) {
        context.settingsDataStore.edit { it[Keys.SETUP_COMPLETED] = completed }
    }

    suspend fun setUserName(name: String) {
        context.settingsDataStore.edit { it[Keys.USER_NAME] = name.trim() }
    }

    suspend fun setWakeName(name: String) {
        val cleaned = name.trim().ifEmpty { "Zoya" }
        context.settingsDataStore.edit { it[Keys.WAKE_NAME] = cleaned }
    }

    suspend fun setContinuousWake(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CONTINUOUS_WAKE] = enabled }
    }

    suspend fun setAutoSleepAfterReply(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_SLEEP] = enabled }
    }

    suspend fun setSpeakRepliesAloud(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SPEAK_REPLIES] = enabled }
    }

    suspend fun setAnnounceIncomingMessages(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ANNOUNCE_MESSAGES] = enabled }
    }

    suspend fun selectVoicePreset(presetId: String) {
        val preset = VoicePresets.byId(presetId)
        context.settingsDataStore.edit {
            it[Keys.VOICE_PRESET_ID] = preset.id
            it[Keys.TTS_PITCH] = preset.pitch
            it[Keys.TTS_SPEED] = preset.speed
        }
    }

    suspend fun setTtsPitch(pitch: Float) {
        context.settingsDataStore.edit { it[Keys.TTS_PITCH] = pitch.coerceIn(0.55f, 2.0f) }
    }

    suspend fun setTtsSpeed(speed: Float) {
        context.settingsDataStore.edit { it[Keys.TTS_SPEED] = speed.coerceIn(0.6f, 1.5f) }
    }

    suspend fun setPreferredTtsVoice(voiceName: String) {
        context.settingsDataStore.edit { it[Keys.PREFERRED_VOICE] = voiceName }
    }

    suspend fun setMoodState(mood: EmotionMood, affection: Int, drama: Int) {
        context.settingsDataStore.edit {
            it[Keys.CURRENT_MOOD] = mood.id
            it[Keys.AFFECTION_LEVEL] = affection.coerceIn(0, 100)
            it[Keys.DRAMA_LEVEL] = drama.coerceIn(0, 100)
        }
    }

    suspend fun setAutoMoodEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_MOOD_ENABLED] = enabled }
    }

    suspend fun setDramaLevel(drama: Int) {
        context.settingsDataStore.edit { it[Keys.DRAMA_LEVEL] = drama.coerceIn(0, 100) }
    }

    suspend fun setAffectionLevel(affection: Int) {
        context.settingsDataStore.edit { it[Keys.AFFECTION_LEVEL] = affection.coerceIn(0, 100) }
    }

    suspend fun setPreferredModel(model: String) {
        context.settingsDataStore.edit { it[Keys.PREFERRED_MODEL] = model }
    }

    suspend fun setUpdateServerUrl(url: String) {
        context.settingsDataStore.edit { it[Keys.UPDATE_SERVER_URL] = url.trim() }
    }

    suspend fun setDismissedUpdateVersionCode(versionCode: Int) {
        context.settingsDataStore.edit { it[Keys.DISMISSED_UPDATE_CODE] = versionCode }
    }
}

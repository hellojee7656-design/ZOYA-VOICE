package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.ContextCompat
import com.example.model.EmotionMood
import com.example.model.VoicePreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class TtsVoiceOption(
    val id: String,
    val label: String,
    val locale: String
)

/**
 * Manages hands-free Wake Name listening, single-utterance command capture with
 * automatic end-of-speech completion, and expressive TextToSpeech voice changer playback.
 */
class VoiceEngine(
    private val context: Context,
    private val onWakeCommandCaptured: (String) -> Unit,
    private val onWakeNameOnlyDetected: () -> Unit,
    private val onSpeechErrorMessage: (String) -> Unit,
    private val onSpeakingFinished: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var wakeName: String = "Zoya"
    private var continuousWakeMode = false
    private var listeningForActiveCommand = false
    private var isSpeakingNow = false
    private var currentPitch = 1.18f
    private var currentSpeed = 0.96f
    private var preferredVoiceName = ""
    private var restartScheduled = false

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isWakeLoopRunning = MutableStateFlow(false)
    val isWakeLoopRunning: StateFlow<Boolean> = _isWakeLoopRunning.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<TtsVoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<TtsVoiceOption>> = _availableVoices.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                // Prefer Indian/Pakistani English or Hindi/Urdu locale if available for natural accent
                val preferredLocales = listOf(
                    Locale.forLanguageTag("ur-PK"),
                    Locale.forLanguageTag("hi-IN"),
                    Locale.forLanguageTag("en-IN"),
                    Locale.US
                )
                for (loc in preferredLocales) {
                    val res = tts?.isLanguageAvailable(loc) ?: TextToSpeech.LANG_NOT_SUPPORTED
                    if (res >= TextToSpeech.LANG_AVAILABLE) {
                        tts?.language = loc
                        break
                    }
                }
                refreshAvailableVoices()
                applyVoiceSettings(currentPitch, currentSpeed, preferredVoiceName)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isSpeakingNow = true
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        isSpeakingNow = false
                        _isSpeaking.value = false
                        mainHandler.post {
                            onSpeakingFinished()
                            if (continuousWakeMode && !listeningForActiveCommand) {
                                scheduleWakeRestart(550L)
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeakingNow = false
                        _isSpeaking.value = false
                        mainHandler.post {
                            onSpeakingFinished()
                            if (continuousWakeMode && !listeningForActiveCommand) {
                                scheduleWakeRestart(700L)
                            }
                        }
                    }
                })
            }
        }
    }

    private fun refreshAvailableVoices() {
        val list = tts?.voices
            ?.filter { v ->
                val lang = v.locale.language.lowercase(Locale.ROOT)
                lang in listOf("ur", "hi", "en") && !v.isNetworkConnectionRequired
            }
            ?.sortedByDescending { it.locale.language == "ur" || it.locale.language == "hi" || it.name.contains("female", true) }
            ?.take(12)
            ?.map { v ->
                val cleanName = v.name
                    .substringAfterLast("-")
                    .replaceFirstChar { it.uppercase() }
                TtsVoiceOption(
                    id = v.name,
                    label = "${v.locale.displayLanguage} · $cleanName",
                    locale = v.locale.toLanguageTag()
                )
            }
            .orEmpty()
        _availableVoices.value = list
    }

    fun updateWakeName(name: String) {
        wakeName = name.trim().ifEmpty { "Zoya" }
    }

    fun applyVoiceSettings(pitch: Float, speed: Float, voiceName: String) {
        currentPitch = pitch.coerceIn(0.55f, 2.0f)
        currentSpeed = speed.coerceIn(0.6f, 1.5f)
        preferredVoiceName = voiceName
        val engine = tts ?: return
        if (!ttsReady) return
        engine.setPitch(currentPitch)
        engine.setSpeechRate(currentSpeed)
        if (voiceName.isNotBlank()) {
            val match: Voice? = engine.voices?.firstOrNull { it.name == voiceName }
            if (match != null) {
                engine.voice = match
            }
        }
    }

    fun previewPreset(preset: VoicePreset, voiceName: String) {
        applyVoiceSettings(preset.pitch, preset.speed, voiceName)
        speak(preset.sampleLine, notifyDone = false)
    }

    fun speakWithMood(text: String, mood: EmotionMood, notifyDone: Boolean = true) {
        val clean = text.replace(Regex("[*_#`]"), "").trim()
        if (clean.isEmpty()) {
            if (notifyDone) onSpeakingFinished()
            return
        }
        if (!ttsReady) {
            if (notifyDone) onSpeakingFinished()
            return
        }
        stopListeningInternal()
        val modulatedPitch = (currentPitch + mood.pitchDelta).coerceIn(0.55f, 2.0f)
        val modulatedSpeed = (currentSpeed * mood.speedMultiplier).coerceIn(0.60f, 1.50f)
        tts?.setPitch(modulatedPitch)
        tts?.setSpeechRate(modulatedSpeed)
        val utteranceId = if (notifyDone) "reply_${UUID.randomUUID()}" else "preview_${UUID.randomUUID()}"
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun speak(text: String, notifyDone: Boolean = true) {
        val clean = text.replace(Regex("[*_#`]"), "").trim()
        if (clean.isEmpty()) {
            if (notifyDone) onSpeakingFinished()
            return
        }
        if (!ttsReady) {
            if (notifyDone) onSpeakingFinished()
            return
        }
        stopListeningInternal()
        tts?.setPitch(currentPitch)
        tts?.setSpeechRate(currentSpeed)
        val utteranceId = if (notifyDone) "reply_${UUID.randomUUID()}" else "preview_${UUID.randomUUID()}"
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stopSpeaking() {
        tts?.stop()
        isSpeakingNow = false
        _isSpeaking.value = false
    }

    fun setContinuousWakeEnabled(enabled: Boolean) {
        continuousWakeMode = enabled
        if (enabled) {
            startWakeListening()
        } else {
            _isWakeLoopRunning.value = false
            if (!listeningForActiveCommand) {
                stopListeningInternal()
            }
        }
    }

    fun startActiveCommandListening() {
        if (!hasAudioPermission()) {
            onSpeechErrorMessage("Microphone permission needed to listen.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onSpeechErrorMessage("Speech recognition is not available on this device.")
            return
        }
        stopSpeaking()
        listeningForActiveCommand = true
        _partialTranscript.value = ""
        startRecognizer(isWakeLoop = false)
    }

    fun startWakeListening() {
        if (!continuousWakeMode || !hasAudioPermission()) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return
        if (isSpeakingNow || listeningForActiveCommand) return
        _isWakeLoopRunning.value = true
        startRecognizer(isWakeLoop = true)
    }

    fun stopAllListening() {
        listeningForActiveCommand = false
        continuousWakeMode = false
        _isWakeLoopRunning.value = false
        stopListeningInternal()
    }

    fun cancelActiveListening() {
        listeningForActiveCommand = false
        _partialTranscript.value = ""
        stopListeningInternal()
        if (continuousWakeMode) scheduleWakeRestart(400L)
    }

    private fun startRecognizer(isWakeLoop: Boolean) {
        mainHandler.post {
            restartScheduled = false
            stopListeningInternal()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = !isWakeLoop
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _audioLevel.value = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _isListening.value = false
                    _audioLevel.value = 0f
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _audioLevel.value = 0f
                    if (isWakeLoop && continuousWakeMode && !isSpeakingNow && !listeningForActiveCommand) {
                        val backoffMs = when (error) {
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1200L
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                _isWakeLoopRunning.value = false
                                return
                            }
                            else -> 650L
                        }
                        scheduleWakeRestart(backoffMs)
                    } else if (!isWakeLoop) {
                        listeningForActiveCommand = false
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> ""
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Weak signal — try typing or tapping again."
                            else -> ""
                        }
                        if (msg.isNotBlank()) onSpeechErrorMessage(msg)
                        if (continuousWakeMode) scheduleWakeRestart(600L)
                    }
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    _audioLevel.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val spoken = matches.firstOrNull()?.trim().orEmpty()

                    if (isWakeLoop) {
                        handleWakePhrase(spoken, matches)
                    } else {
                        listeningForActiveCommand = false
                        _partialTranscript.value = ""
                        if (spoken.isNotBlank()) {
                            onWakeCommandCaptured(spoken)
                        } else if (continuousWakeMode) {
                            scheduleWakeRestart(500L)
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (!isWakeLoop && partial.isNotBlank()) {
                        _partialTranscript.value = partial
                    } else if (isWakeLoop && containsWakeName(partial)) {
                        // Fast wake detection right when user calls the name
                        handleWakePhrase(partial, listOf(partial))
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-PK")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, if (isWakeLoop) 1500L else 2200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, if (isWakeLoop) 1300L else 1800L)
            }
            try {
                recognizer.startListening(intent)
            } catch (_: Exception) {
                if (isWakeLoop && continuousWakeMode) scheduleWakeRestart(1000L)
            }
        }
    }

    private fun handleWakePhrase(bestMatch: String, allMatches: List<String>) {
        val hit = allMatches.firstOrNull { containsWakeName(it) }
        if (hit != null) {
            val remainder = stripWakeName(hit)
            if (remainder.length >= 4) {
                // User said "Zoya call Ali" in one breath!
                stopListeningInternal()
                onWakeCommandCaptured(remainder)
            } else {
                // User just said "Zoya" — wake up and listen for their command!
                onWakeNameOnlyDetected()
                startActiveCommandListening()
            }
        } else if (continuousWakeMode && !isSpeakingNow && !listeningForActiveCommand) {
            scheduleWakeRestart(450L)
        }
    }

    private fun containsWakeName(text: String): Boolean {
        val target = wakeName.lowercase(Locale.ROOT).trim()
        val hay = text.lowercase(Locale.ROOT)
        if (target.isEmpty() || hay.isEmpty()) return false
        if (hay.contains(target)) return true
        // Light fuzzy matching for common speech-to-text variants (e.g., Zoya -> Zoya/Soya/Zoia)
        val normalizedTarget = target.replace("z", "s").replace("y", "i")
        val normalizedHay = hay.replace("z", "s").replace("y", "i")
        return normalizedTarget.length >= 3 && normalizedHay.contains(normalizedTarget)
    }

    private fun stripWakeName(text: String): String {
        val target = Regex("(?i)\\b${Regex.escape(wakeName.trim())}\\b")
        return text.replace(target, "")
            .replace(Regex("(?i)^(hey|hi|hello|oye|sun|suno|yaar|jaan)\\s+"), "")
            .trim()
    }

    private fun scheduleWakeRestart(delayMs: Long) {
        if (restartScheduled || !continuousWakeMode) return
        restartScheduled = true
        mainHandler.postDelayed({
            restartScheduled = false
            if (continuousWakeMode && !isSpeakingNow && !listeningForActiveCommand) {
                startWakeListening()
            }
        }, delayMs)
    }

    private fun stopListeningInternal() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        } finally {
            speechRecognizer = null
            _isListening.value = false
            _audioLevel.value = 0f
        }
    }

    private fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun release() {
        stopAllListening()
        tts?.stop()
        tts?.shutdown()
        tts = null
        mainHandler.removeCallbacksAndMessages(null)
    }
}

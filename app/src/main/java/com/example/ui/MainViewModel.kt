package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ZoyaApplication
import com.example.data.CompanionPreferences
import com.example.data.DecryptedMemory
import com.example.data.db.ChatMessageEntity
import com.example.data.db.IncomingMessageEntity
import com.example.data.db.NoteEntity
import com.example.model.AppTab
import com.example.model.AppUpdateInfo
import com.example.model.DeviceActionType
import com.example.model.EmotionMood
import com.example.model.MemorySuggestion
import com.example.model.NetworkQuality
import com.example.model.PendingActionConfirmation
import com.example.model.VoiceLifecycleState
import com.example.model.VoicePreset
import com.example.model.VoicePresets
import com.example.network.LocalBrainEngine
import com.example.service.MessageNotificationListener
import com.example.service.WakeListeningService
import com.example.update.UpdateCheckResult
import com.example.voice.TtsVoiceOption
import com.example.voice.VoiceEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CompanionUiState(
    val selectedTab: AppTab = AppTab.HOME,
    val lifecycleState: VoiceLifecycleState = VoiceLifecycleState.STANDBY,
    val lastUserPrompt: String = "",
    val lastReply: String = "",
    val lastActionBadge: String = "",
    val statusBanner: String = "",
    val apiKeyMasked: String = "",
    val hasApiKey: Boolean = false,
    val isVerifyingKey: Boolean = false,
    val keyFeedbackMessage: String = "",
    val keyFeedbackSuccess: Boolean? = null,
    val showSetupGate: Boolean = true,
    val permissionRefreshTick: Int = 0,
    val pendingConfirmation: PendingActionConfirmation? = null,
    val pendingMemorySuggestion: MemorySuggestion? = null,
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val updateStatusMessage: String = "",
    val isDownloadingUpdate: Boolean = false,
    val updateDownloadProgress: Float = 0f,
    val updateDownloadStatus: String = ""
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ZoyaApplication
    private val keyStore = app.apiKeyStore
    private val prefsRepo = app.preferences
    private val repository = app.repository
    private val geminiClient = app.geminiClient
    private val actionExecutor = app.actionExecutor
    private val networkMonitor = app.networkMonitor
    private val updateManager = app.updateManager

    private var startupUpdateChecked = false

    private val _uiState = MutableStateFlow(
        CompanionUiState(
            apiKeyMasked = keyStore.getMaskedKey(),
            hasApiKey = keyStore.hasApiKey(),
            showSetupGate = !keyStore.hasApiKey()
        )
    )
    val uiState: StateFlow<CompanionUiState> = _uiState.asStateFlow()

    val preferences: StateFlow<CompanionPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, CompanionPreferences())

    val notes: StateFlow<List<NoteEntity>> = repository.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<DecryptedMemory>> = repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val chatMessages: StateFlow<List<ChatMessageEntity>> = repository.chatMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val incomingMessages: StateFlow<List<IncomingMessageEntity>> = repository.incomingMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val networkQuality: StateFlow<NetworkQuality> = networkMonitor.quality

    private val voiceEngine = VoiceEngine(
        context = application.applicationContext,
        onWakeCommandCaptured = { spoken -> processUserMessage(spoken) },
        onWakeNameOnlyDetected = {
            _uiState.value = _uiState.value.copy(
                lifecycleState = VoiceLifecycleState.ACTIVE_LISTENING,
                statusBanner = "Haan, sun rahi hoon..."
            )
            val userName = preferences.value.userName
            val ack = if (userName.isNotBlank()) "Haan $userName?" else "Haan, bolo?"
            voiceEngineSpeakShort(ack)
        },
        onSpeechErrorMessage = { msg ->
            _uiState.value = _uiState.value.copy(
                statusBanner = msg,
                lifecycleState = resolveIdleState()
            )
        },
        onSpeakingFinished = {
            val prefs = preferences.value
            val idle = if (prefs.continuousWakeEnabled) {
                VoiceLifecycleState.LISTENING_WAKE
            } else {
                resolveIdleState()
            }
            _uiState.value = _uiState.value.copy(lifecycleState = idle)
        }
    )

    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val audioLevel: StateFlow<Float> = voiceEngine.audioLevel
    val isListening: StateFlow<Boolean> = voiceEngine.isListening
    val isSpeaking: StateFlow<Boolean> = voiceEngine.isSpeaking
    val availableTtsVoices: StateFlow<List<TtsVoiceOption>> = voiceEngine.availableVoices

    init {
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                voiceEngine.updateWakeName(prefs.wakeName)
                voiceEngine.applyVoiceSettings(prefs.ttsPitch, prefs.ttsSpeed, prefs.preferredTtsVoiceName)
                WakeListeningService.updateWakeName(app.applicationContext, prefs.wakeName)
                // Strictly block entering main app until a valid API key is stored
                val hasKey = keyStore.hasApiKey()
                _uiState.value = _uiState.value.copy(
                    showSetupGate = !hasKey,
                    hasApiKey = hasKey,
                    apiKeyMasked = keyStore.getMaskedKey()
                )
                if (!startupUpdateChecked && hasKey && prefs.updateServerUrl.isNotBlank() &&
                    networkMonitor.currentQuality() != NetworkQuality.OFFLINE
                ) {
                    startupUpdateChecked = true
                    checkForUpdates(autoLaunchDialog = true)
                }
            }
        }
        viewModelScope.launch {
            MessageNotificationListener.incomingEvents.collect { event ->
                val prefs = preferences.value
                val banner = "${event.appLabel}: ${event.sender} — ${event.text}"
                _uiState.value = _uiState.value.copy(statusBanner = banner)
                if (prefs.announceIncomingMessages && prefs.speakRepliesAloud && !voiceEngine.isListening.value) {
                    val userRef = if (prefs.userName.isNotBlank()) "${prefs.userName}, " else ""
                    val spokenAlert = "$userRef${event.sender} ka ${event.appLabel} message aaya hai: ${event.text}"
                    _uiState.value = _uiState.value.copy(
                        lastReply = spokenAlert,
                        lastActionBadge = "Incoming ${event.appLabel}"
                    )
                    voiceEngine.speak(spokenAlert, notifyDone = true)
                }
            }
        }
        viewModelScope.launch {
            networkQuality.collect { quality ->
                if (quality == NetworkQuality.OFFLINE && _uiState.value.lifecycleState == VoiceLifecycleState.STANDBY) {
                    _uiState.value = _uiState.value.copy(lifecycleState = VoiceLifecycleState.OFFLINE_READY)
                } else if (quality != NetworkQuality.OFFLINE && _uiState.value.lifecycleState == VoiceLifecycleState.OFFLINE_READY) {
                    _uiState.value = _uiState.value.copy(lifecycleState = resolveIdleState())
                }
            }
        }
    }

    private fun resolveIdleState(): VoiceLifecycleState {
        return when {
            preferences.value.continuousWakeEnabled -> VoiceLifecycleState.LISTENING_WAKE
            networkQuality.value == NetworkQuality.OFFLINE -> VoiceLifecycleState.OFFLINE_READY
            else -> VoiceLifecycleState.STANDBY
        }
    }

    private fun voiceEngineSpeakShort(line: String) {
        if (preferences.value.speakRepliesAloud) {
            voiceEngine.speak(line, notifyDone = false)
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.value = _uiState.value.copy(selectedTab = tab)
    }

    fun clearBanner() {
        _uiState.value = _uiState.value.copy(statusBanner = "")
    }

    fun refreshPermissions() {
        _uiState.value = _uiState.value.copy(
            permissionRefreshTick = _uiState.value.permissionRefreshTick + 1
        )
    }

    // ---- Mandatory Validated API Key Setup & Personalization ----

    fun completeSetupWithKey(rawKey: String, userName: String, wakeName: String) {
        val cleanedKey = rawKey.trim()
        val cleanedUser = userName.trim()
        val cleanedAgent = wakeName.trim().ifEmpty { "Zoya" }
        if (cleanedKey.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                keyFeedbackMessage = "Please enter a valid Gemini API key to activate the app.",
                keyFeedbackSuccess = false
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isVerifyingKey = true,
                keyFeedbackMessage = "Validating API key...",
                keyFeedbackSuccess = null
            )
            val result = geminiClient.verifyApiKey(cleanedKey)
            if (!result.isValid) {
                // Do NOT enter the main app when key is invalid!
                _uiState.value = _uiState.value.copy(
                    isVerifyingKey = false,
                    keyFeedbackMessage = result.message,
                    keyFeedbackSuccess = false,
                    showSetupGate = true
                )
                return@launch
            }

            keyStore.saveApiKey(cleanedKey)
            prefsRepo.setUserName(cleanedUser)
            prefsRepo.setWakeName(cleanedAgent)
            prefsRepo.setPreferredModel(result.workingModel)
            prefsRepo.setSetupCompleted(true)
            if (cleanedUser.isNotBlank()) {
                repository.upsertMemory("Personal", "user_name", cleanedUser, importance = 5, source = "setup")
            }

            _uiState.value = _uiState.value.copy(
                isVerifyingKey = false,
                hasApiKey = true,
                apiKeyMasked = keyStore.getMaskedKey(),
                showSetupGate = false,
                keyFeedbackMessage = result.message,
                keyFeedbackSuccess = true,
                statusBanner = "$cleanedAgent activated!"
            )

            val greetingName = if (cleanedUser.isNotBlank()) " $cleanedUser" else ""
            val greet = "Salam$greetingName! Main $cleanedAgent hoon. Jab bhi mera naam loge main foran aa jaungi."
            repository.addChatMessage(isUser = false, text = greet, moodId = preferences.value.currentMood.id)
            _uiState.value = _uiState.value.copy(lastReply = greet)
            if (preferences.value.speakRepliesAloud) {
                voiceEngine.speak(greet, notifyDone = true)
            }
        }
    }

    /**
     * Validates the new API key BEFORE replacing the saved key so an invalid typo
     * never breaks the user's working assistant.
     */
    fun saveAndVerifyApiKeyInSettings(rawKey: String) {
        val cleaned = rawKey.trim()
        if (cleaned.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                keyFeedbackMessage = "Please enter an API key first.",
                keyFeedbackSuccess = false
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isVerifyingKey = true,
                keyFeedbackMessage = "Validating new API key...",
                keyFeedbackSuccess = null
            )
            val result = geminiClient.verifyApiKey(cleaned)
            if (!result.isValid) {
                _uiState.value = _uiState.value.copy(
                    isVerifyingKey = false,
                    keyFeedbackMessage = "${result.message} (Previous key kept safe.)",
                    keyFeedbackSuccess = false
                )
                return@launch
            }
            keyStore.saveApiKey(cleaned)
            prefsRepo.setPreferredModel(result.workingModel)
            _uiState.value = _uiState.value.copy(
                isVerifyingKey = false,
                hasApiKey = true,
                apiKeyMasked = keyStore.getMaskedKey(),
                keyFeedbackMessage = "Updated & verified (${result.workingModel})",
                keyFeedbackSuccess = true
            )
        }
    }

    fun setUserName(name: String) {
        viewModelScope.launch {
            val cleaned = name.trim()
            prefsRepo.setUserName(cleaned)
            if (cleaned.isNotBlank()) {
                repository.upsertMemory("Personal", "user_name", cleaned, importance = 5, source = "settings")
            }
            _uiState.value = _uiState.value.copy(
                statusBanner = if (cleaned.isNotBlank()) "Updated your name to $cleaned" else "Your name cleared"
            )
        }
    }

    fun setWakeName(name: String) {
        viewModelScope.launch {
            val cleaned = name.trim().ifEmpty { "Zoya" }
            prefsRepo.setWakeName(cleaned)
            voiceEngine.updateWakeName(cleaned)
            WakeListeningService.updateWakeName(app.applicationContext, cleaned)
            _uiState.value = _uiState.value.copy(
                statusBanner = "Agent wake name updated to \"$cleaned\". Previous name stopped."
            )
        }
    }

    // ---- Voice Control & Background Wake Service ----

    fun onOrbTapped() {
        if (voiceEngine.isSpeaking.value) {
            voiceEngine.stopSpeaking()
            _uiState.value = _uiState.value.copy(lifecycleState = resolveIdleState())
            return
        }
        if (voiceEngine.isListening.value) {
            voiceEngine.cancelActiveListening()
            _uiState.value = _uiState.value.copy(lifecycleState = resolveIdleState())
        } else {
            _uiState.value = _uiState.value.copy(
                lifecycleState = VoiceLifecycleState.ACTIVE_LISTENING,
                statusBanner = ""
            )
            voiceEngine.startActiveCommandListening()
        }
    }

    fun setContinuousWakeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setContinuousWake(enabled)
            voiceEngine.setContinuousWakeEnabled(enabled)
            if (enabled) {
                WakeListeningService.start(app.applicationContext, preferences.value.wakeName)
            } else {
                WakeListeningService.stop(app.applicationContext)
            }
            _uiState.value = _uiState.value.copy(
                lifecycleState = if (enabled) VoiceLifecycleState.LISTENING_WAKE else resolveIdleState(),
                statusBanner = if (enabled) "Say \"${preferences.value.wakeName}\" anytime to wake her" else "Wake listening stopped"
            )
        }
    }

    fun setAutoSleepAfterReply(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setAutoSleepAfterReply(enabled)
    }

    fun setSpeakRepliesAloud(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setSpeakRepliesAloud(enabled)
    }

    fun setAnnounceIncomingMessages(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setAnnounceIncomingMessages(enabled)
    }

    // ---- Voice Changer ----

    fun selectVoicePreset(preset: VoicePreset) {
        viewModelScope.launch {
            prefsRepo.selectVoicePreset(preset.id)
            voiceEngine.previewPreset(preset, preferences.value.preferredTtsVoiceName)
        }
    }

    fun setPitch(pitch: Float) {
        viewModelScope.launch {
            prefsRepo.setTtsPitch(pitch)
            voiceEngine.applyVoiceSettings(pitch, preferences.value.ttsSpeed, preferences.value.preferredTtsVoiceName)
        }
    }

    fun setSpeed(speed: Float) {
        viewModelScope.launch {
            prefsRepo.setTtsSpeed(speed)
            voiceEngine.applyVoiceSettings(preferences.value.ttsPitch, speed, preferences.value.preferredTtsVoiceName)
        }
    }

    fun setPreferredTtsVoice(voiceName: String) {
        viewModelScope.launch {
            prefsRepo.setPreferredTtsVoice(voiceName)
            voiceEngine.applyVoiceSettings(preferences.value.ttsPitch, preferences.value.ttsSpeed, voiceName)
        }
    }

    fun testCurrentVoice() {
        val preset = VoicePresets.byId(preferences.value.voicePresetId)
        voiceEngine.applyVoiceSettings(
            preferences.value.ttsPitch,
            preferences.value.ttsSpeed,
            preferences.value.preferredTtsVoiceName
        )
        voiceEngine.speak(preset.sampleLine, notifyDone = false)
    }

    // ---- Personality & Feelings (Automatic Mood System) ----

    fun setAutoMoodEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAutoMoodEnabled(enabled)
            _uiState.value = _uiState.value.copy(
                statusBanner = if (enabled) "Automatic Mood Mode enabled" else "Manual Mood Mode enabled"
            )
        }
    }

    fun setMood(mood: EmotionMood) {
        viewModelScope.launch {
            val current = preferences.value
            val nextAffection = when (mood) {
                EmotionMood.AFFECTIONATE -> maxOf(current.affectionLevel, 88)
                EmotionMood.ANGRY -> (current.affectionLevel - 10).coerceAtLeast(35)
                EmotionMood.CARING, EmotionMood.SUPPORTIVE -> maxOf(current.affectionLevel, 82)
                else -> current.affectionLevel
            }
            prefsRepo.setMoodState(mood, nextAffection, current.dramaLevel)
        }
    }

    fun setAffectionLevel(level: Int) = viewModelScope.launch {
        prefsRepo.setAffectionLevel(level)
    }

    fun setDramaLevel(level: Int) = viewModelScope.launch {
        prefsRepo.setDramaLevel(level)
    }

    // ---- Main Conversation, Memory Retrieval & Sensitive Action Confirmation ----

    fun processUserMessage(rawInput: String) {
        val userText = rawInput.trim()
        if (userText.isEmpty()) return

        viewModelScope.launch {
            val prefs = preferences.value
            val currentMood = prefs.currentMood
            val quality = networkMonitor.currentQuality()

            _uiState.value = _uiState.value.copy(
                lastUserPrompt = userText,
                lifecycleState = VoiceLifecycleState.THINKING,
                statusBanner = ""
            )

            // Snapshot recent history BEFORE inserting current prompt to avoid duplicate user turns
            val historyBeforeCurrent = repository.getRecentChatHistory(limit = 8)
            repository.addChatMessage(isUser = true, text = userText, moodId = currentMood.id)

            val latestIncoming = repository.getLatestIncomingMessage()
            val relevantMemories = repository.retrieveRelevantMemories(userText, limit = 8)

            var networkErr = ""
            val geminiDirective = if (keyStore.hasApiKey() && quality != NetworkQuality.OFFLINE) {
                val result = geminiClient.chatWithCompanion(
                    apiKey = keyStore.getApiKey(),
                    userName = prefs.userName,
                    wakeName = prefs.wakeName,
                    userText = userText,
                    autoMoodEnabled = prefs.autoMoodEnabled,
                    currentMood = currentMood,
                    affectionLevel = prefs.affectionLevel,
                    dramaLevel = prefs.dramaLevel,
                    recentHistory = historyBeforeCurrent,
                    relevantMemories = relevantMemories,
                    latestSender = latestIncoming?.sender,
                    latestIncomingText = latestIncoming?.text,
                    networkQuality = quality,
                    preferredModel = prefs.preferredModel
                )
                networkErr = result.errorMessage
                result.directive
            } else {
                if (quality == NetworkQuality.OFFLINE) networkErr = "No internet connection"
                null
            }

            val directive = geminiDirective
                ?: LocalBrainEngine.tryParseQuickAction(
                    userText = userText,
                    currentMood = currentMood,
                    userName = prefs.userName,
                    wakeName = prefs.wakeName,
                    latestSender = latestIncoming?.sender,
                    latestMessage = latestIncoming?.text
                )
                ?: LocalBrainEngine.generateEmotionalFallback(
                    userText = userText,
                    currentMood = currentMood,
                    userName = prefs.userName,
                    wakeName = prefs.wakeName,
                    networkErrorReason = networkErr
                )

            val shiftedMood = when {
                !prefs.autoMoodEnabled -> currentMood
                geminiDirective != null -> directive.mood
                else -> LocalBrainEngine.detectMoodShift(userText, currentMood)
            }
            if (shiftedMood != currentMood) {
                prefsRepo.setMoodState(shiftedMood, prefs.affectionLevel, prefs.dramaLevel)
            }

            // Hold sensitive actions (Call, SMS, WhatsApp, Reply) for explicit user confirmation!
            var pendingConfirm: PendingActionConfirmation? = null
            var badgeText = ""
            var finalReply = directive.reply

            if (directive.action.requiresConfirmation) {
                pendingConfirm = actionExecutor.buildConfirmation(directive)
                badgeText = "Waiting for confirmation"
            } else if (directive.action != DeviceActionType.NONE) {
                val actionResult = actionExecutor.execute(directive)
                badgeText = actionResult.summary
                if (!actionResult.success && actionResult.fallbackDetail.isNotBlank()) {
                    finalReply = "${directive.reply} ${actionResult.fallbackDetail}"
                }
            }

            repository.addChatMessage(
                isUser = false,
                text = finalReply,
                moodId = shiftedMood.id,
                actionBadge = badgeText,
                source = directive.source
            )

            _uiState.value = _uiState.value.copy(
                lastReply = finalReply,
                lastActionBadge = badgeText,
                pendingConfirmation = pendingConfirm,
                pendingMemorySuggestion = directive.suggestedMemory ?: _uiState.value.pendingMemorySuggestion,
                lifecycleState = if (prefs.speakRepliesAloud) VoiceLifecycleState.SPEAKING else resolveIdleState(),
                statusBanner = if (geminiDirective == null && networkErr.isNotBlank()) networkErr else ""
            )

            if (prefs.speakRepliesAloud) {
                voiceEngine.speakWithMood(finalReply, shiftedMood, notifyDone = true)
            } else if (!prefs.autoSleepAfterReply && prefs.continuousWakeEnabled) {
                voiceEngine.startWakeListening()
            }
        }
    }

    fun confirmPendingAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.value = _uiState.value.copy(pendingConfirmation = null)
        viewModelScope.launch {
            val result = actionExecutor.execute(pending.directive)
            _uiState.value = _uiState.value.copy(
                lastActionBadge = result.summary,
                statusBanner = if (result.success) result.summary else "${result.summary} ${result.fallbackDetail}".trim()
            )
            if (preferences.value.speakRepliesAloud) {
                val line = if (result.success) "Ho gaya! ${result.summary}" else "Oops, ${result.summary}"
                voiceEngine.speak(line, notifyDone = false)
            }
        }
    }

    fun cancelPendingAction() {
        _uiState.value = _uiState.value.copy(
            pendingConfirmation = null,
            lastActionBadge = "Action cancelled",
            statusBanner = "Cancelled — nothing was sent or dialed."
        )
    }

    // ---- Long-Term Memory CRUD & Backup ----

    fun approveSuggestedMemory() {
        val suggestion = _uiState.value.pendingMemorySuggestion ?: return
        _uiState.value = _uiState.value.copy(pendingMemorySuggestion = null)
        viewModelScope.launch {
            repository.upsertMemory(
                category = suggestion.category,
                key = suggestion.memoryKey,
                value = suggestion.value,
                importance = 4,
                source = "conversation"
            )
            _uiState.value = _uiState.value.copy(statusBanner = "Saved to encrypted long-term memory")
        }
    }

    fun dismissSuggestedMemory() {
        _uiState.value = _uiState.value.copy(pendingMemorySuggestion = null)
    }

    fun saveMemory(id: Long?, category: String, key: String, value: String, importance: Int) {
        if (value.isBlank()) return
        viewModelScope.launch {
            if (id == null || id == 0L) {
                repository.upsertMemory(category, key.ifBlank { value.take(20) }, value, importance, source = "manual")
            } else {
                repository.updateMemoryById(id, category, key, value, importance)
            }
            _uiState.value = _uiState.value.copy(statusBanner = "Memory saved securely")
        }
    }

    fun deleteMemory(id: Long) = viewModelScope.launch {
        repository.deleteMemory(id)
    }

    fun clearAllMemories() = viewModelScope.launch {
        repository.clearAllMemories()
        _uiState.value = _uiState.value.copy(statusBanner = "All memories cleared")
    }

    suspend fun exportMemoriesJson(): String = repository.exportMemoriesJson()

    fun importMemoriesJson(rawJson: String) {
        viewModelScope.launch {
            val count = repository.importMemoriesJson(rawJson)
            _uiState.value = _uiState.value.copy(
                statusBanner = if (count > 0) "Imported $count memories safely" else "No valid memories found in file"
            )
        }
    }

    // ---- Centralized App Update System ----

    fun saveUpdateServerUrl(url: String) {
        viewModelScope.launch {
            prefsRepo.setUpdateServerUrl(url)
            _uiState.value = _uiState.value.copy(
                updateStatusMessage = if (url.isNotBlank()) "Update server saved." else "Update server cleared."
            )
        }
    }

    fun checkForUpdates(autoLaunchDialog: Boolean = false) {
        viewModelScope.launch {
            val url = preferences.value.updateServerUrl
            _uiState.value = _uiState.value.copy(isCheckingUpdate = true, updateStatusMessage = "Checking for updates...")
            when (val res = updateManager.checkForUpdates(url)) {
                is UpdateCheckResult.Available -> {
                    val dismissed = preferences.value.dismissedUpdateVersionCode
                    val showModal = !autoLaunchDialog || res.info.isCritical || res.info.versionCode > dismissed
                    _uiState.value = _uiState.value.copy(
                        isCheckingUpdate = false,
                        availableUpdate = res.info,
                        showUpdateDialog = showModal,
                        updateStatusMessage = "Update available: v${res.info.versionName}"
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.value = _uiState.value.copy(
                        isCheckingUpdate = false,
                        availableUpdate = null,
                        updateStatusMessage = "Up to date (v${res.currentVersion})"
                    )
                }
                is UpdateCheckResult.NotConfigured -> {
                    _uiState.value = _uiState.value.copy(
                        isCheckingUpdate = false,
                        updateStatusMessage = res.message
                    )
                }
                is UpdateCheckResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isCheckingUpdate = false,
                        updateStatusMessage = res.message
                    )
                }
            }
        }
    }

    fun openUpdateDialog() {
        if (_uiState.value.availableUpdate != null) {
            _uiState.value = _uiState.value.copy(showUpdateDialog = true)
        }
    }

    fun remindMeLaterUpdate() {
        val info = _uiState.value.availableUpdate ?: return
        viewModelScope.launch {
            if (!info.isCritical) {
                prefsRepo.setDismissedUpdateVersionCode(info.versionCode)
                _uiState.value = _uiState.value.copy(showUpdateDialog = false)
            }
        }
    }

    fun startUpdateDownload() {
        val info = _uiState.value.availableUpdate ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isDownloadingUpdate = true,
                updateDownloadProgress = 0.02f,
                updateDownloadStatus = "Preparing update..."
            )
            val result = updateManager.downloadVerifyAndPromptInstall(info) { progress, msg ->
                _uiState.value = _uiState.value.copy(
                    updateDownloadProgress = progress,
                    updateDownloadStatus = msg
                )
            }
            _uiState.value = _uiState.value.copy(
                isDownloadingUpdate = false,
                showUpdateDialog = false,
                updateDownloadStatus = "",
                statusBanner = result.getOrElse { "Update blocked: ${it.localizedMessage}" }
            )
        }
    }

    // ---- Notes CRUD ----

    fun saveManualNote(id: Long?, title: String, content: String) {
        if (content.isBlank() && title.isBlank()) return
        viewModelScope.launch {
            if (id == null || id == 0L) {
                repository.saveNote(title, content, fromVoice = false)
            } else {
                repository.updateNote(NoteEntity(id = id, title = title.ifBlank { content.take(30) }, content = content))
            }
        }
    }

    fun togglePinNote(note: NoteEntity) = viewModelScope.launch {
        repository.togglePinNote(note)
    }

    fun deleteNote(id: Long) = viewModelScope.launch {
        repository.deleteNote(id)
    }

    fun shareNote(context: Context, note: NoteEntity) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, note.title)
            putExtra(Intent.EXTRA_TEXT, "${note.title}\n\n${note.content}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share note").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---- Incoming Messages & Chat History ----

    fun replyToNotification(message: IncomingMessageEntity, replyText: String) {
        if (replyText.isBlank()) return
        viewModelScope.launch {
            val sent = MessageNotificationListener.sendReply(
                context = app.applicationContext,
                notificationKey = message.notificationKey,
                senderName = message.sender,
                replyText = replyText.trim()
            )
            if (sent) {
                repository.markIncomingReplied(message.id)
                _uiState.value = _uiState.value.copy(statusBanner = "Reply sent to ${message.sender}")
            } else {
                MessageNotificationListener.openSenderChat(message.sender)
                _uiState.value = _uiState.value.copy(statusBanner = "Opened ${message.sender}'s chat to reply")
            }
        }
    }

    fun speakIncomingMessage(message: IncomingMessageEntity) {
        val text = "${message.sender} ne ${message.appLabel} par bheja hai: ${message.text}"
        voiceEngine.speak(text, notifyDone = false)
    }

    fun clearIncomingMessages() = viewModelScope.launch {
        repository.clearIncomingMessages()
    }

    fun clearChatHistory() = viewModelScope.launch {
        repository.clearChatHistory()
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
    }
}

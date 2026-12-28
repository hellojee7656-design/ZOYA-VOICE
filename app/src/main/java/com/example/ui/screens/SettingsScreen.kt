package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.CompanionPreferences
import com.example.model.EmotionMood
import com.example.model.NetworkQuality
import com.example.model.VoiceCategory
import com.example.model.VoicePreset
import com.example.model.VoicePresets
import com.example.service.MessageNotificationListener
import com.example.ui.CompanionUiState
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.OrchidSecondary
import com.example.ui.theme.RoseGoldPrimary
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.voice.TtsVoiceOption
import java.util.Locale

@Composable
fun SettingsScreen(
    uiState: CompanionUiState,
    preferences: CompanionPreferences,
    networkQuality: NetworkQuality,
    availableVoices: List<TtsVoiceOption>,
    onSaveUserName: (String) -> Unit,
    onSaveWakeName: (String) -> Unit,
    onToggleContinuousWake: (Boolean) -> Unit,
    onToggleAutoSleep: (Boolean) -> Unit,
    onToggleSpeakReplies: (Boolean) -> Unit,
    onToggleAnnounceMessages: (Boolean) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onSelectVoicePreset: (VoicePreset) -> Unit,
    onPitchChange: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onSelectSystemVoice: (String) -> Unit,
    onTestVoice: () -> Unit,
    onToggleAutoMood: (Boolean) -> Unit,
    onSelectMood: (EmotionMood) -> Unit,
    onAffectionChange: (Int) -> Unit,
    onDramaChange: (Int) -> Unit,
    onSaveUpdateUrl: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onRequestPermissions: (Array<String>) -> Unit
) {
    val context = LocalContext.current
    var userNameDraft by remember(preferences.userName) { mutableStateOf(preferences.userName) }
    var wakeNameDraft by remember(preferences.wakeName) { mutableStateOf(preferences.wakeName) }
    var newApiKeyDraft by remember { mutableStateOf("") }
    var updateUrlDraft by remember(preferences.updateServerUrl) { mutableStateOf(preferences.updateServerUrl) }
    var showKey by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf(VoicePresets.byId(preferences.voicePresetId).category) }
    var voiceDropdownOpen by remember { mutableStateOf(false) }

    val micGranted = remember(uiState.permissionRefreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val contactsGranted = remember(uiState.permissionRefreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    }
    val callGranted = remember(uiState.permissionRefreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
    }
    val smsGranted = remember(uiState.permissionRefreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
    }
    val notifGranted = remember(uiState.permissionRefreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }
    val listenerGranted = remember(uiState.permissionRefreshTick) {
        MessageNotificationListener.isPermissionGranted(context)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text(
                    text = "Personalization, API key, voice changer, updates & access",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            // 1. User Name & Agent Name Personalization
            SettingsSectionCard(title = "Personalization & Wake Name", icon = Icons.Rounded.Person) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = userNameDraft,
                        onValueChange = { userNameDraft = it },
                        label = { Text("Your Name") },
                        placeholder = { Text("How should she call you?") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = textFieldColors(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_user_name_input")
                    )
                    Button(
                        onClick = { onSaveUserName(userNameDraft) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OrchidSecondary, contentColor = ObsidianBg),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("settings_save_user_name_button")
                    ) {
                        Text("Save")
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = wakeNameDraft,
                        onValueChange = { wakeNameDraft = it },
                        label = { Text("AI Agent Wake Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = textFieldColors(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_wake_name_input")
                    )
                    Button(
                        onClick = { onSaveWakeName(wakeNameDraft) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RoseGoldPrimary, contentColor = ObsidianBg),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("settings_save_wake_name_button")
                    ) {
                        Text("Save")
                    }
                }
                Text(
                    text = "Changing the agent name immediately replaces the old wake word across the entire app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary
                )

                ToggleRow(
                    title = "Background Wake Listening",
                    subtitle = "Runs a visible Android notification while listening for \"${preferences.wakeName}\"",
                    checked = preferences.continuousWakeEnabled,
                    onCheckedChange = onToggleContinuousWake
                )
                ToggleRow(
                    title = "Auto-Sleep After Reply",
                    subtitle = "Returns to standby automatically after speaking",
                    checked = preferences.autoSleepAfterReply,
                    onCheckedChange = onToggleAutoSleep
                )
                ToggleRow(
                    title = "Speak Replies Aloud",
                    subtitle = "Use selected TTS voice for all replies",
                    checked = preferences.speakRepliesAloud,
                    onCheckedChange = onToggleSpeakReplies
                )
                ToggleRow(
                    title = "Announce Incoming Messages",
                    subtitle = "Speaks who messaged you & awaits your reply confirmation",
                    checked = preferences.announceIncomingMessages,
                    onCheckedChange = onToggleAnnounceMessages
                )
            }

            // 2. Gemini API Key Manager (validates before overwriting!)
            SettingsSectionCard(title = "Gemini API Key", icon = Icons.Rounded.Key) {
                Surface(
                    color = ObsidianSurfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (uiState.hasApiKey) "Active Encrypted Key" else "Key Required",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.hasApiKey) StatusSuccess else StatusError
                        )
                        Text(
                            text = if (uiState.hasApiKey) uiState.apiKeyMasked else "Not configured",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedTextField(
                    value = newApiKeyDraft,
                    onValueChange = { newApiKeyDraft = it },
                    label = { Text("New Gemini API Key") },
                    placeholder = { Text("AIzaSy...") },
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle key visibility",
                                tint = TextSecondary
                            )
                        }
                    },
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = textFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_api_key_input")
                )

                if (uiState.keyFeedbackMessage.isNotBlank()) {
                    Text(
                        text = uiState.keyFeedbackMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (uiState.keyFeedbackSuccess) {
                            true -> StatusSuccess
                            false -> StatusError
                            null -> TextSecondary
                        }
                    )
                }

                Button(
                    onClick = {
                        onSaveApiKey(newApiKeyDraft)
                        newApiKeyDraft = ""
                    },
                    enabled = !uiState.isVerifyingKey && newApiKeyDraft.trim().isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoseGoldPrimary, contentColor = ObsidianBg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_save_api_key_button")
                ) {
                    if (uiState.isVerifyingKey) {
                        CircularProgressIndicator(color = ObsidianBg, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Validate & Update Key")
                }
            }

            // 3. Voice Changer
            SettingsSectionCard(title = "Voice Changer", icon = Icons.Rounded.RecordVoiceOver) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VoiceCategory.entries.forEach { category ->
                        val active = selectedCategory == category
                        Surface(
                            color = if (active) OrchidSecondary.copy(alpha = 0.22f) else ObsidianSurfaceVariant,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, if (active) OrchidSecondary else ObsidianHairline),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { selectedCategory = category }
                                .testTag("voice_category_${category.name.lowercase()}")
                        ) {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) TextPrimary else TextSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoicePresets.all.filter { it.category == selectedCategory }.forEach { preset ->
                        val isSelected = preferences.voicePresetId == preset.id
                        Surface(
                            color = if (isSelected) RoseGoldPrimary.copy(alpha = 0.16f) else ObsidianSurfaceVariant,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, if (isSelected) RoseGoldPrimary else ObsidianHairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectVoicePreset(preset) }
                                .testTag("voice_preset_${preset.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${preset.subtitle} · Pitch ${String.format(Locale.US, "%.2f", preset.pitch)}x",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                Icon(
                                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                                    contentDescription = "Preview ${preset.name}",
                                    tint = if (isSelected) RoseGoldPrimary else TextSecondary
                                )
                            }
                        }
                    }
                }

                SliderSettingRow(
                    label = "Voice Pitch",
                    valueLabel = String.format(Locale.US, "%.2fx", preferences.ttsPitch),
                    value = preferences.ttsPitch,
                    range = 0.6f..1.9f,
                    onValueChange = onPitchChange
                )
                SliderSettingRow(
                    label = "Speaking Speed",
                    valueLabel = String.format(Locale.US, "%.2fx", preferences.ttsSpeed),
                    value = preferences.ttsSpeed,
                    range = 0.65f..1.4f,
                    onValueChange = onSpeedChange
                )

                if (availableVoices.isNotEmpty()) {
                    Box {
                        OutlinedButton(
                            onClick = { voiceDropdownOpen = true },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ObsidianHairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            val label = availableVoices.firstOrNull { it.id == preferences.preferredTtsVoiceName }?.label
                                ?: "System Voice (Auto)"
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(
                            expanded = voiceDropdownOpen,
                            onDismissRequest = { voiceDropdownOpen = false }
                        ) {
                            availableVoices.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        onSelectSystemVoice(option.id)
                                        voiceDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onTestVoice,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrchidSecondary, contentColor = ObsidianBg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("test_voice_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Preview Selected Voice")
                }
            }

            // 4. Automatic Mood & Personality System (20 Moods)
            SettingsSectionCard(title = "Personality & Automatic Moods", icon = Icons.Rounded.Favorite) {
                ToggleRow(
                    title = "Automatic Mood Mode",
                    subtitle = "Automatically detects tone & switches between 20 moods",
                    checked = preferences.autoMoodEnabled,
                    onCheckedChange = onToggleAutoMood
                )
                Text(
                    text = if (preferences.autoMoodEnabled) {
                        "Current detected mood: ${preferences.currentMood.label} (${preferences.currentMood.hint}). Tap any mood below to override."
                    } else {
                        "Manual mood locked: ${preferences.currentMood.label} (${preferences.currentMood.hint})"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EmotionMood.entries.forEach { mood ->
                        val active = preferences.currentMood == mood
                        Surface(
                            color = if (active) mood.startColor.copy(alpha = 0.24f) else ObsidianSurfaceVariant,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, if (active) mood.startColor else ObsidianHairline),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { onSelectMood(mood) }
                                .testTag("settings_mood_${mood.id}")
                        ) {
                            Text(
                                text = mood.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) TextPrimary else TextSecondary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                SliderSettingRow(
                    label = "Affection & Warmth",
                    valueLabel = "${preferences.affectionLevel}%",
                    value = preferences.affectionLevel.toFloat(),
                    range = 0f..100f,
                    onValueChange = { onAffectionChange(it.toInt()) }
                )
                SliderSettingRow(
                    label = "Playfulness & Attitude",
                    valueLabel = "${preferences.dramaLevel}%",
                    value = preferences.dramaLevel.toFloat(),
                    range = 0f..100f,
                    onValueChange = { onDramaChange(it.toInt()) }
                )
            }

            // 5. Centralized Application Updates
            SettingsSectionCard(title = "App Updates", icon = Icons.Rounded.SystemUpdate) {
                Text(
                    text = "Installed Version: v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = updateUrlDraft,
                    onValueChange = { updateUrlDraft = it },
                    label = { Text("Central Update Manifest URL (HTTPS)") },
                    placeholder = { Text("https://your-domain.com/update.json") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = textFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_server_url_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSaveUpdateUrl(updateUrlDraft) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ObsidianHairline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_update_url_button")
                    ) {
                        Text("Save URL")
                    }
                    Button(
                        onClick = onCheckForUpdates,
                        enabled = !uiState.isCheckingUpdate,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OrchidSecondary, contentColor = ObsidianBg),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("check_updates_button")
                    ) {
                        if (uiState.isCheckingUpdate) {
                            CircularProgressIndicator(color = ObsidianBg, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        } else {
                            Text("Check Now")
                        }
                    }
                }
                if (uiState.updateStatusMessage.isNotBlank()) {
                    Text(
                        text = uiState.updateStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.availableUpdate != null) StatusSuccess else TextTertiary
                    )
                }
                if (uiState.availableUpdate != null) {
                    Button(
                        onClick = onOpenUpdateDialog,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess, contentColor = ObsidianBg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("View Update v${uiState.availableUpdate.versionName}")
                    }
                }
                Text(
                    text = "Updates verify SHA-256 integrity and signing certificate before opening Android's official installer. All settings, API keys, and encrypted memories are preserved.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary
                )
            }

            // 6. Network Optimization
            SettingsSectionCard(title = "Network Optimization", icon = Icons.Rounded.Wifi) {
                val (netLabel, netColor) = when (networkQuality) {
                    NetworkQuality.FAST -> "Fast Connection · Low Latency" to StatusSuccess
                    NetworkQuality.WEAK -> "Weak Signal · Resilient Retry Active" to StatusWarning
                    NetworkQuality.OFFLINE -> "Offline · Local Phone Commands Only" to OrchidSecondary
                }
                Surface(
                    color = ObsidianSurfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(text = netLabel, style = MaterialTheme.typography.titleSmall, color = netColor)
                        Text(
                            text = "Duplicate suppression, smart timeouts, exponential backoff retries, model fallback (${preferences.preferredModel}), and honest error reporting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // 7. Android Permissions Hub
            SettingsSectionCard(title = "Mobile Access & Permissions", icon = Icons.Rounded.Security) {
                PermissionRow("Microphone (Wake & Voice)", micGranted) {
                    onRequestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO))
                }
                PermissionRow("Contacts (Find Numbers)", contactsGranted) {
                    onRequestPermissions(arrayOf(Manifest.permission.READ_CONTACTS))
                }
                PermissionRow("Phone Calls (After Confirm)", callGranted) {
                    onRequestPermissions(arrayOf(Manifest.permission.CALL_PHONE))
                }
                PermissionRow("Send SMS (After Confirm)", smsGranted) {
                    onRequestPermissions(arrayOf(Manifest.permission.SEND_SMS))
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionRow("Notifications", notifGranted) {
                        onRequestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                    }
                }
                PermissionRow("Incoming Message Reader", listenerGranted) {
                    context.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, ObsidianHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = RoseGoldPrimary.copy(alpha = 0.16f),
                    shape = CircleShape,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(imageVector = icon, contentDescription = null, tint = RoseGoldPrimary, modifier = Modifier.size(18.dp))
                    }
                }
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = RoseGoldPrimary,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = ObsidianSurfaceVariant
            )
        )
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(text = valueLabel, style = MaterialTheme.typography.labelMedium, color = RoseGoldPrimary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = RoseGoldPrimary,
                activeTrackColor = RoseGoldPrimary,
                inactiveTrackColor = ObsidianHairline
            )
        )
    }
}

@Composable
private fun PermissionRow(
    label: String,
    granted: Boolean,
    onGrantClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f)
        )
        if (granted) {
            Surface(
                color = StatusSuccess.copy(alpha = 0.16f),
                shape = CircleShape
            ) {
                Text(
                    text = "Active",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusSuccess,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        } else {
            OutlinedButton(
                onClick = onGrantClick,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RoseGoldPrimary.copy(alpha = 0.6f)),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Allow", color = RoseGoldPrimary, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = RoseGoldPrimary,
    unfocusedBorderColor = ObsidianHairline,
    focusedContainerColor = ObsidianSurfaceVariant,
    unfocusedContainerColor = ObsidianSurfaceVariant,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = RoseGoldPrimary,
    unfocusedLabelColor = TextSecondary
)

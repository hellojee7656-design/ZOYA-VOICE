package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CompanionPreferences
import com.example.model.EmotionMood
import com.example.model.NetworkQuality
import com.example.model.VoiceLifecycleState
import com.example.model.VoicePresets
import com.example.ui.CompanionUiState
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.OrchidSecondary
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun HomeScreen(
    uiState: CompanionUiState,
    preferences: CompanionPreferences,
    networkQuality: NetworkQuality,
    partialTranscript: String,
    audioLevel: Float,
    isListening: Boolean,
    isSpeaking: Boolean,
    onOrbClick: () -> Unit,
    onToggleWakeLoop: (Boolean) -> Unit,
    onMoodSelect: (EmotionMood) -> Unit,
    onSendCommand: (String) -> Unit,
    onDismissBanner: () -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onApproveMemory: () -> Unit,
    onDismissMemory: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val mood = preferences.currentMood
    val activeVoicePreset = VoicePresets.byId(preferences.voicePresetId)

    val moodStart by animateColorAsState(mood.startColor, tween(500), label = "moodStart")
    val moodEnd by animateColorAsState(mood.endColor, tween(500), label = "moodEnd")

    val infiniteTransition = rememberInfiniteTransition(label = "orbPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = if (isListening || isSpeaking) 1.09f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isListening || isSpeaking) 680 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val auraAlpha by infiniteTransition.animateFloat(
        initialValue = 0.24f,
        targetValue = if (isListening || isSpeaking) 0.56f else 0.36f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isListening || isSpeaking) 750 else 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "auraAlpha"
    )

    val orbScale = (pulseScale + (audioLevel * 0.14f)).coerceAtMost(1.22f)
    val previewOrb = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_companion_orb_1798484689933)
    } else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            moodStart.copy(alpha = auraAlpha * 0.55f),
                            moodEnd.copy(alpha = auraAlpha * 0.12f),
                            Color.Transparent
                        ),
                        center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.32f),
                        radius = size.width * 0.85f
                    )
                )
            }
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Top bar: Dynamic Agent Name + User Name greeting + Wake toggle + Network pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = preferences.wakeName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val moodTag = if (preferences.autoMoodEnabled) "Auto · ${mood.label}" else mood.label
                    Text(
                        text = if (preferences.userName.isNotBlank()) "Hi ${preferences.userName} · $moodTag" else "${activeVoicePreset.name} · $moodTag",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NetworkStatusPill(quality = networkQuality)
                    Surface(
                        color = if (preferences.continuousWakeEnabled) moodStart.copy(alpha = 0.2f) else ObsidianSurface,
                        shape = CircleShape,
                        border = BorderStroke(
                            1.dp,
                            if (preferences.continuousWakeEnabled) moodStart else ObsidianHairline
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { onToggleWakeLoop(!preferences.continuousWakeEnabled) }
                            .testTag("wake_loop_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Hearing,
                                contentDescription = "Toggle background wake listening",
                                tint = if (preferences.continuousWakeEnabled) moodEnd else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (preferences.continuousWakeEnabled) "Wake ON" else "Wake",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (preferences.continuousWakeEnabled) TextPrimary else TextSecondary
                            )
                        }
                    }
                }
            }

            // Dismissible live status banner
            AnimatedVisibility(visible = uiState.statusBanner.isNotBlank()) {
                Surface(
                    color = ObsidianSurfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, moodStart.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = uiState.statusBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissBanner) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Sensitive Action Confirmation Card (Calls, SMS, WhatsApp, Replies)
            AnimatedVisibility(visible = uiState.pendingConfirmation != null) {
                uiState.pendingConfirmation?.let { pending ->
                    Surface(
                        color = ObsidianSurfaceVariant,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.5.dp, StatusWarning.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .testTag("action_confirmation_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Confirm Action",
                                style = MaterialTheme.typography.titleSmall,
                                color = StatusWarning,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = pending.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onCancelAction,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("cancel_action_button")
                                ) {
                                    Text("Cancel", color = StatusError)
                                }
                                Button(
                                    onClick = onConfirmAction,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess, contentColor = ObsidianBg),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("confirm_action_button")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Confirm")
                                }
                            }
                        }
                    }
                }
            }

            // Long-Term Memory Permission Approval Chip
            AnimatedVisibility(visible = uiState.pendingMemorySuggestion != null) {
                uiState.pendingMemorySuggestion?.let { suggestion ->
                    Surface(
                        color = OrchidSecondary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, OrchidSecondary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .testTag("memory_approval_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = OrchidSecondary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Save to Long-Term Memory?",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = OrchidSecondary
                                )
                            }
                            Text(
                                text = "[${suggestion.category}] ${suggestion.value}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onDismissMemory,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, ObsidianHairline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Not Now", color = TextSecondary)
                                }
                                Button(
                                    onClick = onApproveMemory,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = OrchidSecondary, contentColor = ObsidianBg),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("approve_memory_button")
                                ) {
                                    Text("Save")
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Animated Voice Orb
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(240.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, radius = 122.dp, color = moodStart),
                        onClick = onOrbClick
                    )
                    .testTag("voice_orb_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(226.dp)
                        .scale(orbScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    moodStart.copy(alpha = 0.34f),
                                    moodEnd.copy(alpha = 0.08f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .size(196.dp)
                        .scale(if (isListening || isSpeaking) orbScale * 0.98f else 1f)
                        .clip(CircleShape)
                        .background(ObsidianSurface.copy(alpha = 0.45f))
                )
                AsyncImage(
                    model = R.drawable.img_companion_orb_1798484689933,
                    contentDescription = "Tap to talk to ${preferences.wakeName}",
                    placeholder = previewOrb,
                    error = previewOrb,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(176.dp)
                        .scale(if (isListening || isSpeaking) 1.03f + audioLevel * 0.05f else 1f)
                        .clip(CircleShape)
                        .alpha(0.95f)
                )
                Surface(
                    color = ObsidianBg.copy(alpha = 0.56f),
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, moodStart.copy(alpha = 0.85f)),
                    modifier = Modifier.size(62.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                isSpeaking -> Icons.Rounded.GraphicEq
                                isListening -> Icons.Rounded.Stop
                                else -> Icons.Rounded.Mic
                            },
                            contentDescription = "Voice state",
                            tint = moodEnd,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Explicit Lifecycle Badge (Standby / Listening / Processing / Speaking)
            Surface(
                color = ObsidianSurface.copy(alpha = 0.85f),
                shape = CircleShape,
                border = BorderStroke(1.dp, moodStart.copy(alpha = 0.45f))
            ) {
                Text(
                    text = when {
                        isListening -> "LISTENING · Speak your full command"
                        isSpeaking -> "SPEAKING · ${preferences.wakeName}"
                        uiState.lifecycleState == VoiceLifecycleState.THINKING -> "PROCESSING..."
                        preferences.continuousWakeEnabled -> "WAKE READY · Say \"${preferences.wakeName}\""
                        networkQuality == NetworkQuality.OFFLINE -> "STANDBY · Offline Mode"
                        else -> "STANDBY · Tap orb or say \"${preferences.wakeName}\""
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = moodEnd,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Live Transcript / Reply Card
            Surface(
                color = ObsidianSurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, ObsidianHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (partialTranscript.isNotBlank()) {
                        Text(
                            text = "You: $partialTranscript",
                            style = MaterialTheme.typography.bodyLarge,
                            color = moodEnd
                        )
                    } else {
                        if (uiState.lastUserPrompt.isNotBlank()) {
                            Text(
                                text = "You: \"${uiState.lastUserPrompt}\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextTertiary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val who = if (preferences.userName.isNotBlank()) " ${preferences.userName}" else ""
                        Text(
                            text = uiState.lastReply.ifBlank {
                                "Salam$who! Tap the orb or say \"${preferences.wakeName}\" — call, SMS, WhatsApp, YouTube, memory, notes ya baat cheet, sab ready hai."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary,
                            textAlign = TextAlign.Start
                        )
                    }
                    if (uiState.lastActionBadge.isNotBlank()) {
                        Surface(
                            color = moodStart.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, moodStart.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = uiState.lastActionBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = moodEnd,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Mood Selector Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EmotionMood.entries.forEach { item ->
                    val selected = item == mood
                    Surface(
                        color = if (selected) item.startColor.copy(alpha = 0.22f) else ObsidianSurface,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (selected) item.startColor else ObsidianHairline),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { onMoodSelect(item) }
                            .testTag("mood_chip_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(item.startColor)
                            )
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) TextPrimary else TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick Phone Control & YouTube Playback Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionChip("WhatsApp", Icons.Rounded.Chat) {
                    inputText = "WhatsApp Ali ko message bhejo Salam"
                }
                QuickActionChip("Call", Icons.Rounded.Call) {
                    inputText = "Call Ali"
                }
                QuickActionChip("SMS", Icons.Rounded.Sms) {
                    inputText = "Ali ko SMS bhejo main aa raha hoon"
                }
                QuickActionChip("YouTube", Icons.Rounded.PlayCircle) {
                    onSendCommand("YouTube on karo")
                }
                QuickActionChip("Pause/Play", Icons.Rounded.PauseCircle) {
                    onSendCommand("pause")
                }
                QuickActionChip("Next", Icons.Rounded.SkipNext) {
                    onSendCommand("next video")
                }
                QuickActionChip("Time", Icons.Rounded.Schedule) {
                    onSendCommand("Abhi kya time hua hai?")
                }
                QuickActionChip("Note", Icons.Rounded.EditNote) {
                    inputText = "Note save karo "
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Inline Text Input Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask ${preferences.wakeName} in any language...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = moodStart,
                        unfocusedBorderColor = ObsidianHairline,
                        focusedContainerColor = ObsidianSurface,
                        unfocusedContainerColor = ObsidianSurface,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                onSendCommand(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_command_input")
                )
                Surface(
                    color = moodStart,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (inputText.isNotBlank()) {
                                onSendCommand(inputText)
                                inputText = ""
                            }
                        }
                        .testTag("home_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send command",
                            tint = ObsidianBg,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
private fun NetworkStatusPill(quality: NetworkQuality) {
    val (color, icon, label) = when (quality) {
        NetworkQuality.FAST -> Triple(StatusSuccess, Icons.Rounded.Wifi, "Fast")
        NetworkQuality.WEAK -> Triple(StatusWarning, Icons.Rounded.Wifi, "Weak")
        NetworkQuality.OFFLINE -> Triple(TextTertiary, Icons.Rounded.WifiOff, "Offline")
    }
    Surface(
        color = ObsidianSurface,
        shape = CircleShape,
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        color = ObsidianSurfaceVariant,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ObsidianHairline),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("quick_action_${label.lowercase().replace("/", "_")}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = TextSecondary, modifier = Modifier.size(16.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
        }
    }
}

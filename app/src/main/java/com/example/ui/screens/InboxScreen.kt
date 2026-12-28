package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.ChatMessageEntity
import com.example.data.db.IncomingMessageEntity
import com.example.model.EmotionMood
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.OrchidSecondary
import com.example.ui.theme.RoseGoldPrimary
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InboxScreen(
    incomingMessages: List<IncomingMessageEntity>,
    chatMessages: List<ChatMessageEntity>,
    notificationAccessGranted: Boolean,
    onOpenNotificationAccess: () -> Unit,
    onSpeakIncoming: (IncomingMessageEntity) -> Unit,
    onReplyIncoming: (IncomingMessageEntity, String) -> Unit,
    onClearIncoming: () -> Unit,
    onClearChat: () -> Unit
) {
    var selectedSegment by remember { mutableIntStateOf(0) } // 0 = Incoming, 1 = Chat History
    var replyTarget by remember { mutableStateOf<IncomingMessageEntity?>(null) }
    var replyDraft by remember { mutableStateOf("") }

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
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Messages", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(
                        text = if (selectedSegment == 0) "Incoming alerts & quick reply" else "Your conversation history",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                val hasItems = if (selectedSegment == 0) incomingMessages.isNotEmpty() else chatMessages.isNotEmpty()
                if (hasItems) {
                    IconButton(
                        onClick = { if (selectedSegment == 0) onClearIncoming() else onClearChat() },
                        modifier = Modifier.testTag("clear_messages_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear list",
                            tint = TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Segmented Control
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ObsidianHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    listOf("Incoming (${incomingMessages.size})", "Chat Log").forEachIndexed { idx, label ->
                        val active = selectedSegment == idx
                        Surface(
                            color = if (active) RoseGoldPrimary.copy(alpha = 0.22f) else ObsidianSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = if (active) BorderStroke(1.dp, RoseGoldPrimary.copy(alpha = 0.6f)) else null,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedSegment = idx }
                                .testTag("inbox_segment_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) TextPrimary else TextSecondary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (selectedSegment == 0) {
                if (!notificationAccessGranted) {
                    Surface(
                        color = ObsidianSurfaceVariant,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, OrchidSecondary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = OrchidSecondary
                                )
                                Text(
                                    text = "Enable Message Reader Access",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                            }
                            Text(
                                text = "Allow Notification Access so she can announce incoming WhatsApp/SMS messages aloud and reply when you ask.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Button(
                                onClick = onOpenNotificationAccess,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = OrchidSecondary, contentColor = ObsidianBg),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("enable_notification_listener_button")
                            ) {
                                Text("Open Notification Access", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                if (incomingMessages.isEmpty()) {
                    EmptyStateBox(
                        icon = Icons.Rounded.MarkEmailRead,
                        title = "No incoming messages yet",
                        subtitle = "When someone sends a WhatsApp, SMS, or Telegram message, it will appear here and she can read it aloud."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(incomingMessages, key = { it.id }) { msg ->
                            IncomingMessageCard(
                                msg = msg,
                                onSpeak = { onSpeakIncoming(msg) },
                                onReply = {
                                    replyTarget = msg
                                    replyDraft = ""
                                }
                            )
                        }
                    }
                }
            } else {
                if (chatMessages.isEmpty()) {
                    EmptyStateBox(
                        icon = Icons.Rounded.Forum,
                        title = "No conversations yet",
                        subtitle = "Tap the voice orb on the Voice tab and start talking!"
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(chatMessages, key = { it.id }) { msg ->
                            ChatBubbleRow(msg = msg)
                        }
                    }
                }
            }
        }
    }

    replyTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { replyTarget = null },
            containerColor = ObsidianSurface,
            title = { Text("Reply to ${target.sender}", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "\"${target.text}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = replyDraft,
                        onValueChange = { replyDraft = it },
                        placeholder = { Text("Type your reply...") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reply_dialog_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReplyIncoming(target, replyDraft)
                        replyTarget = null
                    },
                    enabled = replyDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = RoseGoldPrimary, contentColor = ObsidianBg),
                    modifier = Modifier.testTag("reply_dialog_send_button")
                ) {
                    Text("Send Reply")
                }
            },
            dismissButton = {
                TextButton(onClick = { replyTarget = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun IncomingMessageCard(
    msg: IncomingMessageEntity,
    onSpeak: () -> Unit,
    onReply: () -> Unit
) {
    val timeText = remember(msg.receivedAt) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(msg.receivedAt))
    }
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, ObsidianHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = OrchidSecondary.copy(alpha = 0.2f),
                        shape = CircleShape,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = msg.sender.firstOrNull()?.uppercase() ?: "M",
                                style = MaterialTheme.typography.titleSmall,
                                color = OrchidSecondary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = msg.sender,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${msg.appLabel} · $timeText",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    }
                }
                if (msg.isReplied) {
                    Surface(
                        color = StatusSuccess.copy(alpha = 0.16f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = "Replied",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusSuccess,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Text(text = msg.text, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onSpeak,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ObsidianHairline),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Read aloud", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Read")
                }
                Button(
                    onClick = onReply,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoseGoldPrimary, contentColor = ObsidianBg),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = "Reply", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(if (msg.canReply) "Reply" else "Open")
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleRow(msg: ChatMessageEntity) {
    val mood = EmotionMood.fromId(msg.moodId)
    val timeText = remember(msg.timestamp) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(msg.timestamp))
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = if (msg.isUser) RoseGoldPrimary.copy(alpha = 0.2f) else ObsidianSurface,
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (msg.isUser) 20.dp else 6.dp,
                bottomEnd = if (msg.isUser) 6.dp else 20.dp
            ),
            border = BorderStroke(
                1.dp,
                if (msg.isUser) RoseGoldPrimary.copy(alpha = 0.45f) else mood.startColor.copy(alpha = 0.35f)
            ),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = msg.text, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = timeText, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    if (!msg.isUser) {
                        Text(
                            text = mood.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = mood.endColor
                        )
                    }
                    if (msg.actionBadge.isNotBlank()) {
                        Text(
                            text = "· ${msg.actionBadge}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusSuccess,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyStateBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = ObsidianSurfaceVariant,
            shape = CircleShape,
            modifier = Modifier.size(68.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(imageVector = icon, contentDescription = null, tint = RoseGoldPrimary, modifier = Modifier.size(32.dp))
            }
        }
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.ZoyaApplication
import com.example.data.db.IncomingMessageEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class IncomingAlertEvent(
    val sender: String,
    val appLabel: String,
    val text: String,
    val canReply: Boolean,
    val notificationKey: String
)

private data class ReplyActionHandle(
    val action: Notification.Action,
    val remoteInput: RemoteInput,
    val sender: String
)

/**
 * Listens for incoming messaging app notifications (WhatsApp, SMS, Telegram, etc.),
 * stores them locally, exposes real RemoteInput reply execution, and broadcasts alerts
 * so the companion can announce who messaged you aloud.
 */
class MessageNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        val appLabel = SUPPORTED_PACKAGES[pkg] ?: return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString()?.trim().orEmpty()

        if (sender.isBlank() || text.isBlank()) return
        if (text.equals("Checking for new messages", ignoreCase = true)) return

        val replyHandle = extractReplyAction(notification, sender)
        if (replyHandle != null) {
            replyHandles[sbn.key] = replyHandle
            replyHandlesBySender[sender.lowercase()] = replyHandle
        }

        // Cache launch intent so user can open the chat if needed
        notification.contentIntent?.let { contentIntents[sender.lowercase()] = it }

        val event = IncomingAlertEvent(
            sender = sender,
            appLabel = appLabel,
            text = text,
            canReply = replyHandle != null,
            notificationKey = sbn.key
        )

        val app = application as? ZoyaApplication
        scope.launch {
            app?.repository?.recordIncomingMessage(
                IncomingMessageEntity(
                    notificationKey = sbn.key,
                    packageName = pkg,
                    appLabel = appLabel,
                    sender = sender,
                    text = text,
                    canReply = replyHandle != null
                )
            )
            _incomingEvents.emit(event)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.key?.let { replyHandles.remove(it) }
    }

    private fun extractReplyAction(notification: Notification, sender: String): ReplyActionHandle? {
        val actions = notification.actions ?: return null
        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            val firstInput = inputs.firstOrNull { it.allowFreeFormInput } ?: continue
            return ReplyActionHandle(action = action, remoteInput = firstInput, sender = sender)
        }
        return null
    }

    companion object {
        private val SUPPORTED_PACKAGES = mapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "com.google.android.apps.messaging" to "Messages",
            "com.samsung.android.messaging" to "Messages",
            "com.android.mms" to "SMS",
            "org.telegram.messenger" to "Telegram",
            "com.facebook.orca" to "Messenger",
            "com.instagram.android" to "Instagram"
        )

        private val replyHandles = ConcurrentHashMap<String, ReplyActionHandle>()
        private val replyHandlesBySender = ConcurrentHashMap<String, ReplyActionHandle>()
        private val contentIntents = ConcurrentHashMap<String, PendingIntent>()

        private val _incomingEvents = MutableSharedFlow<IncomingAlertEvent>(extraBufferCapacity = 16)
        val incomingEvents: SharedFlow<IncomingAlertEvent> = _incomingEvents.asSharedFlow()

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                ?: return false
            val componentName = ComponentName(context, MessageNotificationListener::class.java).flattenToString()
            return flat.split(":").any { it.equals(componentName, ignoreCase = true) || it.contains(context.packageName) }
        }

        fun sendReply(
            context: Context,
            notificationKey: String?,
            senderName: String?,
            replyText: String
        ): Boolean {
            val handle = notificationKey?.let { replyHandles[it] }
                ?: senderName?.lowercase()?.let { q ->
                    replyHandlesBySender.entries.firstOrNull { it.key.contains(q) || q.contains(it.key) }?.value
                }
                ?: return false

            return try {
                val intent = Intent()
                val bundle = Bundle().apply {
                    putCharSequence(handle.remoteInput.resultKey, replyText)
                }
                RemoteInput.addResultsToIntent(arrayOf(handle.remoteInput), intent, bundle)
                handle.action.actionIntent.send(context, 0, intent)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun openSenderChat(senderName: String?): Boolean {
            val pending = senderName?.lowercase()?.let { q ->
                contentIntents.entries.firstOrNull { it.key.contains(q) || q.contains(it.key) }?.value
            } ?: return false
            return try {
                pending.send()
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}

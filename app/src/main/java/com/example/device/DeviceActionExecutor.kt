package com.example.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.ContactsContract
import android.telephony.SmsManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.data.ZoyaRepository
import com.example.model.ActionResult
import com.example.model.AssistantDirective
import com.example.model.DeviceActionType
import com.example.model.PendingActionConfirmation
import com.example.service.MessageNotificationListener
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ContactMatch(val displayName: String, val phoneNumber: String)

/**
 * Executes real Android mobile actions requested by voice or text:
 * Calls, SMS, WhatsApp messaging, YouTube search/play/playback controls, Notes,
 * Time/Date, Incoming Message Reading/Replying, and launching installed apps.
 * Sensitive actions (Call, SMS, WhatsApp, Reply) provide resolved confirmation previews first.
 */
class DeviceActionExecutor(
    private val context: Context,
    private val repository: ZoyaRepository
) {

    suspend fun buildConfirmation(directive: AssistantDirective): PendingActionConfirmation? {
        if (!directive.action.requiresConfirmation) return null
        return when (directive.action) {
            DeviceActionType.CALL_CONTACT -> {
                val contact = resolveContact(directive.target)
                val name = contact?.displayName ?: directive.target.ifBlank { "Unknown" }
                val phone = contact?.phoneNumber.orEmpty()
                PendingActionConfirmation(
                    directive = directive.copy(target = phone.ifBlank { directive.target }),
                    resolvedName = name,
                    resolvedPhone = phone,
                    description = if (phone.isNotBlank()) "Call $name ($phone)?" else "Contact \"$name\" number not found — grant Contacts permission or verify name."
                )
            }
            DeviceActionType.SEND_SMS -> {
                val contact = resolveContact(directive.target)
                val name = contact?.displayName ?: directive.target.ifBlank { "Unknown" }
                val phone = contact?.phoneNumber.orEmpty()
                val body = directive.messageBody.ifBlank { "Salam!" }
                PendingActionConfirmation(
                    directive = directive,
                    resolvedName = name,
                    resolvedPhone = phone,
                    description = "Send SMS to $name${if (phone.isNotBlank()) " ($phone)" else ""}: \"$body\""
                )
            }
            DeviceActionType.SEND_WHATSAPP -> {
                val contact = resolveContact(directive.target)
                val name = contact?.displayName ?: directive.target.ifBlank { "Contact" }
                val phone = contact?.phoneNumber.orEmpty()
                val body = directive.messageBody.ifBlank { "Salam, kaise ho?" }
                PendingActionConfirmation(
                    directive = directive,
                    resolvedName = name,
                    resolvedPhone = phone,
                    description = "Prepare WhatsApp message for $name: \"$body\""
                )
            }
            DeviceActionType.REPLY_MESSAGE -> {
                val latest = if (directive.target.isNotBlank()) {
                    repository.findLatestIncomingBySender(directive.target) ?: repository.getLatestIncomingMessage()
                } else {
                    repository.getLatestIncomingMessage()
                }
                val sender = latest?.sender ?: directive.target.ifBlank { "Sender" }
                val body = directive.messageBody.ifBlank { "Okay" }
                PendingActionConfirmation(
                    directive = directive.copy(target = sender),
                    resolvedName = sender,
                    resolvedPhone = "",
                    description = "Reply to $sender: \"$body\""
                )
            }
            else -> null
        }
    }

    suspend fun execute(directive: AssistantDirective): ActionResult {
        return when (directive.action) {
            DeviceActionType.NONE -> ActionResult(true, "")
            DeviceActionType.TELL_TIME -> {
                val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
                ActionResult(true, "Time: $timeStr")
            }
            DeviceActionType.TELL_DATE -> {
                val dateStr = SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date())
                ActionResult(true, "Date: $dateStr")
            }
            DeviceActionType.SAVE_NOTE -> {
                val content = directive.messageBody.ifBlank { directive.target }.trim()
                if (content.isBlank()) {
                    ActionResult(false, "Note text empty")
                } else {
                    val title = directive.target.ifBlank { content.take(30) }
                    repository.saveNote(title = title, content = content, fromVoice = true)
                    ActionResult(true, "Saved to Notepad")
                }
            }
            DeviceActionType.CALL_CONTACT -> callContact(directive.target)
            DeviceActionType.SEND_SMS -> sendSms(directive.target, directive.messageBody)
            DeviceActionType.SEND_WHATSAPP -> openWhatsAppMessage(directive.target, directive.messageBody)
            DeviceActionType.OPEN_YOUTUBE -> openYouTube(directive.target.ifBlank { directive.messageBody })
            DeviceActionType.MEDIA_PLAY_PAUSE -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Playback toggled")
            DeviceActionType.MEDIA_NEXT -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Skipped to next")
            DeviceActionType.MEDIA_PREVIOUS -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Went to previous")
            DeviceActionType.READ_MESSAGES -> {
                val latest = repository.getLatestIncomingMessage()
                if (latest != null) {
                    ActionResult(true, "${latest.appLabel}: ${latest.sender}")
                } else {
                    ActionResult(true, "Inbox empty")
                }
            }
            DeviceActionType.REPLY_MESSAGE -> replyToIncoming(directive.target, directive.messageBody)
            DeviceActionType.OPEN_APP -> openAppByName(directive.target)
        }
    }

    private fun resolveContact(target: String): ContactMatch? {
        val cleaned = target.trim()
        if (cleaned.isEmpty()) return null
        val isRawNumber = cleaned.matches(Regex("[+0-9\\s\\-]{5,}"))
        return if (isRawNumber) ContactMatch(cleaned, cleaned.replace(Regex("[\\s\\-]"), ""))
        else findContactByName(cleaned)
    }

    fun findContactByName(query: String): ContactMatch? {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return null
        if (!hasPermission(Manifest.permission.READ_CONTACTS)) return null

        return try {
            val resolver = context.contentResolver
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("%$cleaned%")
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                args,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)?.trim().orEmpty()
                    val number = cursor.getString(1)?.replace(Regex("[\\s\\-()]"), "").orEmpty()
                    if (number.isNotBlank()) ContactMatch(name.ifBlank { cleaned }, number) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun dispatchMediaKey(keyCode: Int, successLabel: String): ActionResult {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val eventTime = SystemClock.uptimeMillis()
            val downEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0)
            val upEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0)
            audioManager.dispatchMediaKeyEvent(downEvent)
            audioManager.dispatchMediaKeyEvent(upEvent)
            ActionResult(true, successLabel)
        } catch (_: Exception) {
            ActionResult(false, "Media control unavailable")
        }
    }

    @SuppressLint("MissingPermission")
    private fun callContact(target: String): ActionResult {
        val contact = resolveContact(target)
        val number = contact?.phoneNumber
        if (number.isNullOrBlank()) {
            return if (!hasPermission(Manifest.permission.READ_CONTACTS)) {
                ActionResult(false, "Contacts permission needed", "Enable Contacts in Settings to search by name.")
            } else {
                ActionResult(false, "Number not found for $target")
            }
        }

        return try {
            val intent = if (hasPermission(Manifest.permission.CALL_PHONE)) {
                Intent(Intent.ACTION_CALL, Uri.parse("tel:$number"))
            } else {
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val actionVerb = if (hasPermission(Manifest.permission.CALL_PHONE)) "Calling" else "Dialing"
            ActionResult(true, "$actionVerb ${contact.displayName}")
        } catch (e: Exception) {
            ActionResult(false, "Could not start call", e.localizedMessage.orEmpty())
        }
    }

    private fun sendSms(target: String, messageBody: String): ActionResult {
        val cleaned = target.trim()
        val body = messageBody.trim().ifBlank { "Salam!" }
        if (cleaned.isEmpty()) return ActionResult(false, "SMS recipient missing")

        val contact = resolveContact(cleaned)
        val number = contact?.phoneNumber
        if (number != null && hasPermission(Manifest.permission.SEND_SMS)) {
            return try {
                val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                val parts = smsManager.divideMessage(body)
                if (parts.size > 1) {
                    smsManager.sendMultipartTextMessage(number, null, parts, null, null)
                } else {
                    smsManager.sendTextMessage(number, null, body, null, null)
                }
                ActionResult(true, "SMS sent to ${contact.displayName}")
            } catch (_: Exception) {
                openSmsComposer(number, body, contact.displayName)
            }
        }

        return openSmsComposer(number.orEmpty(), body, contact?.displayName ?: cleaned)
    }

    private fun openSmsComposer(number: String, body: String, displayName: String): ActionResult {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
                putExtra("sms_body", body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionResult(true, "SMS ready for $displayName")
        } catch (_: Exception) {
            ActionResult(false, "No SMS app found")
        }
    }

    private fun openWhatsAppMessage(target: String, messageBody: String): ActionResult {
        val body = messageBody.trim().ifBlank { "Salam, kaise ho?" }
        val encodedText = URLEncoder.encode(body, "UTF-8")
        val contact = resolveContact(target)

        val whatsappPkg = when {
            isPackageInstalled("com.whatsapp") -> "com.whatsapp"
            isPackageInstalled("com.whatsapp.w4b") -> "com.whatsapp.w4b"
            else -> null
        }

        return try {
            if (contact != null) {
                val normalizedNumber = contact.phoneNumber.replace(Regex("[^0-9]"), "")
                val uri = Uri.parse("https://api.whatsapp.com/send?phone=$normalizedNumber&text=$encodedText")
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    whatsappPkg?.let { setPackage(it) }
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                ActionResult(true, "WhatsApp opened for ${contact.displayName}")
            } else if (whatsappPkg != null) {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage(whatsappPkg)
                    putExtra(Intent.EXTRA_TEXT, body)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(sendIntent)
                ActionResult(true, "WhatsApp opened (select ${target.ifBlank { "contact" }})")
            } else {
                val fallbackUri = Uri.parse("https://api.whatsapp.com/send?text=$encodedText")
                context.startActivity(Intent(Intent.ACTION_VIEW, fallbackUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ActionResult(true, "WhatsApp link opened")
            }
        } catch (_: Exception) {
            ActionResult(false, "WhatsApp not installed")
        }
    }

    private fun openYouTube(query: String): ActionResult {
        val cleaned = query.trim()
        return try {
            if (cleaned.isNotBlank()) {
                val encoded = URLEncoder.encode(cleaned, "UTF-8")
                val ytIntent = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.youtube")
                    putExtra("query", cleaned)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (ytIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(ytIntent)
                } else {
                    val webIntent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.youtube.com/results?search_query=$encoded")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(webIntent)
                }
                ActionResult(true, "YouTube: $cleaned")
            } else {
                val launch = context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                    ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"))
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                ActionResult(true, "YouTube opened")
            }
        } catch (_: Exception) {
            ActionResult(false, "Could not open YouTube")
        }
    }

    private suspend fun replyToIncoming(senderQuery: String, replyBody: String): ActionResult {
        val body = replyBody.trim()
        if (body.isEmpty()) return ActionResult(false, "Reply text empty")

        val msg = if (senderQuery.isNotBlank()) {
            repository.findLatestIncomingBySender(senderQuery) ?: repository.getLatestIncomingMessage()
        } else {
            repository.getLatestIncomingMessage()
        }

        if (msg == null) return ActionResult(false, "No incoming message to reply to")

        val sent = MessageNotificationListener.sendReply(
            context = context,
            notificationKey = msg.notificationKey,
            senderName = msg.sender,
            replyText = body
        )
        return if (sent) {
            repository.markIncomingReplied(msg.id)
            ActionResult(true, "Replied to ${msg.sender}")
        } else {
            MessageNotificationListener.openSenderChat(msg.sender)
            ActionResult(false, "Opened ${msg.sender}'s chat to finish reply")
        }
    }

    private fun openAppByName(name: String): ActionResult {
        val lower = name.lowercase(Locale.ROOT)
        val knownPackage = when {
            lower.contains("whatsapp") -> "com.whatsapp"
            lower.contains("youtube") -> "com.google.android.youtube"
            lower.contains("instagram") -> "com.instagram.android"
            lower.contains("facebook") -> "com.facebook.katana"
            lower.contains("spotify") -> "com.spotify.music"
            lower.contains("chrome") -> "com.android.chrome"
            lower.contains("maps") -> "com.google.android.apps.maps"
            lower.contains("telegram") -> "org.telegram.messenger"
            lower.contains("keep") -> "com.google.android.keep"
            lower.contains("settings") -> return try {
                context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ActionResult(true, "Opened Settings")
            } catch (_: Exception) {
                ActionResult(false, "Could not open Settings")
            }
            lower.contains("camera") -> return try {
                context.startActivity(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ActionResult(true, "Opened Camera")
            } catch (_: Exception) {
                ActionResult(false, "Could not open Camera")
            }
            lower.contains("clock") || lower.contains("alarm") -> return try {
                context.startActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ActionResult(true, "Opened Clock")
            } catch (_: Exception) {
                ActionResult(false, "Could not open Clock")
            }
            else -> null
        }

        if (knownPackage != null) {
            val launch = context.packageManager.getLaunchIntentForPackage(knownPackage)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return ActionResult(true, "Opened ${name.replaceFirstChar { it.uppercase() }}")
            }
        }

        return ActionResult(false, "App not found: $name")
    }

    private fun isPackageInstalled(pkg: String): Boolean = try {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: Exception) {
        false
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}

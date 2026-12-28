package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppTab
import com.example.service.MessageNotificationListener
import com.example.ui.MainViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SetupGateScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RoseGoldContainer
import com.example.ui.theme.RoseGoldPrimary
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                ZoyaApp()
            }
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val Destinations = listOf(
    NavDestination(AppTab.HOME, R.string.nav_home, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    NavDestination(AppTab.INBOX, R.string.nav_inbox, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    NavDestination(AppTab.MEMORY, R.string.nav_memory, Icons.Rounded.Psychology, Icons.Outlined.Psychology),
    NavDestination(AppTab.NOTES, R.string.nav_notes, Icons.Rounded.Description, Icons.Outlined.Description),
    NavDestination(AppTab.SETTINGS, R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune)
)

@Composable
private fun ZoyaApp(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val incomingMessages by viewModel.incomingMessages.collectAsStateWithLifecycle()
    val networkQuality by viewModel.networkQuality.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableTtsVoices.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissions()
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) viewModel.onOrbTapped()
    }

    val wakeMicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) viewModel.setContinuousWakeEnabled(true)
    }

    // Zero-permission SAF launchers for scalable encrypted memory JSON backup & restore
    val exportMemoryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.exportMemoriesJson()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
            }
        }
    }

    val importMemoryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                }.getOrDefault("")
                if (content.isNotBlank()) viewModel.importMemoriesJson(content)
            }
        }
    }

    // Mandatory first-launch validated API key & personalization gate
    if (uiState.showSetupGate) {
        SetupGateScreen(
            defaultUserName = preferences.userName,
            defaultWakeName = preferences.wakeName,
            isVerifying = uiState.isVerifyingKey,
            feedbackMessage = uiState.keyFeedbackMessage,
            feedbackSuccess = uiState.keyFeedbackSuccess,
            onVerifyAndStart = { key, userName, wakeName ->
                viewModel.completeSetupWithKey(key, userName, wakeName)
                val initialPerms = buildList {
                    add(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }.toTypedArray()
                permissionLauncher.launch(initialPerms)
            }
        )
        return
    }

    BackHandler(enabled = uiState.selectedTab != AppTab.HOME) {
        viewModel.selectTab(AppTab.HOME)
    }

    val listenerGranted = remember(uiState.permissionRefreshTick) {
        MessageNotificationListener.isPermissionGranted(context)
    }

    // Centralized Update Available Dialog
    if (uiState.showUpdateDialog && uiState.availableUpdate != null) {
        val update = uiState.availableUpdate!!
        AlertDialog(
            onDismissRequest = { if (!update.isCritical && !uiState.isDownloadingUpdate) viewModel.remindMeLaterUpdate() },
            containerColor = ObsidianSurface,
            title = {
                Text("Update Available · v${update.versionName}", color = TextPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Released: ${update.releaseDate}", style = MaterialTheme.typography.labelSmall, color = RoseGoldPrimary)
                    Text("What's New:\n${update.whatsNew}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    Text("Bug Fixes:\n${update.bugFixes}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    if (uiState.isDownloadingUpdate) {
                        LinearProgressIndicator(
                            progress = { uiState.updateDownloadProgress },
                            color = StatusSuccess,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(uiState.updateDownloadStatus, style = MaterialTheme.typography.labelSmall, color = StatusSuccess)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.startUpdateDownload() },
                    enabled = !uiState.isDownloadingUpdate,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess, contentColor = ObsidianBg),
                    modifier = Modifier.testTag("update_now_button")
                ) {
                    Text("Update Now")
                }
            },
            dismissButton = {
                if (!update.isCritical && !uiState.isDownloadingUpdate) {
                    TextButton(
                        onClick = { viewModel.remindMeLaterUpdate() },
                        modifier = Modifier.testTag("remind_later_update_button")
                    ) {
                        Text("Remind Me Later", color = TextSecondary)
                    }
                }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        val screenContent: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier = modifier.fillMaxSize()) {
                when (uiState.selectedTab) {
                    AppTab.HOME -> HomeScreen(
                        uiState = uiState,
                        preferences = preferences,
                        networkQuality = networkQuality,
                        partialTranscript = partialTranscript,
                        audioLevel = audioLevel,
                        isListening = isListening,
                        isSpeaking = isSpeaking,
                        onOrbClick = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) viewModel.onOrbTapped()
                            else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onToggleWakeLoop = { enabled ->
                            if (enabled) {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) viewModel.setContinuousWakeEnabled(true)
                                else wakeMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.setContinuousWakeEnabled(false)
                            }
                        },
                        onMoodSelect = { viewModel.setMood(it) },
                        onSendCommand = { viewModel.processUserMessage(it) },
                        onDismissBanner = { viewModel.clearBanner() },
                        onConfirmAction = { viewModel.confirmPendingAction() },
                        onCancelAction = { viewModel.cancelPendingAction() },
                        onApproveMemory = { viewModel.approveSuggestedMemory() },
                        onDismissMemory = { viewModel.dismissSuggestedMemory() }
                    )

                    AppTab.INBOX -> InboxScreen(
                        incomingMessages = incomingMessages,
                        chatMessages = chatMessages,
                        notificationAccessGranted = listenerGranted,
                        onOpenNotificationAccess = {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        onSpeakIncoming = { viewModel.speakIncomingMessage(it) },
                        onReplyIncoming = { msg, reply -> viewModel.replyToNotification(msg, reply) },
                        onClearIncoming = { viewModel.clearIncomingMessages() },
                        onClearChat = { viewModel.clearChatHistory() }
                    )

                    AppTab.MEMORY -> MemoryScreen(
                        memories = memories,
                        onSaveMemory = { id, cat, key, value, importance ->
                            viewModel.saveMemory(id, cat, key, value, importance)
                        },
                        onDeleteMemory = { viewModel.deleteMemory(it) },
                        onClearAllMemories = { viewModel.clearAllMemories() },
                        onExportBackup = { exportMemoryLauncher.launch("zoya_memory_backup.json") },
                        onImportBackup = { importMemoryLauncher.launch(arrayOf("application/json", "text/plain")) }
                    )

                    AppTab.NOTES -> NotesScreen(
                        notes = notes,
                        onSaveNote = { id, title, content -> viewModel.saveManualNote(id, title, content) },
                        onTogglePin = { viewModel.togglePinNote(it) },
                        onDeleteNote = { viewModel.deleteNote(it) },
                        onShareNote = { viewModel.shareNote(context, it) }
                    )

                    AppTab.SETTINGS -> SettingsScreen(
                        uiState = uiState,
                        preferences = preferences,
                        networkQuality = networkQuality,
                        availableVoices = availableVoices,
                        onSaveUserName = { viewModel.setUserName(it) },
                        onSaveWakeName = { viewModel.setWakeName(it) },
                        onToggleContinuousWake = { enabled ->
                            if (enabled) {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) viewModel.setContinuousWakeEnabled(true)
                                else wakeMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.setContinuousWakeEnabled(false)
                            }
                        },
                        onToggleAutoSleep = { viewModel.setAutoSleepAfterReply(it) },
                        onToggleSpeakReplies = { viewModel.setSpeakRepliesAloud(it) },
                        onToggleAnnounceMessages = { viewModel.setAnnounceIncomingMessages(it) },
                        onSaveApiKey = { viewModel.saveAndVerifyApiKeyInSettings(it) },
                        onSelectVoicePreset = { viewModel.selectVoicePreset(it) },
                        onPitchChange = { viewModel.setPitch(it) },
                        onSpeedChange = { viewModel.setSpeed(it) },
                        onSelectSystemVoice = { viewModel.setPreferredTtsVoice(it) },
                        onTestVoice = { viewModel.testCurrentVoice() },
                        onToggleAutoMood = { viewModel.setAutoMoodEnabled(it) },
                        onSelectMood = { viewModel.setMood(it) },
                        onAffectionChange = { viewModel.setAffectionLevel(it) },
                        onDramaChange = { viewModel.setDramaLevel(it) },
                        onSaveUpdateUrl = { viewModel.saveUpdateServerUrl(it) },
                        onCheckForUpdates = { viewModel.checkForUpdates(autoLaunchDialog = false) },
                        onOpenUpdateDialog = { viewModel.openUpdateDialog() },
                        onRequestPermissions = { perms -> permissionLauncher.launch(perms) }
                    )
                }
            }
        }

        if (useNavRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = ObsidianSurface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Destinations.forEach { dest ->
                        val selected = uiState.selectedTab == dest.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(dest.tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = { Text(stringResource(dest.labelRes)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = RoseGoldPrimary,
                                selectedTextColor = RoseGoldPrimary,
                                indicatorColor = RoseGoldContainer,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("nav_${dest.tab.name.lowercase()}")
                        )
                    }
                }
                screenContent(Modifier.weight(1f))
            }
        } else {
            Scaffold(
                containerColor = ObsidianBg,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        Destinations.forEach { dest ->
                            val selected = uiState.selectedTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = RoseGoldPrimary,
                                    selectedTextColor = RoseGoldPrimary,
                                    indicatorColor = RoseGoldContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("nav_${dest.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                screenContent(Modifier.padding(innerPadding))
            }
        }
    }
}

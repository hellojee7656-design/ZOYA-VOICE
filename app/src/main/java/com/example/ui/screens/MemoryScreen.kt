package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DecryptedMemory
import com.example.model.MemoryCategories
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.OrchidSecondary
import com.example.ui.theme.RoseGoldPrimary
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryScreen(
    memories: List<DecryptedMemory>,
    onSaveMemory: (id: Long?, category: String, key: String, value: String, importance: Int) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearAllMemories: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var editingMemory by remember { mutableStateOf<DecryptedMemory?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filtered = remember(memories, searchQuery, selectedCategory) {
        memories.filter { m ->
            val catOk = selectedCategory == "All" || m.category.equals(selectedCategory, ignoreCase = true)
            val queryOk = searchQuery.isBlank() ||
                m.memoryKey.contains(searchQuery, ignoreCase = true) ||
                m.value.contains(searchQuery, ignoreCase = true) ||
                m.category.contains(searchQuery, ignoreCase = true)
            catOk && queryOk
        }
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
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Long-Term Memory", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = StatusSuccess,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${memories.size} encrypted items saved",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                if (memories.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.testTag("clear_all_memories_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear all memories",
                            tint = StatusError
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Export / Import scalable backup row (zero storage permissions via SAF)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onExportBackup,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianHairline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_memory_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Export JSON", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onImportBackup,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianHairline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("import_memory_button")
                ) {
                    Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Import Backup", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search saved memories...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RoseGoldPrimary,
                    unfocusedBorderColor = ObsidianHairline,
                    focusedContainerColor = ObsidianSurface,
                    unfocusedContainerColor = ObsidianSurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("memory_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (listOf("All") + MemoryCategories.all).forEach { cat ->
                    val active = selectedCategory == cat
                    Surface(
                        color = if (active) OrchidSecondary.copy(alpha = 0.22f) else ObsidianSurface,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (active) OrchidSecondary else ObsidianHairline),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { selectedCategory = cat }
                            .testTag("memory_cat_${cat.lowercase()}")
                    ) {
                        Text(
                            text = cat,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) TextPrimary else TextSecondary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filtered.isEmpty()) {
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
                            Icon(
                                imageVector = Icons.Rounded.Psychology,
                                contentDescription = null,
                                tint = OrchidSecondary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Text(
                        text = if (memories.isEmpty()) "No memories saved yet" else "No matching memories",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Your assistant stores approved personal facts, preferences, and instructions encrypted here so she remembers across restarts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { memory ->
                        MemoryCard(
                            memory = memory,
                            onEdit = {
                                editingMemory = memory
                                showEditor = true
                            },
                            onDelete = { onDeleteMemory(memory.id) }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingMemory = null
                showEditor = true
            },
            containerColor = OrchidSecondary,
            contentColor = ObsidianBg,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_memory_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add long-term memory")
        }
    }

    if (showEditor) {
        var category by remember(editingMemory) { mutableStateOf(editingMemory?.category ?: MemoryCategories.all.first()) }
        var keyText by remember(editingMemory) { mutableStateOf(editingMemory?.memoryKey.orEmpty()) }
        var valueText by remember(editingMemory) { mutableStateOf(editingMemory?.value.orEmpty()) }
        var importance by remember(editingMemory) { mutableIntStateOf(editingMemory?.importance ?: 4) }

        AlertDialog(
            onDismissRequest = { showEditor = false },
            containerColor = ObsidianSurface,
            title = { Text(if (editingMemory == null) "Save Memory" else "Edit Memory", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MemoryCategories.all.forEach { cat ->
                            val selected = cat == category
                            Surface(
                                color = if (selected) OrchidSecondary.copy(alpha = 0.25f) else ObsidianSurfaceVariant,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, if (selected) OrchidSecondary else ObsidianHairline),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { category = cat }
                            ) {
                                Text(
                                    cat,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) TextPrimary else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        label = { Text("Label / Key (e.g. favorite_tea)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("memory_key_input")
                    )
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { valueText = it },
                        label = { Text("Information to Remember") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("memory_value_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveMemory(editingMemory?.id, category, keyText, valueText, importance)
                        showEditor = false
                    },
                    enabled = valueText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = OrchidSecondary, contentColor = ObsidianBg),
                    modifier = Modifier.testTag("memory_save_button")
                ) {
                    Text("Save Encrypted")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = ObsidianSurface,
            title = { Text("Clear All Memories?", color = TextPrimary) },
            text = {
                Text(
                    "This permanently deletes all saved long-term memories from encrypted storage.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllMemories()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError, contentColor = ObsidianBg)
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun MemoryCard(
    memory: DecryptedMemory,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = remember(memory.updatedAt) {
        SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(memory.updatedAt))
    }
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, ObsidianHairline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onEdit)
            .testTag("memory_card_${memory.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = OrchidSecondary.copy(alpha = 0.18f),
                    shape = CircleShape
                ) {
                    Text(
                        text = memory.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = OrchidSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(text = dateLabel, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
            }
            Text(
                text = memory.memoryKey.replace("_", " ").replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelMedium,
                color = RoseGoldPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = memory.value,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit memory", tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory", tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

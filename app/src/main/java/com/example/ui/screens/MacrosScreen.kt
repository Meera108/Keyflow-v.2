package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MacroItem
import com.example.data.model.TypingSettings
import com.example.data.repository.KeyActionCodec
import com.example.domain.VersionGate
import com.example.ui.theme.AmberSpeed
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.EmeraldPlay
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

@Composable
fun MacrosScreen(
    macros: List<MacroItem>,
    settings: TypingSettings,
    selectedMacroForDetail: MacroItem?,
    onOpenDetail: (MacroItem) -> Unit,
    onCloseDetail: () -> Unit,
    onPlayInTestPad: (MacroItem) -> Unit,
    onTogglePin: (MacroItem) -> Unit,
    onDuplicate: (MacroItem) -> Unit,
    onDelete: (Long) -> Unit,
    onUpdateMacro: (MacroItem) -> Unit,
    onCreateFromText: (title: String, text: String, delayMs: Long) -> Unit,
    onGoToStudio: () -> Unit,
    onSecretDeveloperTrigger: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var pinnedOnly by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val filteredMacros = remember(macros, searchQuery, pinnedOnly) {
        macros.filter { macro ->
            val matchesPin = !pinnedOnly || macro.isPinned
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                macro.title.lowercase().contains(q) ||
                macro.previewText.lowercase().contains(q)
            matchesPin && matchesQuery
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Saved Typing Macros",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "${macros.size} recorded sequences ready for instant replay",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { incoming ->
                        if (incoming.trim() == VersionGate.DEVELOPER_PANEL_SECRET_CODE) {
                            searchQuery = ""
                            onSecretDeveloperTrigger()
                        } else {
                            searchQuery = incoming
                        }
                    },
                    placeholder = { Text("Search macros…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("macros_search_input")
                )
                FilterChip(
                    selected = pinnedOnly,
                    onClick = { pinnedOnly = !pinnedOnly },
                    label = { Text("Pinned") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (pinnedOnly) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("filter_pinned_chip")
                )
            }

            if (filteredMacros.isEmpty()) {
                EmptyMacrosState(
                    hasAnyMacros = macros.isNotEmpty(),
                    onGoToStudio = onGoToStudio,
                    onCreateTextMacro = { showCreateDialog = true },
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(filteredMacros, key = { it.id }) { macro ->
                        MacroCard(
                            macro = macro,
                            settings = settings,
                            onPlay = { onPlayInTestPad(macro) },
                            onEdit = { onOpenDetail(macro) },
                            onTogglePin = { onTogglePin(macro) },
                            onDuplicate = { onDuplicate(macro) },
                            onDelete = { onDelete(macro.id) }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("create_text_macro_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = "Create macro from text")
        }
    }

    if (showCreateDialog) {
        CreateTextMacroDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { title, text, delayMs ->
                onCreateFromText(title, text, delayMs)
                showCreateDialog = false
            }
        )
    }

    if (selectedMacroForDetail != null) {
        MacroDetailDialog(
            macro = selectedMacroForDetail,
            settings = settings,
            onDismiss = onCloseDetail,
            onSave = { updated ->
                onUpdateMacro(updated)
                onCloseDetail()
            }
        )
    }
}

@Composable
private fun MacroCard(
    macro: MacroItem,
    settings: TypingSettings,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val estMs = macro.estimatedDurationMs(settings)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("macro_card_${macro.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            1.dp,
            if (macro.isPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier.testTag("pin_macro_${macro.id}")
                ) {
                    Icon(
                        imageVector = if (macro.isPinned) Icons.Default.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (macro.isPinned) "Unpin macro" else "Pin macro",
                        tint = if (macro.isPinned) AmberSpeed else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = macro.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = String.format(
                            "%d keys • Orig %.1fs • Replay ~%.1fs • Used %dx",
                            macro.keyCount,
                            macro.totalDurationMs / 1000.0,
                            estMs / 1000.0,
                            macro.usageCount
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (macro.customSpeedMultiplier != null || macro.repeatCount > 1) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = AmberSpeed.copy(alpha = 0.16f)
                    ) {
                        val badge = buildString {
                            macro.customSpeedMultiplier?.let { append("${it}x") }
                            if (macro.repeatCount > 1) {
                                if (isNotEmpty()) append(" • ")
                                append("×${macro.repeatCount}")
                            }
                        }
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberSpeed,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(12.dp)
            ) {
                Text(
                    text = macro.previewText,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPlay),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("play_macro_${macro.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Test Replay")
                }

                FilledTonalButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("edit_macro_${macro.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Inspect")
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = onDuplicate,
                    modifier = Modifier.testTag("duplicate_macro_${macro.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Duplicate macro"
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_macro_${macro.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete macro",
                        tint = CoralAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyMacrosState(
    hasAnyMacros: Boolean,
    onGoToStudio: () -> Unit,
    onCreateTextMacro: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Keyboard,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (hasAnyMacros) "No matching macros" else "No Recorded Macros Yet",
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (hasAnyMacros) {
                "Try clearing your search or pinned filter."
            } else {
                "Record live typing in the Studio or on the KeyFlow System Keyboard, or create one from text."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!hasAnyMacros) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onGoToStudio) {
                    Text("Record in Studio")
                }
                OutlinedButton(onClick = onCreateTextMacro) {
                    Text("Create from Text")
                }
            }
        }
    }
}

@Composable
private fun CreateTextMacroDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, text: String, delayMs: Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var keyDelayMs by remember { mutableIntStateOf(55) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Macro from Text") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Macro Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Text to Auto-Type") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Base Key Interval: ${keyDelayMs}ms (~${(1000 / keyDelayMs.coerceAtLeast(1))} CPS)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = keyDelayMs.toFloat(),
                    onValueChange = { keyDelayMs = it.roundToInt() },
                    valueRange = 15f..250f
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, text, keyDelayMs.toLong()) },
                enabled = text.isNotEmpty()
            ) {
                Text("Save Macro")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun MacroDetailDialog(
    macro: MacroItem,
    settings: TypingSettings,
    onDismiss: () -> Unit,
    onSave: (MacroItem) -> Unit
) {
    var title by remember { mutableStateOf(macro.title) }
    var editedText by remember { mutableStateOf(macro.previewText) }
    var replaceStepsWithEditedText by remember { mutableStateOf(false) }
    var useCustomSpeed by remember { mutableStateOf(macro.customSpeedMultiplier != null) }
    var customSpeed by remember {
        mutableStateOf(macro.customSpeedMultiplier ?: settings.speedMultiplier)
    }
    var repeatCount by remember { mutableIntStateOf(macro.repeatCount) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Inspect & Edit Macro") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Macro Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = editedText,
                    onValueChange = {
                        editedText = it
                        replaceStepsWithEditedText = (it != macro.previewText)
                    },
                    label = { Text("Typed Output Text") },
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 13.sp),
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Recorded Keystroke Timeline (${macro.actions.size} events)",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    macro.actions.take(40).forEach { step ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = step.displayLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${step.delayMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Per-macro speed override
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Custom Speed Override", style = MaterialTheme.typography.titleSmall)
                    FilterChip(
                        selected = useCustomSpeed,
                        onClick = { useCustomSpeed = !useCustomSpeed },
                        label = { Text(if (useCustomSpeed) "${customSpeed}x" else "Use Global") }
                    )
                }
                if (useCustomSpeed) {
                    Slider(
                        value = customSpeed,
                        onValueChange = { customSpeed = (it * 4f).roundToInt() / 4f },
                        valueRange = 0.25f..8.0f
                    )
                }

                // Repeat Count
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Repeat Loops", style = MaterialTheme.typography.titleSmall)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (repeatCount > 1) repeatCount-- },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) { Text("-") }
                        Text(
                            text = "${repeatCount}x",
                            style = MaterialTheme.typography.labelLarge
                        )
                        OutlinedButton(
                            onClick = { if (repeatCount < 20) repeatCount++ },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) { Text("+") }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val newActions = if (replaceStepsWithEditedText) {
                        KeyActionCodec.actionsFromPlainText(editedText, 55L)
                    } else {
                        macro.actions
                    }
                    onSave(
                        macro.copy(
                            title = title,
                            actions = newActions,
                            customSpeedMultiplier = if (useCustomSpeed) customSpeed else null,
                            repeatCount = repeatCount
                        )
                    )
                }
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

package com.example.revision.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.revision.data.model.Card
import com.example.revision.hardware.audio.CardTtsManager
import com.example.revision.ui.theme.GitHubDanger
import com.example.revision.ui.theme.GitHubPrimary
import java.util.Locale

enum class TtsReadTarget(val label: String) {
    ALL("All (Prompt + Answer + Notes)"),
    PROMPT("Prompt Only"),
    ANSWER("Answer Only"),
    NOTES("Personal Notes Only")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CardTtsControls(
    card: Card,
    ttsManager: CardTtsManager,
    modifier: Modifier = Modifier
) {
    val ttsState by ttsManager.state.collectAsState()
    var showConfigSheet by remember { mutableStateOf(false) }
    var selectedTarget by remember { mutableStateOf(TtsReadTarget.ALL) }
    var testSampleText by remember {
        mutableStateOf("Hello! This is a quick test of voice speed, pitch, and clarity.")
    }

    fun buildSections(target: TtsReadTarget): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        if (target == TtsReadTarget.ALL || target == TtsReadTarget.PROMPT) {
            list.add("Prompt" to card.prompt)
        }
        if (target == TtsReadTarget.ALL || target == TtsReadTarget.ANSWER) {
            list.add("Answer" to card.answer)
        }
        if ((target == TtsReadTarget.ALL || target == TtsReadTarget.NOTES) && !card.notes.isNullOrBlank()) {
            list.add("Personal Notes" to card.notes)
        }
        return list
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (ttsState.isSpeaking) Icons.Default.GraphicEq else Icons.Default.RecordVoiceOver,
                    contentDescription = "Read Aloud",
                    tint = if (ttsState.isSpeaking) GitHubDanger else GitHubPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (ttsState.isSpeaking) {
                            "Speaking: ${ttsState.currentSection ?: "Card"}"
                        } else {
                            "Listen (Text-to-Speech)"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${String.format(Locale.US, "%.2fx", ttsState.speechRate)} · Pitch ${String.format(Locale.US, "%.2fx", ttsState.pitch)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (ttsState.isSpeaking) {
                    Button(
                        onClick = { ttsManager.stop() },
                        colors = ButtonDefaults.buttonColors(containerColor = GitHubDanger)
                    ) {
                        Icon(Icons.Default.Stop, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop")
                    }
                } else {
                    Button(
                        onClick = { showConfigSheet = true },
                        enabled = ttsState.isReady
                    ) {
                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play")
                    }
                }
                OutlinedButton(onClick = { showConfigSheet = true }) {
                    Icon(Icons.Default.Tune, contentDescription = "TTS Settings", modifier = Modifier.size(16.dp))
                }
            }
        }
    }

    if (showConfigSheet) {
        ModalBottomSheet(onDismissRequest = { showConfigSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Text-to-Speech Reader",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { ttsManager.openSystemTtsSettings() }) {
                        Icon(Icons.Default.Settings, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Phone TTS Settings")
                    }
                }

                // What to speak
                Text("Read Section", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TtsReadTarget.entries.forEach { target ->
                        val enabled = target != TtsReadTarget.NOTES || !card.notes.isNullOrBlank()
                        FilterChip(
                            selected = selectedTarget == target,
                            enabled = enabled,
                            onClick = { selectedTarget = target },
                            label = { Text(target.label) }
                        )
                    }
                }

                // Speed presets + Slider
                Text(
                    text = "Voice Speed: ${String.format(Locale.US, "%.2fx", ttsState.speechRate)}",
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { rate ->
                        FilterChip(
                            selected = kotlin.math.abs(ttsState.speechRate - rate) < 0.05f,
                            onClick = { ttsManager.setSpeechRate(rate) },
                            label = { Text("${rate}x") }
                        )
                    }
                }
                Slider(
                    value = ttsState.speechRate,
                    onValueChange = { ttsManager.setSpeechRate(it) },
                    valueRange = 0.5f..2.5f
                )

                // Pitch Slider
                Text(
                    text = "Voice Pitch: ${String.format(Locale.US, "%.2fx", ttsState.pitch)}",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = ttsState.pitch,
                    onValueChange = { ttsManager.setPitch(it) },
                    valueRange = 0.5f..1.8f
                )

                // Engine Selector (if multiple installed)
                if (ttsState.engines.size > 1) {
                    var engineMenuOpen by remember { mutableStateOf(false) }
                    val activeEngineLabel = ttsState.engines
                        .firstOrNull { it.name == ttsState.selectedEngine }?.label
                        ?: ttsState.selectedEngine ?: "Default Engine"
                    Box {
                        OutlinedButton(
                            onClick = { engineMenuOpen = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Engine: $activeEngineLabel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(expanded = engineMenuOpen, onDismissRequest = { engineMenuOpen = false }) {
                            ttsState.engines.forEach { eng ->
                                DropdownMenuItem(
                                    text = { Text(eng.label) },
                                    onClick = {
                                        engineMenuOpen = false
                                        ttsManager.initEngine(eng.name)
                                    }
                                )
                            }
                        }
                    }
                }

                // Voice Selector (searchable, all installed + available voices)
                if (ttsState.voices.isNotEmpty()) {
                    var voiceDialogOpen by remember { mutableStateOf(false) }
                    val activeVoice = ttsState.voices.firstOrNull { it.name == ttsState.selectedVoiceName }
                    val voiceLabel = activeVoice?.let { CardTtsManager.formatVoiceLabel(it) } ?: "System Default Voice"
                    OutlinedButton(
                        onClick = { voiceDialogOpen = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Voice: $voiceLabel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    if (voiceDialogOpen) {
                        var searchQuery by remember { mutableStateOf("") }
                        var installedOnly by remember { mutableStateOf(true) }
                        val filteredVoices = remember(ttsState.voices, searchQuery, installedOnly) {
                            ttsState.voices.filter { v ->
                                val matchesInstall = !installedOnly || CardTtsManager.isVoiceInstalled(v)
                                val label = CardTtsManager.formatVoiceLabel(v)
                                val matchesQuery = searchQuery.isBlank() ||
                                    label.contains(searchQuery, ignoreCase = true) ||
                                    v.name.contains(searchQuery, ignoreCase = true)
                                matchesInstall && matchesQuery
                            }
                        }
                        AlertDialog(
                            onDismissRequest = { voiceDialogOpen = false },
                            title = { Text("Select Voice (${filteredVoices.size})") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        label = { Text("Search language or voice") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = installedOnly,
                                            onClick = { installedOnly = true },
                                            label = { Text("Installed Ready") }
                                        )
                                        FilterChip(
                                            selected = !installedOnly,
                                            onClick = { installedOnly = false },
                                            label = { Text("All (${ttsState.voices.size})") }
                                        )
                                    }
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 320.dp)
                                    ) {
                                        items(filteredVoices, key = { it.name }) { voice ->
                                            val isSelected = voice.name == ttsState.selectedVoiceName
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        ttsManager.selectVoice(voice.name)
                                                        voiceDialogOpen = false
                                                    }
                                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = CardTtsManager.formatVoiceLabel(voice),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) GitHubPrimary else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (isSelected) {
                                                    Icon(Icons.Default.Check, null, tint = GitHubPrimary, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            HorizontalDivider()
                                        }
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { voiceDialogOpen = false }) { Text("Close") }
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = testSampleText,
                    onValueChange = { testSampleText = it },
                    label = { Text("Test Voice Text (editable)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )

                ttsState.error?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (ttsState.isSpeaking) {
                        OutlinedButton(
                            onClick = { ttsManager.stop() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Stop, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop")
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                val sample = testSampleText.ifBlank { "Testing voice." }
                                ttsManager.speakSections(listOf("Voice Test" to sample))
                            },
                            enabled = ttsState.isReady,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.GraphicEq, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test Voice")
                        }
                    }
                    Button(
                        onClick = {
                            ttsManager.speakSections(buildSections(selectedTarget))
                            showConfigSheet = false
                        },
                        enabled = ttsState.isReady,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Start Speaking", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

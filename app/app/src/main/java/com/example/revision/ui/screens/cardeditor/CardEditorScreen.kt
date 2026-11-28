package com.example.revision.ui.screens.cardeditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.ui.Alignment
import com.example.revision.ui.components.CardStudyViewer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.revision.data.model.AudioNote
import com.example.revision.data.model.Card
import com.example.revision.data.model.NumericalAnswer
import com.example.revision.data.model.SchemaConstants
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CardEditorScreen(
    card: Card,
    audioDir: File,
    onSave: (Card) -> Unit,
    onSaveAudioNote: (AudioNote) -> Unit,
    onDeleteAudioNote: (String) -> Unit,
    onBack: () -> Unit
) {
    var title by remember(card.id) { mutableStateOf(card.title) }
    var subject by remember(card.id) { mutableStateOf(card.subject) }
    var topicPathStr by remember(card.id) { mutableStateOf(card.effectiveTopicPath().joinToString(" / ")) }
    val selectedTypes = remember(card.id) {
        mutableStateListOf<String>().apply { addAll(card.effectiveTypes()) }
    }
    var reviewStatus by remember(card.id) { mutableStateOf(card.reviewStatus) }
    var language by remember(card.id) { mutableStateOf(card.language ?: "") }
    var prompt by remember(card.id) { mutableStateOf(card.prompt) }
    var optionsText by remember(card.id) { mutableStateOf(card.options.orEmpty().joinToString("\n")) }
    var correctOptionsText by remember(card.id) { mutableStateOf(card.correctOptions.orEmpty().joinToString(", ")) }
    var natValue by remember(card.id) { mutableStateOf(card.numericalAnswer?.value?.toString() ?: "") }
    var natMin by remember(card.id) { mutableStateOf(card.numericalAnswer?.min?.toString() ?: "") }
    var natMax by remember(card.id) { mutableStateOf(card.numericalAnswer?.max?.toString() ?: "") }
    var natUnit by remember(card.id) { mutableStateOf(card.numericalAnswer?.unit ?: "") }
    var answer by remember(card.id) { mutableStateOf(card.answer) }
    var studyNotes by remember(card.id) { mutableStateOf(card.studyNotes ?: "") }
    var obsidianRef by remember(card.id) { mutableStateOf(card.obsidianRef ?: "") }
    var notes by remember(card.id) { mutableStateOf(card.notes ?: "") }
    var tagsText by remember(card.id) { mutableStateOf(card.tags.joinToString(", ")) }
    var examRefsText by remember(card.id) { mutableStateOf(card.examRefs.orEmpty().joinToString(", ")) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isPreviewMode by remember { mutableStateOf(false) }
    val isDark = isSystemInDarkTheme()

    fun buildPreviewCard(): Card {
        val activeTypes = selectedTypes.ifEmpty { listOf("conceptual") }
        val parsedTopicPath = topicPathStr.split("/").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("General") }
        val hasMcqOrMsq = "mcq" in activeTypes || "msq" in activeTypes
        return card.copy(
            title = title.ifBlank { "Untitled Card" },
            subject = subject.ifBlank { "General" },
            category = parsedTopicPath.last(),
            topicPath = parsedTopicPath,
            type = activeTypes.first(),
            types = if (activeTypes.size > 1) activeTypes.toList() else null,
            reviewStatus = reviewStatus,
            language = language.trim().ifBlank { null },
            prompt = prompt.ifBlank { "_Empty prompt_" },
            options = optionsText.lines().map { it.trim() }.filter { it.isNotEmpty() }.takeIf { hasMcqOrMsq },
            correctOptions = correctOptionsText.split(",").mapNotNull { it.trim().toIntOrNull() }.distinct().takeIf { hasMcqOrMsq },
            numericalAnswer = if ("nat" in activeTypes) NumericalAnswer(natValue.toDoubleOrNull(), natMin.toDoubleOrNull(), natMax.toDoubleOrNull(), natUnit.trim().ifBlank { null }) else null,
            answer = answer.ifBlank { "_Empty answer_" },
            studyNotes = studyNotes.trim().ifBlank { null },
            obsidianRef = obsidianRef.trim().ifBlank { null },
            notes = notes.trim().ifBlank { null },
            tags = SchemaConstants.normalizeTags(tagsText.split(",", " ").map { it.trim() }.filter { it.isNotEmpty() })
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (card.title.isBlank()) "New Card" else "Edit Card") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { isPreviewMode = !isPreviewMode }) {
                        Icon(
                            imageVector = if (isPreviewMode) Icons.Default.Edit else Icons.Default.Visibility,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isPreviewMode) "Raw MD" else "Preview")
                    }
                    TextButton(onClick = {
                        if (title.isBlank() || prompt.isBlank() || answer.isBlank()) {
                            validationError = "Title, Prompt, and Answer are required."
                            return@TextButton
                        }
                        val parsedTopicPath = topicPathStr.split("/")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .ifEmpty { listOf("General") }
                        val activeTypes = selectedTypes.ifEmpty { listOf("conceptual") }
                        val hasMcqOrMsq = "mcq" in activeTypes || "msq" in activeTypes
                        val hasNat = "nat" in activeTypes
                        val parsedOptions = optionsText.lines()
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .takeIf { hasMcqOrMsq }
                        val parsedCorrect = correctOptionsText.split(",")
                            .mapNotNull { it.trim().toIntOrNull() }
                            .distinct()
                            .takeIf { hasMcqOrMsq }
                        val parsedNat = if (hasNat) {
                            NumericalAnswer(
                                value = natValue.toDoubleOrNull(),
                                min = natMin.toDoubleOrNull(),
                                max = natMax.toDoubleOrNull(),
                                unit = natUnit.trim().ifBlank { null }
                            )
                        } else null
                        val parsedTags = SchemaConstants.normalizeTags(
                            tagsText.split(",", " ").map { it.trim() }.filter { it.isNotEmpty() }
                        )
                        val parsedExams = examRefsText.split(",")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                            .ifEmpty { null }

                        onSave(
                            card.copy(
                                title = title.trim(),
                                subject = subject.trim().ifBlank { "General" },
                                category = parsedTopicPath.last(),
                                topicPath = parsedTopicPath,
                                type = activeTypes.first(),
                                types = if (activeTypes.size > 1) activeTypes.toList() else null,
                                reviewStatus = reviewStatus,
                                language = language.trim().ifBlank { null },
                                prompt = prompt.trim(),
                                options = parsedOptions,
                                correctOptions = parsedCorrect,
                                numericalAnswer = parsedNat,
                                answer = answer.trim(),
                                studyNotes = studyNotes.trim().ifBlank { null },
                                obsidianRef = obsidianRef.trim().ifBlank { null },
                                notes = notes.trim().ifBlank { null },
                                tags = parsedTags,
                                examRefs = parsedExams
                            )
                        )
                        onBack()
                    }) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { paddingValues ->
        if (isPreviewMode) {
            androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
                CardStudyViewer(
                    card = buildPreviewCard(),
                    isDarkTheme = isDark,
                    audioDir = audioDir,
                    onIntervalSelected = {},
                    onInteractionChecked = {},
                    onSaveAudioNote = onSaveAudioNote,
                    onDeleteAudioNote = onDeleteAudioNote
                )
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            validationError?.let { err ->
                item {
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title *") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Subject") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = topicPathStr,
                        onValueChange = { topicPathStr = it },
                        label = { Text("Topic Path (A / B / C)") },
                        modifier = Modifier.weight(1.4f)
                    )
                }
            }
            item {
                Text("Card Types (combine 1 or more)", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SchemaConstants.VALID_CARD_TYPES.forEach { t ->
                        val active = t in selectedTypes
                        FilterChip(
                            selected = active,
                            onClick = {
                                if (active) {
                                    if (selectedTypes.size > 1) selectedTypes.remove(t)
                                } else {
                                    selectedTypes.add(t)
                                }
                            },
                            label = { Text((if (active) "✓ " else "+ ") + t) }
                        )
                    }
                }
            }
            item {
                Text("Review Status", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("draft", "verified", "flagged").forEach { s ->
                        FilterChip(selected = reviewStatus == s, onClick = { reviewStatus = s }, label = { Text(s) })
                    }
                }
            }
            if ("coding" in selectedTypes || "code_analysis" in selectedTypes) {
                item {
                    OutlinedTextField(
                        value = language,
                        onValueChange = { language = it },
                        label = { Text("Language (e.g. python, kotlin, c)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Prompt (Markdown / LaTeX / {{c1::cloze}}) *") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
            }
            if ("mcq" in selectedTypes || "msq" in selectedTypes) {
                item {
                    OutlinedTextField(
                        value = optionsText,
                        onValueChange = { optionsText = it },
                        label = { Text("Options (one per line)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                }
                item {
                    OutlinedTextField(
                        value = correctOptionsText,
                        onValueChange = { correctOptionsText = it },
                        label = { Text("Correct Option Indices (0-based, comma-separated)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if ("nat" in selectedTypes) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = natValue, onValueChange = { natValue = it }, label = { Text("Value") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = natMin, onValueChange = { natMin = it }, label = { Text("Min") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = natMax, onValueChange = { natMax = it }, label = { Text("Max") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = natUnit, onValueChange = { natUnit = it }, label = { Text("Unit") }, modifier = Modifier.weight(1f))
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = answer,
                    onValueChange = { answer = it },
                    label = { Text("Answer (Markdown / LaTeX) *") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
            }
            item {
                OutlinedTextField(
                    value = studyNotes,
                    onValueChange = { studyNotes = it },
                    label = { Text("Detailed Study Notes / Theory (Markdown, Mermaid, Obsidian)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4
                )
            }
            item {
                OutlinedTextField(
                    value = obsidianRef,
                    onValueChange = { obsidianRef = it },
                    label = { Text("Obsidian Vault Ref (e.g. Computer Networks/ARP.md)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Personal Notes") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tagsText,
                        onValueChange = { tagsText = it },
                        label = { Text("Tags (#tag1, #tag2)") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = examRefsText,
                        onValueChange = { examRefsText = it },
                        label = { Text("Exam Refs") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                CardVoiceNotesSection(
                    cardId = card.id,
                    audioNotes = card.audioNotes.orEmpty(),
                    audioDir = audioDir,
                    onSaveAudioNote = onSaveAudioNote,
                    onDeleteAudioNote = onDeleteAudioNote
                )
            }
            item { Spacer(modifier = Modifier.width(1.dp)) }
        }
    }
}

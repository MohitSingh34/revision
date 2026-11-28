package com.example.revision.ui.components

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.IconButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.revision.hardware.audio.CardTtsManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.revision.data.model.AudioNote
import com.example.revision.data.model.Card
import com.example.revision.domain.spacedrepetition.SpacedRepetitionEngine
import com.example.revision.ui.screens.cardeditor.CardVoiceNotesSection
import com.example.revision.ui.theme.GitHubDanger
import com.example.revision.ui.theme.GitHubPrimary
import com.example.revision.ui.theme.GitHubSuccess
import com.example.revision.ui.theme.GitHubWarning
import java.io.File
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardStudyViewer(
    card: Card,
    isDarkTheme: Boolean,
    audioDir: File,
    onIntervalSelected: (Int) -> Unit,
    onInteractionChecked: (Boolean) -> Unit,
    onMarkCompleted: (Int?) -> Unit = {},
    onSaveAudioNote: (AudioNote) -> Unit,
    onDeleteAudioNote: (String) -> Unit
) {
    var showAnswer by remember(card.id) { mutableStateOf(false) }
    var selectedMcqIndex by remember(card.id) { mutableStateOf<Int?>(null) }
    val selectedMsqIndices = remember(card.id) { mutableStateListOf<Int>() }
    var msqChecked by remember(card.id) { mutableStateOf(false) }

    var natInput by remember(card.id) { mutableStateOf("") }
    var natChecked by remember(card.id) { mutableStateOf<Boolean?>(null) }

    val revealedClozes = remember(card.id) { mutableStateListOf<Int>() }
    val activeTypes = remember(card.id, card.type, card.types) { card.effectiveTypes() }
    var zoomedDiagram by remember(card.id) { mutableStateOf<Pair<String, String>?>(null) }
    val context = LocalContext.current
    val ttsManager = remember(context) { CardTtsManager(context) }

    LaunchedEffect(card.id) {
        ttsManager.stop()
    }
    DisposableEffect(ttsManager) {
        onDispose { ttsManager.shutdown() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // Breadcrumb & Badges
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = card.subject + " / " + card.effectiveTopicPath().joinToString(" / "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                activeTypes.forEach { t ->
                    BadgePill(t.uppercase(), GitHubPrimary)
                }
                val statusColor = when (card.reviewStatus) {
                    "verified" -> GitHubSuccess
                    "flagged" -> GitHubDanger
                    else -> GitHubWarning
                }
                BadgePill(card.reviewStatus.uppercase(), statusColor)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = card.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(10.dp))
        CardTtsControls(card = card, ttsManager = ttsManager)
        Spacer(modifier = Modifier.height(10.dp))

        // Prompt rendering (Cloze interactive or Markdown/MathJax)
        if ("cloze" in activeTypes) {
            ClozePromptView(
                prompt = card.prompt,
                revealedIndices = revealedClozes,
                onRevealIndex = { idx -> if (idx !in revealedClozes) revealedClozes.add(idx) },
                onRevealAll = {
                    val matches = Regex("\\{\\{c\\d+::([^}]+)\\}\\}").findAll(card.prompt).count()
                    for (i in 0 until matches) {
                        if (i !in revealedClozes) revealedClozes.add(i)
                    }
                    showAnswer = true
                }
            )
        } else {
            MarkdownWebView(
                markdown = card.prompt,
                isDark = isDarkTheme,
                onOpenZoom = { t, rawHtml -> zoomedDiagram = t to "RAW_HTML:$rawHtml" }
            )
        }

        // Interactive MCQ / MSQ / NAT (any combination can render together)
        if ("mcq" in activeTypes && "msq" !in activeTypes) {
            val options = card.options.orEmpty()
            val correctSet = card.correctOptions.orEmpty().toSet()
            Spacer(modifier = Modifier.height(12.dp))
            options.forEachIndexed { idx, opt ->
                val isSelected = selectedMcqIndex == idx
                val isCorrect = idx in correctSet
                val borderColor = when {
                    selectedMcqIndex == null -> MaterialTheme.colorScheme.outline
                    isCorrect -> GitHubSuccess
                    isSelected && !isCorrect -> GitHubDanger
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                }
                val bgColor = when {
                    selectedMcqIndex == null -> MaterialTheme.colorScheme.surface
                    isCorrect -> GitHubSuccess.copy(alpha = 0.14f)
                    isSelected && !isCorrect -> GitHubDanger.copy(alpha = 0.14f)
                    else -> MaterialTheme.colorScheme.surface
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable(enabled = selectedMcqIndex == null) {
                            selectedMcqIndex = idx
                            showAnswer = true
                            onInteractionChecked(idx in correctSet)
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = bgColor,
                    border = BorderStroke(1.5.dp, borderColor)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${('A' + idx)}.",
                            fontWeight = FontWeight.Bold,
                            color = borderColor,
                            modifier = Modifier.width(28.dp)
                        )
                        Text(
                            text = opt,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (selectedMcqIndex != null && isCorrect) {
                            Icon(Icons.Default.CheckCircle, null, tint = GitHubSuccess, modifier = Modifier.size(18.dp))
                        } else if (selectedMcqIndex != null && isSelected && !isCorrect) {
                            Icon(Icons.Default.Close, null, tint = GitHubDanger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        if ("msq" in activeTypes) {
            val options = card.options.orEmpty()
            val correctSet = card.correctOptions.orEmpty().toSet()
            Spacer(modifier = Modifier.height(12.dp))
            options.forEachIndexed { idx, opt ->
                val checked = idx in selectedMsqIndices
                val isCorrect = idx in correctSet
                val borderColor = when {
                    !msqChecked -> MaterialTheme.colorScheme.outline
                    isCorrect -> GitHubSuccess
                    checked && !isCorrect -> GitHubDanger
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable(enabled = !msqChecked) {
                            if (checked) selectedMsqIndices.remove(idx) else selectedMsqIndices.add(idx)
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, borderColor)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                if (!msqChecked) {
                                    if (checked) selectedMsqIndices.remove(idx) else selectedMsqIndices.add(idx)
                                }
                            }
                        )
                        Text(opt, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                }
            }
            if (!msqChecked) {
                Button(
                    onClick = {
                        msqChecked = true
                        showAnswer = true
                        onInteractionChecked(selectedMsqIndices.toSet() == correctSet)
                    },
                    enabled = selectedMsqIndices.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) {
                    Text("Check Answer")
                }
            }
        }

        if ("nat" in activeTypes) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = natInput,
                    onValueChange = { natInput = it },
                    label = {
                        val unit = card.numericalAnswer?.unit
                        Text(if (unit.isNullOrBlank()) "Numerical Answer" else "Answer ($unit)")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val parsed = natInput.trim().toDoubleOrNull()
                        val na = card.numericalAnswer
                        val ok = if (parsed != null && na != null) {
                            when {
                                na.min != null && na.max != null -> parsed in na.min..na.max
                                na.value != null -> abs(parsed - na.value) <= 1e-4
                                else -> false
                            }
                        } else false
                        natChecked = ok
                        showAnswer = true
                        onInteractionChecked(ok)
                    },
                    enabled = natInput.isNotBlank()
                ) {
                    Text("Check")
                }
            }
            natChecked?.let { isOk ->
                Text(
                    text = if (isOk) "Correct!" else "Incorrect — check the solution below.",
                    color = if (isOk) GitHubSuccess else GitHubDanger,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        // Reveal Answer Button
        if (!showAnswer) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { showAnswer = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reveal Answer")
            }
        }

        // Detailed Study Notes & Diagrams (always readable even before revealing quick answer)
        if (!card.studyNotes.isNullOrBlank() || !card.diagrams.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, GitHubPrimary.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Detailed Study Notes & Diagrams",
                            style = MaterialTheme.typography.labelLarge,
                            color = GitHubPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        card.obsidianRef?.takeIf { it.isNotBlank() }?.let { ref ->
                            BadgePill("Obsidian: $ref", GitHubPrimary)
                        }
                    }
                    if (!card.studyNotes.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        MarkdownWebView(
                            markdown = card.studyNotes,
                            isDark = isDarkTheme,
                            onOpenZoom = { t, rawHtml -> zoomedDiagram = t to "RAW_HTML:$rawHtml" }
                        )
                    }
                    card.diagrams.orEmpty().forEach { diag ->
                        Spacer(modifier = Modifier.height(10.dp))
                        val relFile = diag.file?.trim()
                        val localDiagFile = relFile?.let {
                            File(File(audioDir.parentFile ?: audioDir, "diagrams"), File(it).name)
                        }
                        val fileText = remember(relFile, localDiagFile) {
                            if (relFile == null) null
                            else if (localDiagFile != null && localDiagFile.exists()) {
                                runCatching { localDiagFile.readText() }.getOrNull()
                            } else {
                                runCatching {
                                    context.assets.open(relFile.removePrefix("assets/")).bufferedReader().use { it.readText() }
                                }.getOrNull()
                            }
                        }

                        val diagMd = remember(diag, fileText) {
                            when {
                                diag.kind == "mermaid" && !diag.source.isNullOrBlank() -> "```mermaid\n${diag.source}\n```"
                                !diag.source.isNullOrBlank() -> "```${diag.kind}\n${diag.source}\n```"
                                !fileText.isNullOrBlank() -> "```${diag.kind}\n$fileText\n```"
                                relFile != null -> "Asset: `$relFile`"
                                else -> ""
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${diag.title} (${diag.kind.uppercase()})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (diagMd.isNotBlank()) {
                                TextButton(onClick = { zoomedDiagram = diag.title to diagMd }) {
                                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoom", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Zoom", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        if (diagMd.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { zoomedDiagram = diag.title to diagMd }
                            ) {
                                MarkdownWebView(
                                    markdown = diagMd,
                                    isDark = isDarkTheme,
                                    onOpenZoom = { _, _ -> zoomedDiagram = diag.title to diagMd }
                                )
                            }
                        }
                        diag.caption?.takeIf { it.isNotBlank() }?.let { cap ->
                            Text(cap, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Answer + Personal Notes + Retention Intervals
        AnimatedVisibility(
            visible = showAnswer,
            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn()
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Answer",
                            style = MaterialTheme.typography.labelLarge,
                            color = GitHubSuccess,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        MarkdownWebView(
                            markdown = card.answer,
                            isDark = isDarkTheme
                        )
                    }
                }

                if (!card.notes.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = GitHubWarning.copy(alpha = 0.12f)),
                        border = BorderStroke(1.dp, GitHubWarning.copy(alpha = 0.5f))
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.Lightbulb, null, tint = GitHubWarning, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Personal Notes", style = MaterialTheme.typography.labelMedium, color = GitHubWarning, fontWeight = FontWeight.Bold)
                                Text(card.notes, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Next Review Interval",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                // All 11 allowed retention intervals
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpacedRepetitionEngine.ALLOWED_INTERVALS.forEach { interval ->
                        val chipColor = when {
                            interval <= 5 -> GitHubWarning
                            interval <= 30 -> GitHubPrimary
                            else -> GitHubSuccess
                        }
                        OutlinedButton(
                            onClick = { onIntervalSelected(interval) },
                            border = BorderStroke(1.dp, chipColor.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = chipColor),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("${interval}d", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Tags & Exam Refs
        if (card.tags.isNotEmpty() || !card.examRefs.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                card.tags.forEach { tag ->
                    AssistChip(onClick = {}, label = { Text(tag, style = MaterialTheme.typography.labelSmall) })
                }
                card.examRefs.orEmpty().forEach { ref ->
                    AssistChip(onClick = {}, label = { Text(ref, style = MaterialTheme.typography.labelSmall) })
                }
            }
        }

        // Separate Mark Completed Card (BTTH 6-Tier Cultivation Ladder: 1, 3, 7, 15, 30, 90)
        Spacer(modifier = Modifier.height(14.dp))
        val isActiveCompleted = SpacedRepetitionEngine.isCompleted(card)
        val isInBacklog = SpacedRepetitionEngine.isInBacklog(card)
        val currentRealm = SpacedRepetitionEngine.cardRealm(card)
        var selectedInitialDays by remember(card.id) {
            mutableStateOf(
                SpacedRepetitionEngine.COMPLETION_LADDER.firstOrNull {
                    it >= (card.retention.completionStepDays ?: card.retention.intervalDays)
                } ?: 1
            )
        }
        val nextCompletionDays = SpacedRepetitionEngine.nextCompletionDays(card, selectedInitialDays)
        val nextRealm = SpacedRepetitionEngine.realmForDays(nextCompletionDays)
        val realmColor = Color(currentRealm.colorHex)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = when {
                    isInBacklog -> GitHubDanger.copy(alpha = 0.10f)
                    isActiveCompleted -> realmColor.copy(alpha = 0.12f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                }
            ),
            border = BorderStroke(
                1.dp,
                when {
                    isInBacklog -> GitHubDanger.copy(alpha = 0.6f)
                    isActiveCompleted -> realmColor.copy(alpha = 0.65f)
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                }
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = when {
                        isInBacklog -> "Backlog Frozen · Clear ${nextRealm.title} (${nextCompletionDays}d)"
                        isActiveCompleted -> "${currentRealm.chinese} · ${currentRealm.title} (${card.retention.completionStepDays ?: card.retention.intervalDays}d)"
                        else -> "Cultivation Realm: Mortal"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        isInBacklog -> GitHubDanger
                        isActiveCompleted -> realmColor
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        isInBacklog -> "Due review missed — frozen until backlog review is completed (does not promote yet)."
                        currentRealm.minDays >= 90 -> "Peak Saint Realm (90d) held! Keep reviewing before expiry."
                        isActiveCompleted -> "Mark again before window ends to ascend to ${nextRealm.title} (${nextCompletionDays}d)"
                        else -> "Spark (1d) → Spirit (3d) → Huang (7d) → Ancestor (15d) → Venerate (30d) → Saint (90d)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isActiveCompleted && !isInBacklog) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SpacedRepetitionEngine.COMPLETION_LADDER.forEach { days ->
                            val selected = selectedInitialDays == days
                            val chipRealm = SpacedRepetitionEngine.realmForDays(days)
                            OutlinedButton(
                                onClick = { selectedInitialDays = days },
                                border = BorderStroke(1.dp, if (selected) GitHubSuccess else MaterialTheme.colorScheme.outline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (selected) GitHubSuccess.copy(alpha = 0.18f) else Color.Transparent,
                                    contentColor = if (selected) GitHubSuccess else MaterialTheme.colorScheme.onSurface
                                ),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("${chipRealm.title} (${days}d)", fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onMarkCompleted(if (isActiveCompleted || isInBacklog) null else selectedInitialDays) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isInBacklog) GitHubWarning else if (isActiveCompleted) realmColor else GitHubSuccess,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            isInBacklog -> "Clear Backlog · ${nextRealm.title} (${nextCompletionDays}d)"
                            isActiveCompleted -> "Mark Completed · ${nextRealm.title} (${nextCompletionDays}d)"
                            else -> "Mark Completed · ${nextRealm.title} (${selectedInitialDays}d)"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Non-blocking Per-Card Voice Notes & Seekbar Editor
        Spacer(modifier = Modifier.height(14.dp))
        CardVoiceNotesSection(
            cardId = card.id,
            audioNotes = card.audioNotes.orEmpty(),
            audioDir = audioDir,
            onSaveAudioNote = onSaveAudioNote,
            onDeleteAudioNote = onDeleteAudioNote
        )

        // Bottom Per-Card Time Spent & Study Sessions
        Spacer(modifier = Modifier.height(14.dp))
        val totalTimeMs = SpacedRepetitionEngine.totalTimeSpentMs(card)
        val lineCount = remember(card.id, card.prompt, card.answer, card.studyNotes, card.notes) {
            SpacedRepetitionEngine.countCardLines(card)
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Time Spent: ${SpacedRepetitionEngine.formatDuration(totalTimeMs)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$lineCount lines · ${card.studySessions.size} sessions",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (card.firstOpenedAt != null) {
                    Text(
                        text = "First opened: ${card.firstOpenedAt.take(10)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                if (card.studySessions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    card.studySessions.takeLast(5).reversed().forEachIndexed { idx, session ->
                        val speedTag = if (session.countedForSpeed) "used for speed" else "≤3m, not in speed"
                        Text(
                            text = "• ${session.recordedAt.take(16).replace("T", " ")} — ${SpacedRepetitionEngine.formatDuration(session.durationMs)} ($speedTag)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    zoomedDiagram?.let { (diagTitle, diagPayload) ->
        Dialog(
            onDismissRequest = { zoomedDiagram = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .fillMaxHeight(0.86f),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                var zoomWebView by remember { mutableStateOf<WebView?>(null) }
                Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(diagTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Pinch to zoom, drag to pan, or use - / +", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { zoomWebView?.zoomOut() }) { Text("−") }
                            TextButton(onClick = { zoomWebView?.zoomIn() }) { Text("+") }
                            IconButton(onClick = { zoomedDiagram = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Close Zoom")
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val html = remember(diagPayload, isDarkTheme) {
                        if (diagPayload.startsWith("RAW_HTML:")) {
                            val inner = diagPayload.removePrefix("RAW_HTML:")
                            val bg = if (isDarkTheme) "#0D1117" else "#FFFFFF"
                            val fg = if (isDarkTheme) "#E6EDF3" else "#1E293B"
                            """
                            <!DOCTYPE html>
                            <html>
                            <head>
                              <meta name="viewport" content="width=device-width, initial-scale=1.0, minimum-scale=0.5, maximum-scale=10.0, user-scalable=yes">
                              <style>
                                body { margin: 8px; background: $bg; color: $fg; font-family: sans-serif; }
                                svg, img { max-width: none !important; width: 100%; height: auto; }
                                .mermaid svg { min-width: 600px; }
                              </style>
                            </head>
                            <body>$inner</body>
                            </html>
                            """.trimIndent()
                        } else {
                            MarkdownHtmlBuilder.toHtml(diagPayload, isDarkTheme)
                        }
                    }
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.setSupportZoom(true)
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                setBackgroundColor(
                                    if (isDarkTheme) android.graphics.Color.parseColor("#0D1117")
                                    else android.graphics.Color.WHITE
                                )
                                loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                                zoomWebView = this
                            }
                        },
                        update = { wv ->
                            zoomWebView = wv
                            wv.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun ClozePromptView(
    prompt: String,
    revealedIndices: List<Int>,
    onRevealIndex: (Int) -> Unit,
    onRevealAll: () -> Unit
) {
    val regex = remember { Regex("\\{\\{c\\d+::([^}]+)\\}\\}") }
    val matches = remember(prompt) { regex.findAll(prompt).toList() }

    Column {
        var lastIndex = 0
        val parts = mutableListOf<Pair<Boolean, String>>() // isBlank -> text
        matches.forEach { m ->
            if (m.range.first > lastIndex) {
                parts.add(false to prompt.substring(lastIndex, m.range.first))
            }
            parts.add(true to m.groupValues[1])
            lastIndex = m.range.last + 1
        }
        if (lastIndex < prompt.length) {
            parts.add(false to prompt.substring(lastIndex))
        }

        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            var blankCounter = 0
            parts.forEach { (isBlank, text) ->
                if (!isBlank) {
                    Text(text, style = MaterialTheme.typography.bodyLarge)
                } else {
                    val idx = blankCounter++
                    val revealed = idx in revealedIndices
                    Surface(
                        modifier = Modifier.clickable { onRevealIndex(idx) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (revealed) GitHubSuccess.copy(alpha = 0.2f) else GitHubPrimary.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, if (revealed) GitHubSuccess else GitHubPrimary)
                    ) {
                        Text(
                            text = if (revealed) text else " [ ... ] ",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (revealed) GitHubSuccess else GitHubPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = onRevealAll) {
            Text("Reveal All Blanks")
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun MarkdownWebView(
    markdown: String,
    isDark: Boolean,
    onOpenZoom: ((String, String) -> Unit)? = null
) {
    val html = remember(markdown, isDark) { MarkdownHtmlBuilder.toHtml(markdown, isDark) }
    AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                if (onOpenZoom != null) {
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun openZoom(title: String, rawHtml: String) {
                                post { onOpenZoom(title, rawHtml) }
                            }
                        },
                        "AndroidDiagramBridge"
                    )
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                }
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        }
    )
}

@Composable
private fun BadgePill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(text = text, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

package com.example.revision.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.revision.data.saf.DownloadsSaver
import com.example.revision.ui.theme.GitHubPrimary
import com.example.revision.ui.theme.GitHubSuccess
import com.example.revision.ui.theme.GitHubWarning
import kotlinx.coroutines.launch

private val AI_GENERATION_PROMPT = """
Read the attached AGENTS.md, research.md, and cards-db.schema.json (schema_version "1.2.0") carefully.
Generate high-retention study notes and Q&A cards from my attached notes/PDFs/videos as valid JSON matching cards-db.schema.json.

Strict rules (Current Database Standard):
1. Root object: schema_version ("1.2.0"), exported_at (UTC ISO-8601), allowed_intervals_days ([1,2,3,4,5,7,15,30,90,180,360]), profiles, decks, cards.
2. Give my profile a clean slug id (e.g. "mohit") and deck id (e.g. "subject-slug").
3. Organize cards into nested hierarchies using topic_path (e.g. ["Chapter 1", "Topic", "Subtopic"]) and set category to the leaf segment.
4. Bundled Card Structure (2 cards per topic — do NOT split 1 question per card):
   a) Concepts & Visuals Card (type: "study_note"): Populate study_notes with Obsidian callouts (> [!ABSTRACT] Core Idea, > [!TIP], > [!WARNING]), comparison tables, LaTeX (${'$'}...${'$'}), vertical-only Mermaid diagrams (flowchart TD / sequenceDiagram / stateDiagram-v2 — NEVER horizontal LR or mindmap), obsidian_ref, and diagrams ([{id, kind: "mermaid|excalidraw|cnvs|svg|image", title, source?, file?, caption?}]).
   b) Comprehensive Q&A Bank Card (type: "conceptual"): Bundle 10–15+ deep exam, technical-interview, and system-design questions and answers for that topic in one card. Explain every newly introduced technical term inline.
5. NEVER generate "mcq" or "msq" cards. Supported types: "study_note", "conceptual", "code_analysis", "coding", "nat", "cloze".
6. All tags must be lowercase #tag matching ^#[a-z0-9][a-z0-9-_]*$.
7. Set review_status to "draft", edited_by_user to false, and omit retention (or use default interval_days: 1, status: "new", review_count: 0). Completion cultivation ladder uses [1, 3, 7, 15, 30, 90] (Spark -> Spirit -> Huang -> Ancestor -> Venerate -> Saint) at >=90% subject coverage.
8. Merge via `python3 scripts/db_tool.py merge data/revision-db.json incoming.json --out data/revision-db.json` and verify with `validate` (or output ONLY valid JSON to paste/import here).
""".trimIndent()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesGenerationScreen(
    onBack: () -> Unit,
    onImportFileMerge: () -> Unit,
    onPasteJsonImport: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val downloadedFiles = remember { mutableStateListOf<String>() }
    var pastedJson by remember { mutableStateOf("") }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("AI Notes Generation Kit", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Intro Banner
            Card(
                colors = CardDefaults.cardColors(containerColor = GitHubPrimary.copy(alpha = 0.12f)),
                border = BorderStroke(1.dp, GitHubPrimary.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "How to Generate Notes with Any AI",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = GitHubPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Download the schema & agent guide below, send them to ChatGPT / Claude / Gemini along with your study PDFs or notes, and import the generated JSON back here.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Step 1: Download Files
            StepHeader("Step 1", "Download Reference Files to Downloads/RevisionNotesKit")
            Button(
                onClick = {
                    scope.launch {
                        val ok = DownloadsSaver.saveAllKitAsZipToDownloads(context)
                        snackbarHostState.showSnackbar(
                            if (ok) "Saved revision-notes-kit.zip to Downloads/RevisionNotesKit/"
                            else "Failed to save ZIP to Downloads"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.FolderZip, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Download All as ZIP (Recommended)")
            }

            DownloadsSaver.KIT_FILES.forEach { item ->
                val isDownloaded = item.displayName in downloadedFiles
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (item.recommendedForAi) {
                                    Spacer(Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(GitHubSuccess.copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "SEND TO AI",
                                            color = GitHubSuccess,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val ok = DownloadsSaver.saveAssetToDownloads(
                                        context = context,
                                        assetPath = item.assetPath,
                                        fileName = item.displayName
                                    )
                                    if (ok && item.displayName !in downloadedFiles) {
                                        downloadedFiles.add(item.displayName)
                                    }
                                    snackbarHostState.showSnackbar(
                                        if (ok) "Saved ${item.displayName} to Downloads/RevisionNotesKit/"
                                        else "Failed to save ${item.displayName}"
                                    )
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isDownloaded) Icons.Default.CheckCircle else Icons.Default.Download,
                                contentDescription = "Download ${item.displayName}",
                                tint = if (isDownloaded) GitHubSuccess else GitHubPrimary
                            )
                        }
                    }
                }
            }

            // Step 2: Copy AI Prompt
            StepHeader("Step 2", "Send Files + Instructions to Any AI")
            Text(
                text = "Attach AGENTS.md and cards-db.schema.json (plus your lecture PDFs or notes) to your AI chat, and paste these instructions:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = AI_GENERATION_PROMPT,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(AI_GENERATION_PROMPT))
                            scope.launch { snackbarHostState.showSnackbar("AI prompt copied to clipboard") }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy AI Instructions")
                    }
                }
            }

            // Step 3: Paste JSON or Import File
            StepHeader("Step 3", "Import the Generated JSON")
            Text(
                text = "Either save the AI's output as a .json file and tap Import, OR paste the JSON directly below. Merge mode keeps all your existing progress, personal notes, and voice recordings safe.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedButton(
                onClick = onImportFileMerge,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pick .json / .zip File to Merge")
            }

            OutlinedTextField(
                value = pastedJson,
                onValueChange = { pastedJson = it },
                label = { Text("Or paste AI-generated JSON here") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
                maxLines = 8
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (pastedJson.isNotBlank()) {
                            onPasteJsonImport(pastedJson, true)
                            pastedJson = ""
                        }
                    },
                    enabled = pastedJson.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = GitHubSuccess),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Merge JSON")
                }
                OutlinedButton(
                    onClick = {
                        if (pastedJson.isNotBlank()) {
                            onPasteJsonImport(pastedJson, false)
                            pastedJson = ""
                        }
                    },
                    enabled = pastedJson.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Replace DB", color = GitHubWarning)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StepHeader(step: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(GitHubPrimary.copy(alpha = 0.18f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(step, color = GitHubPrimary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

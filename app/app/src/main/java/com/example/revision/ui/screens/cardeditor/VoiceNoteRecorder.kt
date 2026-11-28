package com.example.revision.ui.screens.cardeditor

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.revision.data.model.AudioNote
import com.example.revision.data.model.SchemaConstants
import com.example.revision.domain.audio.PieceTable
import com.example.revision.domain.audio.WavFormat
import com.example.revision.hardware.audio.VoicePlayer
import com.example.revision.hardware.audio.VoiceRecorder
import com.example.revision.ui.components.audio.SeekbarWaveform
import com.example.revision.ui.theme.GitHubDanger
import com.example.revision.ui.theme.GitHubPrimary
import com.example.revision.ui.theme.GitHubSuccess
import com.example.revision.ui.theme.GitHubWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

@Composable
fun CardVoiceNotesSection(
    cardId: String,
    audioNotes: List<AudioNote>,
    audioDir: File,
    onSaveAudioNote: (AudioNote) -> Unit,
    onDeleteAudioNote: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { VoicePlayer() }
    var playingNoteId by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }

    var editingNote by remember { mutableStateOf<AudioNote?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            playJob?.cancel()
            player.stop()
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Voice Notes (${audioNotes.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Button(
                    onClick = {
                        playJob?.cancel()
                        player.stop()
                        playingNoteId = null
                        editingNote = null
                        showEditor = true
                    },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Record Voice Note", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (audioNotes.isEmpty() && !showEditor) {
                Text(
                    text = "No voice notes yet. Tap Record while reading the card.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            audioNotes.forEach { note ->
                val isThisPlaying = playingNoteId == note.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (isThisPlaying) {
                                playJob?.cancel()
                                player.stop()
                                playingNoteId = null
                            } else {
                                playJob?.cancel()
                                player.stop()
                                val wavFile = File(audioDir, File(note.file).name)
                                val info = WavFormat.readHeader(wavFile)
                                if (info != null) {
                                    playingNoteId = note.id
                                    playJob = scope.launch {
                                        player.play(
                                            file = wavFile,
                                            sampleRate = info.sampleRate,
                                            startOffsetBytes = info.dataOffset,
                                            endOffsetBytes = info.dataOffset + info.dataLength,
                                            onProgress = {},
                                            onComplete = { playingNoteId = null }
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (isThisPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = GitHubPrimary
                        )
                    }

                    Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(note.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        val srKhz = (note.sampleRate ?: 24000) / 1000f
                        val srLabel = if (srKhz == 44.1f) "44.1 kHz" else "${srKhz.toInt()} kHz"
                        Text(
                            text = "${formatDurationMs(note.durationMs.toLong())} · $srLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = {
                            playJob?.cancel()
                            player.stop()
                            playingNoteId = null
                            editingNote = note
                            showEditor = true
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                    }

                    IconButton(
                        onClick = {
                            if (isThisPlaying) {
                                playJob?.cancel()
                                player.stop()
                                playingNoteId = null
                            }
                            onDeleteAudioNote(note.id)
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = GitHubDanger, modifier = Modifier.size(18.dp))
                    }
                }
            }

            AnimatedVisibility(visible = showEditor) {
                VoiceNoteRecorderPanel(
                    cardId = cardId,
                    existingNote = editingNote,
                    audioDir = audioDir,
                    cacheDir = context.cacheDir,
                    onSave = { savedNote ->
                        showEditor = false
                        editingNote = null
                        onSaveAudioNote(savedNote)
                    },
                    onCancel = {
                        showEditor = false
                        editingNote = null
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceNoteRecorderPanel(
    cardId: String,
    existingNote: AudioNote?,
    audioDir: File,
    cacheDir: File,
    onSave: (AudioNote) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recorder = remember { VoiceRecorder() }
    val player = remember { VoicePlayer() }
    val pieceTable = remember { PieceTable() }

    val initialRate = existingNote?.sampleRate ?: 24000
    var sampleRate by remember(existingNote) { mutableIntStateOf(initialRate) }
    val sampleRateLocked = existingNote != null

    var label by remember(existingNote) {
        mutableStateOf(existingNote?.label ?: "Voice Note")
    }

    var isRecording by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(existingNote?.durationMs?.toLong() ?: 0L) }
    var selectionStartMs by remember { mutableStateOf<Long?>(null) }
    var selectionEndMs by remember { mutableStateOf<Long?>(null) }
    var zoomFactor by remember { mutableFloatStateOf(1f) }

    var recDurationMs by remember { mutableLongStateOf(0L) }
    var recBytes by remember { mutableLongStateOf(0L) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showUnsavedDialog by remember { mutableStateOf(false) }

    val amplitudes = remember { mutableStateListOf<Int>() }
    val liveRecAmplitudes = remember { mutableStateListOf<Int>() }

    var recJob by remember { mutableStateOf<Job?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }

    fun bytesToMs(bytes: Long): Long {
        val bytesPerSec = sampleRate * 2L
        return if (bytesPerSec > 0) (bytes * 1000L) / bytesPerSec else 0L
    }

    fun msToBytes(ms: Long): Long {
        val raw = (ms * sampleRate * 2L) / 1000L
        return raw - (raw % 2L)
    }

    fun refreshFromPieceTable() {
        val totalBytes = pieceTable.totalLengthBytes()
        totalDurationMs = bytesToMs(totalBytes)
        currentPositionMs = currentPositionMs.coerceIn(0L, totalDurationMs)
        scope.launch(Dispatchers.IO) {
            val amps = pieceTable.extractWaveformAmplitudes(180)
            withContext(Dispatchers.Main) {
                amplitudes.clear()
                amplitudes.addAll(amps)
            }
        }
    }

    // Load existing WAV into PieceTable on open
    DisposableEffect(existingNote) {
        if (existingNote != null) {
            val wavFile = File(audioDir, File(existingNote.file).name)
            val info = WavFormat.readHeader(wavFile)
            if (info != null) {
                sampleRate = info.sampleRate
                pieceTable.resetWithPiece(wavFile, info.dataOffset, info.dataLength)
                refreshFromPieceTable()
            }
        } else {
            pieceTable.clear()
        }
        onDispose {
            recJob?.cancel()
            playJob?.cancel()
            recorder.stopRecording()
            player.stop()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            statusBanner = "Microphone permission is required to record voice notes."
        }
    }

    fun startOrStopRecording() {
        if (isRecording) {
            recorder.stopRecording()
            isRecording = false
            return
        }

        val hasPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }

        // Mid-timeline guard: disallow recording in middle if no [start, end] selection
        val tolMs = 60L
        val hasSelection = selectionStartMs != null && selectionEndMs != null &&
            (selectionEndMs!! - selectionStartMs!!) > 20L
        val atEnd = totalDurationMs == 0L || abs(totalDurationMs - currentPositionMs) <= tolMs

        if (!hasSelection && !atEnd) {
            statusBanner = "Mid-timeline playhead: select a [start, end] range to re-record, or tap Jump to End to append."
            return
        }

        statusBanner = null
        playJob?.cancel()
        player.stop()
        isPlaying = false

        liveRecAmplitudes.clear()
        recDurationMs = 0L
        recBytes = 0L
        isRecording = true

        val takeFile = File(cacheDir, "rec_${UUID.randomUUID()}.pcm")
        recJob = scope.launch {
            val writtenBytes = recorder.startRecording(
                outputFile = takeFile,
                sampleRate = sampleRate,
                onProgress = { durMs, bytes, amp ->
                    recDurationMs = durMs
                    recBytes = bytes
                    liveRecAmplitudes.add(amp)
                }
            )
            isRecording = false
            if (writtenBytes > 0L) {
                if (hasSelection) {
                    val startB = msToBytes(selectionStartMs!!)
                    val lenB = msToBytes(selectionEndMs!! - selectionStartMs!!)
                    pieceTable.reRecord(startB, lenB, takeFile, 0L, writtenBytes)
                    selectionStartMs = null
                    selectionEndMs = null
                } else {
                    pieceTable.append(takeFile, 0L, writtenBytes)
                }
                refreshFromPieceTable()
                currentPositionMs = totalDurationMs
            }
        }
    }

    fun togglePlayback() {
        if (isPlaying) {
            playJob?.cancel()
            player.stop()
            isPlaying = false
            return
        }
        if (pieceTable.totalLengthBytes() <= 0L) return
        val previewFile = File(cacheDir, "preview_${UUID.randomUUID()}.wav")
        isPlaying = true
        playJob = scope.launch(Dispatchers.IO) {
            pieceTable.compileToWavWithFade(previewFile, sampleRate, fadeMs = 8)
            val startPcmByte = msToBytes(currentPositionMs)
            val endPcmByte = selectionEndMs?.let { msToBytes(it) } ?: Long.MAX_VALUE
            val startOffset = WavFormat.HEADER_SIZE + startPcmByte
            val endOffset = if (endPcmByte == Long.MAX_VALUE) Long.MAX_VALUE else WavFormat.HEADER_SIZE + endPcmByte

            player.play(
                file = previewFile,
                sampleRate = sampleRate,
                startOffsetBytes = startOffset,
                endOffsetBytes = endOffset,
                onProgress = { bytePos ->
                    val pcmPos = (bytePos - WavFormat.HEADER_SIZE).coerceAtLeast(0L)
                    currentPositionMs = bytesToMs(pcmPos)
                },
                onComplete = {
                    isPlaying = false
                    previewFile.delete()
                }
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "rec_pulse")
    val recDotColor by infiniteTransition.animateColor(
        initialValue = GitHubDanger,
        targetValue = GitHubDanger.copy(alpha = 0.25f),
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "rec_dot"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isRecording) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(recDotColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "REC ${formatDurationMs(recDurationMs)} (${String.format(Locale.US, "%.2f", recBytes / (1024.0 * 1024.0))} MB)",
                            color = GitHubDanger,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = if (existingNote == null) "New Voice Note" else "Edit Voice Note",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                IconButton(
                    onClick = {
                        if (pieceTable.hasUnsavedChanges()) showUnsavedDialog = true else onCancel()
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            )

            // Sample rate selector (locked on edit/append)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Quality:", style = MaterialTheme.typography.labelSmall)
                listOf(16000 to "16k", 24000 to "24k", 44100 to "44.1k").forEach { (rate, tag) ->
                    FilterChip(
                        selected = sampleRate == rate,
                        onClick = { if (!sampleRateLocked && totalDurationMs == 0L) sampleRate = rate },
                        enabled = !sampleRateLocked && totalDurationMs == 0L,
                        label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            statusBanner?.let { msg ->
                Text(
                    text = msg,
                    color = GitHubWarning,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            // Waveform Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .padding(top = 8.dp)
            ) {
                SeekbarWaveform(
                    amplitudes = if (isRecording) liveRecAmplitudes else amplitudes,
                    currentPositionMs = currentPositionMs,
                    totalDurationMs = totalDurationMs,
                    selectionStartMs = selectionStartMs,
                    selectionEndMs = selectionEndMs,
                    zoomFactor = zoomFactor,
                    isRecording = isRecording,
                    onSeek = { currentPositionMs = it },
                    onSelectionChange = { s, e ->
                        selectionStartMs = s
                        selectionEndMs = e
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${formatDurationMs(currentPositionMs)} / ${formatDurationMs(totalDurationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (selectionStartMs != null && selectionEndMs != null) {
                    Text(
                        text = "Sel: ${formatDurationMs(selectionStartMs!!)}–${formatDurationMs(selectionEndMs!!)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GitHubDanger
                    )
                }
            }

            // Zoom slider (1x - 16x)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Zoom ${zoomFactor.toInt()}x", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = zoomFactor,
                    onValueChange = { zoomFactor = it },
                    valueRange = 1f..16f,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
            }

            // Primary transport + edit controls
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val hasSelection = selectionStartMs != null && selectionEndMs != null
                Button(
                    onClick = { startOrStopRecording() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) GitHubDanger else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(if (isRecording) Icons.Default.Stop else Icons.Default.Mic, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when {
                            isRecording -> "Stop"
                            hasSelection -> "Re-record"
                            totalDurationMs > 0L -> "Append"
                            else -> "Record"
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                OutlinedButton(
                    onClick = { togglePlayback() },
                    enabled = !isRecording && totalDurationMs > 0L
                ) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isPlaying) "Pause" else "Play", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = { selectionStartMs = currentPositionMs },
                    enabled = totalDurationMs > 0L
                ) { Text("Set Start", style = MaterialTheme.typography.labelSmall) }

                OutlinedButton(
                    onClick = {
                        val s = selectionStartMs ?: 0L
                        if (currentPositionMs >= s) selectionEndMs = currentPositionMs
                        else {
                            selectionEndMs = s
                            selectionStartMs = currentPositionMs
                        }
                    },
                    enabled = totalDurationMs > 0L
                ) { Text("Set End", style = MaterialTheme.typography.labelSmall) }

                OutlinedButton(
                    onClick = {
                        selectionStartMs = null
                        selectionEndMs = null
                    },
                    enabled = hasSelection
                ) { Text("Clear Sel", style = MaterialTheme.typography.labelSmall) }

                OutlinedButton(
                    onClick = { currentPositionMs = totalDurationMs },
                    enabled = totalDurationMs > 0L
                ) {
                    Icon(Icons.Default.SkipNext, null, modifier = Modifier.size(16.dp))
                    Text("End", style = MaterialTheme.typography.labelSmall)
                }

                OutlinedButton(
                    onClick = {
                        val s = selectionStartMs ?: return@OutlinedButton
                        val e = selectionEndMs ?: return@OutlinedButton
                        pieceTable.delete(msToBytes(s), msToBytes(e - s))
                        selectionStartMs = null
                        selectionEndMs = null
                        refreshFromPieceTable()
                    },
                    enabled = hasSelection && !isRecording
                ) { Text("Delete Range", style = MaterialTheme.typography.labelSmall, color = GitHubDanger) }

                IconButton(
                    onClick = {
                        pieceTable.undo()
                        refreshFromPieceTable()
                    },
                    enabled = pieceTable.canUndo() && !isRecording
                ) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }

                IconButton(
                    onClick = {
                        pieceTable.redo()
                        refreshFromPieceTable()
                    },
                    enabled = pieceTable.canRedo() && !isRecording
                ) { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo") }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        if (pieceTable.hasUnsavedChanges()) showUnsavedDialog = true else onCancel()
                    }
                ) { Text("Cancel") }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (pieceTable.totalLengthBytes() <= 0L) return@Button
                        val noteId = existingNote?.id ?: "${SchemaConstants.slugify(cardId, "card")}-rec-${UUID.randomUUID().toString().take(6)}"
                        val destFile = File(audioDir, "$noteId.wav")
                        scope.launch(Dispatchers.IO) {
                            pieceTable.compileToWavWithFade(destFile, sampleRate, fadeMs = 8)
                            pieceTable.markSaved()
                            val now = SchemaConstants.utcNowIso()
                            val savedNote = AudioNote(
                                id = noteId,
                                label = label.ifBlank { "Voice Note" },
                                file = "assets/audio/$noteId.wav",
                                mimeType = "audio/wav",
                                durationMs = bytesToMs(pieceTable.totalLengthBytes()).toInt(),
                                sampleRate = sampleRate,
                                createdAt = existingNote?.createdAt ?: now,
                                updatedAt = now
                            )
                            withContext(Dispatchers.Main) {
                                onSave(savedNote)
                            }
                        }
                    },
                    enabled = !isRecording && pieceTable.totalLengthBytes() > 0L,
                    colors = ButtonDefaults.buttonColors(containerColor = GitHubSuccess)
                ) {
                    Text("Save Note")
                }
            }
        }
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text("Discard unsaved audio edits?") },
            text = { Text("You have unsaved recording or editing changes. Discard them?") },
            confirmButton = {
                TextButton(onClick = {
                    showUnsavedDialog = false
                    onCancel()
                }) { Text("Discard", color = GitHubDanger) }
            },
            dismissButton = {
                TextButton(onClick = { showUnsavedDialog = false }) { Text("Keep Editing") }
            }
        )
    }
}

private fun formatDurationMs(ms: Long): String {
    val tenths = (ms / 100) % 10
    val totalSec = ms / 1000
    val sec = totalSec % 60
    val min = totalSec / 60
    return String.format(Locale.US, "%02d:%02d.%d", min, sec, tenths)
}

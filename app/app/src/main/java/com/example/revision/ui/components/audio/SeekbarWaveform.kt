package com.example.revision.ui.components.audio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.revision.ui.theme.GitHubDanger
import com.example.revision.ui.theme.GitHubPrimary
import kotlin.math.max
import kotlin.math.min

@Composable
fun SeekbarWaveform(
    amplitudes: List<Int>,
    currentPositionMs: Long,
    totalDurationMs: Long,
    selectionStartMs: Long?,
    selectionEndMs: Long?,
    zoomFactor: Float = 1f,
    isRecording: Boolean = false,
    onSeek: (Long) -> Unit,
    onSelectionChange: (start: Long?, end: Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasWidth by remember { mutableFloatStateOf(0f) }

    // Compute visible time window [windowStartMs, windowEndMs] centered around currentPositionMs when zoomed
    val effectiveDuration = totalDurationMs.coerceAtLeast(1L)
    val windowDuration = (effectiveDuration / zoomFactor.coerceIn(1f, 16f)).toLong().coerceAtLeast(1L)
    val halfWindow = windowDuration / 2L
    val windowStartMs = if (zoomFactor <= 1.01f) {
        0L
    } else {
        (currentPositionMs - halfWindow).coerceIn(0L, (effectiveDuration - windowDuration).coerceAtLeast(0L))
    }
    val windowEndMs = (windowStartMs + windowDuration).coerceAtMost(effectiveDuration)

    fun xToMs(x: Float): Long {
        if (canvasWidth <= 0f || totalDurationMs <= 0L) return 0L
        val ratio = (x / canvasWidth).coerceIn(0f, 1f)
        return (windowStartMs + (ratio * (windowEndMs - windowStartMs))).toLong().coerceIn(0L, totalDurationMs)
    }

    val bgColor = MaterialTheme.colorScheme.background

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .pointerInput(totalDurationMs, windowStartMs, windowEndMs) {
                detectTapGestures(
                    onTap = { offset ->
                        if (totalDurationMs > 0L) {
                            onSeek(xToMs(offset.x))
                        }
                    }
                )
            }
            .pointerInput(totalDurationMs, windowStartMs, windowEndMs) {
                var dragStartMs: Long? = null
                detectDragGestures(
                    onDragStart = { offset ->
                        if (totalDurationMs > 0L) {
                            dragStartMs = xToMs(offset.x)
                        }
                    },
                    onDrag = { change, _ ->
                        val start = dragStartMs ?: return@detectDragGestures
                        if (totalDurationMs > 0L) {
                            val currentMs = xToMs(change.position.x)
                            onSelectionChange(min(start, currentMs), max(start, currentMs))
                        }
                    },
                    onDragEnd = { dragStartMs = null },
                    onDragCancel = { dragStartMs = null }
                )
            }
    ) {
        canvasWidth = size.width
        val h = size.height
        val barWidth = 4f
        val gap = 2f
        val effectiveWidth = barWidth + gap
        val numBars = (size.width / effectiveWidth).toInt()
        if (numBars <= 0) return@Canvas

        // Draw selection highlight background
        if (selectionStartMs != null && selectionEndMs != null && totalDurationMs > 0L) {
            val selLeftRatio = ((selectionStartMs - windowStartMs).toFloat() / (windowEndMs - windowStartMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
            val selRightRatio = ((selectionEndMs - windowStartMs).toFloat() / (windowEndMs - windowStartMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
            if (selRightRatio > selLeftRatio) {
                drawRect(
                    color = GitHubDanger.copy(alpha = 0.18f),
                    topLeft = Offset(selLeftRatio * size.width, 0f),
                    size = Size((selRightRatio - selLeftRatio) * size.width, h)
                )
            }
        }

        if (amplitudes.isEmpty()) {
            // Center baseline
            drawLine(
                color = Color.Gray.copy(alpha = 0.4f),
                start = Offset(0f, h / 2f),
                end = Offset(size.width, h / 2f),
                strokeWidth = 2f
            )
            return@Canvas
        }

        val maxAmp = amplitudes.maxOrNull()?.coerceAtLeast(1) ?: 1

        if (isRecording) {
            // Live scrolling red bars from the tail of amplitudes
            val visible = amplitudes.takeLast(numBars)
            val startX = size.width - visible.size * effectiveWidth
            visible.forEachIndexed { idx, amp ->
                val barHeight = ((amp.toFloat() / maxAmp) * (h * 0.9f)).coerceAtLeast(4f)
                val x = startX + idx * effectiveWidth
                val y = (h - barHeight) / 2f
                drawRect(
                    color = GitHubDanger,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight)
                )
            }
            return@Canvas
        }

        val totalAmpSize = amplitudes.size
        val startAmpRatio = windowStartMs.toFloat() / effectiveDuration.toFloat()
        val endAmpRatio = windowEndMs.toFloat() / effectiveDuration.toFloat()

        for (i in 0 until numBars) {
            val barRatioInWindow = i.toFloat() / numBars.toFloat()
            val globalRatio = startAmpRatio + barRatioInWindow * (endAmpRatio - startAmpRatio)
            val ampIdx = (globalRatio * totalAmpSize).toInt().coerceIn(0, totalAmpSize - 1)
            val amp = amplitudes[ampIdx]

            val barHeight = ((amp.toFloat() / maxAmp) * (h * 0.9f)).coerceAtLeast(3f)
            val x = i * effectiveWidth
            val y = (h - barHeight) / 2f
            val barTimeMs = (globalRatio * totalDurationMs).toLong()

            val color = when {
                selectionStartMs != null && selectionEndMs != null && barTimeMs in selectionStartMs..selectionEndMs ->
                    GitHubDanger
                barTimeMs <= currentPositionMs ->
                    GitHubPrimary
                else ->
                    Color.Gray.copy(alpha = 0.5f)
            }

            drawRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight)
            )
        }

        // Draw playhead
        if (totalDurationMs > 0L && currentPositionMs in windowStartMs..windowEndMs) {
            val playheadRatio = (currentPositionMs - windowStartMs).toFloat() / (windowEndMs - windowStartMs).coerceAtLeast(1L)
            val playheadX = playheadRatio * size.width
            drawLine(
                color = Color.White,
                start = Offset(playheadX, 0f),
                end = Offset(playheadX, h),
                strokeWidth = 3f
            )
        }
    }
}

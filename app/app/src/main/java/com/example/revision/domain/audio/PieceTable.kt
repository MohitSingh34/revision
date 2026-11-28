package com.example.revision.domain.audio

import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Represents a piece of audio data.
 * @param sourceFile The file containing the audio data.
 * @param sourceOffset The start position of this piece in the source file (in bytes).
 * @param length The length of this piece in the source file (in bytes, should be even for 16-bit PCM).
 */
data class AudioPiece(
    val sourceFile: File,
    val sourceOffset: Long,
    val length: Long
)

/**
 * A non-destructive audio editor using a piece table data structure.
 * Designed for 16-bit mono PCM data without headers.
 */
class PieceTable {
    private var pieces: MutableList<AudioPiece> = mutableListOf()
    private val undoStack: MutableList<List<AudioPiece>> = mutableListOf()
    private val redoStack: MutableList<List<AudioPiece>> = mutableListOf()
    private var savedSnapshot: List<AudioPiece> = emptyList()

    init {
        saveState()
    }

    fun canUndo(): Boolean = undoStack.size > 1
    fun canRedo(): Boolean = redoStack.isNotEmpty()
    fun hasUnsavedChanges(): Boolean = pieces.toList() != savedSnapshot
    fun markSaved() {
        savedSnapshot = pieces.toList()
    }

    fun resetWithPiece(file: File, offset: Long, length: Long) {
        pieces.clear()
        undoStack.clear()
        redoStack.clear()
        if (length > 0) {
            pieces.add(AudioPiece(file, offset, length))
        }
        saveState()
        markSaved()
    }

    fun clear() {
        pieces.clear()
        undoStack.clear()
        redoStack.clear()
        saveState()
        markSaved()
    }

    fun append(file: File, offset: Long, length: Long) {
        if (length <= 0) return
        pieces.add(AudioPiece(file, offset, length))
        saveState()
        redoStack.clear()
    }

    fun delete(startByte: Long, lengthBytes: Long) {
        if (lengthBytes <= 0) return
        val alignedStart = startByte - (startByte % 2)
        val alignedLen = lengthBytes - (lengthBytes % 2)
        if (alignedLen <= 0) return

        val endByte = alignedStart + alignedLen
        val newPieces = mutableListOf<AudioPiece>()
        var currentOffset = 0L

        for (piece in pieces) {
            val pieceStart = currentOffset
            val pieceEnd = currentOffset + piece.length

            if (pieceEnd <= alignedStart || pieceStart >= endByte) {
                newPieces.add(piece)
            } else {
                if (pieceStart < alignedStart) {
                    val keepLength = alignedStart - pieceStart
                    newPieces.add(AudioPiece(piece.sourceFile, piece.sourceOffset, keepLength))
                }
                if (pieceEnd > endByte) {
                    val skipLength = endByte - pieceStart
                    val keepLength = pieceEnd - endByte
                    newPieces.add(AudioPiece(piece.sourceFile, piece.sourceOffset + skipLength, keepLength))
                }
            }
            currentOffset = pieceEnd
        }

        pieces = newPieces
        saveState()
        redoStack.clear()
    }

    fun reRecord(startByte: Long, lengthBytes: Long, newFile: File, newOffset: Long, newLength: Long) {
        val alignedStart = startByte - (startByte % 2)
        val alignedLen = lengthBytes - (lengthBytes % 2)

        // Perform delete without pushing intermediate undo state
        if (alignedLen > 0) {
            val endByte = alignedStart + alignedLen
            val trimmed = mutableListOf<AudioPiece>()
            var cur = 0L
            for (piece in pieces) {
                val pStart = cur
                val pEnd = cur + piece.length
                if (pEnd <= alignedStart || pStart >= endByte) {
                    trimmed.add(piece)
                } else {
                    if (pStart < alignedStart) {
                        trimmed.add(AudioPiece(piece.sourceFile, piece.sourceOffset, alignedStart - pStart))
                    }
                    if (pEnd > endByte) {
                        val skip = endByte - pStart
                        trimmed.add(AudioPiece(piece.sourceFile, piece.sourceOffset + skip, pEnd - endByte))
                    }
                }
                cur = pEnd
            }
            pieces = trimmed
        }

        val newPieces = mutableListOf<AudioPiece>()
        var currentOffset = 0L
        var inserted = false

        if (pieces.isEmpty()) {
            if (newLength > 0) newPieces.add(AudioPiece(newFile, newOffset, newLength))
            inserted = true
        } else {
            for (piece in pieces) {
                if (!inserted && currentOffset >= alignedStart) {
                    if (newLength > 0) newPieces.add(AudioPiece(newFile, newOffset, newLength))
                    inserted = true
                }
                val pieceStart = currentOffset
                val pieceEnd = currentOffset + piece.length
                if (!inserted && alignedStart > pieceStart && alignedStart < pieceEnd) {
                    val keepFirst = alignedStart - pieceStart
                    newPieces.add(AudioPiece(piece.sourceFile, piece.sourceOffset, keepFirst))
                    if (newLength > 0) newPieces.add(AudioPiece(newFile, newOffset, newLength))
                    inserted = true
                    val keepSecond = pieceEnd - alignedStart
                    newPieces.add(AudioPiece(piece.sourceFile, piece.sourceOffset + keepFirst, keepSecond))
                } else {
                    newPieces.add(piece)
                }
                currentOffset = pieceEnd
            }
            if (!inserted && newLength > 0) {
                newPieces.add(AudioPiece(newFile, newOffset, newLength))
            }
        }

        pieces = newPieces
        saveState()
        redoStack.clear()
    }

    fun undo() {
        if (undoStack.size > 1) {
            redoStack.add(undoStack.removeAt(undoStack.lastIndex))
            pieces = undoStack.last().toMutableList()
        }
    }

    fun redo() {
        if (redoStack.isNotEmpty()) {
            val state = redoStack.removeAt(redoStack.lastIndex)
            undoStack.add(state)
            pieces = state.toMutableList()
        }
    }

    private fun saveState() {
        undoStack.add(pieces.toList())
    }

    fun totalLengthBytes(): Long = pieces.sumOf { it.length }

    /**
     * Compiles all raw PCM pieces sequentially into [outputFile] without WAV header.
     */
    fun compileToFile(outputFile: File) {
        outputFile.outputStream().use { out ->
            for (piece in pieces) {
                RandomAccessFile(piece.sourceFile, "r").use { raf ->
                    raf.seek(piece.sourceOffset)
                    val buffer = ByteArray(4096)
                    var remaining = piece.length
                    while (remaining > 0) {
                        val toRead = min(remaining, buffer.size.toLong()).toInt()
                        val bytesRead = raf.read(buffer, 0, toRead)
                        if (bytesRead <= 0) break
                        out.write(buffer, 0, bytesRead)
                        remaining -= bytesRead
                    }
                }
            }
        }
    }

    /**
     * Compiles all pieces into a mono 16-bit WAV file at [outputFile], applying an [fadeMs]
     * linear fade-in/fade-out at internal splice boundaries to eliminate clicks.
     */
    fun compileToWavWithFade(outputFile: File, sampleRate: Int, fadeMs: Int = 8) {
        val fadeSamples = ((sampleRate * fadeMs) / 1000.0).roundToInt().coerceAtLeast(1)
        val totalPcmBytes = totalLengthBytes()

        FileOutputStream(outputFile).use { fos ->
            fos.write(ByteArray(WavFormat.HEADER_SIZE))

            pieces.forEachIndexed { pieceIdx, piece ->
                val totalSamples = (piece.length / 2).toInt()
                if (totalSamples <= 0) return@forEachIndexed

                val applyFadeIn = pieceIdx > 0
                val applyFadeOut = pieceIdx < pieces.lastIndex
                val fadeInCount = if (applyFadeIn) min(fadeSamples, totalSamples / 2) else 0
                val fadeOutCount = if (applyFadeOut) min(fadeSamples, totalSamples / 2) else 0

                RandomAccessFile(piece.sourceFile, "r").use { raf ->
                    raf.seek(piece.sourceOffset)
                    val chunkSamples = 2048
                    val byteBuf = ByteArray(chunkSamples * 2)
                    var samplePos = 0

                    while (samplePos < totalSamples) {
                        val samplesToRead = min(chunkSamples, totalSamples - samplePos)
                        val bytesToRead = samplesToRead * 2
                        val read = raf.read(byteBuf, 0, bytesToRead)
                        if (read <= 0) break
                        val actualSamples = read / 2

                        val bb = ByteBuffer.wrap(byteBuf, 0, actualSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until actualSamples) {
                            val globalIdx = samplePos + i
                            val rawSample = bb.getShort(i * 2).toInt()
                            var gain = 1.0f
                            if (fadeInCount > 0 && globalIdx < fadeInCount) {
                                gain = globalIdx.toFloat() / fadeInCount.toFloat()
                            }
                            if (fadeOutCount > 0 && globalIdx >= totalSamples - fadeOutCount) {
                                val distFromEnd = totalSamples - 1 - globalIdx
                                gain = min(gain, distFromEnd.toFloat() / fadeOutCount.toFloat())
                            }
                            if (gain < 1.0f) {
                                val scaled = (rawSample * gain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                bb.putShort(i * 2, scaled.toShort())
                            }
                        }
                        fos.write(byteBuf, 0, actualSamples * 2)
                        samplePos += actualSamples
                    }
                }
            }
        }
        WavFormat.writeHeader(outputFile, sampleRate, totalPcmBytes)
    }

    /**
     * Samples peak amplitudes across the current timeline into [bucketCount] bars (0..32767).
     */
    fun extractWaveformAmplitudes(bucketCount: Int = 180): List<Int> {
        val totalBytes = totalLengthBytes()
        if (totalBytes < 2 || bucketCount <= 0) return emptyList()
        val totalSamples = totalBytes / 2
        val samplesPerBucket = (totalSamples.toDouble() / bucketCount).coerceAtLeast(1.0)
        val result = IntArray(bucketCount)

        var globalSampleIdx = 0L
        for (piece in pieces) {
            val pieceSamples = piece.length / 2
            if (pieceSamples <= 0) continue
            RandomAccessFile(piece.sourceFile, "r").use { raf ->
                raf.seek(piece.sourceOffset)
                val stepSamples = (samplesPerBucket / 8.0).toLong().coerceAtLeast(1L)
                val buf = ByteArray(2)
                var localSample = 0L
                while (localSample < pieceSamples) {
                    raf.seek(piece.sourceOffset + localSample * 2)
                    if (raf.read(buf) != 2) break
                    val sample = ((buf[0].toInt() and 0xFF) or (buf[1].toInt() shl 8)).toShort().toInt()
                    val amp = abs(sample)
                    val bucket = ((globalSampleIdx + localSample) / samplesPerBucket).toInt()
                        .coerceIn(0, bucketCount - 1)
                    if (amp > result[bucket]) {
                        result[bucket] = amp
                    }
                    localSample += stepSamples
                }
            }
            globalSampleIdx += pieceSamples
        }
        return result.toList()
    }
}

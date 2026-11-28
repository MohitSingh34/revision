package com.example.revision.domain.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class WavInfo(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val dataOffset: Long,
    val dataLength: Long
)

object WavFormat {

    const val HEADER_SIZE = 44

    /**
     * Writes a standard 44-byte WAV header for mono 16-bit PCM at offset 0.
     */
    fun writeHeader(file: File, sampleRate: Int, pcmDataLength: Long) {
        val totalDataLen = pcmDataLength + 36
        val byteRate = sampleRate * 2 // 16-bit mono = 2 bytes per sample

        RandomAccessFile(file, "rw").use { raf ->
            val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(totalDataLen.toInt())
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // Sub-chunk size, 16 for PCM
                putShort(1) // Audio format (1 = PCM)
                putShort(1) // Number of channels (1 = Mono)
                putInt(sampleRate)
                putInt(byteRate)
                putShort(2) // Block align (2 bytes per sample for mono 16-bit)
                putShort(16) // Bits per sample
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(pcmDataLength.toInt())
            }.array()

            raf.seek(0)
            raf.write(header)
        }
    }

    /**
     * Parses a WAV file header to locate sampleRate and PCM data chunk offset/length.
     */
    fun readHeader(file: File): WavInfo? {
        if (!file.exists() || file.length() < HEADER_SIZE) return null
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val riff = ByteArray(12)
                if (raf.read(riff) != 12) return null
                if (String(riff, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                    String(riff, 8, 4, Charsets.US_ASCII) != "WAVE"
                ) {
                    return null
                }

                var sampleRate = 24000
                var channels = 1
                var bitsPerSample = 16
                var dataOffset = -1L
                var dataLength = 0L

                val chunkHeader = ByteArray(8)
                while (raf.filePointer + 8 <= raf.length()) {
                    if (raf.read(chunkHeader) != 8) break
                    val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                    val chunkSize = ByteBuffer.wrap(chunkHeader, 4, 4)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .int.toLong() and 0xFFFFFFFFL

                    when (chunkId) {
                        "fmt " -> {
                            val fmtBytes = ByteArray(minOf(chunkSize.toInt(), 16))
                            raf.readFully(fmtBytes)
                            val bb = ByteBuffer.wrap(fmtBytes).order(ByteOrder.LITTLE_ENDIAN)
                            bb.short // audioFormat
                            channels = bb.short.toInt() and 0xFFFF
                            sampleRate = bb.int
                            bb.int // byteRate
                            bb.short // blockAlign
                            bitsPerSample = bb.short.toInt() and 0xFFFF
                            if (chunkSize > 16) {
                                raf.seek(raf.filePointer + (chunkSize - 16))
                            }
                        }
                        "data" -> {
                            dataOffset = raf.filePointer
                            dataLength = minOf(chunkSize, raf.length() - dataOffset)
                            break
                        }
                        else -> {
                            raf.seek(raf.filePointer + chunkSize)
                        }
                    }
                }

                if (dataOffset < 0) return null
                WavInfo(
                    sampleRate = sampleRate,
                    channels = channels,
                    bitsPerSample = bitsPerSample,
                    dataOffset = dataOffset,
                    dataLength = dataLength
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}

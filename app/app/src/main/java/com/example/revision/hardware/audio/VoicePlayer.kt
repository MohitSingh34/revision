package com.example.revision.hardware.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.min

class VoicePlayer {

    private var audioTrack: AudioTrack? = null
    @Volatile
    private var isPlaying = false

    suspend fun play(
        file: File,
        sampleRate: Int = 24000,
        startOffsetBytes: Long = 0L,
        endOffsetBytes: Long = Long.MAX_VALUE,
        onProgress: (currentBytePos: Long) -> Unit,
        onComplete: () -> Unit
    ) = withContext(Dispatchers.IO) {
        if (!file.exists()) {
            withContext(Dispatchers.Main) { onComplete() }
            return@withContext
        }

        val channelConfig = AudioFormat.CHANNEL_OUT_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            .coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(audioFormat)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelConfig)
                    .build()
            )
            .setBufferSizeInBytes(minBufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        track.play()
        isPlaying = true

        val buffer = ByteArray(minBufferSize)
        var currentPos = startOffsetBytes.coerceAtLeast(0L)
        val fileEnd = min(file.length(), endOffsetBytes)

        try {
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(currentPos)
                while (isActive && isPlaying && currentPos < fileEnd) {
                    val toRead = min(buffer.size.toLong(), fileEnd - currentPos).toInt()
                    val bytesRead = raf.read(buffer, 0, toRead)
                    if (bytesRead <= 0) break

                    track.write(buffer, 0, bytesRead)
                    currentPos += bytesRead

                    withContext(Dispatchers.Main) {
                        onProgress(currentPos)
                    }
                }
            }
        } finally {
            stop()
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun stop() {
        isPlaying = false
        try {
            audioTrack?.stop()
        } catch (_: Exception) {
        } finally {
            runCatching { audioTrack?.release() }
            audioTrack = null
        }
    }
}

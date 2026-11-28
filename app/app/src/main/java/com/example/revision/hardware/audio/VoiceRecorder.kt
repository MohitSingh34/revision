package com.example.revision.hardware.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

class VoiceRecorder {

    private var audioRecord: AudioRecord? = null
    @Volatile
    private var isRecording = false

    @SuppressLint("MissingPermission")
    suspend fun startRecording(
        outputFile: File,
        sampleRate: Int = 24000,
        onProgress: (durationMs: Long, bytesWritten: Long, amplitude: Int) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            .coerceAtLeast(4096)
        val bufferSize = minBufferSize * 2

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            audioFormat,
            bufferSize
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext 0L
        }

        audioRecord = recorder
        val buffer = ByteArray(bufferSize)
        var totalBytesRead = 0L

        recorder.startRecording()
        isRecording = true

        try {
            FileOutputStream(outputFile, false).use { fos ->
                while (isActive && isRecording) {
                    val bytesRead = recorder.read(buffer, 0, buffer.size)
                    if (bytesRead > 0) {
                        val evenBytes = bytesRead - (bytesRead % 2)
                        if (evenBytes > 0) {
                            fos.write(buffer, 0, evenBytes)
                            totalBytesRead += evenBytes

                            var maxAmplitude = 0
                            for (i in 0 until evenBytes step 2) {
                                val sample = ((buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)).toShort().toInt()
                                val absSample = abs(sample)
                                if (absSample > maxAmplitude) {
                                    maxAmplitude = absSample
                                }
                            }

                            val durationMs = (totalBytesRead / 2) * 1000 / sampleRate
                            withContext(Dispatchers.Main) {
                                onProgress(durationMs, totalBytesRead, maxAmplitude)
                            }
                        }
                    }
                }
            }
        } finally {
            isRecording = false
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            audioRecord = null
        }

        totalBytesRead
    }

    fun stopRecording() {
        isRecording = false
    }
}

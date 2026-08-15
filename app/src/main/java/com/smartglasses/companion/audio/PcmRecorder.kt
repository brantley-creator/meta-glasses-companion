package com.smartglasses.companion.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.util.Log
import com.smartglasses.companion.data.MicSource
import kotlin.concurrent.thread

private const val TAG = "PcmRecorder"
private const val OUTPUT_SAMPLE_RATE = 16_000
private const val GLASSES_CAPTURE_RATE = 8_000
private const val INTERVAL_MS = 200

class PcmRecorder {
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var recordingThread: Thread? = null
    @Volatile private var streaming = false

    val outputSampleRate: Int = OUTPUT_SAMPLE_RATE

    @SuppressLint("MissingPermission")
    fun start(
        source: MicSource,
        chunkMs: Int = INTERVAL_MS,
        enableAec: Boolean? = null,
        onChunk: (ByteArray) -> Unit,
    ): Boolean {
        stop()
        val captureRate = if (source == MicSource.Glasses) GLASSES_CAPTURE_RATE else OUTPUT_SAMPLE_RATE
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val minBuf = AudioRecord.getMinBufferSize(captureRate, channelConfig, AudioFormat.ENCODING_PCM_16BIT)
        val interval = chunkMs.coerceIn(20, 200)
        val samplesPerChunk = captureRate * interval / 1000
        val bytesPerChunk = samplesPerChunk * 2
        val bufferSize = maxOf(minBuf, bytesPerChunk)

        val record =
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                captureRate,
                channelConfig,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord failed to initialize (state=${record.state}, rate=$captureRate)")
            record.release()
            return false
        }

        val useAec = enableAec ?: (source != MicSource.Glasses)
        if (useAec) {
            try {
                if (AcousticEchoCanceler.isAvailable()) {
                    echoCanceler = AcousticEchoCanceler.create(record.audioSessionId)?.also { it.enabled = true }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AEC: ${e.message}")
            }
        }

        audioRecord = record
        streaming = true
        record.startRecording()
        val upsample = source == MicSource.Glasses && captureRate == GLASSES_CAPTURE_RATE

        recordingThread =
            thread(name = "pcm-record", isDaemon = true) {
                val buffer = ByteArray(bytesPerChunk)
                while (streaming) {
                    val read = audioRecord?.read(buffer, 0, bytesPerChunk) ?: -1
                    if (read > 0) {
                        val pcm =
                            if (upsample) {
                                upsample8kTo16k(buffer, read)
                            } else if (read == bytesPerChunk) {
                                buffer.copyOf()
                            } else {
                                buffer.copyOf(read)
                            }
                        onChunk(pcm)
                    }
                }
            }
        Log.d(TAG, "Recording started source=$source captureRate=$captureRate upsample=$upsample chunkMs=$interval aec=$useAec")
        return true
    }

    fun stop() {
        streaming = false
        recordingThread?.join(500)
        recordingThread = null
        try {
            echoCanceler?.release()
        } catch (_: Exception) {
        }
        echoCanceler = null
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        audioRecord?.release()
        audioRecord = null
    }

    private fun upsample8kTo16k(input: ByteArray, length: Int): ByteArray {
        val sampleCount = length / 2
        val out = ByteArray(sampleCount * 4)
        var o = 0
        var i = 0
        while (i + 1 < length) {
            val s0 = ((input[i].toInt() and 0xff) or (input[i + 1].toInt() shl 8)).toShort()
            val nextIndex = i + 2
            val s1 =
                if (nextIndex + 1 < length) {
                    ((input[nextIndex].toInt() and 0xff) or (input[nextIndex + 1].toInt() shl 8)).toShort()
                } else {
                    s0
                }
            writeSample(out, o, s0)
            o += 2
            val interpolated = ((s0.toInt() + s1.toInt()) / 2).toShort()
            writeSample(out, o, interpolated)
            o += 2
            i += 2
        }
        return out
    }

    private fun writeSample(out: ByteArray, offset: Int, sample: Short) {
        out[offset] = (sample.toInt() and 0xff).toByte()
        out[offset + 1] = ((sample.toInt() shr 8) and 0xff).toByte()
    }
}

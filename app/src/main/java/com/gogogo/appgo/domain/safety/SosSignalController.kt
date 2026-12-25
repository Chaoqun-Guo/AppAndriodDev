package com.gogogo.appgo.domain.safety

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure native Android emergency signaling helper:
 * - Rear camera LED Morse SOS strobe (`... --- ...`) via CameraManager.setTorchMode
 * - Pulsed 3 kHz rescue whistle via AudioTrack (USAGE_ALARM)
 */
class SosSignalController(context: Context) {
    private val appContext = context.applicationContext
    private val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    @Volatile
    private var torchRunning = false
    private var torchThread: Thread? = null

    @Volatile
    private var whistleRunning = false
    private var whistleThread: Thread? = null

    fun hasFlashlight(): Boolean = findTorchCameraId() != null

    fun startMorseTorch(onUnavailable: () -> Unit = {}) {
        if (torchRunning) return
        val camId = findTorchCameraId()
        if (camId == null || cameraManager == null) {
            onUnavailable()
            return
        }
        torchRunning = true
        torchThread = Thread {
            // Standard Morse timing unit: 200ms (dot = 1u, dash = 3u, intra-gap = 1u, char-gap = 3u, word-gap = 7u)
            val unit = 200L
            val pattern = listOf(
                unit to unit, unit to unit, unit to (unit * 3),       // S: ...
                (unit * 3) to unit, (unit * 3) to unit, (unit * 3) to (unit * 3), // O: ---
                unit to unit, unit to unit, unit to (unit * 7),       // S: ...
            )
            try {
                while (torchRunning) {
                    for ((onMs, offMs) in pattern) {
                        if (!torchRunning) break
                        setTorch(camId, true)
                        Thread.sleep(onMs)
                        setTorch(camId, false)
                        if (!torchRunning) break
                        Thread.sleep(offMs)
                    }
                }
            } catch (_: InterruptedException) {
                // Clean exit
            } finally {
                setTorch(camId, false)
                torchRunning = false
            }
        }.apply {
            isDaemon = true
            name = "AppGo-SOS-Torch"
            start()
        }
    }

    fun stopMorseTorch() {
        torchRunning = false
        torchThread?.interrupt()
        torchThread = null
        findTorchCameraId()?.let { setTorch(it, false) }
    }

    fun startWhistle() {
        if (whistleRunning) return
        whistleRunning = true
        whistleThread = Thread {
            val sampleRate = 44_100
            val toneFreqHz = 3_000.0
            val beepFrames = (sampleRate * 0.45).toInt()
            val silenceFrames = (sampleRate * 0.30).toInt()
            val totalFrames = beepFrames + silenceFrames
            val pcm = ShortArray(totalFrames)
            val fadeFrames = (sampleRate * 0.015).toInt()
            for (i in 0 until beepFrames) {
                val env = when {
                    i < fadeFrames -> i.toDouble() / fadeFrames
                    i > beepFrames - fadeFrames -> (beepFrames - i).toDouble() / fadeFrames
                    else -> 1.0
                }
                pcm[i] = (sin(2.0 * PI * toneFreqHz * i / sampleRate) * Short.MAX_VALUE * 0.85 * env)
                    .toInt()
                    .toShort()
            }

            var track: AudioTrack? = null
            try {
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(pcm.size * 2)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.setLoopPoints(0, totalFrames, -1)
                track.play()
                while (whistleRunning) {
                    Thread.sleep(100L)
                }
            } catch (_: InterruptedException) {
                // Clean exit
            } catch (_: Throwable) {
                // Audio device unavailable
            } finally {
                runCatching {
                    track?.stop()
                    track?.release()
                }
                whistleRunning = false
            }
        }.apply {
            isDaemon = true
            name = "AppGo-SOS-Whistle"
            start()
        }
    }

    fun stopWhistle() {
        whistleRunning = false
        whistleThread?.interrupt()
        whistleThread = null
    }

    fun stopAll() {
        stopMorseTorch()
        stopWhistle()
    }

    private fun findTorchCameraId(): String? = runCatching {
        cameraManager?.cameraIdList?.firstOrNull { id ->
            val chars = cameraManager.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }.getOrNull()

    private fun setTorch(cameraId: String, enabled: Boolean) {
        runCatching {
            cameraManager?.setTorchMode(cameraId, enabled)
        }
    }
}

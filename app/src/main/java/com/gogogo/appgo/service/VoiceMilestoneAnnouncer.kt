package com.gogogo.appgo.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Offline voice milestone announcer backed by Android's native TextToSpeech engine.
 * Requests transient ducking audio focus (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`) so music
 * and podcasts smoothly lower volume during prompts and resume immediately afterwards.
 * Zero cloud APIs or third-party SDKs.
 */
class VoiceMilestoneAnnouncer(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val focusRequest: AudioFocusRequest = AudioFocusRequest.Builder(
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
    )
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .setAcceptsDelayedFocusGain(false)
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener { /* transient duck only */ }
        .build()

    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ready: Boolean = false
    @Volatile
    private var pendingText: String? = null
    @Volatile
    private var holdingFocus: Boolean = false

    fun speak(text: String) {
        if (text.isBlank()) return
        val engine = tts
        if (engine == null) {
            pendingText = text
            tts = runCatching { TextToSpeech(appContext, this) }.getOrNull()
            return
        }
        if (!ready) {
            pendingText = text
            return
        }
        requestFocus()
        val ok = runCatching {
            val res = engine.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "appgo_milestone_${System.currentTimeMillis()}",
            )
            res == TextToSpeech.SUCCESS
        }.getOrDefault(false)
        if (!ok) {
            abandonFocus()
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ready = false
            return
        }
        val engine = tts ?: return
        val targetLocale = Locale.getDefault()
        val preferred = if (targetLocale.language.equals("zh", ignoreCase = true)) {
            Locale.SIMPLIFIED_CHINESE
        } else {
            targetLocale
        }
        val langRes = runCatching { engine.setLanguage(preferred) }.getOrNull()
        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
            runCatching { engine.setLanguage(Locale.US) }
        }
        engine.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = abandonFocus()
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = abandonFocus()
                override fun onError(utteranceId: String?, errorCode: Int) = abandonFocus()
                override fun onStop(utteranceId: String?, interrupted: Boolean) = abandonFocus()
            },
        )
        ready = true
        val queued = pendingText
        pendingText = null
        if (!queued.isNullOrBlank()) {
            speak(queued)
        }
    }

    private fun requestFocus() {
        val am = audioManager ?: return
        if (holdingFocus) return
        val result = runCatching { am.requestAudioFocus(focusRequest) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            holdingFocus = true
        }
    }

    private fun abandonFocus() {
        if (!holdingFocus) return
        holdingFocus = false
        runCatching { audioManager?.abandonAudioFocusRequest(focusRequest) }
    }

    fun shutdown() {
        ready = false
        pendingText = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        abandonFocus()
        tts = null
    }

    companion object {
        /**
         * Formats a concise spoken milestone announcement for a completed kilometer.
         */
        fun formatMilestoneText(
            kilometer: Int,
            elapsedSeconds: Long,
            elevationGainMeters: Double,
            isZh: Boolean = true,
        ): String {
            val totalMin = (elapsedSeconds / 60L).coerceAtLeast(0L)
            val sec = (elapsedSeconds % 60L).coerceAtLeast(0L)
            val gainRounded = elevationGainMeters.roundToInt()
            return if (isZh) {
                val timePart = when {
                    totalMin >= 60L -> "用时${totalMin / 60L}小时${totalMin % 60L}分"
                    totalMin > 0L -> "用时${totalMin}分${sec}秒"
                    else -> "用时${sec}秒"
                }
                val gainPart = if (gainRounded > 0) "，累计爬升${gainRounded}米" else ""
                "已完成第${kilometer}公里，${timePart}${gainPart}。"
            } else {
                val timePart = when {
                    totalMin >= 60L -> "${totalMin / 60L} hours ${totalMin % 60L} minutes"
                    totalMin > 0L -> "$totalMin minutes $sec seconds"
                    else -> "$sec seconds"
                }
                val gainPart = if (gainRounded > 0) ", total climb $gainRounded meters" else ""
                "Kilometer $kilometer completed in $timePart$gainPart."
            }
        }
    }
}

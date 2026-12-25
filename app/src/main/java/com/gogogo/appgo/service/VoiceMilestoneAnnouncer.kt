package com.gogogo.appgo.service

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Offline voice milestone announcer backed by Android's native TextToSpeech engine.
 * Zero cloud APIs or third-party SDKs.
 */
class VoiceMilestoneAnnouncer(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ready: Boolean = false
    @Volatile
    private var pendingText: String? = null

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
        runCatching {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "appgo_milestone_${System.currentTimeMillis()}")
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ready = false
            return
        }
        val engine = tts ?: return
        val zhResult = runCatching { engine.setLanguage(Locale.SIMPLIFIED_CHINESE) }.getOrNull()
        if (zhResult == TextToSpeech.LANG_MISSING_DATA || zhResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            runCatching { engine.setLanguage(Locale.getDefault()) }
        }
        ready = true
        val queued = pendingText
        pendingText = null
        if (!queued.isNullOrBlank()) {
            speak(queued)
        }
    }

    fun shutdown() {
        ready = false
        pendingText = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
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
        ): String {
            val totalMin = (elapsedSeconds / 60L).coerceAtLeast(0L)
            val sec = (elapsedSeconds % 60L).coerceAtLeast(0L)
            val timePart = when {
                totalMin >= 60L -> {
                    val h = totalMin / 60L
                    val m = totalMin % 60L
                    "用时${h}小时${m}分"
                }
                totalMin > 0L -> "用时${totalMin}分${sec}秒"
                else -> "用时${sec}秒"
            }
            val gainRounded = elevationGainMeters.roundToInt()
            val gainPart = if (gainRounded > 0) "，累计爬升${gainRounded}米" else ""
            return "已完成第${kilometer}公里，${timePart}${gainPart}。"
        }
    }
}

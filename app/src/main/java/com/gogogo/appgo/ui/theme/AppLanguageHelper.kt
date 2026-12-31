package com.gogogo.appgo.ui.theme

import androidx.core.content.edit
import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

enum class AppLanguageOption(val tag: String) {
    SYSTEM(""),
    ZH("zh-CN"),
    EN("en"),
}

/**
 * Zero-dependency per-app language switcher supporting both Android 13+ native
 * `LocaleManager.applicationLocales` (synced with System Settings) and API 29–32 fallback.
 */
object AppLanguageHelper {
    private const val PREFS = "appgo_language_prefs"
    private const val KEY_TAG = "selected_locale_tag"

    fun currentLanguageTag(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = context.getSystemService(LocaleManager::class.java)
            val tags = lm?.applicationLocales?.toLanguageTags().orEmpty()
            return when {
                tags.startsWith("zh", ignoreCase = true) -> AppLanguageOption.ZH.tag
                tags.startsWith("en", ignoreCase = true) -> AppLanguageOption.EN.tag
                else -> AppLanguageOption.SYSTEM.tag
            }
        }
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TAG, AppLanguageOption.SYSTEM.tag)
            .orEmpty()
    }

    fun applyLanguage(context: Context, tag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = context.getSystemService(LocaleManager::class.java)
            lm?.applicationLocales = if (tag.isBlank()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(tag)
            }
            return
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit {
            putString(KEY_TAG, tag)
        }
        (context as? Activity)?.recreate()
    }

    fun wrapBaseContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = base.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TAG, "")
            .orEmpty()
        if (tag.isBlank()) return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }

    /** Returns a Context whose resources match the active in-app language (safe for Coordinators/Services). */
    fun localizedString(context: Context, resId: Int, vararg args: Any): String {
        val ctx = wrapBaseContext(context)
        return if (args.isEmpty()) ctx.getString(resId) else ctx.getString(resId, *args)
    }
}

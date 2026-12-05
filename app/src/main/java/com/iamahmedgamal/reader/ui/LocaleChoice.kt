package com.iamahmedgamal.reader.ui

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * The interface language. Arabic is the default because the app reads Arabic books; English stays as
 * a second option behind one button. The choice is stored on the device and applied by wrapping the
 * base context, so a phone set to English still opens the app in Arabic with RTL layout.
 */
object LocaleChoice {
    const val AR = LangTag.AR
    const val EN = LangTag.EN
    private const val FILE = "ui"
    private const val KEY = "ui_lang"

    fun current(ctx: Context): String {
        val stored = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)
        return if (stored == null) LangTag.deviceDefault(Locale.getDefault().language) else normalise(stored)
    }

    /** The choice he made, or null when the phone's own language decides. */
    fun stored(ctx: Context): String? =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)?.let { normalise(it) }

    /** null clears the choice, so the app goes back to following the phone. */
    fun setChoice(ctx: Context, tag: String?) {
        val e = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
        if (tag == null) e.remove(KEY) else e.putString(KEY, normalise(tag))
        e.apply()
    }

    fun set(ctx: Context, tag: String) = setChoice(ctx, tag)

    /** Anything unrecognised falls back to Arabic, never to the phone's own locale. */
    fun normalise(tag: String?): String = LangTag.normalise(tag)

    fun other(tag: String): String = LangTag.other(tag)

    fun wrap(base: Context): Context {
        // Latin digits in both languages. Arabic-Indic numerals in a page number read as decoration, and
        // two digit systems in one screen is harder to scan than either one alone; the tag only changes
        // the numbering system, so the language and the RTL layout stay exactly as they were.
        val locale = Locale.forLanguageTag(current(base) + "-u-nu-latn")
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(locale)
        cfg.setLayoutDirection(locale)
        return base.createConfigurationContext(cfg)
    }
}

package com.iamahmedgamal.reader.ui

import android.content.Context

/**
 * Where the reader's text size and leading live between sessions.
 *
 * Its own file, so [TextSize] stays arithmetic a test can run without a phone. The store is one small
 * preferences file, the same way the language choice and the reading progress are kept.
 */
object TextSizePrefs {

    private const val FILE = "text"
    private const val KEY_SIZE = "size"
    private const val KEY_LEAD = "lead"

    fun size(ctx: Context): Int = TextSize.size(read(ctx, KEY_SIZE))

    fun lead(ctx: Context): Int = TextSize.lead(read(ctx, KEY_LEAD))

    fun setSize(ctx: Context, pct: Int) = write(ctx, KEY_SIZE, TextSize.size(pct))

    fun setLead(ctx: Context, pct: Int) = write(ctx, KEY_LEAD, TextSize.lead(pct))

    /** The designed size when nothing was ever set: a reader who never touched the buttons gets the app. */
    private fun read(ctx: Context, key: String): Int =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(key, 100)

    private fun write(ctx: Context, key: String, v: Int) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt(key, v).apply()
    }
}

package com.iamahmedgamal.reader.data

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Play-only distribution: never fetch or install an APK from inside Rawi. */
object PlayStore {
    fun open(ctx: Context): Boolean {
        if (com.iamahmedgamal.reader.BuildConfig.ISOLATED_LAB) return false
        val id = ctx.packageName
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")).setPackage("com.android.vending")
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))
        return runCatching { ctx.startActivity(market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }
            .getOrElse { runCatching { ctx.startActivity(web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false) }
    }
}

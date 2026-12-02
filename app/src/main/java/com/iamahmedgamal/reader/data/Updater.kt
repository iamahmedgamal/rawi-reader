package com.iamahmedgamal.reader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** In-app update: reads a small version.json from a public location, downloads the APK, checks its hash, hands it to the system installer. */
object Updater {
    const val MANIFEST = "https://github.com/iamahmedgamal/reader-updates/releases/latest/download/version.json"

    data class Info(val versionCode: Int, val versionName: String, val apkUrl: String, val sha256: String, val notes: String)

    private fun get(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10000; readTimeout = 20000; instanceFollowRedirects = true
    }

    fun installedCode(ctx: Context): Long {
        val p = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(p)
    }

    /** Returns the newer build, or null when up to date or offline. Never throws. */
    fun check(ctx: Context): Info? = try {
        val c = get(MANIFEST)
        val j = JSONObject(c.inputStream.bufferedReader().readText())
        val info = Info(j.getInt("versionCode"), j.optString("versionName"), j.getString("apkUrl"), j.optString("sha256"), j.optString("notes"))
        if (info.versionCode > installedCode(ctx) && info.apkUrl.startsWith("https://")) info else null
    } catch (e: Throwable) { null }

    /** Downloads and verifies. Returns the APK file, or throws with a readable message. */
    fun download(ctx: Context, info: Info, onProgress: (Int) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val out = File(dir, "update.apk")
        val c = get(info.apkUrl)
        val total = c.contentLength.toLong()
        val md = MessageDigest.getInstance("SHA-256")
        c.inputStream.use { i -> out.outputStream().use { o ->
            val buf = ByteArray(64 * 1024); var done = 0L; var n: Int
            while (i.read(buf).also { n = it } > 0) { o.write(buf, 0, n); md.update(buf, 0, n); done += n; if (total > 0) onProgress((done * 100 / total).toInt()) }
        } }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        if (info.sha256.isNotEmpty() && !hex.equals(info.sha256, true)) { out.delete(); error("Download is corrupted") }
        return out
    }

    /** Opens the system installer. When "install unknown apps" is off, opens that setting first and returns false. */
    fun install(ctx: Context, apk: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", apk)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }
}

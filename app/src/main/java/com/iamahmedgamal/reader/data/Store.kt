package com.iamahmedgamal.reader.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Chapter(val title: String, val text: String)
data class Doc(val id: String, val title: String, val chapters: List<Chapter>)
data class DocMeta(val id: String, val title: String, val chapterCount: Int, val createdAt: Long)
data class Progress(val chapter: Int, val sentence: Int)

/** Plain files + SharedPreferences. No database, no network, nothing paid. */
class Store(private val ctx: Context) {
    private val dir = File(ctx.filesDir, "docs").also { it.mkdirs() }
    private val prefs = ctx.getSharedPreferences("progress", Context.MODE_PRIVATE)

    fun add(title: String, chapters: List<Chapter>): Doc {
        val id = UUID.randomUUID().toString().take(12)
        val doc = Doc(id, title, chapters)
        val arr = JSONArray()
        chapters.forEach { arr.put(JSONObject().put("t", it.title).put("x", it.text)) }
        File(dir, "$id.json").writeText(JSONObject().put("title", title).put("chapters", arr).toString())
        File(dir, "$id.meta").writeText(
            JSONObject().put("title", title).put("n", chapters.size).put("at", System.currentTimeMillis()).toString()
        )
        return doc
    }

    fun list(): List<DocMeta> = (dir.listFiles { f -> f.extension == "meta" } ?: emptyArray()).mapNotNull {
        runCatching {
            val j = JSONObject(it.readText())
            DocMeta(it.nameWithoutExtension, j.getString("title"), j.getInt("n"), j.getLong("at"))
        }.getOrNull()
    }.sortedByDescending { it.createdAt }

    fun load(id: String): Doc? = runCatching {
        val j = JSONObject(File(dir, "$id.json").readText())
        val a = j.getJSONArray("chapters")
        Doc(id, j.getString("title"), (0 until a.length()).map {
            Chapter(a.getJSONObject(it).getString("t"), a.getJSONObject(it).getString("x"))
        })
    }.getOrNull()

    fun delete(id: String) {
        File(dir, "$id.json").delete(); File(dir, "$id.meta").delete()
        prefs.edit().remove("p_$id").apply()
    }

    fun progress(id: String): Progress {
        val s = prefs.getString("p_$id", null) ?: return Progress(0, 0)
        val p = s.split(":")
        return Progress(p.getOrNull(0)?.toIntOrNull() ?: 0, p.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    fun saveProgress(id: String, chapter: Int, sentence: Int) {
        prefs.edit().putString("p_$id", "$chapter:$sentence").apply()
    }

    var lastDocId: String?
        get() = prefs.getString("last", null)
        set(v) { prefs.edit().putString("last", v).apply() }

    var rate: Float
        get() = prefs.getFloat("rate", 1f)
        set(v) { prefs.edit().putFloat("rate", v).apply() }
}

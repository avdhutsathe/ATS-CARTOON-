package com.ats.cartoon

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** एक पात्र / फुगा / फोटो. स्थान व आकार stage च्या प्रमाणात (0..1). */
data class Actor(
    var kind: String,                 // "char:boy", "img:file.png", "text"
    var x0: Float, var y0: Float, var s0: Float,
    var x1: Float, var y1: Float, var s1: Float,
    var flip: Boolean = false,
    var text: String = "",
    var tFrom: Float = 0f,            // दृश्याच्या किती भागापासून दिसेल (0..1)
    var tTo: Float = 1f,
    var color: Int = 0xFFFFFFFF.toInt()
) {
    val moves get() = x0 != x1 || y0 != y1 || s0 != s1

    fun toJson() = JSONObject().apply {
        put("k", kind); put("x0", x0.toDouble()); put("y0", y0.toDouble()); put("s0", s0.toDouble())
        put("x1", x1.toDouble()); put("y1", y1.toDouble()); put("s1", s1.toDouble())
        put("f", flip); put("t", text); put("a", tFrom.toDouble()); put("b", tTo.toDouble()); put("c", color)
    }

    companion object {
        fun from(o: JSONObject) = Actor(
            o.getString("k"),
            o.getDouble("x0").toFloat(), o.getDouble("y0").toFloat(), o.getDouble("s0").toFloat(),
            o.getDouble("x1").toFloat(), o.getDouble("y1").toFloat(), o.getDouble("s1").toFloat(),
            o.optBoolean("f"), o.optString("t"),
            o.optDouble("a", 0.0).toFloat(), o.optDouble("b", 1.0).toFloat(),
            o.optInt("c", 0xFFFFFFFF.toInt())
        )
    }
}

/** एक दृश्य. */
data class Scene(
    var bg: String = "village",       // village, night, sea, room, school, color, img:file
    var bgColor: Int = 0xFF9ED8F0.toInt(),
    var duration: Float = 4f,
    val actors: MutableList<Actor> = mutableListOf()
) {
    fun toJson() = JSONObject().apply {
        put("bg", bg); put("bc", bgColor); put("d", duration.toDouble())
        put("actors", JSONArray().apply { actors.forEach { put(it.toJson()) } })
    }

    fun deepCopy() = Scene(bg, bgColor, duration, actors.map { it.copy() }.toMutableList())

    companion object {
        fun from(o: JSONObject) = Scene(
            o.optString("bg", "village"), o.optInt("bc", 0xFF9ED8F0.toInt()), o.optDouble("d", 4.0).toFloat(),
            o.optJSONArray("actors")?.let { a -> (0 until a.length()).map { Actor.from(a.getJSONObject(it)) } }
                ?.toMutableList() ?: mutableListOf()
        )
    }
}

/** एक प्रकल्प: गोष्ट (story) किंवा flipbook. */
class Project(
    val id: String,
    var name: String,
    val type: String,                 // "story" / "flip"
    val portrait: Boolean,
    var fps: Int = 8,                 // flipbook साठी
    var bgColor: Int = 0xFFFFFFFF.toInt(),
    var frames: Int = 1,
    val scenes: MutableList<Scene> = mutableListOf(),
    var modified: Long = System.currentTimeMillis()
) {
    /** Export आकार */
    val width get() = if (portrait) 720 else 1280
    val height get() = if (portrait) 1280 else 720
    val aspect get() = width.toFloat() / height

    fun dir(ctx: Context) = File(File(ctx.filesDir, "projects"), id).apply { mkdirs() }
    fun narration(ctx: Context) = File(dir(ctx), "narration.m4a")
    fun frameFile(ctx: Context, i: Int) = File(dir(ctx), "frame_$i.png")

    fun save(ctx: Context) {
        modified = System.currentTimeMillis()
        val o = JSONObject().apply {
            put("id", id); put("name", name); put("type", type); put("portrait", portrait)
            put("fps", fps); put("bgColor", bgColor); put("frames", frames); put("modified", modified)
            put("scenes", JSONArray().apply { scenes.forEach { put(it.toJson()) } })
        }
        File(dir(ctx), "project.json").writeText(o.toString())
    }

    companion object {
        fun load(f: File): Project? = try {
            val o = JSONObject(f.readText())
            Project(
                o.getString("id"), o.getString("name"), o.getString("type"), o.optBoolean("portrait"),
                o.optInt("fps", 8), o.optInt("bgColor", 0xFFFFFFFF.toInt()), o.optInt("frames", 1),
                o.optJSONArray("scenes")?.let { a -> (0 until a.length()).map { Scene.from(a.getJSONObject(it)) } }
                    ?.toMutableList() ?: mutableListOf(),
                o.optLong("modified")
            )
        } catch (_: Exception) { null }

        fun all(ctx: Context): List<Project> =
            File(ctx.filesDir, "projects").listFiles()?.mapNotNull { load(File(it, "project.json")) }
                ?.sortedByDescending { it.modified } ?: emptyList()

        fun byId(ctx: Context, id: String) = load(File(File(File(ctx.filesDir, "projects"), id), "project.json"))
    }
}

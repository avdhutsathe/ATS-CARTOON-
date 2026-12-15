package com.ats.cartoon

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** ✏️ Flipbook: प्रत्येक frame काढा → video. */
class FlipbookActivity : AppCompatActivity() {

    private lateinit var project: Project
    private lateinit var draw: DrawView
    private lateinit var strip: LinearLayout
    private lateinit var info: TextView
    private lateinit var btnPlay: MaterialButton
    private lateinit var btnVoice: MaterialButton
    private val d by lazy { resources.displayMetrics.density }
    private var cur = 0
    private val thumbs = HashMap<Int, Bitmap>()
    private val handler = Handler(Looper.getMainLooper())
    private var playing = false
    private var playIdx = 0
    private val recorder by lazy { Recorder(this) }
    private var narrationPlayer: MediaPlayer? = null
    private val bw get() = project.width / 2
    private val bh get() = project.height / 2

    private val micPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startRecording() else toast("Microphone परवानगी लागेल")
    }

    private val penColors = listOf("#2B2118", "#E53935", "#FB8C00", "#FDD835", "#43A047", "#1E88E5", "#8E24AA", "#EC407A", "#795548", "#FFFFFF")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        project = Project.byId(this, intent.getStringExtra("id") ?: "") ?: run { finish(); return }
        buildUi()
        loadFrame(0)
    }

    override fun onPause() {
        super.onPause()
        stopPlay()
        if (recorder.recording) stopRecording()
        saveCurrent()
        project.save(this)
    }

    // ---------- UI ----------

    private fun btn(t: String, filled: Boolean = false, f: () -> Unit) =
        MaterialButton(this, null, if (filled) com.google.android.material.R.attr.materialButtonStyle else com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = t; textSize = 13f; isAllCaps = false; setOnClickListener { f() }
        }

    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding((8 * d).toInt(), (2 * d).toInt(), (8 * d).toInt(), (2 * d).toInt())
    }

    private fun LinearLayout.add(v: View) = addView(v, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = (6 * d).toInt() })
    private fun hs(l: LinearLayout) = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(l) }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(getColor(R.color.bg)) }
        val top = row().apply { setBackgroundColor(Color.parseColor("#2BB3A3")); setPadding((4 * d).toInt(), (6 * d).toInt(), (8 * d).toInt(), (6 * d).toInt()) }
        top.addView(TextView(this).apply {
            text = "←"; textSize = 24f; setTextColor(Color.WHITE); setPadding((12 * d).toInt(), 0, (12 * d).toInt(), 0)
            setOnClickListener { finish() }
        })
        top.addView(TextView(this).apply { text = project.name; textSize = 17f; setTextColor(Color.WHITE); isSingleLine = true },
            LinearLayout.LayoutParams(0, -2, 1f))
        btnPlay = MaterialButton(this).apply {
            text = "▶ पाहा"; setBackgroundColor(Color.WHITE); setTextColor(Color.parseColor("#1E8C80"))
            setOnClickListener { if (playing) stopPlay() else startPlay() }
        }
        top.addView(btnPlay)
        top.addView(MaterialButton(this).apply {
            text = "Video ⬇"; setBackgroundColor(Color.parseColor("#FF7A1A")); setOnClickListener { export() }
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = (6 * d).toInt() })
        root.addView(top)

        draw = DrawView(this).also {
            it.aspect = project.aspect
            it.bgColor = project.bgColor
            it.onStroke = { thumbs.remove(cur); refreshStrip() }
        }
        val box = FrameLayout(this)
        box.addView(draw, FrameLayout.LayoutParams(-1, -1))
        root.addView(box, LinearLayout.LayoutParams(-1, 0, 1f))

        info = TextView(this).apply { textSize = 12f; setTextColor(getColor(R.color.muted)); setPadding((12 * d).toInt(), (4 * d).toInt(), (12 * d).toInt(), 0) }
        root.addView(info)

        // रंग
        val colors = row()
        for (c in penColors) {
            val v = View(this).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor(c)); setStroke((2 * d).toInt(), Color.parseColor("#BBA88F")) }
                setOnClickListener { draw.penColor = Color.parseColor(c); draw.eraser = false; toast("रंग निवडला") }
            }
            colors.addView(v, LinearLayout.LayoutParams((34 * d).toInt(), (34 * d).toInt()).apply { marginEnd = (8 * d).toInt() })
        }
        root.addView(hs(colors))

        // साधने
        val tools = row()
        tools.add(btn("✏️ पातळ") { draw.penSize = 4f; draw.eraser = false })
        tools.add(btn("🖊 मध्यम") { draw.penSize = 9f; draw.eraser = false })
        tools.add(btn("🖌 जाड") { draw.penSize = 18f; draw.eraser = false })
        tools.add(btn("🧽 खोडरबर") { draw.eraser = true })
        tools.add(btn("↶ Undo") { if (!draw.undoLast()) toast("Undo नाही") })
        tools.add(btn("👻 मागचे चित्र") { draw.showOnion = !draw.showOnion; toast(if (draw.showOnion) "मागचे चित्र फिकट दिसेल" else "मागचे चित्र लपवले") })
        tools.add(btn("🗑 पुसा") { draw.clear() })
        tools.add(btn("🎨 पार्श्वभूमी") { bgColor() })
        tools.add(btn("⏩ वेग") { fpsDialog() })
        btnVoice = btn("🎤 आवाज") { voiceMenu() }
        tools.add(btnVoice)
        root.addView(hs(tools))

        // frames
        strip = row()
        root.addView(hs(strip), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (8 * d).toInt() })
        setContentView(root)
    }

    // ---------- Frames ----------

    private fun blank() = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)

    private fun readFrame(i: Int): Bitmap? {
        val f = project.frameFile(this, i)
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inMutable = true; inPreferredConfig = Bitmap.Config.ARGB_8888 })
    }

    private fun loadFrame(i: Int) {
        cur = i.coerceIn(0, project.frames - 1)
        draw.bmp = readFrame(cur) ?: blank()
        draw.onion = if (cur > 0) readFrame(cur - 1) else null
        updateInfo(); refreshStrip()
    }

    private fun saveCurrent() {
        val b = draw.bmp ?: return
        try { project.frameFile(this, cur).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (_: Exception) { }
    }

    private fun goTo(i: Int) { stopPlay(); saveCurrent(); loadFrame(i) }

    /** फाईल नावे सरकवा (मधे frame घालणे / काढणे). */
    private fun shift(from: Int, by: Int) {
        if (by > 0) for (i in project.frames - 1 downTo from) project.frameFile(this, i).renameTo(project.frameFile(this, i + by))
        else for (i in from until project.frames) project.frameFile(this, i).renameTo(project.frameFile(this, i + by))
        thumbs.clear()
    }

    private fun addFrame(copy: Boolean) {
        stopPlay(); saveCurrent()
        val at = cur + 1
        shift(at, 1)
        project.frames++
        val src = project.frameFile(this, cur)
        if (copy && src.exists()) src.copyTo(project.frameFile(this, at), overwrite = true)
        else project.frameFile(this, at).delete()
        project.save(this)
        loadFrame(at)
    }

    private fun deleteFrame() {
        if (project.frames <= 1) { draw.clear(); return }
        stopPlay()
        project.frameFile(this, cur).delete()
        shift(cur + 1, -1)
        project.frames--
        project.save(this)
        loadFrame(cur.coerceAtMost(project.frames - 1))
    }

    private fun thumb(i: Int): Bitmap? {
        thumbs[i]?.let { return it }
        val src = if (i == cur) draw.bmp else BitmapFactory.decodeFile(project.frameFile(this, i).path, BitmapFactory.Options().apply { inSampleSize = 4 })
        val t = src?.let { Bitmap.createScaledBitmap(it, (72 * d * project.aspect / project.aspect).toInt().coerceAtLeast(8), (72 * d / project.aspect).toInt().coerceAtLeast(8), true) }
        if (t != null && i != cur) thumbs[i] = t
        return t
    }

    private fun refreshStrip() {
        strip.removeAllViews()
        val tw = (72 * d).toInt(); val th = (72 * d / project.aspect).toInt().coerceAtLeast(24)
        for (i in 0 until project.frames) {
            val cell = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    setColor(project.bgColor); setStroke((if (i == cur) 3 else 1) * d.toInt(), if (i == cur) Color.parseColor("#FF7A1A") else Color.parseColor("#D7C7B0"))
                }
                setOnClickListener { goTo(i) }
            }
            cell.addView(ImageView(this).apply { setImageBitmap(thumb(i)); scaleType = ImageView.ScaleType.FIT_XY }, FrameLayout.LayoutParams(-1, -1))
            cell.addView(TextView(this).apply { text = "${i + 1}"; textSize = 10f; setTextColor(Color.parseColor("#7A6A5A")); setPadding(4, 0, 4, 0) })
            strip.addView(cell, LinearLayout.LayoutParams(tw, th).apply { marginEnd = (6 * d).toInt() })
        }
        strip.add(btn("+ नवीन", true) { addFrame(false) })
        strip.add(btn("⧉ प्रत") { addFrame(true) })
        strip.add(btn("✕ frame") { deleteFrame() })
    }

    private fun updateInfo() {
        val sec = project.frames.toFloat() / project.fps
        info.text = "Frame ${cur + 1}/${project.frames} · वेग ${project.fps} frames/सेकंद · एकूण %.1f सेकंद · फिकट दिसते ते मागचे चित्र".format(sec)
    }

    // ---------- Preview ----------

    private val tick = object : Runnable {
        override fun run() {
            if (!playing) return
            if (playIdx >= project.frames) {
                if (recorder.recording) { stopRecording(); stopPlay(); return }
                playIdx = 0
            }
            draw.playFrame = composite(playIdx)
            draw.invalidate()
            playIdx++
            handler.postDelayed(this, 1000L / project.fps)
        }
    }

    private fun composite(i: Int): Bitmap? = if (i == cur) draw.bmp else readFrame(i)

    private fun startPlay(withNarration: Boolean = true) {
        saveCurrent()
        playing = true; playIdx = 0
        btnPlay.text = "■ थांबा"
        val f = project.narration(this)
        if (withNarration && f.exists() && f.length() > 0) {
            narrationPlayer = try { MediaPlayer().apply { setDataSource(f.path); prepare(); start() } } catch (_: Exception) { null }
        }
        handler.post(tick)
    }

    private fun stopPlay() {
        playing = false
        handler.removeCallbacks(tick)
        if (::draw.isInitialized) { draw.playFrame = null; draw.invalidate() }
        if (::btnPlay.isInitialized) btnPlay.text = "▶ पाहा"
        narrationPlayer?.release(); narrationPlayer = null
    }

    private fun fpsDialog() {
        val opts = listOf(2, 4, 6, 8, 12, 24)
        MaterialAlertDialogBuilder(this).setTitle("⏩ वेग (frames प्रति सेकंद)")
            .setItems(opts.map { "$it" + when (it) { 2 -> " – खूप हळू"; 8 -> " – सामान्य"; 24 -> " – खूप सरळ"; else -> "" } }.toTypedArray()) { _, w ->
                project.fps = opts[w]; project.save(this); updateInfo()
            }.show()
    }

    private fun bgColor() {
        val colors = listOf("#FFFFFF", "#FFF3E0", "#FFECB3", "#C8E6C9", "#B3E5FC", "#E1BEE7", "#FFCDD2", "#263238")
        val names = arrayOf("पांढरा", "क्रीम", "पिवळा", "हिरवा", "निळा", "जांभळा", "गुलाबी", "काळा")
        MaterialAlertDialogBuilder(this).setTitle("🎨 पार्श्वभूमी रंग").setItems(names) { _, w ->
            project.bgColor = Color.parseColor(colors[w]); draw.bgColor = project.bgColor; project.save(this); refreshStrip()
        }.show()
    }

    // ---------- आवाज ----------

    private fun voiceMenu() {
        if (recorder.recording) { stopRecording(); stopPlay(); return }
        val has = project.narration(this).let { it.exists() && it.length() > 0 }
        val items = if (has) arrayOf("🎤 पुन्हा रेकॉर्ड करा", "🗑 आवाज काढा") else arrayOf("🎤 रेकॉर्ड सुरू करा")
        MaterialAlertDialogBuilder(this).setTitle("🎤 आवाज")
            .setMessage("Animation एकदा सुरुवातीपासून चालेल – पाहत पाहत बोला.")
            .setItems(items) { _, w ->
                if (w == 1) { project.narration(this).delete(); toast("आवाज काढला") }
                else if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
                else micPerm.launch(Manifest.permission.RECORD_AUDIO)
            }.show()
    }

    private fun startRecording() {
        try {
            recorder.start(project.narration(this))
            btnVoice.text = "⏹ थांबवा"
            startPlay(withNarration = false)
            toast("🔴 रेकॉर्ड चालू – बोला")
        } catch (_: Exception) { toast("रेकॉर्ड सुरू झाले नाही") }
    }

    private fun stopRecording() {
        recorder.stop()
        btnVoice.text = "🎤 आवाज"
        toast("आवाज जतन झाला ✓")
    }

    // ---------- Export ----------

    private fun export() {
        stopPlay(); saveCurrent(); project.save(this)
        val vfps = 24
        val frames = (project.frames * vfps / project.fps).coerceAtLeast(1)
        val prog = LinearProgressIndicator(this).apply { max = 100 }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((24 * d).toInt(), (12 * d).toInt(), (24 * d).toInt(), 0); addView(prog) }
        val dlg = MaterialAlertDialogBuilder(this).setTitle("Video तयार होत आहे…").setView(box).setCancelable(false).show()
        lifecycleScope.launch {
            try {
                val w = project.width; val h = project.height
                val dst = RectF(0f, 0f, w.toFloat(), h.toFloat())
                var lastIdx = -1; var lastBmp: Bitmap? = null
                val file = withContext(Dispatchers.Default) {
                    Exporter.export(this@FlipbookActivity, w, h, vfps, frames, project.narration(this@FlipbookActivity),
                        draw = { c, i ->
                            val fi = (i * project.fps / vfps).coerceAtMost(project.frames - 1)
                            if (fi != lastIdx) { lastBmp?.recycle(); lastBmp = readFrame(fi); lastIdx = fi }
                            c.drawColor(project.bgColor)
                            lastBmp?.let { c.drawBitmap(it, null, dst, null) }
                        },
                        progress = { p -> runOnUiThread { prog.setProgressCompat(p, true) } })
                }
                val uri = withContext(Dispatchers.IO) { Exporter.saveToGallery(this@FlipbookActivity, file, project.name) }
                dlg.dismiss()
                MaterialAlertDialogBuilder(this@FlipbookActivity).setTitle("🎉 Video तयार!")
                    .setMessage("Gallery मध्ये: Movies / ATS Cartoon")
                    .setPositiveButton("पाहा") { _, _ -> openVideo(this@FlipbookActivity, uri, false) }
                    .setNeutralButton("शेअर") { _, _ -> openVideo(this@FlipbookActivity, uri, true) }
                    .setNegativeButton("ठीक", null).show()
            } catch (e: Throwable) {
                dlg.dismiss()
                MaterialAlertDialogBuilder(this@FlipbookActivity).setTitle("Video बनवता आला नाही")
                    .setMessage(e.message ?: e.javaClass.simpleName).setPositiveButton("ठीक", null).show()
            }
        }
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    @Suppress("unused") private fun unusedUri(u: Uri) = File(u.path ?: "")
}

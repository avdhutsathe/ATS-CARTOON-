package com.ats.cartoon

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.slider.RangeSlider
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 🎬 गोष्ट (animation) editor. */
class StoryActivity : AppCompatActivity() {

    private lateinit var project: Project
    private lateinit var renderer: SceneRenderer
    private lateinit var stage: StageView
    private lateinit var sceneBar: LinearLayout
    private lateinit var actorBar: View
    private lateinit var hint: TextView
    private lateinit var btnPlay: MaterialButton
    private lateinit var btnVoice: MaterialButton
    private lateinit var btnText: MaterialButton
    private val recorder by lazy { Recorder(this) }
    private var narrationPlayer: MediaPlayer? = null
    private val d by lazy { resources.displayMetrics.density }

    private var pickTarget = "actor"   // actor / bg
    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importImage(uri)
    }
    private val micPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startRecording() else toast("आवाजासाठी microphone परवानगी लागेल")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        project = Project.byId(this, intent.getStringExtra("id") ?: "") ?: run { finish(); return }
        if (project.scenes.isEmpty()) project.scenes += defaultScene()
        renderer = SceneRenderer(this, project)
        buildUi()
        refreshScenes()
    }

    override fun onPause() {
        super.onPause()
        if (recorder.recording) stopRecording()
        stopPreview()
        project.save(this)
    }

    private fun defaultScene() = Scene("village", duration = 4f).apply {
        actors += Actor("char:boy", 0.15f, 0.68f, 0.35f, 0.75f, 0.68f, 0.35f)
        actors += Actor("char:sun", 0.85f, 0.18f, 0.18f, 0.85f, 0.18f, 0.18f)
    }

    // ---------------- UI ----------------

    private fun btn(text: String, tonal: Boolean = true, onClick: () -> Unit) =
        MaterialButton(this, null, if (tonal) com.google.android.material.R.attr.materialButtonOutlinedStyle else com.google.android.material.R.attr.materialButtonStyle).apply {
            this.text = text; textSize = 13f; isAllCaps = false
            setOnClickListener { onClick() }
        }

    private fun row(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding((8 * d).toInt(), (2 * d).toInt(), (8 * d).toInt(), (2 * d).toInt())
    }

    private fun scroll(inner: LinearLayout) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false; addView(inner)
    }

    private fun LinearLayout.add(v: View) = addView(v, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = (6 * d).toInt() })

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(getColor(R.color.bg)) }

        val top = row().apply { setBackgroundColor(Color.parseColor("#E8650C")); setPadding((4 * d).toInt(), (6 * d).toInt(), (8 * d).toInt(), (6 * d).toInt()) }
        top.addView(TextView(this).apply {
            text = "←"; textSize = 24f; setTextColor(Color.WHITE); setPadding((12 * d).toInt(), 0, (12 * d).toInt(), 0)
            setOnClickListener { finish() }
        })
        top.addView(TextView(this).apply {
            text = project.name; textSize = 17f; setTextColor(Color.WHITE); isSingleLine = true
            setOnClickListener { rename(this) }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        btnPlay = MaterialButton(this).apply {
            text = "▶ पाहा"; setBackgroundColor(Color.WHITE); setTextColor(Color.parseColor("#E8650C"))
            setOnClickListener { if (stage.isPlaying) stopPreview() else startPreview() }
        }
        top.addView(btnPlay)
        top.addView(MaterialButton(this).apply {
            text = "Video ⬇"; setBackgroundColor(Color.parseColor("#2BB3A3"))
            setOnClickListener { export() }
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = (6 * d).toInt() })
        root.addView(top)

        sceneBar = row()
        root.addView(scroll(sceneBar))

        stage = StageView(this).also {
            it.project = project; it.renderer = renderer
            it.onSelect = { i -> updateActorBar(i) }
            it.onChanged = { project.save(this) }
            it.onPlayEnd = { stopPreview() }
        }
        val stageBox = FrameLayout(this)
        stageBox.addView(stage, FrameLayout.LayoutParams(-1, -1))
        root.addView(stageBox, LinearLayout.LayoutParams(-1, 0, 1f))

        val modeRow = row()
        val toggle = MaterialButtonToggleGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        val bStart = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply { id = View.generateViewId(); text = "① सुरुवातीची जागा"; textSize = 12.5f }
        val bEnd = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply { id = View.generateViewId(); text = "② शेवटची जागा"; textSize = 12.5f }
        toggle.addView(bStart); toggle.addView(bEnd)
        toggle.check(bStart.id)
        toggle.addOnButtonCheckedListener { _, id, checked -> if (checked) { stage.mode = if (id == bEnd.id) 1 else 0; updateHint() } }
        modeRow.addView(toggle)
        root.addView(modeRow)

        hint = TextView(this).apply { setTextColor(getColor(R.color.muted)); textSize = 12f; setPadding((12 * d).toInt(), 0, (12 * d).toInt(), (2 * d).toInt()) }
        root.addView(hint)

        // निवडलेल्या पात्रासाठी
        val ab = row()
        ab.add(btn("↔ उलटा") { cur()?.let { it.flip = !it.flip; changed() } })
        btnText = btn("✎ मजकूर") { cur()?.let { a -> textDialog(a.text) { a.text = it; changed() } } }
        ab.add(btnText)
        ab.add(btn("📍 हलू नये") { cur()?.let { a -> if (stage.mode == 0) { a.x1 = a.x0; a.y1 = a.y0; a.s1 = a.s0 } else { a.x0 = a.x1; a.y0 = a.y1; a.s0 = a.s1 }; changed() } })
        ab.add(btn("⏱ कधी दिसेल") { cur()?.let { visibilityDialog(it) } })
        ab.add(btn("⬆ पुढे") { val i = stage.selected; val l = stage.scene.actors; if (i in 0 until l.size - 1) { l.add(l.removeAt(i)); stage.select(l.size - 1); changed() } })
        ab.add(btn("⧉ प्रत") { cur()?.let { a -> stage.scene.actors += a.copy(x0 = a.x0 + 0.05f, x1 = a.x1 + 0.05f); stage.select(stage.scene.actors.size - 1); changed() } })
        ab.add(btn("🗑 काढा") { val i = stage.selected; if (i >= 0) { stage.scene.actors.removeAt(i); stage.select(-1); changed() } })
        actorBar = scroll(ab).apply { visibility = View.GONE }
        root.addView(actorBar)

        // जोडा
        val tools = row()
        tools.add(btn("+ पात्र", false) { charPicker() })
        tools.add(btn("💬 संवाद", false) { textDialog("") { addText(it) } })
        tools.add(btn("🖼 फोटो") { pickTarget = "actor"; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
        tools.add(btn("🏞 पार्श्वभूमी") { bgPicker() })
        tools.add(btn("⏱ वेळ") { durationDialog() })
        btnVoice = btn("🎤 आवाज") { voiceMenu() }
        tools.add(btnVoice)
        root.addView(scroll(tools), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (8 * d).toInt() })

        setContentView(root)
        updateHint()
    }

    private fun cur(): Actor? = stage.scene.actors.getOrNull(stage.selected)

    private fun changed() { stage.invalidate(); project.save(this); updateActorBar(stage.selected) }

    private fun updateActorBar(i: Int) {
        val a = stage.scene.actors.getOrNull(i)
        actorBar.visibility = if (a != null) View.VISIBLE else View.GONE
        btnText.visibility = if (a?.kind == "text") View.VISIBLE else View.GONE
        updateHint()
    }

    private fun updateHint() {
        hint.text = when {
            stage.mode == 0 -> "पात्र ओढा = जागा, दोन बोटे = मोठे/लहान. हलवायचे असल्यास ② निवडून शेवटची जागा ठरवा."
            else -> "② शेवटची जागा: पात्र जिथे पोचायला हवे तिथे ओढा. ▶ पाहा ने हालचाल दिसेल."
        }
    }

    // ---------------- दृश्ये ----------------

    private fun refreshScenes() {
        sceneBar.removeAllViews()
        project.scenes.forEachIndexed { i, s ->
            val b = MaterialButton(this, null, if (i == stage.sceneIndex) com.google.android.material.R.attr.materialButtonStyle
            else com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "दृश्य ${i + 1} · ${s.duration.toInt()}s"; textSize = 12.5f
                setOnClickListener { stage.sceneIndex = i; refreshScenes(); updateActorBar(-1) }
                setOnLongClickListener { sceneMenu(i); true }
            }
            sceneBar.add(b)
        }
        sceneBar.add(btn("+ दृश्य") {
            val last = project.scenes.last()
            project.scenes += Scene(last.bg, last.bgColor, 4f)
            stage.sceneIndex = project.scenes.size - 1
            project.save(this); refreshScenes()
            toast("नवीन दृश्य – पात्र जोडा")
        })
        sceneBar.add(TextView(this).apply { text = "दाबून धरा = पर्याय"; textSize = 11f; setTextColor(getColor(R.color.muted)) })
    }

    private fun sceneMenu(i: Int) {
        MaterialAlertDialogBuilder(this)
            .setTitle("दृश्य ${i + 1}")
            .setItems(arrayOf("प्रत बनवा (पुढचे दृश्य)", "डावीकडे सरकवा", "काढून टाका")) { _, w ->
                when (w) {
                    0 -> { project.scenes.add(i + 1, project.scenes[i].deepCopy()); stage.sceneIndex = i + 1 }
                    1 -> if (i > 0) { project.scenes.add(i - 1, project.scenes.removeAt(i)); stage.sceneIndex = i - 1 }
                    2 -> if (project.scenes.size > 1) { project.scenes.removeAt(i); stage.sceneIndex = 0 } else toast("किमान एक दृश्य हवे")
                }
                project.save(this); refreshScenes(); updateActorBar(-1)
            }.show()
    }

    // ---------------- जोडणे ----------------

    private fun addActor(kind: String, size: Float) {
        val n = stage.scene.actors.size
        val x = 0.3f + (n % 4) * 0.12f
        stage.scene.actors += Actor(kind, x, 0.62f, size, x, 0.62f, size)
        stage.select(stage.scene.actors.size - 1)
        changed()
    }

    private fun addText(t: String) {
        if (t.isBlank()) return
        stage.scene.actors += Actor("text", 0.5f, 0.25f, 0.2f, 0.5f, 0.25f, 0.2f, text = t)
        stage.select(stage.scene.actors.size - 1)
        changed()
    }

    private fun charPicker() {
        val grid = GridLayout(this).apply { columnCount = 4; setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), 0) }
        var dlg: AlertDialog? = null
        for ((k, label) in Painter.characters) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
                setOnClickListener {
                    val size = when (k) { "house", "tree" -> 0.45f; "sun", "moon", "cloud" -> 0.2f; "butterfly", "bird", "ball", "star", "flower" -> 0.15f; else -> 0.35f }
                    addActor("char:$k", size); dlg?.dismiss()
                }
            }
            cell.addView(CharPreview(this, k), LinearLayout.LayoutParams((64 * d).toInt(), (64 * d).toInt()))
            cell.addView(TextView(this).apply { text = label; textSize = 12f; gravity = Gravity.CENTER })
            grid.addView(cell)
        }
        val sv = android.widget.ScrollView(this).apply { addView(grid) }
        dlg = MaterialAlertDialogBuilder(this).setTitle("पात्र निवडा").setView(sv).setNegativeButton("रद्द", null).show()
    }

    private fun bgPicker() {
        val labels = Painter.backgrounds.map { it.second } + "📷 माझा फोटो"
        MaterialAlertDialogBuilder(this)
            .setTitle("पार्श्वभूमी")
            .setItems(labels.toTypedArray()) { _, w ->
                if (w == Painter.backgrounds.size) {
                    pickTarget = "bg"; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } else {
                    val key = Painter.backgrounds[w].first
                    if (key == "color") colorPicker { c -> stage.scene.bg = "color"; stage.scene.bgColor = c; changed() }
                    else { stage.scene.bg = key; changed() }
                }
            }.show()
    }

    private fun colorPicker(onPick: (Int) -> Unit) {
        val colors = listOf("#FFFFFF", "#FFF3E0", "#FFECB3", "#C8E6C9", "#B3E5FC", "#E1BEE7", "#FFCDD2", "#263238")
        val names = arrayOf("पांढरा", "क्रीम", "पिवळा", "हिरवा", "निळा", "जांभळा", "गुलाबी", "काळा")
        MaterialAlertDialogBuilder(this).setTitle("रंग").setItems(names) { _, w -> onPick(Color.parseColor(colors[w])) }.show()
    }

    private fun importImage(uri: Uri) {
        lifecycleScope.launch {
            val name = withContext(Dispatchers.IO) {
                try {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
                    var s = 1
                    while (maxOf(o.outWidth, o.outHeight) / s > 1600) s *= 2
                    val b = contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
                    } ?: return@withContext null
                    val png = b.hasAlpha()
                    val n = "img_${System.currentTimeMillis()}." + if (png) "png" else "jpg"
                    File(project.dir(this@StoryActivity), n).outputStream().use {
                        b.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, it)
                    }
                    n
                } catch (_: Exception) { null }
            } ?: run { toast("फोटो उघडता आला नाही"); return@launch }
            if (pickTarget == "bg") { stage.scene.bg = "img:$name"; changed() }
            else addActor("img:$name", 0.4f)
        }
    }

    // ---------------- dialogs ----------------

    private fun textDialog(old: String, onOk: (String) -> Unit) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((22 * d).toInt(), (8 * d).toInt(), (22 * d).toInt(), 0) }
        val til = TextInputLayout(this).apply { hint = "संवाद (मराठी चालेल)" }
        val et = TextInputEditText(til.context).apply {
            setText(old); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE; minLines = 2
        }
        til.addView(et); box.addView(til)
        MaterialAlertDialogBuilder(this).setTitle("💬 संवादाचा फुगा").setView(box)
            .setNegativeButton("रद्द", null)
            .setPositiveButton("ठीक") { _, _ -> onOk(et.text?.toString().orEmpty().trim()) }
            .show()
    }

    private fun durationDialog() {
        val sc = stage.scene
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((22 * d).toInt(), (8 * d).toInt(), (22 * d).toInt(), 0) }
        val label = TextView(this).apply { text = "${sc.duration.toInt()} सेकंद"; textSize = 18f }
        val sl = Slider(this).apply {
            valueFrom = 1f; valueTo = 30f; stepSize = 1f; value = sc.duration.coerceIn(1f, 30f)
            addOnChangeListener { _, v, _ -> label.text = "${v.toInt()} सेकंद" }
        }
        box.addView(label); box.addView(sl)
        MaterialAlertDialogBuilder(this).setTitle("⏱ या दृश्याची वेळ").setView(box)
            .setNegativeButton("रद्द", null)
            .setPositiveButton("ठीक") { _, _ -> sc.duration = sl.value; project.save(this); refreshScenes() }
            .show()
    }

    private fun visibilityDialog(a: Actor) {
        val dur = stage.scene.duration
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((22 * d).toInt(), (8 * d).toInt(), (22 * d).toInt(), 0) }
        val label = TextView(this).apply { textSize = 16f }
        val rs = RangeSlider(this).apply {
            valueFrom = 0f; valueTo = dur; stepSize = if (dur >= 2) 0.5f else 0.1f
            values = listOf((a.tFrom * dur).coerceIn(0f, dur), (a.tTo * dur).coerceIn(0f, dur))
        }
        fun upd() { label.text = "%.1f ते %.1f सेकंद (हालचालही याच वेळेत)".format(rs.values[0], rs.values[1]) }
        rs.addOnChangeListener { _, _, _ -> upd() }; upd()
        box.addView(label); box.addView(rs)
        MaterialAlertDialogBuilder(this).setTitle("⏱ कधी दिसेल").setView(box)
            .setNegativeButton("रद्द", null)
            .setPositiveButton("ठीक") { _, _ ->
                a.tFrom = rs.values[0] / dur; a.tTo = maxOf(rs.values[1] / dur, a.tFrom + 0.01f); changed()
            }.show()
    }

    private fun rename(tv: TextView) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((22 * d).toInt(), (8 * d).toInt(), (22 * d).toInt(), 0) }
        val til = TextInputLayout(this).apply { hint = "नाव" }
        val et = TextInputEditText(til.context).apply { setText(project.name) }
        til.addView(et); box.addView(til)
        MaterialAlertDialogBuilder(this).setTitle("गोष्टीचे नाव").setView(box).setNegativeButton("रद्द", null)
            .setPositiveButton("ठीक") { _, _ -> project.name = et.text?.toString()?.trim().orEmpty().ifEmpty { project.name }; tv.text = project.name; project.save(this) }
            .show()
    }

    // ---------------- Preview व आवाज ----------------

    private fun startPreview(withNarration: Boolean = true) {
        stage.play()
        btnPlay.text = "■ थांबा"
        val f = project.narration(this)
        if (withNarration && f.exists() && f.length() > 0) {
            narrationPlayer = try { MediaPlayer().apply { setDataSource(f.path); prepare(); start() } } catch (_: Exception) { null }
        }
    }

    private fun stopPreview() {
        if (::stage.isInitialized) stage.stop()
        if (::btnPlay.isInitialized) btnPlay.text = "▶ पाहा"
        narrationPlayer?.release(); narrationPlayer = null
        if (recorder.recording) stopRecording()
    }

    private fun voiceMenu() {
        if (recorder.recording) { stopRecording(); return }
        val has = project.narration(this).let { it.exists() && it.length() > 0 }
        val items = if (has) arrayOf("🎤 पुन्हा रेकॉर्ड करा", "🗑 आवाज काढा") else arrayOf("🎤 रेकॉर्ड सुरू करा")
        MaterialAlertDialogBuilder(this)
            .setTitle("🎤 निवेदन / आवाज")
            .setMessage("गोष्ट सुरुवातीपासून चालू होईल. ती पाहत पाहत बोला – तुमचा आवाज video सोबत जाईल.")
            .setItems(items) { _, w ->
                if (w == 1) { project.narration(this).delete(); toast("आवाज काढला") }
                else if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
                else micPerm.launch(Manifest.permission.RECORD_AUDIO)
            }.show()
    }

    private fun startRecording() {
        try {
            recorder.start(project.narration(this))
            btnVoice.text = "⏹ रेकॉर्ड थांबवा"
            startPreview(withNarration = false)
            toast("🔴 रेकॉर्ड चालू – बोला")
        } catch (e: Exception) { toast("रेकॉर्ड सुरू झाले नाही") }
    }

    private fun stopRecording() {
        recorder.stop()
        btnVoice.text = "🎤 आवाज"
        toast("आवाज जतन झाला ✓")
    }

    // ---------------- Export ----------------

    private fun export() {
        stopPreview()
        project.save(this)
        val fps = 24
        val total = renderer.totalSec()
        val frames = (total * fps).toInt().coerceAtLeast(1)
        val prog = LinearProgressIndicator(this).apply { max = 100; isIndeterminate = false }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((24 * d).toInt(), (12 * d).toInt(), (24 * d).toInt(), 0); addView(prog) }
        val dlg = MaterialAlertDialogBuilder(this).setTitle("Video तयार होत आहे…").setView(box).setCancelable(false).show()
        lifecycleScope.launch {
            try {
                val w = project.width; val h = project.height
                val exportRenderer = SceneRenderer(this@StoryActivity, project)
                val file = withContext(Dispatchers.Default) {
                    Exporter.export(this@StoryActivity, w, h, fps, frames, project.narration(this@StoryActivity),
                        draw = { c, i -> exportRenderer.drawAt(c, w.toFloat(), h.toFloat(), i.toFloat() / fps) },
                        progress = { p -> runOnUiThread { prog.setProgressCompat(p, true) } })
                }
                val uri = withContext(Dispatchers.IO) { Exporter.saveToGallery(this@StoryActivity, file, project.name) }
                dlg.dismiss()
                done(uri)
            } catch (e: Throwable) {
                dlg.dismiss()
                MaterialAlertDialogBuilder(this@StoryActivity).setTitle("Video बनवता आला नाही")
                    .setMessage(e.message ?: e.javaClass.simpleName).setPositiveButton("ठीक", null).show()
            }
        }
    }

    private fun done(uri: Uri) {
        MaterialAlertDialogBuilder(this)
            .setTitle("🎉 Video तयार!")
            .setMessage("Gallery मध्ये: Movies / ATS Cartoon")
            .setPositiveButton("पाहा") { _, _ -> openVideo(this, uri, false) }
            .setNeutralButton("शेअर") { _, _ -> openVideo(this, uri, true) }
            .setNegativeButton("ठीक", null)
            .show()
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
}

fun openVideo(a: AppCompatActivity, uri: Uri, share: Boolean) {
    val u = if (uri.scheme == "file") androidx.core.content.FileProvider.getUriForFile(a, a.packageName + ".files", File(uri.path!!)) else uri
    val i = if (share) Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, u)
    else Intent(Intent.ACTION_VIEW).setDataAndType(u, "video/mp4")
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { a.startActivity(Intent.createChooser(i, if (share) "शेअर करा" else "पाहा")) } catch (_: Exception) { }
}

package com.ats.cartoon

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.Date
import java.util.UUID

/** मुख्य स्क्रीन: नवीन गोष्ट / Flipbook आणि जुने प्रकल्प. */
class MainActivity : AppCompatActivity() {

    private lateinit var list: LinearLayout
    private val d by lazy { resources.displayMetrics.density }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((16 * d).toInt(), (20 * d).toInt(), (16 * d).toInt(), (16 * d).toInt()) }
        root.addView(TextView(this).apply { text = "ATS CARTOON"; textSize = 28f; setTextColor(getColor(R.color.ink)); setTypeface(typeface, android.graphics.Typeface.BOLD) })
        root.addView(TextView(this).apply { text = "स्वतःचे कार्टून video बनवा · इंटरनेटशिवाय"; textSize = 14f; setTextColor(getColor(R.color.muted)) })

        root.addView(bigCard("🎬  नवीन गोष्ट (Animation)", "पार्श्वभूमी, पात्रे, हालचाल, संवाद व आवाज", Color.parseColor("#FF7A1A")) { create("story") },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = (20 * d).toInt() })
        root.addView(bigCard("✏️  नवीन Flipbook", "प्रत्येक frame बोटाने काढा → हलणारे चित्र", Color.parseColor("#2BB3A3")) { create("flip") },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = (12 * d).toInt() })

        root.addView(TextView(this).apply { text = "माझे प्रकल्प"; textSize = 19f; setTextColor(getColor(R.color.ink)); setTypeface(typeface, android.graphics.Typeface.BOLD) },
            LinearLayout.LayoutParams(-2, -2).apply { topMargin = (26 * d).toInt(); bottomMargin = (6 * d).toInt() })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)
        root.addView(TextView(this).apply {
            text = "बनलेले video: Gallery → Movies / ATS Cartoon"; textSize = 12f; setTextColor(getColor(R.color.muted))
        }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = (16 * d).toInt() })
        setContentView(ScrollView(this).apply { setBackgroundColor(getColor(R.color.bg)); addView(root) })
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun bigCard(title: String, sub: String, color: Int, onClick: () -> Unit) = MaterialCardView(this).apply {
        radius = 18 * d; cardElevation = 3 * d; setCardBackgroundColor(color); strokeWidth = 0
        setOnClickListener { onClick() }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding((20 * d).toInt(), (20 * d).toInt(), (20 * d).toInt(), (20 * d).toInt())
            addView(TextView(context).apply { text = title; textSize = 20f; setTextColor(Color.WHITE); setTypeface(typeface, android.graphics.Typeface.BOLD) })
            addView(TextView(context).apply { text = sub; textSize = 13.5f; setTextColor(Color.parseColor("#F2FFFFFF")) })
        })
    }

    private fun refresh() {
        list.removeAllViews()
        val ps = Project.all(this)
        if (ps.isEmpty()) {
            list.addView(TextView(this).apply { text = "अजून एकही प्रकल्प नाही. वरून सुरुवात करा!"; setTextColor(getColor(R.color.muted)); setPadding(0, (12 * d).toInt(), 0, 0) })
        }
        for (p in ps) {
            val card = MaterialCardView(this).apply {
                radius = 14 * d; cardElevation = 1 * d; setCardBackgroundColor(Color.WHITE); strokeWidth = 0
                setOnClickListener { open(p) }
                setOnLongClickListener { menu(p); true }
            }
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding((14 * d).toInt(), (12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt())
            }
            r.addView(TextView(this).apply { text = if (p.type == "story") "🎬" else "✏️"; textSize = 26f })
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((12 * d).toInt(), 0, 0, 0) }
            col.addView(TextView(this).apply { text = p.name; textSize = 16f; setTextColor(getColor(R.color.ink)) })
            val detail = if (p.type == "story") "${p.scenes.size} दृश्ये" else "${p.frames} frames"
            col.addView(TextView(this).apply {
                text = "$detail · ${if (p.portrait) "उभा 9:16" else "आडवा 16:9"} · ${DateFormat.format("dd MMM, hh:mm a", Date(p.modified))}"
                textSize = 12f; setTextColor(getColor(R.color.muted))
            })
            r.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
                text = "⋮"; textSize = 20f; setOnClickListener { menu(p) }
            })
            card.addView(r)
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (8 * d).toInt() })
        }
    }

    private fun open(p: Project) {
        startActivity(Intent(this, if (p.type == "story") StoryActivity::class.java else FlipbookActivity::class.java).putExtra("id", p.id))
    }

    private fun menu(p: Project) {
        MaterialAlertDialogBuilder(this).setTitle(p.name)
            .setItems(arrayOf("उघडा", "काढून टाका")) { _, w ->
                if (w == 0) open(p)
                else MaterialAlertDialogBuilder(this).setTitle("काढून टाकायचे?").setMessage(p.name + "\n(बनलेले video Gallery मध्ये राहतील)")
                    .setNegativeButton("रद्द", null)
                    .setPositiveButton("काढा") { _, _ -> p.dir(this).deleteRecursively(); refresh() }.show()
            }.show()
    }

    private fun create(type: String) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((22 * d).toInt(), (8 * d).toInt(), (22 * d).toInt(), 0) }
        val til = TextInputLayout(this).apply { hint = "नाव" }
        val et = TextInputEditText(til.context).apply { setText(if (type == "story") "माझी गोष्ट" else "माझे चित्र") }
        til.addView(et); box.addView(til)
        box.addView(TextView(this).apply { text = "Video चा आकार"; setPadding(0, (12 * d).toInt(), 0, 0) })
        val group = android.widget.RadioGroup(this)
        val land = android.widget.RadioButton(this).apply { id = View.generateViewId(); text = "आडवा 16:9 (YouTube, TV)"; isChecked = true }
        val port = android.widget.RadioButton(this).apply { id = View.generateViewId(); text = "उभा 9:16 (Reels, Status, Shorts)" }
        group.addView(land); group.addView(port); box.addView(group)
        MaterialAlertDialogBuilder(this).setTitle(if (type == "story") "🎬 नवीन गोष्ट" else "✏️ नवीन Flipbook").setView(box)
            .setNegativeButton("रद्द", null)
            .setPositiveButton("सुरू करा") { _, _ ->
                val p = Project(UUID.randomUUID().toString(), et.text?.toString()?.trim().orEmpty().ifEmpty { "Cartoon" }, type, port.isChecked)
                p.save(this)
                open(p)
            }.show()
    }
}

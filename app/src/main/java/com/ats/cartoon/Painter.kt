package com.ats.cartoon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** अंगभूत कार्टून पात्रे व पार्श्वभूमी – सर्व Canvas ने काढलेले (इंटरनेट/फाईल्स नकोत). */
object Painter {

    val characters = listOf(
        "boy" to "मुलगा", "girl" to "मुलगी", "man" to "बाबा", "cat" to "मांजर", "dog" to "कुत्रा",
        "bird" to "पक्षी", "butterfly" to "फुलपाखरू", "sun" to "सूर्य", "moon" to "चंद्र", "cloud" to "ढग",
        "tree" to "झाड", "flower" to "फूल", "house" to "घर", "car" to "गाडी", "ball" to "चेंडू", "star" to "तारा"
    )

    val backgrounds = listOf(
        "village" to "गाव / शेत", "night" to "रात्र", "sea" to "समुद्र", "room" to "घरात",
        "school" to "शाळा (फळा)", "forest" to "जंगल", "color" to "साधा रंग"
    )

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = Color.parseColor("#2B2118")
    }

    private fun fill(c: Int): Paint { p.style = Paint.Style.FILL; p.shader = null; p.color = c; return p }
    private fun line(w: Float, c: Int = Color.parseColor("#2B2118")): Paint { stroke.strokeWidth = w; stroke.color = c; return stroke }

    // ---------------- पार्श्वभूमी ----------------

    fun drawBackground(c: Canvas, w: Float, h: Float, bg: String, bgColor: Int, t: Float, image: Bitmap?) {
        when (bg) {
            "night" -> {
                p.shader = LinearGradient(0f, 0f, 0f, h, Color.parseColor("#0B1B3F"), Color.parseColor("#2C3E7A"), Shader.TileMode.CLAMP)
                p.style = Paint.Style.FILL; c.drawRect(0f, 0f, w, h, p); p.shader = null
                val rnd = java.util.Random(7)
                repeat(40) {
                    val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h * 0.6f
                    val tw = 0.6f + 0.4f * sin(t * 3 + it).toFloat()
                    c.drawCircle(x, y, h * 0.004f * tw + 1f, fill(Color.argb((200 * tw).toInt(), 255, 255, 220)))
                }
                c.drawCircle(w * 0.82f, h * 0.18f, h * 0.08f, fill(Color.parseColor("#FFF6C8")))
                c.drawCircle(w * 0.85f, h * 0.16f, h * 0.075f, fill(Color.parseColor("#1A2B5C")))
                hills(c, w, h, Color.parseColor("#1E3A2B"), Color.parseColor("#163024"))
            }
            "sea" -> {
                sky(c, w, h, "#7FD3F5", "#D8F3FF")
                c.drawCircle(w * 0.18f, h * 0.18f, h * 0.08f, fill(Color.parseColor("#FFD54F")))
                val seaTop = h * 0.55f
                c.drawRect(0f, seaTop, w, h * 0.82f, fill(Color.parseColor("#1E88C8")))
                for (row in 0..3) {
                    val y = seaTop + row * h * 0.07f + h * 0.03f
                    val path = Path()
                    var x = -w * 0.1f + (t * 40 * (row + 1)) % (w * 0.1f)
                    path.moveTo(x, y)
                    while (x < w * 1.1f) { path.quadTo(x + w * 0.025f, y - h * 0.015f, x + w * 0.05f, y); x += w * 0.05f }
                    c.drawPath(path, line(h * 0.006f, Color.parseColor("#BFE9FF")))
                }
                c.drawRect(0f, h * 0.82f, w, h, fill(Color.parseColor("#F2D18B")))
            }
            "room" -> {
                c.drawRect(0f, 0f, w, h * 0.75f, fill(Color.parseColor("#F7E3C3")))
                c.drawRect(0f, h * 0.75f, w, h, fill(Color.parseColor("#B07A4A")))
                c.drawRect(0f, h * 0.74f, w, h * 0.76f, fill(Color.parseColor("#8A5A32")))
                val wr = RectF(w * 0.62f, h * 0.15f, w * 0.88f, h * 0.48f)
                c.drawRect(wr, fill(Color.parseColor("#AEE3FA")))
                c.drawRect(wr, line(h * 0.012f, Color.parseColor("#8A5A32")))
                c.drawLine(wr.centerX(), wr.top, wr.centerX(), wr.bottom, stroke)
                c.drawLine(wr.left, wr.centerY(), wr.right, wr.centerY(), stroke)
                c.drawRect(w * 0.08f, h * 0.2f, w * 0.26f, h * 0.42f, fill(Color.parseColor("#E57373")))
                c.drawRect(w * 0.08f, h * 0.2f, w * 0.26f, h * 0.42f, line(h * 0.008f, Color.parseColor("#8A5A32")))
            }
            "school" -> {
                c.drawRect(0f, 0f, w, h, fill(Color.parseColor("#F3E9D2")))
                val b = RectF(w * 0.1f, h * 0.1f, w * 0.9f, h * 0.62f)
                c.drawRect(b, fill(Color.parseColor("#2F5D3A")))
                c.drawRect(b, line(h * 0.02f, Color.parseColor("#8A5A32")))
                c.drawRect(0f, h * 0.8f, w, h, fill(Color.parseColor("#C8A27A")))
            }
            "forest" -> {
                sky(c, w, h, "#9ED8F0", "#E6F7FF")
                hills(c, w, h, Color.parseColor("#5BAF4A"), Color.parseColor("#3E8E3A"))
                for (i in 0..6) {
                    val x = w * (0.05f + i * 0.15f)
                    val s = h * (0.35f + 0.08f * ((i * 37) % 3))
                    drawChar(c, "tree", x, h * 0.78f - s / 2, s, t + i, false)
                }
            }
            "color" -> c.drawRect(0f, 0f, w, h, fill(bgColor))
            else -> {
                if (bg.startsWith("img:") && image != null) {
                    val s = max(w / image.width, h / image.height)
                    val dw = image.width * s; val dh = image.height * s
                    c.drawBitmap(image, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), null)
                } else {
                    // गाव / शेत
                    sky(c, w, h, "#8FD3F4", "#E3F6FF")
                    c.drawCircle(w * 0.85f, h * 0.17f, h * 0.08f, fill(Color.parseColor("#FFD54F")))
                    cloudShape(c, w * 0.25f + (t * 8) % (w * 0.2f), h * 0.18f, h * 0.12f)
                    cloudShape(c, w * 0.6f + (t * 5) % (w * 0.15f), h * 0.12f, h * 0.09f)
                    hills(c, w, h, Color.parseColor("#7CC46A"), Color.parseColor("#5DAE4E"))
                }
            }
        }
    }

    private fun sky(c: Canvas, w: Float, h: Float, top: String, bottom: String) {
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, 0f, h, Color.parseColor(top), Color.parseColor(bottom), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null
    }

    private fun hills(c: Canvas, w: Float, h: Float, back: Int, front: Int) {
        val pa = Path().apply {
            moveTo(0f, h * 0.62f); quadTo(w * 0.25f, h * 0.48f, w * 0.5f, h * 0.6f)
            quadTo(w * 0.75f, h * 0.5f, w, h * 0.58f); lineTo(w, h); lineTo(0f, h); close()
        }
        c.drawPath(pa, fill(back))
        val pb = Path().apply {
            moveTo(0f, h * 0.75f); quadTo(w * 0.4f, h * 0.66f, w, h * 0.74f); lineTo(w, h); lineTo(0f, h); close()
        }
        c.drawPath(pb, fill(front))
    }

    private fun cloudShape(c: Canvas, x: Float, y: Float, s: Float) {
        val f = fill(Color.WHITE)
        c.drawCircle(x, y, s * 0.35f, f)
        c.drawCircle(x - s * 0.35f, y + s * 0.1f, s * 0.25f, f)
        c.drawCircle(x + s * 0.35f, y + s * 0.1f, s * 0.27f, f)
        c.drawRoundRect(RectF(x - s * 0.6f, y + s * 0.05f, x + s * 0.62f, y + s * 0.33f), s * 0.15f, s * 0.15f, f)
    }

    // ---------------- पात्रे ----------------

    /**
     * (cx, cy) मध्यबिंदू, size = उंची (pixels), t = सेकंद (हालचालीसाठी), moving = चालत आहे का.
     */
    fun drawChar(c: Canvas, kind: String, cx: Float, cy: Float, size: Float, t: Float, flip: Boolean, moving: Boolean = true) {
        c.save()
        c.translate(cx, cy)
        val k = size / 100f
        c.scale(if (flip) -k else k, k)
        val ph = t * 2f * PI.toFloat()
        val swing = if (moving) sin(ph * 1.6f) else 0f
        val blink = (t % 3.2f) > 3.05f
        when (kind) {
            "boy", "girl", "man" -> person(c, kind, swing, blink, t)
            "cat" -> cat(c, swing, blink, t)
            "dog" -> dog(c, swing, blink, t)
            "bird" -> bird(c, t)
            "butterfly" -> butterfly(c, t)
            "sun" -> sun(c, t)
            "moon" -> {
                c.drawCircle(0f, 0f, 40f, fill(Color.parseColor("#FFF3B0")))
                c.drawCircle(16f, -10f, 36f, fill(Color.parseColor("#1A2B5C")))
            }
            "cloud" -> { c.translate(0f, sin(t * 1.5f) * 3f); cloudShape(c, 0f, -5f, 80f) }
            "tree" -> tree(c, t)
            "flower" -> flower(c, t)
            "house" -> house(c)
            "car" -> car(c, t, moving)
            "ball" -> {
                c.translate(0f, -kotlin.math.abs(sin(t * 4f)) * 25f + 12f)
                c.drawCircle(0f, 0f, 30f, fill(Color.parseColor("#E53935")))
                c.drawArc(RectF(-30f, -30f, 30f, 30f), 200f, 140f, false, line(6f, Color.WHITE))
                c.drawCircle(0f, 0f, 30f, line(3f))
            }
            "star" -> star(c, t)
        }
        c.restore()
    }

    private fun eyes(c: Canvas, x1: Float, x2: Float, y: Float, r: Float, blink: Boolean) {
        if (blink) {
            c.drawLine(x1 - r, y, x1 + r, y, line(2.5f)); c.drawLine(x2 - r, y, x2 + r, y, stroke)
        } else {
            c.drawCircle(x1, y, r, fill(Color.parseColor("#2B2118"))); c.drawCircle(x2, y, r, p)
            c.drawCircle(x1 + r * 0.35f, y - r * 0.35f, r * 0.35f, fill(Color.WHITE)); c.drawCircle(x2 + r * 0.35f, y - r * 0.35f, r * 0.35f, p)
        }
    }

    private fun person(c: Canvas, kind: String, swing: Float, blink: Boolean, t: Float) {
        val skin = Color.parseColor("#F2C29B")
        val shirt = when (kind) { "girl" -> Color.parseColor("#EC5B9A"); "man" -> Color.parseColor("#3C6FB5"); else -> Color.parseColor("#2BB3A3") }
        val bob = kotlin.math.abs(swing) * 2f
        c.translate(0f, -bob)
        // पाय
        val legLen = 26f
        for (s in listOf(1f, -1f)) {
            c.save(); c.translate(0f, 18f); c.rotate(swing * 22f * s)
            c.drawRoundRect(RectF(-6f, 0f, 6f, legLen), 5f, 5f, fill(if (kind == "girl") skin else Color.parseColor("#3A3A55")))
            c.drawRoundRect(RectF(-8f, legLen - 6f, 10f, legLen + 3f), 4f, 4f, fill(Color.parseColor("#2B2118")))
            c.restore()
        }
        // शरीर
        if (kind == "girl") {
            val d = Path().apply { moveTo(-12f, -12f); lineTo(12f, -12f); lineTo(22f, 24f); lineTo(-22f, 24f); close() }
            c.drawPath(d, fill(shirt))
        } else {
            c.drawRoundRect(RectF(-15f, -12f, 15f, 22f), 8f, 8f, fill(shirt))
        }
        // हात
        for (s in listOf(1f, -1f)) {
            c.save(); c.translate(14f * s, -8f); c.rotate(-swing * 25f * s + 8f * s)
            c.drawRoundRect(RectF(-4f, 0f, 4f, 24f), 4f, 4f, fill(shirt))
            c.drawCircle(0f, 25f, 4.5f, fill(skin))
            c.restore()
        }
        // डोके
        val hy = -32f
        if (kind == "girl") c.drawRoundRect(RectF(-22f, hy - 18f, 22f, hy + 22f), 14f, 14f, fill(Color.parseColor("#3B2314")))
        c.drawCircle(0f, hy, 19f, fill(skin))
        // केस
        val hair = Color.parseColor(if (kind == "man") "#2B2118" else "#3B2314")
        c.drawArc(RectF(-20f, hy - 21f, 20f, hy + 8f), 180f, 180f, true, fill(hair))
        if (kind == "girl") {
            c.drawCircle(15f, hy - 14f, 6f, fill(Color.parseColor("#EC5B9A")))
            c.drawCircle(21f, hy - 10f, 5f, p)
        }
        if (kind == "man") c.drawRoundRect(RectF(-9f, hy + 7f, 9f, hy + 11f), 2f, 2f, fill(Color.parseColor("#2B2118")))
        eyes(c, -7f, 7f, hy - 1f, 2.8f, blink)
        c.drawArc(RectF(-7f, hy + 2f, 7f, hy + 11f), 20f, 140f, false, line(2.5f))
        c.drawCircle(-12f, hy + 5f, 3f, fill(Color.argb(90, 255, 100, 100))); c.drawCircle(12f, hy + 5f, 3f, p)
    }

    private fun cat(c: Canvas, swing: Float, blink: Boolean, t: Float) {
        val fur = Color.parseColor("#F4A340")
        val tail = Path().apply { moveTo(22f, 10f); quadTo(48f, 0f + sin(t * 5) * 8f, 40f, -22f) }
        c.drawPath(tail, line(8f, fur))
        for (x in listOf(-16f, -6f, 8f, 18f)) {
            val a = if (x < 0) swing else -swing
            c.save(); c.translate(x, 16f); c.rotate(a * 18f)
            c.drawRoundRect(RectF(-4f, 0f, 4f, 22f), 4f, 4f, fill(fur)); c.restore()
        }
        c.drawOval(RectF(-28f, -6f, 30f, 24f), fill(fur))
        val hx = -22f; val hy = -16f
        val ear = Path().apply { moveTo(hx - 16f, hy - 6f); lineTo(hx - 12f, hy - 26f); lineTo(hx - 2f, hy - 12f); close()
            moveTo(hx + 16f, hy - 6f); lineTo(hx + 12f, hy - 26f); lineTo(hx + 2f, hy - 12f); close() }
        c.drawPath(ear, fill(fur))
        c.drawCircle(hx, hy, 17f, fill(fur))
        eyes(c, hx - 6f, hx + 6f, hy - 2f, 2.6f, blink)
        c.drawCircle(hx, hy + 5f, 2.2f, fill(Color.parseColor("#E57373")))
        for (s in listOf(-1f, 1f)) { c.drawLine(hx + 4f * s, hy + 6f, hx + 20f * s, hy + 3f, line(1.2f)); c.drawLine(hx + 4f * s, hy + 8f, hx + 20f * s, hy + 10f, stroke) }
    }

    private fun dog(c: Canvas, swing: Float, blink: Boolean, t: Float) {
        val fur = Color.parseColor("#B07A4A")
        c.save(); c.translate(26f, -2f); c.rotate(sin(t * 12f) * 20f - 30f)
        c.drawRoundRect(RectF(-3f, -22f, 4f, 0f), 4f, 4f, fill(fur)); c.restore()
        for (x in listOf(-16f, -6f, 10f, 20f)) {
            val a = if (x < 0) swing else -swing
            c.save(); c.translate(x, 16f); c.rotate(a * 18f)
            c.drawRoundRect(RectF(-5f, 0f, 5f, 22f), 5f, 5f, fill(fur)); c.restore()
        }
        c.drawRoundRect(RectF(-28f, -8f, 30f, 24f), 16f, 16f, fill(fur))
        val hx = -24f; val hy = -18f
        c.drawCircle(hx, hy, 18f, fill(fur))
        c.drawOval(RectF(hx - 24f, hy - 12f, hx - 10f, hy + 14f), fill(Color.parseColor("#6D4526")))
        c.drawOval(RectF(hx + 10f, hy - 12f, hx + 24f, hy + 14f), p)
        c.drawOval(RectF(hx - 9f, hy + 2f, hx + 9f, hy + 15f), fill(Color.parseColor("#E8C9A6")))
        eyes(c, hx - 6f, hx + 6f, hy - 3f, 2.6f, blink)
        c.drawCircle(hx, hy + 5f, 3.2f, fill(Color.parseColor("#2B2118")))
    }

    private fun bird(c: Canvas, t: Float) {
        val flap = sin(t * 14f)
        c.drawOval(RectF(-22f, -14f, 22f, 14f), fill(Color.parseColor("#4FA3E0")))
        c.save(); c.translate(2f, -4f); c.rotate(-20f - flap * 35f)
        c.drawOval(RectF(-4f, -30f, 14f, 0f), fill(Color.parseColor("#2F7CC0"))); c.restore()
        c.drawCircle(-18f, -10f, 11f, fill(Color.parseColor("#4FA3E0")))
        c.drawCircle(-21f, -12f, 2.4f, fill(Color.parseColor("#2B2118")))
        val beak = Path().apply { moveTo(-28f, -11f); lineTo(-38f, -7f); lineTo(-28f, -4f); close() }
        c.drawPath(beak, fill(Color.parseColor("#FFB300")))
        val tail = Path().apply { moveTo(20f, -2f); lineTo(34f, -10f); lineTo(34f, 6f); close() }
        c.drawPath(tail, fill(Color.parseColor("#2F7CC0")))
    }

    private fun butterfly(c: Canvas, t: Float) {
        val f = 0.35f + 0.65f * kotlin.math.abs(sin(t * 10f))
        c.save(); c.scale(f, 1f)
        val w1 = fill(Color.parseColor("#AB47BC"))
        c.drawOval(RectF(-40f, -34f, -2f, 4f), w1); c.drawOval(RectF(2f, -34f, 40f, 4f), w1)
        val w2 = fill(Color.parseColor("#FFB300"))
        c.drawOval(RectF(-32f, 0f, -2f, 28f), w2); c.drawOval(RectF(2f, 0f, 32f, 28f), w2)
        c.restore()
        c.drawRoundRect(RectF(-3f, -26f, 3f, 26f), 3f, 3f, fill(Color.parseColor("#2B2118")))
        c.drawLine(0f, -26f, -8f, -38f, line(2f)); c.drawLine(0f, -26f, 8f, -38f, stroke)
    }

    private fun sun(c: Canvas, t: Float) {
        c.save(); c.rotate(t * 20f)
        for (i in 0 until 12) { c.rotate(30f); c.drawLine(0f, -36f, 0f, -48f, line(6f, Color.parseColor("#FFB300"))) }
        c.restore()
        c.drawCircle(0f, 0f, 32f, fill(Color.parseColor("#FFD54F")))
        eyes(c, -10f, 10f, -4f, 3f, (t % 3.2f) > 3.05f)
        c.drawArc(RectF(-12f, -2f, 12f, 16f), 20f, 140f, false, line(3f))
    }

    private fun tree(c: Canvas, t: Float) {
        c.drawRoundRect(RectF(-8f, 0f, 8f, 50f), 4f, 4f, fill(Color.parseColor("#8A5A32")))
        c.save(); c.rotate(sin(t * 1.4f) * 2.5f, 0f, 40f)
        val g = fill(Color.parseColor("#4CAF50"))
        c.drawCircle(0f, -22f, 28f, g); c.drawCircle(-22f, -4f, 22f, g); c.drawCircle(22f, -4f, 22f, g)
        c.drawCircle(0f, -40f, 18f, fill(Color.parseColor("#66BB6A")))
        c.drawCircle(-10f, -12f, 4f, fill(Color.parseColor("#E53935"))); c.drawCircle(14f, -26f, 4f, p); c.drawCircle(8f, 2f, 4f, p)
        c.restore()
    }

    private fun flower(c: Canvas, t: Float) {
        c.save(); c.rotate(sin(t * 2f) * 6f, 0f, 48f)
        c.drawLine(0f, 0f, 0f, 48f, line(4f, Color.parseColor("#3E8E3A")))
        c.drawOval(RectF(0f, 22f, 18f, 32f), fill(Color.parseColor("#4CAF50")))
        val pet = fill(Color.parseColor("#EC5B9A"))
        for (i in 0 until 6) { val a = i * PI / 3; c.drawCircle((cos(a) * 14).toFloat(), (sin(a) * 14).toFloat() - 4f, 10f, pet) }
        c.drawCircle(0f, -4f, 8f, fill(Color.parseColor("#FFD54F")))
        c.restore()
    }

    private fun house(c: Canvas) {
        c.drawRect(-38f, -10f, 38f, 45f, fill(Color.parseColor("#F5D7A1")))
        val roof = Path().apply { moveTo(-46f, -8f); lineTo(0f, -48f); lineTo(46f, -8f); close() }
        c.drawPath(roof, fill(Color.parseColor("#C0392B")))
        c.drawRect(-10f, 12f, 10f, 45f, fill(Color.parseColor("#8A5A32")))
        c.drawRect(16f, 2f, 32f, 18f, fill(Color.parseColor("#AEE3FA")))
        c.drawRect(-32f, 2f, -16f, 18f, p)
    }

    private fun car(c: Canvas, t: Float, moving: Boolean) {
        val body = Path().apply {
            moveTo(-48f, 10f); lineTo(-48f, -6f); lineTo(-26f, -8f); lineTo(-14f, -26f); lineTo(20f, -26f)
            lineTo(32f, -8f); lineTo(48f, -4f); lineTo(48f, 10f); close()
        }
        c.drawPath(body, fill(Color.parseColor("#E53935")))
        c.drawRect(-10f, -22f, 2f, -9f, fill(Color.parseColor("#AEE3FA"))); c.drawRect(6f, -22f, 18f, -9f, p)
        for (x in listOf(-28f, 28f)) {
            c.save(); c.translate(x, 12f); if (moving) c.rotate(-t * 360f)
            c.drawCircle(0f, 0f, 12f, fill(Color.parseColor("#2B2118")))
            c.drawCircle(0f, 0f, 5f, fill(Color.parseColor("#BDBDBD")))
            c.drawLine(-9f, 0f, 9f, 0f, line(2f, Color.parseColor("#BDBDBD")))
            c.restore()
        }
        c.drawCircle(-46f, 0f, 3f, fill(Color.parseColor("#FFEB3B")))
    }

    private fun star(c: Canvas, t: Float) {
        val s = 0.85f + 0.15f * sin(t * 6f)
        c.scale(s, s)
        val path = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) 40f else 17f
            val a = -PI / 2 + i * PI / 5
            val x = (cos(a) * r).toFloat(); val y = (sin(a) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        c.drawPath(path, fill(Color.parseColor("#FFD54F")))
        c.drawPath(path, line(3f, Color.parseColor("#F9A825")))
    }

    // ---------------- संवादाचा फुगा ----------------

    /** (cx, cy) फुग्याचा मध्य, size = अक्षर-उंचीचे प्रमाण. परत: फुग्याची चौकट. */
    fun drawBubble(c: Canvas, text: String, cx: Float, cy: Float, fontPx: Float, maxW: Float, fillColor: Int, flip: Boolean): RectF {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = fontPx; color = Color.parseColor("#2B2118"); isFakeBoldText = true }
        val want = min(maxW, max(fontPx * 3, tp.measureText(text) + 2))
        val l = StaticLayout.Builder.obtain(text, 0, text.length, tp, want.toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val pad = fontPx * 0.6f
        val bw = l.width + pad * 2; val bh = l.height + pad * 2
        val r = RectF(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2)
        val tail = Path().apply {
            val tx = if (flip) r.right - bw * 0.25f else r.left + bw * 0.25f
            moveTo(tx - fontPx * 0.4f, r.bottom - 1); lineTo(tx + (if (flip) fontPx else -fontPx) * 0.6f, r.bottom + fontPx * 1.1f)
            lineTo(tx + fontPx * 0.5f, r.bottom - 1); close()
        }
        c.drawPath(tail, fill(fillColor))
        c.drawRoundRect(r, fontPx * 0.8f, fontPx * 0.8f, p)
        c.drawRoundRect(r, fontPx * 0.8f, fontPx * 0.8f, line(max(2f, fontPx * 0.08f)))
        c.drawPath(tail, stroke)
        c.save(); c.translate(r.left + pad, r.top + pad); l.draw(c); c.restore()
        return r
    }
}

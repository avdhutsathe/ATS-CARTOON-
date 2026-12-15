package com.ats.cartoon

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** एका पात्राचे छोटे चित्र (निवड यादीसाठी). */
class CharPreview(ctx: Context, private val kind: String) : View(ctx) {
    override fun onDraw(c: Canvas) {
        c.drawColor(Color.parseColor("#FFF3E0"))
        Painter.drawChar(c, kind, width / 2f, height / 2f, min(width, height) * 0.8f, 0.3f, false, false)
    }
}

/** गोष्टीचा stage: दृश्य दाखवणे, पात्रे ओढणे / मोठे-लहान करणे, preview. */
class StageView(ctx: Context) : View(ctx) {

    lateinit var project: Project
    lateinit var renderer: SceneRenderer
    var sceneIndex = 0
        set(v) { field = v; selected = -1; invalidate() }
    /** 0 = सुरुवातीची जागा, 1 = शेवटची जागा */
    var mode = 0
        set(v) { field = v; invalidate() }
    var selected = -1
        private set

    var onSelect: ((Int) -> Unit)? = null
    var onChanged: (() -> Unit)? = null
    var onPlayEnd: (() -> Unit)? = null

    private var playing = false
    private var playStart = 0L
    private val stage = RectF()

    private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 4f; color = Color.parseColor("#FF7A1A")
        pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
    }
    private val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 5f; color = Color.parseColor("#CC2BB3A3")
        pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
    }

    val scene get() = project.scenes[sceneIndex]

    fun select(i: Int) { selected = i; onSelect?.invoke(i); invalidate() }

    fun play() { playing = true; playStart = SystemClock.uptimeMillis(); select(-1); invalidate() }
    fun stop() { playing = false; invalidate() }
    val isPlaying get() = playing

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val maxH = MeasureSpec.getSize(heightMeasureSpec)
        var h = (w / project.aspect).toInt()
        if (maxH in 1 until h) h = maxH
        setMeasuredDimension(w, h)
    }

    private fun computeStage() {
        val a = project.aspect
        var sw = width.toFloat(); var sh = sw / a
        if (sh > height) { sh = height.toFloat(); sw = sh * a }
        stage.set((width - sw) / 2, (height - sh) / 2, (width + sw) / 2, (height + sh) / 2)
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.parseColor("#3A2E25"))
        if (project.scenes.isEmpty()) return
        computeStage()
        c.save(); c.clipRect(stage); c.translate(stage.left, stage.top)
        val w = stage.width(); val h = stage.height()
        if (playing) {
            val t = (SystemClock.uptimeMillis() - playStart) / 1000f
            if (t >= renderer.totalSec()) {
                playing = false
                renderer.drawAt(c, w, h, renderer.totalSec() - 0.01f)
                c.restore()
                onPlayEnd?.invoke()
                return
            }
            renderer.drawAt(c, w, h, t)
            c.restore()
            postInvalidateOnAnimation()
            return
        }
        val sc = scene
        renderer.draw(c, w, h, sc, if (mode == 0) 0f else sc.duration * 0.999f, mode.toFloat())
        val a = sc.actors.getOrNull(selected)
        if (a != null) {
            val (x0, y0, _) = renderer.pos(a, 0f)
            val (x1, y1, _) = renderer.pos(a, 1f)
            if (a.moves) {
                c.drawLine(x0 * w, y0 * h, x1 * w, y1 * h, pathPaint)
                c.saveLayerAlpha(0f, 0f, w, h, 90)
                renderer.drawActor(c, w, h, a, if (mode == 0) 1f else 0f, 0f, false)
                c.restore()
            }
            val (x, y, s) = renderer.pos(a, mode.toFloat())
            val r = hitRadius(a, s, h)
            c.drawCircle(x * w, y * h, r, selPaint)
        }
        c.restore()
    }

    private fun hitRadius(a: Actor, s: Float, h: Float): Float =
        if (a.kind == "text") max(s * h * 0.9f, 60f) else max(s * h * 0.55f, 40f)

    // ---------- Touch ----------

    private var dragIdx = -1
    private var lastX = 0f; private var lastY = 0f
    private var pinchStart = 0f; private var scaleStart = 0f

    private fun hit(x: Float, y: Float): Int {
        val w = stage.width(); val h = stage.height()
        for (i in scene.actors.indices.reversed()) {
            val a = scene.actors[i]
            val (ax, ay, s) = renderer.pos(a, mode.toFloat())
            if (hypot(x - (stage.left + ax * w), y - (stage.top + ay * h)) <= hitRadius(a, s, h)) return i
        }
        return -1
    }

    private fun moveBy(a: Actor, dx: Float, dy: Float) {
        val linked = !a.moves
        if (mode == 0 || linked) { a.x0 = (a.x0 + dx).coerceIn(-0.3f, 1.3f); a.y0 = (a.y0 + dy).coerceIn(-0.3f, 1.3f) }
        if (mode == 1 || linked) { a.x1 = (a.x1 + dx).coerceIn(-0.3f, 1.3f); a.y1 = (a.y1 + dy).coerceIn(-0.3f, 1.3f) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (playing || project.scenes.isEmpty()) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragIdx = hit(e.x, e.y)
                select(dragIdx)
                lastX = e.x; lastY = e.y
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val a = scene.actors.getOrNull(selected) ?: return true
                pinchStart = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))
                scaleStart = if (mode == 0) a.s0 else a.s1
            }
            MotionEvent.ACTION_MOVE -> {
                val a = scene.actors.getOrNull(selected) ?: return true
                if (e.pointerCount >= 2 && pinchStart > 0) {
                    val d = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))
                    val ns = (scaleStart * d / pinchStart).coerceIn(0.05f, 1.5f)
                    val linked = !a.moves
                    if (mode == 0 || linked) a.s0 = ns
                    if (mode == 1 || linked) a.s1 = ns
                } else if (dragIdx >= 0) {
                    moveBy(a, (e.x - lastX) / stage.width(), (e.y - lastY) / stage.height())
                    lastX = e.x; lastY = e.y
                }
                invalidate()
            }
            MotionEvent.ACTION_POINTER_UP -> { pinchStart = 0f; dragIdx = -1 }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragIdx >= 0 || pinchStart > 0) onChanged?.invoke()
                dragIdx = -1; pinchStart = 0f
            }
        }
        return true
    }
}

/** Flipbook चित्र काढण्याचा canvas (onion skin सह). */
class DrawView(ctx: Context) : View(ctx) {

    var bmp: Bitmap? = null
        set(v) { field = v; undo.clear(); invalidate() }
    var onion: Bitmap? = null
        set(v) { field = v; invalidate() }
    var showOnion = true
        set(v) { field = v; invalidate() }
    var bgColor = Color.WHITE
        set(v) { field = v; invalidate() }
    var aspect = 16f / 9f
    var playFrame: Bitmap? = null      // preview साठी

    var penColor = Color.parseColor("#2B2118")
    var penSize = 8f
    var eraser = false
    var onStroke: (() -> Unit)? = null

    private val undo = ArrayDeque<Bitmap>()
    private val dst = RectF()
    private val path = Path()
    private var lx = 0f; private var ly = 0f
    private val onionPaint = Paint().apply { alpha = 70 }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val bgPaint = Paint()
    private val border = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.parseColor("#D7C7B0") }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val maxH = MeasureSpec.getSize(heightMeasureSpec)
        var h = (w / aspect).toInt()
        if (maxH in 1 until h) h = maxH
        setMeasuredDimension(w, h)
    }

    private fun computeDst() {
        var sw = width.toFloat(); var sh = sw / aspect
        if (sh > height) { sh = height.toFloat(); sw = sh * aspect }
        dst.set((width - sw) / 2, (height - sh) / 2, (width + sw) / 2, (height + sh) / 2)
    }

    override fun onDraw(c: Canvas) {
        computeDst()
        c.drawColor(Color.parseColor("#3A2E25"))
        bgPaint.color = bgColor
        c.drawRect(dst, bgPaint)
        val pf = playFrame
        if (pf != null) { c.drawBitmap(pf, null, dst, null); return }
        if (showOnion) onion?.let { c.drawBitmap(it, null, dst, onionPaint) }
        bmp?.let { c.drawBitmap(it, null, dst, null) }
        c.drawRect(dst, border)
    }

    fun undoLast(): Boolean {
        val b = bmp ?: return false
        val prev = undo.removeLastOrNull() ?: return false
        Canvas(b).apply { drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR); drawBitmap(prev, 0f, 0f, null) }
        prev.recycle()
        invalidate(); onStroke?.invoke()
        return true
    }

    fun clear() {
        val b = bmp ?: return
        pushUndo(b)
        Canvas(b).drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        invalidate(); onStroke?.invoke()
    }

    private fun pushUndo(b: Bitmap) {
        undo.addLast(b.copy(Bitmap.Config.ARGB_8888, false))
        while (undo.size > 12) undo.removeFirst().recycle()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val b = bmp ?: return true
        if (playFrame != null) return true
        val sx = b.width / dst.width(); val sy = b.height / dst.height()
        val x = (e.x - dst.left) * sx; val y = (e.y - dst.top) * sy
        pen.strokeWidth = penSize * b.width / 640f
        if (eraser) { pen.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR); pen.strokeWidth *= 2.5f }
        else { pen.xfermode = null; pen.color = penColor }
        val cv = Canvas(b)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pushUndo(b)
                path.reset(); path.moveTo(x, y); lx = x; ly = y
                cv.drawPoint(x, y, pen.apply { style = Paint.Style.FILL_AND_STROKE })
                pen.style = Paint.Style.STROKE
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.historySize) {
                    val hx = (e.getHistoricalX(i) - dst.left) * sx; val hy = (e.getHistoricalY(i) - dst.top) * sy
                    seg(cv, hx, hy)
                }
                seg(cv, x, y)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onStroke?.invoke()
        }
        invalidate()
        return true
    }

    private fun seg(cv: Canvas, x: Float, y: Float) {
        val p = Path(); p.moveTo(lx, ly); p.quadTo(lx, ly, (lx + x) / 2, (ly + y) / 2); p.lineTo(x, y)
        cv.drawPath(p, pen)
        lx = x; ly = y
    }
}

package com.ats.cartoon

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer

/** दृश्य काढणे (stage व export दोन्हीसाठी). */
class SceneRenderer(private val ctx: Context, private val project: Project) {

    private val images = HashMap<String, Bitmap?>()

    fun image(name: String): Bitmap? = images.getOrPut(name) {
        val f = File(project.dir(ctx), name)
        if (!f.exists()) null else {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            var s = 1
            while (maxOf(o.outWidth, o.outHeight) / s > 1600) s *= 2
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
        }
    }

    private fun ease(f: Float): Float { val x = f.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }

    /** फ्रॅक्शन f (0..1) वर actor ची जागा. */
    fun pos(a: Actor, f: Float): Triple<Float, Float, Float> {
        val e = ease(f)
        return Triple(a.x0 + (a.x1 - a.x0) * e, a.y0 + (a.y1 - a.y0) * e, a.s0 + (a.s1 - a.s0) * e)
    }

    /**
     * w×h canvas वर दृश्य. sec = दृश्यातील वेळ (सेकंद), fixedF = edit साठी ठराविक स्थिती (null = वेळेनुसार).
     */
    fun draw(c: Canvas, w: Float, h: Float, scene: Scene, sec: Float, fixedF: Float? = null, alphaOthers: Int = 255) {
        val bgImg = if (scene.bg.startsWith("img:")) image(scene.bg.removePrefix("img:")) else null
        Painter.drawBackground(c, w, h, scene.bg, scene.bgColor, sec, bgImg)
        val frac = if (scene.duration > 0) sec / scene.duration else 0f
        for (a in scene.actors) {
            if (fixedF == null && (frac < a.tFrom || frac > a.tTo + 0.0001f)) continue
            val f = fixedF ?: if (a.tTo > a.tFrom) ((frac - a.tFrom) / (a.tTo - a.tFrom)) else 0f
            drawActor(c, w, h, a, f, sec, fixedF == null && a.moves && f in 0f..1f)
        }
    }

    fun drawActor(c: Canvas, w: Float, h: Float, a: Actor, f: Float, sec: Float, moving: Boolean) {
        val (x, y, s) = pos(a, f)
        val px = x * w; val py = y * h; val size = s * h
        when {
            a.kind.startsWith("char:") -> Painter.drawChar(c, a.kind.removePrefix("char:"), px, py, size, sec, a.flip, moving || isAlwaysMoving(a.kind))
            a.kind.startsWith("img:") -> image(a.kind.removePrefix("img:"))?.let { b ->
                val bh = size; val bw = bh * b.width / b.height
                c.save(); c.translate(px, py); if (a.flip) c.scale(-1f, 1f)
                c.drawBitmap(b, null, RectF(-bw / 2, -bh / 2, bw / 2, bh / 2), null)
                c.restore()
            }
            a.kind == "text" -> Painter.drawBubble(c, a.text, px, py, size * 0.28f, w * 0.6f, a.color, a.flip)
        }
    }

    private fun isAlwaysMoving(kind: String) =
        kind.endsWith("bird") || kind.endsWith("butterfly") || kind.endsWith("sun") || kind.endsWith("cloud") || kind.endsWith("star")

    fun totalSec() = project.scenes.sumOf { it.duration.toDouble() }.toFloat()

    /** एकूण वेळेवरून (scene index, scene मधील वेळ) */
    fun locate(t: Float): Pair<Int, Float> {
        var acc = 0f
        project.scenes.forEachIndexed { i, s ->
            if (t < acc + s.duration || i == project.scenes.size - 1) return i to (t - acc).coerceIn(0f, s.duration)
            acc += s.duration
        }
        return 0 to 0f
    }

    fun drawAt(c: Canvas, w: Float, h: Float, t: Float) {
        if (project.scenes.isEmpty()) { c.drawColor(Color.WHITE); return }
        val (i, st) = locate(t)
        draw(c, w, h, project.scenes[i], st)
    }
}

/** MP4 video बनवणे (H.264 + पर्यायी निवेदन AAC). */
object Exporter {

    fun export(
        ctx: Context, w: Int, h: Int, fps: Int, frames: Int, narration: File?,
        draw: (Canvas, Int) -> Unit, progress: (Int) -> Unit
    ): File {
        val out = File(ctx.cacheDir, "export_${System.currentTimeMillis()}.mp4")
        val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 5_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = enc.createInputSurface()
        enc.start()
        val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        var ex: MediaExtractor? = null
        var audioFmt: MediaFormat? = null
        if (narration != null && narration.exists() && narration.length() > 0) {
            try {
                val e = MediaExtractor(); e.setDataSource(narration.path)
                for (i in 0 until e.trackCount) {
                    val f = e.getTrackFormat(i)
                    if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { e.selectTrack(i); audioFmt = f; ex = e; break }
                }
            } catch (_: Exception) { ex = null; audioFmt = null }
        }

        var vTrack = -1; var aTrack = -1; var started = false; var outCount = 0L
        val info = MediaCodec.BufferInfo()
        val frameUs = 1_000_000L / fps

        fun drain(end: Boolean) {
            if (end) enc.signalEndOfInputStream()
            while (true) {
                val idx = enc.dequeueOutputBuffer(info, 10_000)
                when {
                    idx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                    idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        vTrack = muxer.addTrack(enc.outputFormat)
                        audioFmt?.let { aTrack = muxer.addTrack(it) }
                        muxer.start(); started = true
                    }
                    idx >= 0 -> {
                        val buf = enc.getOutputBuffer(idx)
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && started && buf != null) {
                            info.presentationTimeUs = outCount * frameUs
                            outCount++
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            muxer.writeSampleData(vTrack, buf, info)
                        }
                        enc.releaseOutputBuffer(idx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        try {
            for (i in 0 until frames) {
                val c = surface.lockHardwareCanvas()
                try { draw(c, i) } finally { surface.unlockCanvasAndPost(c) }
                drain(false)
                if (i % 5 == 0) progress(i * 100 / frames)
            }
            drain(true)
            if (!started) throw IllegalStateException("Video encoder सुरू झाला नाही")
            val e = ex
            if (e != null && aTrack >= 0) {
                val maxUs = outCount * frameUs
                val bb = ByteBuffer.allocate(512 * 1024)
                val ai = MediaCodec.BufferInfo()
                while (true) {
                    val n = e.readSampleData(bb, 0)
                    if (n < 0) break
                    val ts = e.sampleTime
                    if (ts > maxUs) break
                    ai.set(0, n, ts, if (e.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer.writeSampleData(aTrack, bb, ai)
                    e.advance()
                }
            }
        } finally {
            try { enc.stop() } catch (_: Exception) { }
            enc.release(); surface.release()
            try { if (started) muxer.stop() } catch (_: Exception) { }
            muxer.release()
            ex?.release()
        }
        progress(100)
        return out
    }

    /** Movies/ATS Cartoon मध्ये सेव्ह. */
    fun saveToGallery(ctx: Context, f: File, name: String): Uri {
        val clean = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "ATS_Cartoon" } + ".mp4"
        return if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, clean)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/ATS Cartoon")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v)
                ?: throw IllegalStateException("सेव्ह करता आले नाही")
            ctx.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } }
            v.clear(); v.put(MediaStore.Video.Media.IS_PENDING, 0)
            ctx.contentResolver.update(uri, v, null, null)
            f.delete()
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "ATS Cartoon").apply { mkdirs() }
            val dst = File(dir, clean)
            f.copyTo(dst, overwrite = true); f.delete()
            MediaScannerConnection.scanFile(ctx, arrayOf(dst.path), arrayOf("video/mp4"), null)
            Uri.fromFile(dst)
        }
    }
}

/** निवेदन (आवाज) रेकॉर्डर. */
class Recorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null

    fun start(out: File) {
        out.delete()
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioSamplingRate(44100)
        r.setAudioEncodingBitRate(128000)
        r.setOutputFile(out.path)
        r.prepare(); r.start()
        rec = r
    }

    fun stop() {
        try { rec?.stop() } catch (_: Exception) { }
        rec?.release(); rec = null
    }

    val recording get() = rec != null
}

@Suppress("unused")
private val unusedPaint = Paint()

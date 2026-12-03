package com.speedometer.cebongciater.wear

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Satu View custom untuk layar bulat Galaxy Watch 4 Classic.
 * Latar hitam murni (hemat daya di AMOLED), tanpa dependensi library apa pun.
 *
 * Halaman 0: kecepatan besar + busur gauge. Halaman 1: statistik perjalanan.
 * Ganti halaman: putar bezel / geser kiri-kanan. Tap = pause/lanjut.
 * Tahan lama di halaman statistik = reset perjalanan.
 */
class SpeedView(context: Context) : View(context) {

    companion object {
        const val PAGES = 2
        private val ID: Locale = Locale.forLanguageTag("id-ID")
    }

    var onTogglePause: (() -> Unit)? = null
    var onReset: (() -> Unit)? = null

    var page = 0
    var speedKmh = 0f
    var hasSpeed = false
    var paused = false
    var status: String? = null
    var maxKmh = 0f
    var avgKmh = 0f
    var distanceKm = 0f
    var elapsedMs = 0L

    // Perkiraan sRGB dari warna Pantone terang (layar tidak bisa persis sama dengan tinta Pantone):
    private val green = Color.rgb(68, 214, 44)     // Pantone 802 C
    private val yellow = Color.rgb(254, 221, 0)    // Pantone Yellow C
    private val orange = Color.rgb(254, 80, 0)     // Pantone Orange 021 C
    private val red = Color.rgb(238, 39, 55)       // Pantone 1788 C
    private val dim = Color.rgb(205, 205, 205)     // label: abu-abu terang agar tetap terbaca di bawah matahari

    private val rect = RectF()

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.rgb(70, 70, 70)
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        fontFeatureSettings = "tnum"
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    init {
        setBackgroundColor(Color.BLACK)
        isFocusable = true
        isFocusableInTouchMode = true
    }

    // ---------- Input ----------

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            onTogglePause?.invoke()
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (page == 1) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onReset?.invoke()
            }
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (abs(vx) > abs(vy) && abs(vx) > 400f) {
                changePage(if (vx < 0) 1 else -1)
                return true
            }
            return false
        }
    })

    override fun onTouchEvent(event: MotionEvent): Boolean =
        gestures.onTouchEvent(event) || super.onTouchEvent(event)

    private var rot = 0f
    private var lastRotAt = 0L

    /** Bezel putar fisik Galaxy Watch 4 Classic. */
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_SCROLL &&
            event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)
        ) {
            rot += event.getAxisValue(MotionEvent.AXIS_SCROLL)
            if (abs(rot) >= 0.5f) {
                if (event.eventTime - lastRotAt > 250L) {
                    changePage(if (rot < 0f) 1 else -1)
                    lastRotAt = event.eventTime
                }
                rot = 0f
            }
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun changePage(d: Int) {
        page = ((page + d) % PAGES + PAGES) % PAGES
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        invalidate()
    }

    // ---------- Gambar ----------

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val r = min(w, h) / 2f
        c.drawColor(Color.BLACK)
        if (page == 0) drawSpeedPage(c, cx, cy, r) else drawStatsPage(c, cx, cy, r)
        drawDots(c, cx, cy, r)
    }

    private fun baselineCenter(p: Paint): Float {
        val fm = p.fontMetrics
        return -(fm.ascent + fm.descent) / 2f
    }

    private fun zoneColor(f: Float): Int = when {
        f <= 0.5f -> green
        f <= 0.7f -> yellow
        f <= 0.85f -> orange
        else -> red
    }

    private fun gaugeMax(): Float = when {
        maxKmh <= 36f -> 40f
        maxKmh <= 76f -> 80f
        maxKmh <= 116f -> 120f
        maxKmh <= 196f -> 200f
        else -> 300f
    }

    private fun drawSpeedPage(c: Canvas, cx: Float, cy: Float, r: Float) {
        val sw = r * 0.085f
        track.strokeWidth = sw
        arc.strokeWidth = sw
        val inset = r * 0.06f + sw / 2f
        rect.set(cx - r + inset, cy - r + inset, cx + r - inset, cy + r - inset)

        c.drawArc(rect, 135f, 270f, false, track)
        val f = if (hasSpeed && !paused) (speedKmh / gaugeMax()).coerceIn(0f, 1f) else 0f
        if (f > 0.005f) {
            arc.color = zoneColor(f)
            c.drawArc(rect, 135f, 270f * f, false, arc)
        }

        // Kecepatan
        big.textSize = r * 0.62f
        big.color = if (paused || !hasSpeed) dim else zoneColor((speedKmh / gaugeMax()).coerceIn(0f, 1f))
        val txt = if (hasSpeed) speedKmh.roundToInt().toString() else "--"
        c.drawText(txt, cx, cy + baselineCenter(big) - r * 0.03f, big)

        small.textSize = r * 0.14f
        small.color = dim
        c.drawText("km/jam", cx, cy + r * 0.40f, small)

        // Status (atas)
        status?.let {
            small.textSize = r * 0.12f
            small.color = yellow
            c.drawText(it, cx, cy - r * 0.48f, small)
        }

        // Kecepatan maksimum (di celah bawah gauge)
        small.textSize = r * 0.13f
        small.color = dim
        c.drawText("MAKS ${maxKmh.roundToInt()}", cx, cy + r * 0.66f, small)
    }

    private fun drawStatsPage(c: Canvas, cx: Float, cy: Float, r: Float) {
        val rows = listOf(
            "WAKTU" to fmtTime(elapsedMs),
            "JARAK (km)" to String.format(ID, if (distanceKm < 10f) "%.2f" else "%.1f", distanceKm),
            "RATA-RATA (km/jam)" to String.format(ID, "%.1f", avgKmh),
            "MAKS (km/jam)" to String.format(ID, "%.1f", maxKmh)
        )
        rows.forEachIndexed { i, (label, value) ->
            val y0 = cy - r * 0.62f + i * r * 0.30f
            small.textSize = r * 0.085f
            small.color = dim
            c.drawText(label, cx, y0, small)

            big.textSize = r * 0.20f
            big.color = if (paused && i == 0) yellow else Color.WHITE
            c.drawText(value, cx, y0 + r * 0.215f, big)
        }
    }

    private fun drawDots(c: Canvas, cx: Float, cy: Float, r: Float) {
        val gap = r * 0.09f
        val start = cx - gap * (PAGES - 1) / 2f
        for (i in 0 until PAGES) {
            dot.color = if (i == page) Color.WHITE else Color.rgb(110, 110, 110)
            c.drawCircle(start + i * gap, cy + r * 0.84f, r * 0.025f, dot)
        }
    }

    private fun fmtTime(ms: Long): String {
        val s = ms / 1000L
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        val sec = s % 60L
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
        else String.format(Locale.US, "%02d:%02d", m, sec)
    }
}

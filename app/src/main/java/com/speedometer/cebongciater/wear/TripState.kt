package com.speedometer.cebongciater.wear

import android.content.Context
import android.content.SharedPreferences
import android.location.Location
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min

/** Status perjalanan bersama (satu proses): ditulis Service, dibaca Activity. Semua di main thread. */
object TripState {
    const val MOVING_MS = 0.7f      // < ~2,5 km/jam dianggap diam (buang noise GPS)
    const val STALE_MS = 4000L      // tidak ada fix > 4 detik = sinyal hilang

    var paused = false
    var gpsEnabled = true
    var speedMs = 0f
    var maxMs = 0f
    var distM = 0.0
    var activeMs = 0L
    var movingMs = 0L
    var lastFixAt = 0L              // elapsedRealtime fix terakhir; 0 = belum ada

    private var loaded = false

    fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("trip", Context.MODE_PRIVATE)

    fun isFresh(now: Long) = lastFixAt > 0L && now - lastFixAt <= STALE_MS

    fun clearFix() {
        lastFixAt = 0L
        speedMs = 0f
    }

    fun reset() {
        speedMs = 0f
        maxMs = 0f
        distM = 0.0
        activeMs = 0L
        movingMs = 0L
    }

    fun onLocation(loc: Location) {
        if (paused) return
        val now = SystemClock.elapsedRealtime()
        val dt = if (lastFixAt > 0L) min(now - lastFixAt, 5000L) else 0L
        lastFixAt = now

        val raw = if (loc.hasSpeed()) loc.speed else 0f
        val v = if (raw.isNaN() || raw > 100f) 0f else raw           // buang lonjakan > 360 km/jam
        val accOk = !loc.hasAccuracy() || loc.accuracy <= 50f
        val moving = accOk && v >= MOVING_MS

        speedMs = if (moving) v else 0f
        activeMs += dt
        if (moving) {
            movingMs += dt
            distM += v * dt / 1000.0       // integrasi kecepatan Doppler GPS
            maxMs = max(maxMs, v)
        }
    }

    fun load(p: SharedPreferences) {
        if (loaded) return
        loaded = true
        maxMs = p.getFloat("max", 0f)
        distM = p.getFloat("dist", 0f).toDouble()
        activeMs = p.getLong("active", 0L)
        movingMs = p.getLong("moving", 0L)
        paused = p.getBoolean("paused", false)
    }

    fun save(p: SharedPreferences) {
        p.edit()
            .putFloat("max", maxMs)
            .putFloat("dist", distM.toFloat())
            .putLong("active", activeMs)
            .putLong("moving", movingMs)
            .putBoolean("paused", paused)
            .apply()
    }
}

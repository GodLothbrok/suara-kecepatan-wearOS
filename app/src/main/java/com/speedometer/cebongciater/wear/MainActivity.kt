package com.speedometer.cebongciater.wear

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.WindowManager

/**
 * CebongSpeed untuk Wear OS (Galaxy Watch 4 Classic). Hanya tampilan, tanpa TTS.
 * Pelacakan GPS dijalankan TrackingService (foreground) sehingga tetap jalan saat layar mati.
 * Activity ini hanya menampilkan TripState.
 */
class MainActivity : Activity() {

    private companion object {
        const val REQ_PERMS = 1
    }

    private lateinit var view: SpeedView
    private lateinit var lm: LocationManager
    private lateinit var prefs: SharedPreferences
    private val handler = Handler(Looper.getMainLooper())

    private var permissionDenied = false
    private var askedPermission = false

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        prefs = TripState.prefs(this)
        TripState.load(prefs)

        view = SpeedView(this)
        view.onTogglePause = { togglePause() }
        view.onReset = { resetTrip() }
        setContentView(view)
    }

    override fun onStart() {
        super.onStart()
        ensureTracking()
        handler.post(tick)
    }

    override fun onResume() {
        super.onResume()
        view.requestFocus()   // supaya bezel putar diterima view
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacks(tick)
        TripState.save(prefs)   // service TIDAK dihentikan di sini
    }

    // ---------- Izin & service ----------

    private fun hasPermission() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun requestPerms() {
        askedPermission = true
        val p = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.POST_NOTIFICATIONS)
        requestPermissions(p.toTypedArray(), REQ_PERMS)
    }

    private fun ensureTracking() {
        if (TripState.paused) return
        if (!hasPermission()) {
            if (!askedPermission) requestPerms() else permissionDenied = true
            return
        }
        permissionDenied = false
        TrackingService.start(this)   // aman dipanggil berulang; service mengabaikan start ganda
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERMS) {
            permissionDenied = !hasPermission()
            ensureTracking()
            refresh()
        }
    }

    // ---------- Aksi ----------

    private fun togglePause() {
        if (!hasPermission()) {
            requestPerms()
            return
        }
        TripState.paused = !TripState.paused
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        if (TripState.paused) {
            TrackingService.stop(this)
            TripState.clearFix()
        } else {
            ensureTracking()
        }
        TripState.save(prefs)
        refresh()
    }

    private fun resetTrip() {
        TripState.reset()
        TripState.save(prefs)
        refresh()
    }

    // ---------- Tampilan ----------

    private fun refresh() {
        val t = TripState
        val now = SystemClock.elapsedRealtime()
        val fresh = t.isFresh(now)
        t.gpsEnabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)

        view.paused = t.paused
        view.hasSpeed = fresh && !t.paused
        view.speedKmh = if (fresh) t.speedMs * 3.6f else 0f
        view.maxKmh = t.maxMs * 3.6f
        view.avgKmh = if (t.movingMs > 0L) (t.distM / (t.movingMs / 1000.0) * 3.6).toFloat() else 0f
        view.distanceKm = (t.distM / 1000.0).toFloat()
        view.elapsedMs = t.activeMs
        view.status = when {
            t.paused -> "PAUSE"
            permissionDenied -> "Izin lokasi ditolak"
            !t.gpsEnabled -> "GPS mati"
            !fresh -> "Mencari GPS…"
            else -> null
        }
        view.invalidate()
    }
}

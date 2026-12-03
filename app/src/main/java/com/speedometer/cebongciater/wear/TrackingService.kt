package com.speedometer.cebongciater.wear

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.IBinder
import android.os.Looper

/**
 * Foreground service: menjaga GPS tetap aktif walau layar jam mati / aplikasi di latar.
 * Berhenti saat pause, atau saat tombol "Stop" di notifikasi ditekan.
 */
class TrackingService : Service(), LocationListener {

    companion object {
        const val ACTION_STOP = "com.speedometer.cebongciater.wear.STOP"
        private const val CHANNEL = "tracking"
        private const val NOTIF_ID = 1

        fun start(ctx: Context) {
            ctx.startForegroundService(Intent(ctx, TrackingService::class.java))
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, TrackingService::class.java))
        }
    }

    private lateinit var lm: LocationManager
    private var listening = false

    override fun onCreate() {
        super.onCreate()
        lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = TripState.prefs(this)
        TripState.load(prefs)

        if (intent?.action == ACTION_STOP) {
            TripState.paused = true
            TripState.clearFix()
            TripState.save(prefs)
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        beginUpdates()
        return START_NOT_STICKY
    }

    private fun beginUpdates() {
        if (listening) return
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            stopSelf()
            return
        }
        TripState.gpsEnabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
        TripState.clearFix()
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
            listening = true
        } catch (e: SecurityException) {
            stopSelf()
        } catch (e: IllegalArgumentException) {
            TripState.gpsEnabled = false
        }
    }

    override fun onDestroy() {
        if (listening) {
            lm.removeUpdates(this)
            listening = false
        }
        TripState.clearFix()
        TripState.save(TripState.prefs(this))
        super.onDestroy()
    }

    override fun onLocationChanged(loc: Location) {
        TripState.onLocation(loc)
    }

    override fun onProviderEnabled(provider: String) {
        TripState.gpsEnabled = true
    }

    override fun onProviderDisabled(provider: String) {
        TripState.gpsEnabled = false
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Pelacakan kecepatan", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this, 1,
            Intent(this, TrackingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_media_pause), "Stop", stopPi
        ).build()

        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("CebongSpeed")
            .setContentText("GPS aktif")
            .setContentIntent(open)
            .addAction(stopAction)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }
}

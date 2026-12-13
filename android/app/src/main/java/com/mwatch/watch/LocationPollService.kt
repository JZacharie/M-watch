package com.mwatch.watch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.concurrent.Executors

/**
 * Service en premier plan économe en batterie :
 * - Vérifie GET /api/location/poll toutes les 15 s (demande à la demande).
 * - Pousse automatiquement la localisation + télémétrie toutes les 5 minutes
 *   durant la journée (07:00 → 22:00), et se met en pause la nuit pour l'autonomie.
 */
class LocationPollService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private var running = false
    private var lastPeriodicPushMs = 0L

    private val pollTask = object : Runnable {
        override fun run() {
            if (!running) return
            executor.execute {
                checkPollOnce()
                maybePushPeriodic()
            }
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        WatchTelemetry.registerPassiveSensors(this)
        startForeground(NOTIFICATION_ID, buildNotification())
        running = true
        handler.post(pollTask)
        Log.i(TAG, "LocationPollService démarré (poll ${POLL_INTERVAL_MS}ms, auto ${DAY_PUSH_INTERVAL_MS}ms 07h-22h)")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(pollTask)
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun isDaytime(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour in DAY_START_HOUR until DAY_END_HOUR
    }

    private fun maybePushPeriodic() {
        if (!isDaytime()) return
        val now = System.currentTimeMillis()
        if (now - lastPeriodicPushMs < DAY_PUSH_INTERVAL_MS) return
        if (WatchTelemetry.snapshot(applicationContext).isCharging == true) {
            lastPeriodicPushMs = now
            Log.i(TAG, "Montre en charge : envoi périodique de localisation ignoré")
            return
        }
        lastPeriodicPushMs = now
        Log.i(TAG, "Envoi périodique (5 min journée) de la localisation + capteurs")
        LocationReporter.sendCurrentLocation(applicationContext) { msg ->
            Log.i(TAG, "Résultat envoi périodique : $msg")
        }
    }

    private fun checkPollOnce() {
        try {
            val url = URL("${BuildConfig.API_BASE_URL}/api/location/poll")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
            }
            val code = conn.responseCode
            if (code in 200..299) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                if (json.optBoolean("locate_requested", false)) {
                    lastPeriodicPushMs = System.currentTimeMillis()
                    Log.i(TAG, "Demande de localisation reçue depuis le serveur !")
                    LocationReporter.sendCurrentLocation(applicationContext) { msg ->
                        Log.i(TAG, "Résultat localisation à la demande : $msg")
                    }
                }
            }
            conn.disconnect()
        } catch (e: Exception) {
            Log.w(TAG, "Poll échoué: ${e.message}")
        }
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "M-watch Suivi",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(ch)
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("M-watch actif")
            .setContentText("Suivi 5 min (07h–22h) & appels")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "MwatchPoll"
        private const val CHANNEL_ID = "mwatch_poll"
        private const val NOTIFICATION_ID = 1001
        private const val POLL_INTERVAL_MS = 15_000L
        private const val DAY_PUSH_INTERVAL_MS = 5 * 60_000L
        private const val DAY_START_HOUR = 7
        private const val DAY_END_HOUR = 22

        fun start(context: Context) {
            val intent = Intent(context, LocationPollService::class.java)
            context.startForegroundService(intent)
        }
    }
}

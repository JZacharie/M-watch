package com.mwatch.watch

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.util.Log
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

object LocationReporter {
    private const val TAG = "MwatchLocation"
    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    var lastStatus: String = "Prêt"
    @Volatile
    var lastSentTime: String = "—"
    @Volatile
    var lastAccuracyM: Int? = null

    @SuppressLint("MissingPermission")
    fun sendCurrentLocation(context: Context, onResult: (String) -> Unit) {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()
        fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    upload(context, loc, "wearos-gps", onResult)
                } else {
                    fused.lastLocation
                        .addOnSuccessListener { last ->
                            if (last != null) {
                                upload(context, last, "wearos-last-known", onResult)
                            } else {
                                lastStatus = "GPS indisponible"
                                onResult(lastStatus)
                            }
                        }
                        .addOnFailureListener {
                            lastStatus = "GPS indisponible"
                            onResult(lastStatus)
                        }
                }
            }
            .addOnFailureListener { err ->
                Log.e(TAG, "Erreur GPS", err)
                fused.lastLocation
                    .addOnSuccessListener { last ->
                        if (last != null) {
                            upload(context, last, "wearos-last-known", onResult)
                        } else {
                            lastStatus = "Erreur GPS"
                            onResult(lastStatus)
                        }
                    }
                    .addOnFailureListener {
                        lastStatus = "Erreur GPS"
                        onResult(lastStatus)
                    }
            }
    }

    private fun upload(
        context: Context,
        loc: Location,
        source: String,
        onResult: (String) -> Unit
    ) {
        val telemetry = WatchTelemetry.snapshot(context)
        executor.execute {
            val ok = postLocation(loc.latitude, loc.longitude, loc.accuracy, telemetry, source)
            if (ok) {
                lastAccuracyM = loc.accuracy.toInt()
                lastSentTime = SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(Date())
                lastStatus = "Envoyée ($lastSentTime)"
            } else {
                lastStatus = "Erreur réseau"
            }
            onResult(lastStatus)
        }
    }

    private fun postLocation(
        lat: Double,
        lon: Double,
        accuracy: Float,
        t: WatchTelemetrySnapshot,
        source: String
    ): Boolean {
        return try {
            val url = URL("${BuildConfig.API_BASE_URL}/api/location")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val payload = JSONObject().apply {
                put("lat", lat)
                put("lon", lon)
                put("accuracy_m", accuracy)
                t.batteryPct?.let { put("battery_pct", it) }
                t.isCharging?.let { put("is_charging", it) }
                t.batteryTempC?.let { put("battery_temp_c", it) }
                put("network_type", t.networkType)
                t.stepsToday?.let { put("steps_today", it) }
                t.wearDetected?.let { put("wear_detected", it) }
                put("source", source)
                put("watch_number", BuildConfig.WATCH_NUMBER)
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            Log.i(TAG, "POST /api/location -> HTTP $code ($source, bat=${t.batteryPct}%, net=${t.networkType})")
            code in 200..299
        } catch (e: Exception) {
            Log.e(TAG, "Échec envoi position", e)
            false
        }
    }
}

package com.mwatch.watch

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.os.BatteryManager
import android.util.Log
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object LocationReporter {
    private const val TAG = "MwatchLocation"
    private val executor = Executors.newSingleThreadExecutor()

    @SuppressLint("MissingPermission")
    fun sendCurrentLocation(context: Context, onResult: (String) -> Unit) {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()
        fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    upload(context, loc, "wearos-gps", onResult)
                } else {
                    // Fallback en intérieur : dernière position connue (Wi-Fi / réseau / GPS)
                    fused.lastLocation
                        .addOnSuccessListener { last ->
                            if (last != null) {
                                upload(context, last, "wearos-last-known", onResult)
                            } else {
                                onResult("GPS indisponible")
                            }
                        }
                        .addOnFailureListener {
                            onResult("GPS indisponible")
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
                            onResult("Erreur GPS")
                        }
                    }
                    .addOnFailureListener { onResult("Erreur GPS") }
            }
    }

    private fun upload(
        context: Context,
        loc: Location,
        source: String,
        onResult: (String) -> Unit
    ) {
        val battery = readBatteryPct(context)
        executor.execute {
            val ok = postLocation(loc.latitude, loc.longitude, loc.accuracy, battery, source)
            onResult(if (ok) "Position envoyée" else "Erreur réseau")
        }
    }

    private fun readBatteryPct(context: Context): Int? {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        return (level * 100) / scale
    }

    private fun postLocation(
        lat: Double,
        lon: Double,
        accuracy: Float,
        battery: Int?,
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
                if (battery != null) put("battery_pct", battery)
                put("source", source)
                put("watch_number", BuildConfig.WATCH_NUMBER)
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            Log.i(TAG, "POST /api/location -> HTTP $code ($source)")
            code in 200..299
        } catch (e: Exception) {
            Log.e(TAG, "Échec envoi position", e)
            false
        }
    }
}

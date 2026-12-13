package com.mwatch.watch

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
                if (loc == null) {
                    onResult("GPS indisponible")
                    return@addOnSuccessListener
                }
                val battery = readBatteryPct(context)
                executor.execute {
                    val ok = postLocation(loc.latitude, loc.longitude, loc.accuracy, battery)
                    onResult(if (ok) "Position envoyée" else "Erreur réseau")
                }
            }
            .addOnFailureListener {
                Log.e(TAG, "Erreur GPS", it)
                onResult("Erreur GPS")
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

    private fun postLocation(lat: Double, lon: Double, accuracy: Float, battery: Int?): Boolean {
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
                put("source", "wearos-gps")
                put("watch_number", BuildConfig.WATCH_NUMBER)
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (e: Exception) {
            Log.e(TAG, "Échec envoi position", e)
            false
        }
    }
}

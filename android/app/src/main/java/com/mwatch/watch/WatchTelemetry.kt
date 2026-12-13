package com.mwatch.watch

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager

/**
 * Lecture passive et économe en batterie des capteurs et infos système de la montre.
 * Aucun capteur optique continu (ex. cardio) n'est activé afin de préserver l'autonomie.
 */
data class WatchTelemetrySnapshot(
    val batteryPct: Int? = null,
    val isCharging: Boolean? = null,
    val batteryTempC: Float? = null,
    val networkType: String = "Aucun",
    val stepsToday: Int? = null,
    val wearDetected: Boolean? = null
)

object WatchTelemetry {
    @Volatile
    private var lastSteps: Int? = null
    @Volatile
    private var lastWorn: Boolean? = null
    @Volatile
    private var registered = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_STEP_COUNTER -> lastSteps = event.values.firstOrNull()?.toInt()
                Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT -> {
                    val v = event.values.firstOrNull()
                    if (v != null) lastWorn = v > 0.5f
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    fun registerPassiveSensors(context: Context) {
        if (registered) return
        val sm = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let {
            sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        sm.getDefaultSensor(Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT)?.let {
            sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        registered = true
    }

    fun snapshot(context: Context): WatchTelemetrySnapshot {
        registerPassiveSensors(context)
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else null
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?: Int.MIN_VALUE
        val tempC = if (tempTenths != Int.MIN_VALUE) tempTenths / 10f else null

        val network = readNetworkType(context)
        return WatchTelemetrySnapshot(
            batteryPct = pct,
            isCharging = charging,
            batteryTempC = tempC,
            networkType = network,
            stepsToday = lastSteps,
            wearDetected = lastWorn
        )
    }

    private fun readNetworkType(context: Context): String {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork ?: return "Aucun"
            val caps = cm.getNetworkCapabilities(net) ?: return "Aucun"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "LTE"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "BT"
                else -> "Autre"
            }
        } catch (_: Exception) {
            "Inconnu"
        }
    }
}

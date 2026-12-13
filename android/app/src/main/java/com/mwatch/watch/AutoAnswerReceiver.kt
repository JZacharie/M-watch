package com.mwatch.watch

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.util.Log

/**
 * Récepteur d'appels entrants : décroche automatiquement au bout de 4 sonneries
 * uniquement si le numéro appelant figure dans la liste blanche configurée.
 *
 * NOTE Android 14–16 : exige les permissions runtime READ_PHONE_STATE,
 * READ_CALL_LOG et ANSWER_PHONE_CALLS (accordables par l'utilisateur ou via ADB).
 */
class AutoAnswerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        if (state != TelephonyManager.EXTRA_STATE_RINGING) {
            pendingAnswer?.let { handler.removeCallbacks(it) }
            pendingAnswer = null
            return
        }

        @Suppress("DEPRECATION")
        val incomingRaw = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: return
        val normalized = normalizePhoneNumber(incomingRaw)
        val whitelist = setOf(
            normalizePhoneNumber(BuildConfig.GUARDIAN_NUMBER),
            normalizePhoneNumber(BuildConfig.OFFICE_NUMBER)
        )

        if (!whitelist.contains(normalized)) {
            Log.i(TAG, "Appel ignoré (hors liste blanche) : $normalized")
            return
        }

        val delayMs = BuildConfig.RINGS_BEFORE_ANSWER * BuildConfig.RING_DURATION_MS
        Log.i(TAG, "Appel autorisé de $normalized — décrochage prévu dans ${delayMs}ms (${BuildConfig.RINGS_BEFORE_ANSWER} sonneries)")

        val appContext = context.applicationContext
        val task = Runnable { acceptCallIfRinging(appContext) }
        pendingAnswer?.let { handler.removeCallbacks(it) }
        pendingAnswer = task
        handler.postDelayed(task, delayMs)
    }

    @SuppressLint("MissingPermission")
    private fun acceptCallIfRinging(context: Context) {
        try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            if (tm.callState != TelephonyManager.CALL_STATE_RINGING) return

            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            @Suppress("DEPRECATION")
            telecom.acceptRingingCall()
            // Force l'audio sur le haut-parleur de la montre (jamais le téléphone)
            CallAudioHelper.forceWatchSpeaker(context)
            handler.postDelayed({ CallAudioHelper.forceWatchSpeaker(context) }, 1_200L)
            Log.i(TAG, "Appel décroché automatiquement sur le haut-parleur de la montre.")
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission ANSWER_PHONE_CALLS manquante", e)
        } catch (e: Exception) {
            Log.e(TAG, "Impossible de décrocher automatiquement", e)
        }
    }

    companion object {
        private const val TAG = "MwatchAutoAnswer"
        private val handler = Handler(Looper.getMainLooper())
        private var pendingAnswer: Runnable? = null

        fun normalizePhoneNumber(raw: String): String {
            val cleaned = raw.filter { it.isDigit() || it == '+' }
            return when {
                cleaned.startsWith("00") -> "+${cleaned.drop(2)}"
                cleaned.startsWith("+") -> cleaned
                cleaned.length == 10 && cleaned.startsWith("0") -> "+33${cleaned.drop(1)}"
                else -> cleaned
            }
        }
    }
}

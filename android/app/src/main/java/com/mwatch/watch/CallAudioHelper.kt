package com.mwatch.watch

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log

/**
 * Force l'audio des appels (sortants et entrants décrochés automatiquement)
 * à passer systématiquement par le haut-parleur intégré de la montre, jamais
 * par le téléphone ou un périphérique Bluetooth.
 */
object CallAudioHelper {
    private const val TAG = "MwatchAudio"

    fun forceWatchSpeaker(context: Context) {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val speaker = am.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
                if (speaker != null) {
                    val ok = am.setCommunicationDevice(speaker)
                    Log.i(TAG, "setCommunicationDevice(BUILTIN_SPEAKER) -> $ok")
                } else {
                    Log.w(TAG, "Haut-parleur intégré non trouvé dans availableCommunicationDevices")
                }
            }
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = true

            // Assure un volume d'appel audible sur la montre
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
            val targetVol = (maxVol * 0.85f).toInt().coerceAtLeast(1)
            val curVol = am.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
            if (curVol < targetVol) {
                am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, targetVol, 0)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Impossible de forcer le haut-parleur de la montre", e)
        }
    }
}

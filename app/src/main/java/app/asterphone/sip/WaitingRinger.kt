package app.asterphone.sip

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.net.toUri

/**
 * Rings for a call that comes in while the other call is on hold, which the SIP library leaves silent.
 * Follows the phone's ringer mode: ringtone and vibration, vibration only, or nothing.
 */
internal class WaitingRinger(private val context: Context) {
    private var ringtone: Ringtone? = null
    private var vibrating = false

    /** Rings with the sound at [sound], or the phone's own ringtone, and vibrates if [vibrate]. */
    fun start(sound: String?, vibrate: Boolean) {
        if (ringtone != null || vibrating) return
        val mode = context.getSystemService(AudioManager::class.java)?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (mode == AudioManager.RINGER_MODE_SILENT) return
        if (mode == AudioManager.RINGER_MODE_NORMAL) {
            ringtone = try {
                RingtoneManager.getRingtone(context, sound?.toUri() ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE))
                    ?.apply {
                        audioAttributes = RINGTONE
                        isLooping = true
                        play()
                    }
            } catch (e: RuntimeException) {
                Log.w(TAG, "Can't play the ringtone", e)
                null
            }
        }
        if (vibrate) vibrator()?.let {
            @Suppress("DEPRECATION") // The replacement with VibrationAttributes needs Android 13.
            it.vibrate(VibrationEffect.createWaveform(PATTERN, 0), RINGTONE)
            vibrating = true
        }
    }

    fun stop() {
        ringtone?.stop()
        ringtone = null
        if (vibrating) vibrator()?.cancel()
        vibrating = false
    }

    private fun vibrator(): Vibrator? {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }
        return vibrator?.takeIf { it.hasVibrator() }
    }

    private companion object {
        const val TAG = "WaitingRinger"
        val PATTERN = longArrayOf(0, 1000, 1000)
        val RINGTONE: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }
}

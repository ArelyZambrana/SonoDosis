package com.arely.dosisruido.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * La alarma en el teléfono. Todo va por el canal de ALARMA de Android (`USAGE_ALARM`), que suena aunque el timbre
 * esté en silencio o en vibración (el "No molestar" lo decide la persona en el sistema).
 *
 * Volumen: se sube el de alarma al máximo solo mientras suena. El valor anterior se guarda en disco antes de subirlo:
 * si la app muere con la alarma sonando, se devuelve la próxima vez que se abre.
 */
class AndroidAlarmOutput(context: Context) : AlarmOutput {

    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val prefs = app.getSharedPreferences("alarma", Context.MODE_PRIVATE)
    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var focus: AudioFocusRequest? = null

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    override fun raiseVolume() {
        try {
            // Si quedó un valor guardado de una alarma anterior que no alcanzó a devolverlo, ese es el verdadero.
            val original = prefs.getInt(KEY_ORIGINAL_VOLUME, -1).takeIf { it >= 0 } ?: audio.getStreamVolume(AudioManager.STREAM_ALARM)
            prefs.edit().putInt(KEY_ORIGINAL_VOLUME, original).commit()
            audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "No se pudo subir el volumen de alarma (¿No molestar?): ${e.message}")
        }
    }

    override fun restoreVolume() {
        val original = prefs.getInt(KEY_ORIGINAL_VOLUME, -1)
        if (original < 0) return
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, original, 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "No se pudo devolver el volumen de alarma: ${e.message}")
        }
        prefs.edit().remove(KEY_ORIGINAL_VOLUME).commit()
    }

    @Suppress("DEPRECATION") // es la forma de encender la pantalla desde un servicio, sin abrir una pantalla propia
    override fun wakeScreen() {
        val pm = app.getSystemService(PowerManager::class.java) ?: return
        val lock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
            "SonoDosis:alarma",
        )
        lock.acquire(WAKE_MS)
    }

    override fun startSound(maxMs: Long) {
        stopSound()
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attributes)
            .build()
            .also { audio.requestAudioFocus(it) }
        val uris = listOfNotNull(
            RingtoneManager.getActualDefaultRingtoneUri(app, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )
        for (uri in uris) {
            val p = MediaPlayer()
            try {
                p.setAudioAttributes(attributes)
                p.setDataSource(app, uri)
                p.isLooping = true
                p.prepare()
                p.start()
                player = p
                return
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo reproducir $uri: ${e.message}")
                p.release()
            }
        }
        // Sin ningún tono del sistema: un pitido del propio Android, también por el canal de alarma.
        tone = try {
            ToneGenerator(AudioManager.STREAM_ALARM, 100).also { it.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, maxMs.toInt()) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Sin sonido de alarma: ${e.message}")
            null
        }
    }

    override fun stopSound() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        tone?.let { runCatching { it.stopTone() }; it.release() }
        tone = null
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }

    @Suppress("DEPRECATION") // vibrate(efecto, AudioAttributes) es la vía que respeta USAGE_ALARM en API 26–32
    override fun startVibration(pattern: LongArray) {
        val v = vibrator() ?: return
        if (!v.hasVibrator()) return
        val plan = AlarmPlan(0, 0, pattern)
        val effect = if (v.hasAmplitudeControl()) VibrationEffect.createWaveform(pattern, plan.amplitudes(), 0)
        else VibrationEffect.createWaveform(pattern, 0) // 0 = repetir desde el principio hasta que se cancele
        v.vibrate(effect, attributes)
    }

    override fun stopVibration() {
        vibrator()?.cancel()
    }

    private fun vibrator(): Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        app.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION") app.getSystemService(Vibrator::class.java)
    }

    private companion object {
        const val TAG = "Alarma"
        const val KEY_ORIGINAL_VOLUME = "volumen_original"
        const val WAKE_MS = 10_000L
    }
}

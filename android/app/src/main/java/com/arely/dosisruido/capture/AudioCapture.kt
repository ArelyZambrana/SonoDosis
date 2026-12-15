package com.arely.dosisruido.capture

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder

/**
 * Lee el micrófono en bloques cortos (informe, módulo "Captura"). Prefiere la fuente
 * UNPROCESSED (sin control automático de ganancia) cuando el teléfono la ofrece; si no, MIC.
 * El audio solo pasa por `onSamples` y se descarta: nunca se guarda ni se envía (RNF02).
 */
class AudioCapture(
    private val context: Context,
    private val onSamples: (ShortArray, Int) -> Unit,
    private val onError: (String) -> Unit,
) : Capture {
    override val sampleRate = 48_000

    /** Fuente efectivamente usada ("UNPROCESSED" o "MIC"); relevante para la calibración. */
    @Volatile override var sourceName: String = "-"
        private set

    private var record: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile private var running = false

    @SuppressLint("MissingPermission") // el permiso lo verifica quien llama
    override fun start(): Boolean {
        if (running) return true
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) {
            onError("Este teléfono no admite la captura de audio a $sampleRate Hz.")
            return false
        }
        val bufferBytes = maxOf(minBuf, sampleRate / 4 * 2) // ~250 ms
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val unprocessedSupported = am.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"

        val candidates = buildList {
            if (unprocessedSupported) add(MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED")
            add(MediaRecorder.AudioSource.MIC to "MIC")
        }
        val created = candidates.firstNotNullOfOrNull { (src, name) ->
            val r = AudioRecord(src, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferBytes)
            if (r.state == AudioRecord.STATE_INITIALIZED) r to name else { r.release(); null }
        }
        if (created == null) {
            onError("No se pudo abrir el micrófono.")
            return false
        }
        val (rec, name) = created
        record = rec
        sourceName = name
        running = true
        rec.startRecording()

        thread = Thread({
            val buf = ShortArray(sampleRate / 10) // 100 ms
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) onSamples(buf, n)
                else if (n < 0) {
                    onError("Error de lectura del micrófono ($n).")
                    break
                }
            }
        }, "audio-capture").also { it.start() }
        return true
    }

    override fun stop() {
        running = false
        thread?.join(500)
        thread = null
        record?.let {
            try { it.stop() } catch (_: IllegalStateException) { /* ya detenido */ }
            it.release()
        }
        record = null
    }
}

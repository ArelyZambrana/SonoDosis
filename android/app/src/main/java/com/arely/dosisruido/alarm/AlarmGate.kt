package com.arely.dosisruido.alarm

/**
 * Decide qué segundos de medición NO deben contarse porque el micrófono pudo oír la propia alarma del teléfono
 * (sonando al volumen máximo, haría subir la dosis por culpa de la app y no del ruido del trabajo).
 *
 * Cada bloque de medición dura 1 s y se entrega al terminar. Un bloque se descarta si su tramo de tiempo se cruza con
 * el de la alarma, ampliado por dos márgenes:
 * - [captureLagMs]: el audio llega al programa un poco después de grabarse, así que el bloque cubre algo más atrás;
 * - [guardMs] después de que la alarma calla: queda eco en el lugar y el micrófono todavía entrega sonido grabado.
 *
 * Sin dependencias de Android: el reloj lo pone quien llama (en el teléfono, `SystemClock.elapsedRealtime()`).
 * Se usa desde el hilo de captura y desde el principal, por eso es sincronizada.
 */
class AlarmGate(private val guardMs: Long = 1_500, private val captureLagMs: Long = 300) {
    private var startMs: Long? = null
    private var endMs: Long? = null // null mientras la alarma suena

    @Synchronized
    fun started(nowMs: Long) {
        if (startMs == null || endMs != null) startMs = nowMs // una alarma que sigue (50 % → 100 %) conserva su inicio
        endMs = null
    }

    @Synchronized
    fun stopped(nowMs: Long) {
        if (startMs != null && endMs == null) endMs = nowMs
    }

    /** ¿El bloque de [blockMs] que terminó en [blockEndMs] pudo oír la alarma? */
    @Synchronized
    fun taints(blockEndMs: Long, blockMs: Long = 1_000): Boolean {
        val start = startMs ?: return false
        val coveredUntil = endMs?.plus(guardMs) ?: Long.MAX_VALUE
        val blockStart = blockEndMs - blockMs - captureLagMs
        return blockEndMs > start && blockStart < coveredUntil
    }
}

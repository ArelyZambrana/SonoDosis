package com.arely.dosisruido.alarm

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

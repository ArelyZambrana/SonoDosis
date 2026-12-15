package com.arely.dosisruido.capture

/** Fuente de muestras de audio: el micrófono real o, solo en depuración, un tono simulado. */
interface Capture {
    val sampleRate: Int

    /** Nombre que se muestra y se guarda ("UNPROCESSED", "MIC", "SIMULADO"). */
    val sourceName: String

    fun start(): Boolean
    fun stop()
}

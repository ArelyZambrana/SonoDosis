package com.arely.dosisruido.domain

/**
 * Decide si el teléfono está en un bolsillo con el sensor de proximidad y el de luz (informe,
 * módulo "Detección de bolsillo"). En el bolsillo la tela atenúa el sonido: el nivel real es
 * mayor o igual que el medido, así que esos tramos se marcan `IN_POCKET` y ensanchan el rango.
 *
 * Criterio: bolsillo = proximidad "cerca" Y oscuridad. Cada condición sola es ambigua (la mano
 * tapando el sensor de proximidad; el teléfono boca abajo en un escritorio da oscuridad pero
 * proximidad "lejos"). Para no oscilar se usa histéresis en la luz y un tiempo de confirmación
 * al entrar y al salir. Sin sensor de proximidad no se puede decidir: nunca se afirma bolsillo.
 *
 * Los umbrales son PROVISIONALES: hay que ajustarlos con pruebas en teléfonos reales.
 * No usa Android: el reloj lo pone quien llama (milisegundos monótonos).
 */
class PocketDetector(
    private val hasProximity: Boolean,
    private val hasLight: Boolean,
    private val darkLux: Float = 5f,
    private val brightLux: Float = 20f,
    private val enterAfterMs: Long = 3_000,
    private val exitAfterMs: Long = 2_000,
) {
    private var near = false
    private var dark = false
    private var raw = false
    private var rawSince = 0L
    private var pocket = false

    /** `false` = no hay forma de detectar bolsillo en este teléfono; la app debe decirlo. */
    val canDetect: Boolean get() = hasProximity

    /** `distanceCm` y `maxRangeCm` tal como los entrega `Sensor.TYPE_PROXIMITY`. */
    @Synchronized // los sensores llegan por el hilo principal y se consulta desde el hilo de captura
    fun onProximity(distanceCm: Float, maxRangeCm: Float, nowMs: Long) {
        // Muchos teléfonos son binarios (0 / rango máximo): "cerca" es estar por debajo del máximo.
        near = distanceCm < maxRangeCm && distanceCm < NEAR_MAX_CM
        refresh(nowMs)
    }

    @Synchronized
    fun onLight(lux: Float, nowMs: Long) {
        if (lux <= darkLux) dark = true else if (lux >= brightLux) dark = false // entre ambos: sin cambio
        refresh(nowMs)
    }

    /** Estado actual; se llama una vez por bloque de audio. */
    @Synchronized
    fun inPocket(nowMs: Long): Boolean {
        refresh(nowMs)
        return pocket
    }

    private fun refresh(nowMs: Long) {
        // Sin sensor de luz basta la proximidad; es más ambiguo, pero mejor que ignorar el bolsillo.
        val now = hasProximity && near && (dark || !hasLight)
        if (now != raw) {
            raw = now
            rawSince = nowMs
        }
        val stableMs = nowMs - rawSince
        if (raw && !pocket && stableMs >= enterAfterMs) pocket = true
        if (!raw && pocket && stableMs >= exitAfterMs) pocket = false
    }

    private companion object {
        const val NEAR_MAX_CM = 5f
    }
}

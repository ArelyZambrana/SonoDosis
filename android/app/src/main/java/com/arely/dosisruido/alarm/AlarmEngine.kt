package com.arely.dosisruido.alarm

/** Lo que la alarma hace en el teléfono. Es una interfaz para poder probar la lógica sin Android. */
interface AlarmOutput {
    /** Sube el volumen de alarma al máximo, guardando el valor anterior. */
    fun raiseVolume()

    /** Devuelve el volumen de alarma al valor que tenía antes de subirlo. */
    fun restoreVolume()
    fun wakeScreen()
    fun startSound(maxMs: Long)
    fun stopSound()
    fun startVibration(pattern: LongArray)
    fun stopVibration()
}

interface Scheduler {
    fun postDelayed(ms: Long, task: () -> Unit): Any
    fun cancel(token: Any)
}

data class AlarmState(val active: Boolean = false, val plan: AlarmPlan? = null)

/**
 * Máquina de la alarma: arranca sonido y vibración, la apaga a los [AlarmPlan.maxMs] o cuando la persona la
 * silencia, y avisa a [AlarmGate] para que la medición no cuente ese sonido. El volumen se sube una sola vez por
 * alarma (aunque el 100 % llegue mientras suena el 50 %) y se devuelve al final. Se usa siempre desde el hilo principal.
 */
class AlarmEngine(
    private val out: AlarmOutput,
    private val gate: AlarmGate,
    private val scheduler: Scheduler,
    private val now: () -> Long,
) {
    var state = AlarmState()
        private set
    var onChange: (AlarmState) -> Unit = {}
    private var timer: Any? = null

    fun trigger(plan: AlarmPlan) {
        if (state.active) {
            timer?.let(scheduler::cancel)
            out.stopSound()
            out.stopVibration()
        } else {
            out.raiseVolume()
            gate.started(now())
        }
        out.wakeScreen()
        out.startSound(plan.maxMs)
        out.startVibration(plan.vibration)
        timer = scheduler.postDelayed(plan.maxMs) { stop() }
        state = AlarmState(true, plan)
        onChange(state)
    }

    /** «Entendido»: calla la alarma ya. No hace nada si no está sonando. */
    fun dismiss() {
        if (state.active) stop()
    }

    private fun stop() {
        timer?.let(scheduler::cancel)
        timer = null
        out.stopSound()
        out.stopVibration()
        out.restoreVolume()
        gate.stopped(now())
        state = AlarmState()
        onChange(state)
    }

    /** Si la app murió con la alarma sonando, el volumen pudo quedar al máximo: se devuelve al volver a abrirla. */
    fun restorePendingVolume() {
        if (!state.active) out.restoreVolume()
    }
}

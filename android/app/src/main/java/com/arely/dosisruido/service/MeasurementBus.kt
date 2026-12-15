package com.arely.dosisruido.service

import android.os.Handler
import android.os.Looper
import com.arely.dosisruido.domain.Update

/** Canal sencillo entre el servicio de medición y la pantalla. Siempre entrega en el hilo principal. */
object MeasurementBus {
    fun interface Listener {
        fun onChange(state: State)
    }

    data class State(
        val running: Boolean = false,
        val update: Update? = null,
        val sourceName: String = "-",
        val error: String? = null,
        /** `false` si el teléfono no tiene sensor de proximidad: el bolsillo no se puede detectar. */
        val pocketDetectable: Boolean = true,
        /** `true` mientras suena la alarma de dosis: esos segundos no se miden (ver [com.arely.dosisruido.alarm.AlarmGate]). */
        val paused: Boolean = false,
    )

    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableListOf<Listener>()

    @Volatile var state = State()
        private set

    fun publish(newState: State) {
        state = newState
        main.post { listeners.toList().forEach { it.onChange(newState) } }
    }

    fun addListener(l: Listener) {
        listeners += l
        l.onChange(state)
    }

    fun removeListener(l: Listener) {
        listeners -= l
    }
}

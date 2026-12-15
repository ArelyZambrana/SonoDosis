package com.arely.dosisruido.alarm

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import com.arely.dosisruido.service.AlertNotifier

/**
 * Punto único de la alarma de dosis en toda la app. Lo usan el servicio de medición (avisos reales) y el botón
 * «Probar alerta»: por eso suenan exactamente igual. Puede llamarse desde cualquier hilo; la alarma corre en el principal.
 */
object Alarma {
    fun interface Listener {
        fun onChange(state: AlarmState)
    }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableListOf<Listener>()
    private var engine: AlarmEngine? = null

    /** La medición consulta esto para descartar los segundos en que el micrófono pudo oír la alarma. */
    val gate = AlarmGate()

    @Volatile var state = AlarmState()
        private set

    private fun engine(context: Context): AlarmEngine = engine ?: AlarmEngine(
        out = AndroidAlarmOutput(context),
        gate = gate,
        scheduler = object : Scheduler {
            override fun postDelayed(ms: Long, task: () -> Unit): Any = Runnable(task).also { main.postDelayed(it, ms) }
            override fun cancel(token: Any) = main.removeCallbacks(token as Runnable)
        },
        now = { SystemClock.elapsedRealtime() },
    ).also { e ->
        e.onChange = { s ->
            state = s
            listeners.toList().forEach { it.onChange(s) }
        }
        engine = e
    }

    /** Hace sonar y vibrar la alerta del 50 % o del 100 %. */
    fun lanzar(context: Context, thresholdPct: Double) {
        val app = context.applicationContext
        main.post { engine(app).trigger(AlarmPlan.forThreshold(thresholdPct)) }
    }

    /** «Entendido»: calla la alarma y quita las notificaciones de aviso. */
    fun silenciar(context: Context) {
        val nm = NotificationManagerCompat.from(context.applicationContext)
        nm.cancel(AlertNotifier.ID_HALF)
        nm.cancel(AlertNotifier.ID_LIMIT)
        main.post { engine?.dismiss() }
    }

    /** Si la app murió con la alarma sonando, devuelve el volumen. Se llama al abrir la app. */
    fun devolverVolumenPendiente(context: Context) {
        val app = context.applicationContext
        main.post { engine(app).restorePendingVolume() }
    }

    /** ¿El bloque de medición que acaba de terminar pudo oír la alarma? */
    fun bloqueContaminado(): Boolean = gate.taints(SystemClock.elapsedRealtime())

    fun addListener(l: Listener) {
        listeners += l
        l.onChange(state)
    }

    fun removeListener(l: Listener) {
        listeners -= l
    }
}

package com.arely.dosisruido.calibration

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.arely.dosisruido.net.HttpApi
import com.arely.dosisruido.net.SyncRunner
import com.arely.dosisruido.net.SyncSettings

/** Busca el perfil de calibración fuera del hilo principal. */
object CalibrationRunner {
    private val main = Handler(Looper.getMainLooper())
    private const val DAY_MS = 24L * 3600 * 1000

    /** Marca y modelo tal como los informa Android: son los que el administrador debe registrar en el panel. */
    val brand: String get() = Build.MANUFACTURER
    val model: String get() = Build.MODEL

    /** Búsqueda pedida por la persona, contra la dirección de servidor indicada. */
    fun refresh(context: Context, serverUrl: String, onDone: (CalibrationRepository.Outcome) -> Unit) {
        val store = PrefsProfileStore(context)
        SyncRunner.net.execute {
            val outcome = CalibrationRepository(HttpApi.paraTelefono(context, serverUrl), store, brand, model).refresh()
            main.post { onDone(outcome) }
        }
    }

    /**
     * Actualización automática, como mucho una vez al día. Solo si la persona ya se registró: sin registro
     * la app no habla con el servidor salvo que ella pida buscar la calibración.
     */
    fun refreshIfRegisteredAndStale(context: Context) {
        val settings = SyncSettings(context)
        if (!settings.registered) return
        val store = PrefsProfileStore(context)
        val repo = CalibrationRepository(HttpApi.paraTelefono(context, settings.serverUrl), store, brand, model)
        SyncRunner.net.execute { if (repo.isStale(DAY_MS)) repo.refresh() }
    }
}

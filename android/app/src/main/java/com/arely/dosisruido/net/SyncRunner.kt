package com.arely.dosisruido.net

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.arely.dosisruido.data.AppDatabase
import java.util.concurrent.Executors

/** Ejecuta la red fuera del hilo principal y fuera del hilo de la base. */
object SyncRunner {
    val net = Executors.newSingleThreadExecutor { r -> Thread(r, "net-io") }
    private val main = Handler(Looper.getMainLooper())

    /**
     * Las alertas viajan con la jornada solo si la persona comparte sus datos con su organización; si no,
     * se quedan en el teléfono. (El servidor también lo comprueba y descarta las de quien no comparte.)
     */
    private fun repository(app: Context, settings: SyncSettings): SyncRepository {
        val db = AppDatabase.get(app)
        val alertas: ((String) -> List<com.arely.dosisruido.data.AlertaEntity>)? =
            if (settings.sharing) { uuid -> db.alertas().deJornada(uuid) } else null
        return SyncRepository(HttpApi.paraTelefono(app, settings.serverUrl), db.jornadas(), alertasDe = alertas)
    }

    /** Envío automático al terminar una jornada: no hace nada si la persona no se registró. */
    fun syncIfRegistered(context: Context) {
        val app = context.applicationContext
        val settings = SyncSettings(app)
        val token = settings.token ?: return
        net.execute {
            repository(app, settings).syncPending(token)
        }
    }

    /** Envío pedido desde la pantalla de cuenta; entrega el resultado en el hilo principal. */
    fun syncNow(context: Context, onDone: (SyncReport, pending: Int) -> Unit) {
        val app = context.applicationContext
        val settings = SyncSettings(app)
        net.execute {
            val dao = AppDatabase.get(app).jornadas()
            val token = settings.token
            val report = if (token == null) SyncReport(error = SyncError.UNAUTHORIZED)
            else repository(app, settings).syncPending(token)
            val pending = dao.contarPendientes()
            main.post { onDone(report, pending) }
        }
    }

    /**
     * Borra la cuenta y las jornadas del servidor. Solo si sale bien se olvida la cuenta en el teléfono;
     * si falla, la cuenta sigue y se puede reintentar.
     */
    fun deleteServerData(context: Context, onDone: (DeleteResult) -> Unit) {
        val app = context.applicationContext
        val settings = SyncSettings(app)
        net.execute {
            val token = settings.token
            val result = if (token == null) DeleteResult.AlreadyGone
            else SyncRepository(HttpApi.paraTelefono(app, settings.serverUrl), AppDatabase.get(app).jornadas()).deleteServerData(token)
            if (result is DeleteResult.Deleted || result is DeleteResult.AlreadyGone) {
                settings.purgedBeforeMs = System.currentTimeMillis()
                settings.forget()
            }
            main.post { onDone(result) }
        }
    }

    fun register(context: Context, serverUrl: String, signup: Signup, onDone: (ApiResult<Registration>) -> Unit) {
        val settings = SyncSettings(context.applicationContext)
        net.execute {
            val result = HttpApi.paraTelefono(context, serverUrl).register(signup)
            if (result is ApiResult.Ok) {
                settings.serverUrl = serverUrl
                settings.saveRegistration(signup, result.value)
            }
            main.post { onDone(result) }
        }
    }

    /**
     * Prueba una dirección de servidor antes de guardarla: pide el perfil de calibración de este teléfono, que es
     * público y no cambia nada en el servidor. Entrega el resultado en el hilo principal.
     */
    fun probarServidor(context: Context, serverUrl: String, brand: String, model: String, onDone: (ApiResult<*>) -> Unit) {
        val app = context.applicationContext
        net.execute {
            val result = HttpApi.paraTelefono(app, serverUrl).fetchProfile(brand, model)
            main.post { onDone(result) }
        }
    }

    /** Aceptar o retirar el consentimiento. Solo se cambia lo guardado en el teléfono si el servidor lo confirma. */
    fun setConsent(context: Context, share: Boolean, name: String?, onDone: (ApiResult<Boolean>) -> Unit) {
        val settings = SyncSettings(context.applicationContext)
        net.execute {
            val token = settings.token
            val result: ApiResult<Boolean> =
                if (token == null) ApiResult.Rejected(401, "") else HttpApi.paraTelefono(context, settings.serverUrl).setConsent(token, share, name)
            if (result is ApiResult.Ok) settings.saveConsent(result.value, name)
            main.post { onDone(result) }
        }
    }
}

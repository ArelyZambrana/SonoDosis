package com.arely.dosisruido.net

import android.content.Context
import com.arely.dosisruido.BuildConfig

/**
 * Datos de la cuenta en el servidor. Enviar jornadas es opcional: mientras no haya registro,
 * nada sale del teléfono. El token vive en el almacenamiento privado de la app (sin copias de
 * seguridad, ver `allowBackup` en el manifiesto).
 */
class SyncSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("sync", Context.MODE_PRIVATE)

    var serverUrl: String
        get() = prefs.getString("server_url", null) ?: BuildConfig.DEFAULT_SERVER_URL
        set(v) = prefs.edit().putString("server_url", v.trim()).apply()

    /**
     * Instante del último borrado en el servidor. Las jornadas que terminaron antes de esa fecha no están
     * en el servidor aunque figuren como procesadas: el historial las muestra como "solo en este teléfono".
     */
    var purgedBeforeMs: Long
        get() = prefs.getLong("purged_before_ms", 0L)
        set(v) = prefs.edit().putLong("purged_before_ms", v).apply()

    val token: String? get() = prefs.getString("token", null)
    val alias: String? get() = prefs.getString("alias", null)
    val occupation: String? get() = prefs.getString("occupation", null)
    val inOrganization: Boolean get() = prefs.getBoolean("in_org", false)
    val registered: Boolean get() = token != null
    val shift: String? get() = prefs.getString("shift", null)

    /** La persona aceptó que su organización vea su nombre y sus jornadas (se puede retirar en cualquier momento). */
    val sharing: Boolean get() = prefs.getBoolean("sharing", false)
    val sharedName: String? get() = prefs.getString("shared_name", null)

    fun saveRegistration(signup: Signup, r: Registration) {
        prefs.edit()
            .putString("token", r.token)
            .putString("alias", signup.alias)
            .putString("occupation", signup.occupation)
            .putString("shift", signup.shift)
            .putBoolean("in_org", r.organizationId != null)
            .putBoolean("sharing", r.sharing)
            .putString("shared_name", if (r.sharing) signup.name?.trim() else null)
            .apply()
    }

    fun saveConsent(sharing: Boolean, name: String?) {
        prefs.edit().putBoolean("sharing", sharing).putString("shared_name", if (sharing) name?.trim() else null).apply()
    }

    /** Deja de enviar. Lo ya enviado sigue en el servidor: para borrarlo existe «Borrar mis datos del servidor». */
    fun forget() {
        prefs.edit().remove("token").remove("alias").remove("occupation").remove("shift").remove("in_org")
            .remove("sharing").remove("shared_name").apply()
    }
}

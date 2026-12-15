package com.arely.dosisruido.calibration

import android.content.Context
import com.arely.dosisruido.net.Api
import com.arely.dosisruido.net.ApiResult

/** Dónde se guarda el perfil descargado. Interfaz para poder probar sin Android. */
interface ProfileStore {
    var profile: CalibrationProfile?

    /** Última vez que el servidor contestó (con o sin perfil); 0 si nunca. */
    var checkedAtMs: Long
}

/** Almacenamiento privado de la app; no sale del teléfono ni entra en copias de seguridad (`allowBackup=false`). */
class PrefsProfileStore(context: Context) : ProfileStore {
    private val prefs = context.applicationContext.getSharedPreferences("calibration", Context.MODE_PRIVATE)

    override var profile: CalibrationProfile?
        get() {
            if (!prefs.contains("profile_id")) return null
            return try {
                CalibrationProfile(
                    profileId = prefs.getLong("profile_id", 0),
                    groupId = prefs.getLong("group_id", 0),
                    offsetDb = prefs.getString("offset", null)!!.toDouble(),
                    uncertaintyDb = prefs.getString("uncertainty", null)!!.toDouble(),
                    saturationDb = prefs.getString("saturation", null)!!.toDouble(),
                ).takeIf { CalibrationProfile.isValid(it.offsetDb, it.uncertaintyDb, it.saturationDb) }
            } catch (_: RuntimeException) {
                null // dato dañado: más vale "sin calibrar" que una corrección inventada
            }
        }
        set(v) {
            val e = prefs.edit()
            if (v == null) {
                e.remove("profile_id").remove("group_id").remove("offset").remove("uncertainty").remove("saturation")
            } else {
                e.putLong("profile_id", v.profileId).putLong("group_id", v.groupId)
                    .putString("offset", v.offsetDb.toString())
                    .putString("uncertainty", v.uncertaintyDb.toString())
                    .putString("saturation", v.saturationDb.toString())
            }
            e.apply()
        }

    override var checkedAtMs: Long
        get() = prefs.getLong("checked_at_ms", 0L)
        set(v) = prefs.edit().putLong("checked_at_ms", v).apply()
}

/**
 * Descarga el perfil del modelo de este teléfono y lo guarda. Al servidor solo viajan la marca y el
 * modelo (los que ya expone Android a cualquier app): ningún dato de la persona, ni su cuenta.
 */
class CalibrationRepository(
    private val api: Api,
    private val store: ProfileStore,
    private val brand: String,
    private val model: String,
    private val now: () -> Long = System::currentTimeMillis,
) {
    sealed interface Outcome {
        data class Calibrated(val profile: CalibrationProfile) : Outcome

        /** El servidor no tiene perfil vigente para este modelo. Si había uno guardado, se retiró. */
        data object NotCalibrated : Outcome

        /** No se pudo consultar. Se conserva lo que hubiera guardado. */
        data class Failed(val unreachable: Boolean, val detail: String, val code: Int = 0) : Outcome
    }

    fun refresh(): Outcome = when (val r = api.fetchProfile(brand, model)) {
        is ApiResult.Ok -> {
            store.checkedAtMs = now()
            when (val lookup = r.value) {
                is ProfileLookup.Calibrated -> {
                    store.profile = lookup.profile
                    Outcome.Calibrated(lookup.profile)
                }
                // El administrador pudo quitar el modelo del grupo o retirar el perfil: se deja de aplicar.
                ProfileLookup.NotCalibrated -> {
                    store.profile = null
                    Outcome.NotCalibrated
                }
            }
        }
        is ApiResult.Rejected -> Outcome.Failed(unreachable = false, detail = r.detail, code = r.code)
        is ApiResult.Unreachable -> Outcome.Failed(unreachable = true, detail = r.message)
    }

    /** Para el refresco automático: no consultar más de una vez cada `maxAgeMs`. */
    fun isStale(maxAgeMs: Long): Boolean = now() - store.checkedAtMs >= maxAgeMs
}

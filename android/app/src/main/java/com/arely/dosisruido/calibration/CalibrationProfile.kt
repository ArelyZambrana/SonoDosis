package com.arely.dosisruido.calibration

import com.arely.dosisruido.domain.MicProfile
import org.json.JSONException
import org.json.JSONObject

/**
 * Perfil de calibración del micrófono de un grupo de modelos (informe, RF02). Lo carga el administrador
 * en el servidor a partir de mediciones contra un sonómetro; la app solo lo descarga y lo aplica.
 *
 * `offsetDb` se SUMA al nivel medido; `uncertaintyDb` es la banda ± del rango de dosis; por encima de
 * `saturationDb` el micrófono satura y el nivel real pudo ser mayor.
 */
data class CalibrationProfile(
    val profileId: Long,
    val groupId: Long,
    val offsetDb: Double,
    val uncertaintyDb: Double,
    val saturationDb: Double,
) {
    fun toMicProfile() = MicProfile(groupId = "grupo-$groupId", offsetDb = offsetDb, uncertaintyDb = uncertaintyDb, saturationDb = saturationDb)

    companion object {
        // Mismos límites que valida el servidor. La app no confía en lo que recibe: un perfil fuera de rango
        // (error del servidor, respuesta alterada) se descarta en vez de falsear todas las dosis.
        val OFFSET_RANGE = -30.0..30.0
        val UNCERTAINTY_RANGE = 0.0..20.0
        val SATURATION_RANGE = 60.0..140.0

        fun isValid(offsetDb: Double, uncertaintyDb: Double, saturationDb: Double) =
            offsetDb in OFFSET_RANGE && uncertaintyDb in UNCERTAINTY_RANGE && saturationDb in SATURATION_RANGE // NaN no está en ningún rango
    }
}

/** Respuesta del servidor a "¿hay perfil para este modelo?". */
sealed interface ProfileLookup {
    data class Calibrated(val profile: CalibrationProfile) : ProfileLookup

    /** Modelo desconocido, sin grupo o sin perfil vigente: la app sigue "sin calibrar". */
    data object NotCalibrated : ProfileLookup
}

/**
 * Lee la respuesta de `GET /api/v1/calibracion/perfil`. Lanza [JSONException] si falta un campo o el
 * perfil trae valores fuera de rango.
 */
fun parseProfileLookup(json: JSONObject): ProfileLookup {
    if (!json.getBoolean("calibrado")) return ProfileLookup.NotCalibrated
    val p = json.getJSONObject("perfil")
    val offset = p.getDouble("offset_db")
    val uncertainty = p.getDouble("uncertainty_db")
    val saturation = p.getDouble("saturation_db")
    if (!CalibrationProfile.isValid(offset, uncertainty, saturation)) throw JSONException("Perfil fuera de rango")
    return ProfileLookup.Calibrated(
        CalibrationProfile(
            profileId = p.getLong("perfil_id"),
            groupId = json.getLong("grupo_id"),
            offsetDb = offset,
            uncertaintyDb = uncertainty,
            saturationDb = saturation,
        ),
    )
}

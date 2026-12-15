package com.arely.dosisruido.net

import com.arely.dosisruido.data.AlertaEntity
import com.arely.dosisruido.data.JornadaEntity
import com.arely.dosisruido.domain.LEVEL_FLOOR_DBA
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Lo que sale del teléfono por jornada. */
fun JornadaEntity.toPayload(alertas: List<AlertaEntity> = emptyList()): JSONObject = JSONObject()
    .put("client_uuid", clientUuid)
    .put("inicio", Instant.ofEpochMilli(inicioMs).toString())
    .put("fin", Instant.ofEpochMilli(finMs).toString())
    // Por debajo del piso del micrófono el LAeq no significa nada (y el servidor exige >= 0).
    .put("laeq_db", if (laeqDb != null && laeqDb >= LEVEL_FLOOR_DBA) laeqDb else JSONObject.NULL)
    .put("dosis_low", dosisLow)
    .put("dosis", dosis)
    .put("dosis_high", dosisHigh)
    .put("estado", estado)
    .put("cobertura", cobertura)
    .put("n_bolsillo", nBolsillo)
    .put("sin_calibrar", sinCalibrar)
    .apply { if (alertas.isNotEmpty()) put("alertas", JSONArray(alertas.map { it.toPayload() })) }

private fun AlertaEntity.toPayload(): JSONObject = JSONObject()
    .put("umbral", umbral)
    .put("hora", Instant.ofEpochMilli(horaMs).toString())

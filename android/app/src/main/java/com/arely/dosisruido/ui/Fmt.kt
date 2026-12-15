package com.arely.dosisruido.ui

import android.content.Context
import com.arely.dosisruido.R
import com.arely.dosisruido.domain.LEVEL_FLOOR_DBA

/** Formatos que comparten el historial y el detalle de jornada. */
object Fmt {
    fun level(ctx: Context, db: Double?): String = when {
        db == null -> ctx.getString(R.string.sin_dato)
        db < LEVEL_FLOOR_DBA -> ctx.getString(R.string.nivel_bajo_fmt, LEVEL_FLOOR_DBA.toInt())
        // Un decimal: se comparan contra un sonómetro al calibrar (ver docs/03-protocolo-calibracion.md).
        else -> ctx.getString(R.string.nivel_1d_fmt, db)
    }

    /**
     * Nombre en español de la fuente de audio. Lo guardado (historial, CSV) sigue con el nombre técnico de
     * Android (UNPROCESSED, MIC), que es lo que sirve para comparar teléfonos; esto es solo lo que se ve.
     */
    fun source(ctx: Context, name: String): String = when (name) {
        "UNPROCESSED" -> ctx.getString(R.string.fuente_sin_procesar)
        "MIC" -> ctx.getString(R.string.fuente_estandar)
        "SIMULADO" -> ctx.getString(R.string.fuente_simulada)
        "-", "" -> ctx.getString(R.string.sin_dato)
        else -> name
    }

    fun duration(ctx: Context, seconds: Long): String =
        if (seconds >= 3600) ctx.getString(R.string.duracion_fmt, seconds / 3600, seconds % 3600 / 60)
        else ctx.getString(R.string.duracion_min_fmt, seconds / 60, seconds % 60)
}

package com.arely.dosisruido.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Cómo se agrupan las jornadas guardadas en el teléfono (RF06 / CU04). */
enum class Periodo { DIA, SEMANA, MES }

/**
 * Resumen de un día, una semana o un mes de jornadas. Todo se calcula en el teléfono a partir de los resúmenes
 * ya guardados: no hay red ni audio.
 *
 * - La dosis de un DÍA es la suma de las dosis de las jornadas de ese día (todo el ruido del día cuenta junto).
 * - En una semana o un mes se resumen esos días: dosis diaria promedio y la del día más alto.
 * - Las jornadas con datos insuficientes y las que siguen abiertas NO suman a la dosis (igual que el servidor);
 *   solo se cuentan aparte.
 */
data class ResumenPeriodo(
    val periodo: Periodo,
    /** Primer día del período: el día mismo, el lunes de la semana o el día 1 del mes. */
    val inicio: LocalDate,
    /** Días del período con al menos una jornada con datos suficientes. */
    val diasConDatos: Int,
    /** Jornadas con datos suficientes que entran en las cifras. */
    val jornadas: Int,
    /** Jornadas cerradas con datos insuficientes: se informan pero no suman. */
    val jornadasInsuficientes: Int,
    /** Duración total de las jornadas que entran en las cifras. */
    val duracionS: Long,
    val dosisMedia: Double,
    val dosisMediaBaja: Double,
    val dosisMediaAlta: Double,
    /** Dosis del día más alto del período (valor central). */
    val dosisMaxima: Double,
    /** Días con dosis central ≥ 100 %. */
    val diasSobreLimite: Int,
    /** Días con dosis central ≥ 50 %. */
    val diasSobreMitad: Int,
) {
    val sinDatos: Boolean get() = diasConDatos == 0
}

private fun inicioDe(fecha: LocalDate, periodo: Periodo): LocalDate = when (periodo) {
    Periodo.DIA -> fecha
    Periodo.SEMANA -> fecha.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    Periodo.MES -> YearMonth.from(fecha).atDay(1)
}

/** Resume las jornadas por día, semana (lunes a domingo) o mes. El período más reciente va primero. */
fun resumirPorPeriodo(
    jornadas: List<JornadaEntity>,
    periodo: Periodo,
    zona: ZoneId = ZoneId.systemDefault(),
): List<ResumenPeriodo> {
    val cerradas = jornadas.filter { it.cerrada }
    return cerradas
        .groupBy { inicioDe(java.time.Instant.ofEpochMilli(it.inicioMs).atZone(zona).toLocalDate(), periodo) }
        .map { (inicio, delPeriodo) ->
            val validas = delPeriodo.filter { it.estado == "determined" }
            // Una dosis por día: la suma de las jornadas válidas de ese día.
            val porDia = validas.groupBy { java.time.Instant.ofEpochMilli(it.inicioMs).atZone(zona).toLocalDate() }
                .values
                .map { dia -> Triple(dia.sumOf { it.dosis }, dia.sumOf { it.dosisLow }, dia.sumOf { it.dosisHigh }) }
            val n = porDia.size
            ResumenPeriodo(
                periodo = periodo,
                inicio = inicio,
                diasConDatos = n,
                jornadas = validas.size,
                jornadasInsuficientes = delPeriodo.size - validas.size,
                duracionS = validas.sumOf { it.duracionS },
                dosisMedia = if (n == 0) 0.0 else porDia.sumOf { it.first } / n,
                dosisMediaBaja = if (n == 0) 0.0 else porDia.sumOf { it.second } / n,
                dosisMediaAlta = if (n == 0) 0.0 else porDia.sumOf { it.third } / n,
                dosisMaxima = porDia.maxOfOrNull { it.first } ?: 0.0,
                diasSobreLimite = porDia.count { it.first >= 100.0 },
                diasSobreMitad = porDia.count { it.first >= 50.0 },
            )
        }
        .sortedByDescending { it.inicio }
}

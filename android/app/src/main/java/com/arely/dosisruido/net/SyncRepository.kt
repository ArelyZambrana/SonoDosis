package com.arely.dosisruido.net

import com.arely.dosisruido.data.AlertaEntity
import com.arely.dosisruido.data.JornadaDao

enum class SyncError { UNREACHABLE, UNAUTHORIZED, SERVER }

/**
 * Resultado de un intento de sincronización.
 * @param sent jornadas que el servidor ya tiene (nuevas o repetidas)
 * @param rejected jornadas que el servidor rechazó por sus datos; siguen pendientes y no se reintentan solas
 * @param error por qué se cortó el intento, o `null` si se procesó todo
 */
data class SyncReport(val sent: Int = 0, val rejected: Int = 0, val error: SyncError? = null, val detail: String = "")

/** Resultado de pedir el borrado de la cuenta en el servidor. */
sealed interface DeleteResult {
    /** El servidor borró la cuenta y `jornadas` jornadas. */
    data class Deleted(val jornadas: Int) : DeleteResult

    /** El servidor ya no reconocía la cuenta (token inválido): no había nada que borrar. */
    data object AlreadyGone : DeleteResult

    /** No se pudo borrar; no se cambió nada y se puede reintentar. */
    data class Failed(val error: SyncError, val detail: String) : DeleteResult
}

/**
 * Envía al servidor las jornadas cerradas que aún no se enviaron (RF07). Es idempotente: el
 * servidor reconoce `client_uuid`, así que un reintento tras un corte de red no duplica nada.
 */
class SyncRepository(
    private val api: Api,
    private val dao: JornadaDao,
    private val batchSize: Int = 50,
    /** Alertas de una jornada para enviar con ella; `null` si la persona no comparte sus datos (no se envían). */
    private val alertasDe: ((String) -> List<AlertaEntity>)? = null,
) {
    private fun payload(j: com.arely.dosisruido.data.JornadaEntity) = j.toPayload(alertasDe?.invoke(j.clientUuid).orEmpty())


    /**
     * Pide al servidor borrar la cuenta y todas sus jornadas. Solo si lo logra (o si el servidor ya no
     * la conocía) se marca el historial local como "ya procesado"; si falla, no cambia nada.
     * Las jornadas del teléfono NO se borran: eso es decisión de la persona, desde el historial.
     */
    fun deleteServerData(token: String): DeleteResult = when (val r = api.deleteAccount(token)) {
        is ApiResult.Ok -> {
            dao.marcarTodasSincronizadas()
            DeleteResult.Deleted(r.value)
        }
        is ApiResult.Unreachable -> DeleteResult.Failed(SyncError.UNREACHABLE, r.message)
        is ApiResult.Rejected -> if (r.code == 401) {
            dao.marcarTodasSincronizadas()
            DeleteResult.AlreadyGone
        } else {
            DeleteResult.Failed(SyncError.SERVER, r.detail)
        }
    }

    fun syncPending(token: String): SyncReport {
        val pending = dao.pendientes()
        var sent = 0
        var rejected = 0
        for (batch in pending.chunked(batchSize)) {
            when (val r = api.postJornadas(token, batch.map { payload(it) })) {
                is ApiResult.Ok -> {
                    dao.marcarSincronizadas(batch.map { it.clientUuid })
                    sent += batch.size
                }
                is ApiResult.Unreachable -> return SyncReport(sent, rejected, SyncError.UNREACHABLE, r.message)
                is ApiResult.Rejected -> when {
                    r.code == 401 -> return SyncReport(sent, rejected, SyncError.UNAUTHORIZED, r.detail)
                    // El servidor valida el lote entero: una jornada inválida bloquearía a las demás.
                    r.code == 422 -> {
                        for (j in batch) {
                            when (val one = api.postJornadas(token, listOf(payload(j)))) {
                                is ApiResult.Ok -> {
                                    dao.marcarSincronizadas(listOf(j.clientUuid))
                                    sent++
                                }
                                is ApiResult.Unreachable -> return SyncReport(sent, rejected, SyncError.UNREACHABLE, one.message)
                                is ApiResult.Rejected ->
                                    if (one.code == 422) rejected++ else return SyncReport(sent, rejected, SyncError.SERVER, one.detail)
                            }
                        }
                    }
                    else -> return SyncReport(sent, rejected, SyncError.SERVER, r.detail)
                }
            }
        }
        return SyncReport(sent, rejected)
    }
}

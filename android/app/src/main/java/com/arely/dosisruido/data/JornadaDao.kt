package com.arely.dosisruido.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface JornadaDao {
    /** Inserta o reemplaza por `clientUuid`: la jornada en curso se guarda varias veces. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun guardar(j: JornadaEntity)

    @Query("SELECT * FROM jornada ORDER BY inicioMs DESC")
    fun todas(): List<JornadaEntity>

    /** Jornadas que quedaron abiertas porque el proceso murió; se cierran con su último guardado. */
    @Query("UPDATE jornada SET cerrada = 1 WHERE cerrada = 0")
    fun cerrarAbiertas(): Int

    /** Jornadas terminadas que el servidor todavía no tiene. Las abiertas no se envían. */
    @Query("SELECT * FROM jornada WHERE cerrada = 1 AND sincronizada = 0 ORDER BY inicioMs")
    fun pendientes(): List<JornadaEntity>

    @Query("UPDATE jornada SET sincronizada = 1 WHERE clientUuid IN (:ids)")
    fun marcarSincronizadas(ids: List<String>)

    /**
     * Tras pedir el borrado en el servidor: todo lo que hay en el teléfono pasa a "ya procesado" para que
     * ninguna jornada vieja se reenvíe sola si la persona vuelve a registrarse.
     */
    @Query("UPDATE jornada SET sincronizada = 1")
    fun marcarTodasSincronizadas()

    @Query("SELECT COUNT(*) FROM jornada WHERE cerrada = 1 AND sincronizada = 0")
    fun contarPendientes(): Int

    @Query("DELETE FROM jornada")
    fun borrarTodo()
}

package com.arely.dosisruido.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface AlertaDao {
    /** Si la alerta de ese umbral ya estaba guardada para la jornada, se deja la primera (la hora real del cruce). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun guardar(alertas: List<AlertaEntity>)

    @Query("SELECT * FROM alerta WHERE clientUuid = :uuid ORDER BY horaMs, umbral")
    fun deJornada(uuid: String): List<AlertaEntity>

    @Query("DELETE FROM alerta")
    fun borrarTodo()
}

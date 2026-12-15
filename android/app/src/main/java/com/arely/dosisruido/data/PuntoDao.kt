package com.arely.dosisruido.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PuntoDao {
    /** Inserta o reemplaza por (jornada, minuto): el minuto en curso se reescribe hasta completarse. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun guardar(puntos: List<PuntoEntity>)

    @Query("SELECT * FROM punto WHERE clientUuid = :uuid ORDER BY minuto")
    fun deJornada(uuid: String): List<PuntoEntity>

    @Query("SELECT * FROM jornada WHERE clientUuid = :uuid")
    fun jornada(uuid: String): JornadaEntity?

    @Query("DELETE FROM punto")
    fun borrarTodo()
}

package com.arely.dosisruido.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import java.util.concurrent.Executors

@Database(
    entities = [JornadaEntity::class, PuntoEntity::class, AlertaEntity::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // v2: tabla `punto` (detalle por minuto); no toca `jornada`
        AutoMigration(from = 2, to = 3), // v3: tabla `alerta` (entidad Alerta del informe); no toca lo anterior
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun jornadas(): JornadaDao
    abstract fun puntos(): PuntoDao
    abstract fun alertas(): AlertaDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /**
         * Un solo hilo para todo acceso a la base: no se bloquea el hilo principal ni el de captura,
         * y los guardados de una jornada quedan en el orden en que se pidieron.
         */
        val io = Executors.newSingleThreadExecutor { r -> Thread(r, "db-io") }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "dosis-ruido.db")
                .build()
                .also { instance = it }
        }
    }
}

package com.arely.dosisruido.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.arely.dosisruido.domain.PocketDetector

/** Conecta los sensores de proximidad y luz con [PocketDetector]. */
class PocketSensors(context: Context) : SensorEventListener {

    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val proximity: Sensor? = manager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val light: Sensor? = manager.getDefaultSensor(Sensor.TYPE_LIGHT)

    val detector = PocketDetector(hasProximity = proximity != null, hasLight = light != null)

    fun start() {
        proximity?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        light?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    fun stop() = manager.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        val now = SystemClock.elapsedRealtime()
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> detector.onProximity(event.values[0], event.sensor.maximumRange, now)
            Sensor.TYPE_LIGHT -> detector.onLight(event.values[0], now)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

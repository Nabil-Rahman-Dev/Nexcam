package com.example.core.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

data class HorizonState(
    val rollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val isLevel: Boolean = true,
    val sensorAvailable: Boolean = true
)

class HorizonSensorManager(context: Context) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    fun observeHorizon(): Flow<HorizonState> = callbackFlow {
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || sensor == null) {
            trySend(HorizonState(sensorAvailable = false))
            awaitClose {}
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            private var lastEmitMs = 0L
            override fun onSensorChanged(event: SensorEvent) {
                val now = System.currentTimeMillis()
                if (now - lastEmitMs < 60L) return
                lastEmitMs = now

                if (event.values.size < 3) return
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val rollRad = atan2(x.toDouble(), y.toDouble())
                val rollDeg = Math.toDegrees(rollRad).toFloat()
                val pitchRad = atan2(z.toDouble(), kotlin.math.sqrt((x * x + y * y).toDouble()))
                val pitchDeg = Math.toDegrees(pitchRad).toFloat()
                val roundedRoll = (rollDeg * 10f).roundToInt() / 10f
                val isLevel = abs(roundedRoll) <= 1.5f || abs(abs(roundedRoll) - 90f) <= 1.5f
                trySend(
                    HorizonState(
                        rollDegrees = roundedRoll,
                        pitchDegrees = pitchDeg,
                        isLevel = isLevel,
                        sensorAvailable = true
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val registered = runCatching {
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }.getOrDefault(false)
        if (!registered) {
            trySend(HorizonState(sensorAvailable = false))
        }
        awaitClose { runCatching { sensorManager.unregisterListener(listener) } }
    }
}

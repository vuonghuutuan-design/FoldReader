package com.foldreader.app.foldable

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * Listens to hardware [Sensor.TYPE_HINGE_ANGLE] on API 30+ (supported on Galaxy Z Fold 7)
 * and fires [onHingeFlexTurn] whenever [HingeGestureStateMachine] detects a crisp flex-and-open gesture.
 */
@Composable
fun ObserveHingeFlexTurn(
    enabled: Boolean,
    onHingeFlexTurn: () -> Unit
) {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val context = LocalContext.current
    val latestCallback by rememberUpdatedState(onHingeFlexTurn)
    val stateMachine = remember { HingeGestureStateMachine() }

    DisposableEffect(context, enabled) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val hingeSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)
        if (sensorManager == null || hingeSensor == null) {
            return@DisposableEffect onDispose {}
        }

        stateMachine.reset()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val angle = event?.values?.firstOrNull() ?: return
                if (stateMachine.onAngleSample(angle, SystemClock.elapsedRealtime())) {
                    latestCallback()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, hingeSensor, SensorManager.SENSOR_DELAY_UI)
        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }
}

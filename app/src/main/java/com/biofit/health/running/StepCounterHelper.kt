package com.biofit.health.running

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.biofit.health.data.BiofitRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class StepSensorStatus {
    AVAILABLE,
    PERMISSION_REQUIRED,
    UNAVAILABLE,
}

/**
 * Leitor leve do sensor nativo TYPE_STEP_COUNTER (sem Google Play Services).
 * Mantém a contagem diária local em user_preferences com tratamento de virada de dia e reboot.
 */
class StepCounterHelper(
    private val context: Context,
    private val repository: BiofitRepository,
    private val scope: CoroutineScope,
    private val onStepsUpdated: (Int) -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val stepSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private var isRegistered = false

    fun hasHardwareSensor(): Boolean = stepSensor != null

    fun hasPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun getStatus(): StepSensorStatus {
        if (!hasHardwareSensor()) return StepSensorStatus.UNAVAILABLE
        if (!hasPermission()) return StepSensorStatus.PERMISSION_REQUIRED
        return StepSensorStatus.AVAILABLE
    }

    fun startListening() {
        if (isRegistered) return
        val sensor = stepSensor ?: return
        if (!hasPermission()) return

        // Carrega imediatamente os passos já salvos hoje para evitar exibir 0 antes do primeiro evento do sensor
        scope.launch(Dispatchers.IO) {
            val todayIso = LocalDate.now().toString()
            val snapshot = repository.getStepSnapshot()
            if (snapshot.dateIso == todayIso) {
                onStepsUpdated(snapshot.savedTodaySteps)
            } else {
                onStepsUpdated(0)
            }
        }

        isRegistered = sensorManager?.registerListener(
            this,
            sensor,
            SensorManager.SENSOR_DELAY_UI,
        ) == true
    }

    fun stopListening() {
        if (!isRegistered) return
        sensorManager?.unregisterListener(this)
        isRegistered = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_STEP_COUNTER) return
        val totalSinceBoot = event.values.firstOrNull()?.toLong() ?: return
        scope.launch(Dispatchers.IO) {
            val todayIso = LocalDate.now().toString()
            val previous = repository.getStepSnapshot()
            // Na virada de meia-noite, garante que o acumulado do dia anterior fique salvo em daily_steps
            val prevDate = previous.dateIso
            if (prevDate != null && prevDate != todayIso && previous.savedTodaySteps > 0) {
                repository.recordDailySteps(prevDate, previous.savedTodaySteps)
            }
            val result = RunMetricsCalculator.computeDailyStepsFromSensor(
                todayIso = todayIso,
                currentSensorTotal = totalSinceBoot,
                previous = previous,
            )
            repository.saveStepSnapshot(result.updatedSnapshot)
            onStepsUpdated(result.todaySteps)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

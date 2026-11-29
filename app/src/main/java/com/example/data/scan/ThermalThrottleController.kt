package com.example.data.scan

import android.content.Context
import android.os.Build
import android.os.PowerManager

data class ThermalThrottleStatus(
    val level: Level,
    val label: String?,
    val maxConcurrency: Int,
    val batchDelayMs: Long
) {
    enum class Level { NORMAL, POWER_SAVE, THERMAL_MODERATE, THERMAL_SEVERE }
}

/**
 * Dynamically adapts scan worker concurrency and pacing based on Android thermal status
 * (API 29+) and Battery Saver / user Low-Power preference.
 */
class ThermalThrottleController(private val context: Context) {

    fun currentStatus(lowPowerSetting: Boolean): ThermalThrottleStatus {
        val powerManager = runCatching {
            context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        }.getOrNull()

        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            runCatching { powerManager.currentThermalStatus }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        } else {
            0
        }

        val batterySaver = lowPowerSetting || (powerManager?.isPowerSaveMode == true)
        return resolveStatus(thermalStatus = thermalStatus, batterySaver = batterySaver)
    }

    companion object {
        fun resolveStatus(thermalStatus: Int, batterySaver: Boolean): ThermalThrottleStatus {
            return when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> ThermalThrottleStatus(
                    level = ThermalThrottleStatus.Level.THERMAL_SEVERE,
                    label = "Thermal cool-down active (1 worker)",
                    maxConcurrency = 1,
                    batchDelayMs = 45L
                )
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE -> ThermalThrottleStatus(
                    level = ThermalThrottleStatus.Level.THERMAL_MODERATE,
                    label = "Thermal throttling active (2 workers)",
                    maxConcurrency = 2,
                    batchDelayMs = 20L
                )
                batterySaver -> ThermalThrottleStatus(
                    level = ThermalThrottleStatus.Level.POWER_SAVE,
                    label = "Battery Saver pacing (2 workers)",
                    maxConcurrency = 2,
                    batchDelayMs = 10L
                )
                else -> ThermalThrottleStatus(
                    level = ThermalThrottleStatus.Level.NORMAL,
                    label = null,
                    maxConcurrency = 4,
                    batchDelayMs = 0L
                )
            }
        }
    }
}

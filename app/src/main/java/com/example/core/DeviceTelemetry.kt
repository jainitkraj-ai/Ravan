package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File

data class DeviceResourceSnapshot(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val appUsedRamMb: Long,
    val freeStorageGb: Double,
    val totalStorageGb: Double,
    val isLowRamDevice: Boolean
) {
    val ravanTargetBudgetMb: Long = 1024L
    val targetDeviceRamMb: Long = 4096L
    val appBudgetFraction: Float
        get() = (appUsedRamMb.toFloat() / ravanTargetBudgetMb.toFloat()).coerceIn(0f, 1f)
}

object DeviceTelemetry {
    fun snapshot(context: Context): DeviceResourceSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val runtime = Runtime.getRuntime()
        val appUsedBytes = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)

        val dataDir: File = context.filesDir ?: Environment.getDataDirectory()
        val stat = StatFs(dataDir.path)
        val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val totalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)

        return DeviceResourceSnapshot(
            totalRamMb = memInfo.totalMem / (1024L * 1024L),
            availableRamMb = memInfo.availMem / (1024L * 1024L),
            appUsedRamMb = (appUsedBytes / (1024L * 1024L)).coerceAtLeast(1L),
            freeStorageGb = freeGb,
            totalStorageGb = totalGb,
            isLowRamDevice = am?.isLowRamDevice ?: false
        )
    }
}

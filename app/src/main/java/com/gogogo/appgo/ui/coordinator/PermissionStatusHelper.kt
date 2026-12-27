package com.gogogo.appgo.ui.coordinator

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.gogogo.appgo.ui.AppPermissionStatus

/**
 * Pure Android permission & battery-exemption status collector extracted from [com.gogogo.appgo.ui.AppViewModel].
 */
object PermissionStatusHelper {

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun collect(context: Context): List<AppPermissionStatus> {
        fun isGranted(perm: String) =
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

        return buildList {
            add(
                AppPermissionStatus(
                    permission = Manifest.permission.ACCESS_FINE_LOCATION,
                    label = "精确位置权限",
                    description = "GPS 轨迹记录、海拔与偏航检测",
                    granted = isGranted(Manifest.permission.ACCESS_FINE_LOCATION),
                )
            )
            add(
                AppPermissionStatus(
                    permission = Manifest.permission.ACCESS_COARSE_LOCATION,
                    label = "大致位置权限",
                    description = "天气定位与基础位置获取",
                    granted = isGranted(Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            )
            add(
                AppPermissionStatus(
                    permission = Manifest.permission.ACCESS_BACKGROUND_LOCATION,
                    label = "后台位置权限",
                    description = "息屏持续定位（需在系统设置选“始终允许”）",
                    granted = isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
                    requestableDirectly = Build.VERSION.SDK_INT < Build.VERSION_CODES.R,
                )
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(
                    AppPermissionStatus(
                        permission = Manifest.permission.POST_NOTIFICATIONS,
                        label = "通知权限",
                        description = "后台记录常驻通知、偏航与低电量提醒",
                        granted = isGranted(Manifest.permission.POST_NOTIFICATIONS),
                    )
                )
            }
            add(
                AppPermissionStatus(
                    permission = Manifest.permission.ACTIVITY_RECOGNITION,
                    label = "物理活动识别",
                    description = "辅助判断静止与运动状态",
                    granted = isGranted(Manifest.permission.ACTIVITY_RECOGNITION),
                )
            )
            add(
                AppPermissionStatus(
                    permission = Manifest.permission.CAMERA,
                    label = "相机权限",
                    description = "用于后续航点拍照备注",
                    granted = isGranted(Manifest.permission.CAMERA),
                )
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(
                    AppPermissionStatus(
                        permission = Manifest.permission.BLUETOOTH_SCAN,
                        label = "蓝牙扫描权限",
                        description = "扫描标准 BLE 心率带 (GATT 0x180D)",
                        granted = isGranted(Manifest.permission.BLUETOOTH_SCAN),
                    )
                )
                add(
                    AppPermissionStatus(
                        permission = Manifest.permission.BLUETOOTH_CONNECT,
                        label = "蓝牙连接权限",
                        description = "连接心率带并实时接收心率数据",
                        granted = isGranted(Manifest.permission.BLUETOOTH_CONNECT),
                    )
                )
            }
        }
    }
}

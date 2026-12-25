package com.gogogo.appgo.service

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.gogogo.appgo.domain.sensor.HeartRateParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

data class BleHeartRateDevice(
    val name: String,
    val address: String,
    val rssi: Int,
)

enum class BleHrConnectionState(val label: String) {
    DISCONNECTED("未连接"),
    SCANNING("扫描中"),
    CONNECTING("连接中"),
    CONNECTED("已连接"),
}

data class BleHeartRateState(
    val connectionState: BleHrConnectionState = BleHrConnectionState.DISCONNECTED,
    val heartRateBpm: Int? = null,
    val connectedDeviceName: String = "",
    val connectedDeviceAddress: String = "",
    val discoveredDevices: List<BleHeartRateDevice> = emptyList(),
    val statusMessage: String = "",
    val isError: Boolean = false,
)

/**
 * Pure native Android Bluetooth LE client for standard GATT Heart Rate Service (0x180D).
 * Zero vendor SDKs or cloud dependencies.
 */
@SuppressLint("MissingPermission")
class BleHeartRateManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _state = MutableStateFlow(BleHeartRateState())
    val state: StateFlow<BleHeartRateState> = _state.asStateFlow()

    private var activeGatt: BluetoothGatt? = null
    private var scanning = false
    private val stopScanRunnable = Runnable { stopScan() }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: result.scanRecord?.deviceName?.takeIf { it.isNotBlank() }
                ?: "心率设备 (${address.takeLast(5)})"
            val entry = BleHeartRateDevice(name = name, address = address, rssi = result.rssi)
            _state.update { cur ->
                val updated = cur.discoveredDevices
                    .filterNot { it.address == address }
                    .plus(entry)
                    .sortedByDescending { it.rssi }
                cur.copy(
                    discoveredDevices = updated,
                    statusMessage = "发现 ${updated.size} 台心率设备",
                    isError = false,
                )
            }
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            _state.update {
                it.copy(
                    connectionState = if (activeGatt != null) it.connectionState else BleHrConnectionState.DISCONNECTED,
                    statusMessage = "BLE 扫描失败 (code=$errorCode)",
                    isError = true,
                )
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED) {
                closeGatt()
                _state.update {
                    it.copy(
                        connectionState = BleHrConnectionState.DISCONNECTED,
                        heartRateBpm = null,
                        connectedDeviceName = "",
                        connectedDeviceAddress = "",
                        statusMessage = "心率带连接中断 (status=$status)",
                        isError = true,
                    )
                }
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    _state.update {
                        it.copy(
                            connectionState = BleHrConnectionState.CONNECTING,
                            statusMessage = "已连接，正在发现心率服务...",
                            isError = false,
                        )
                    }
                    runCatching { gatt.discoverServices() }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    closeGatt()
                    _state.update {
                        it.copy(
                            connectionState = BleHrConnectionState.DISCONNECTED,
                            heartRateBpm = null,
                            connectedDeviceName = "",
                            connectedDeviceAddress = "",
                            statusMessage = "心率带已断开",
                            isError = false,
                        )
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _state.update { it.copy(statusMessage = "GATT 服务发现失败", isError = true) }
                return
            }
            val service = gatt.getService(HR_SERVICE_UUID)
            val characteristic = service?.getCharacteristic(HR_MEASUREMENT_UUID)
            if (characteristic == null) {
                disconnect()
                _state.update {
                    it.copy(
                        statusMessage = "该设备不支持标准心率服务 (0x180D)",
                        isError = true,
                    )
                }
                return
            }
            gatt.setCharacteristicNotification(characteristic, true)
            val cccd = characteristic.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(cccd)
                }
            }
            val devName = runCatching { gatt.device.name }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: _state.value.connectedDeviceName
                ?: "BLE 心率带"
            _state.update {
                it.copy(
                    connectionState = BleHrConnectionState.CONNECTED,
                    connectedDeviceName = devName,
                    connectedDeviceAddress = gatt.device.address.orEmpty(),
                    statusMessage = "已连接：$devName",
                    isError = false,
                )
            }
        }

        @Deprecated("Deprecated on API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (characteristic.uuid != HR_MEASUREMENT_UUID) return
            @Suppress("DEPRECATION")
            val raw = characteristic.value ?: return
            handleMeasurementBytes(raw)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (characteristic.uuid != HR_MEASUREMENT_UUID) return
            handleMeasurementBytes(value)
        }
    }

    private fun handleMeasurementBytes(raw: ByteArray) {
        val parsed = HeartRateParser.parse(raw) ?: return
        _state.update {
            it.copy(
                connectionState = BleHrConnectionState.CONNECTED,
                heartRateBpm = parsed.bpm,
                isError = false,
            )
        }
    }

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _state.update { it.copy(statusMessage = "当前设备不支持蓝牙", isError = true) }
            return
        }
        if (!hasBlePermissions()) {
            _state.update { it.copy(statusMessage = "请先授予「附近设备 / 蓝牙」权限", isError = true) }
            return
        }
        if (!adapter.isEnabled) {
            _state.update { it.copy(statusMessage = "请先在系统设置中开启蓝牙", isError = true) }
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _state.update { it.copy(statusMessage = "BLE 扫描器不可用", isError = true) }
            return
        }
        stopScan()
        scanning = true
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(HR_SERVICE_UUID)).build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        _state.update {
            it.copy(
                connectionState = if (activeGatt != null) it.connectionState else BleHrConnectionState.SCANNING,
                discoveredDevices = emptyList(),
                statusMessage = "正在扫描标准心率带 (0x180D)...",
                isError = false,
            )
        }
        runCatching {
            scanner.startScan(listOf(filter), settings, scanCallback)
        }.onFailure { err ->
            scanning = false
            _state.update {
                it.copy(
                    connectionState = BleHrConnectionState.DISCONNECTED,
                    statusMessage = "扫描启动失败: ${err.message ?: "未知错误"}",
                    isError = true,
                )
            }
            return
        }
        mainHandler.postDelayed(stopScanRunnable, SCAN_TIMEOUT_MS)
    }

    fun stopScan() {
        mainHandler.removeCallbacks(stopScanRunnable)
        if (!scanning) return
        scanning = false
        runCatching {
            if (hasBlePermissions()) {
                bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
            }
        }
        _state.update { cur ->
            if (cur.connectionState == BleHrConnectionState.SCANNING) {
                cur.copy(
                    connectionState = BleHrConnectionState.DISCONNECTED,
                    statusMessage = if (cur.discoveredDevices.isEmpty()) "未发现心率带设备（请确认心率带已佩戴并唤醒）" else "扫描完成，发现 ${cur.discoveredDevices.size} 台设备",
                    isError = false,
                )
            } else cur
        }
    }

    fun connect(device: BleHeartRateDevice) {
        val adapter = bluetoothAdapter ?: return
        if (!hasBlePermissions()) {
            _state.update { it.copy(statusMessage = "缺少蓝牙连接权限", isError = true) }
            return
        }
        stopScan()
        closeGatt()
        val remote: BluetoothDevice = runCatching { adapter.getRemoteDevice(device.address) }.getOrNull() ?: run {
            _state.update { it.copy(statusMessage = "无效的设备地址", isError = true) }
            return
        }
        _state.update {
            it.copy(
                connectionState = BleHrConnectionState.CONNECTING,
                connectedDeviceName = device.name,
                connectedDeviceAddress = device.address,
                statusMessage = "正在连接 ${device.name}...",
                isError = false,
            )
        }
        activeGatt = remote.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect() {
        stopScan()
        closeGatt()
        _state.update {
            it.copy(
                connectionState = BleHrConnectionState.DISCONNECTED,
                heartRateBpm = null,
                connectedDeviceName = "",
                connectedDeviceAddress = "",
                statusMessage = "已断开蓝牙心率带",
                isError = false,
            )
        }
    }

    fun release() {
        stopScan()
        closeGatt()
    }

    private fun closeGatt() {
        runCatching {
            activeGatt?.disconnect()
            activeGatt?.close()
        }
        activeGatt = null
    }

    companion object {
        val HR_SERVICE_UUID: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HR_MEASUREMENT_UUID: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val SCAN_TIMEOUT_MS = 12_000L
    }
}

package com.aurora.app.lighting

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.UUID

data class BledomDevice(val name: String, val address: String, val device: BluetoothDevice)

class BledomController(context: Context) {
    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
    private val scanner get() = adapter?.bluetoothLeScanner
    private val main = Handler(Looper.getMainLooper())
    private var scanCallback: ScanCallback? = null
    private data class Connection(val gatt: BluetoothGatt, val characteristic: BluetoothGattCharacteristic)
    private val connections = linkedMapOf<String, Connection>()
    private val connecting = mutableSetOf<String>()

    @SuppressLint("MissingPermission")
    fun scan(onFound: (List<BledomDevice>) -> Unit, onFinished: () -> Unit) {
        stopScan()
        val bluetoothAdapter = adapter
        if (bluetoothAdapter == null) {
            main.post { onFinished() }
            return
        }
        if (!bluetoothAdapter.isEnabled) {
            main.post { onFinished() }
            return
        }
        val bleScanner = bluetoothAdapter.bluetoothLeScanner
        if (bleScanner == null) {
            main.post { onFinished() }
            return
        }

        val found = linkedMapOf<String, BledomDevice>()
        var finished = false
        val finishScan = {
            if (!finished) {
                finished = true
                scanCallback?.let { runCatching { bleScanner.stopScan(it) } }
                scanCallback = null
                onFinished()
            }
        }
        fun consume(result: ScanResult) {
            val device = result.device
            val advertisedName = result.scanRecord?.deviceName
            val deviceName = advertisedName ?: runCatching { device.name }.getOrNull()
            val searchableName = deviceName.orEmpty()
            // Some controllers advertise a short LED/RGB name rather than "BLEDOM".
            val isLedController = searchableName.contains("BLEDOM", true) ||
                searchableName.contains("ELK", true) ||
                searchableName.contains("LED", true) ||
                searchableName.contains("RGB", true)
            if (isLedController) {
                val displayName = deviceName?.takeIf { it.isNotBlank() } ?: "Contrôleur LED"
                found[device.address] = BledomDevice(displayName, device.address, device)
                main.post { onFound(found.values.toList()) }
            }
        }
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                consume(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach(::consume)
            }

            override fun onScanFailed(errorCode: Int) {
                main.post { finishScan() }
            }
        }
        scanCallback = callback
        try {
            bleScanner.startScan(
                null,
                ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0L)
                    .build(),
                callback
            )
            main.postDelayed({ finishScan() }, 15_000L)
        } catch (_: SecurityException) {
            finishScan()
        } catch (_: Exception) {
            finishScan()
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanCallback?.let { runCatching { scanner?.stopScan(it) } }
        scanCallback = null
    }

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice, onResult: (Boolean, String) -> Unit) {
        if (connections.containsKey(device.address) || connecting.contains(device.address)) {
            onResult(connections.containsKey(device.address), if (connections.containsKey(device.address)) "Ruban déjà connecté." else "Connexion en cours…")
            return
        }
        connecting.add(device.address)
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    connecting.remove(device.address)
                    connections.remove(device.address)
                    main.post { onResult(false, "Connexion Bluetooth interrompue (code $status).") }
                    g.close()
                    return
                }
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    g.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    connecting.remove(device.address)
                    connections.remove(device.address)
                    main.post { onResult(false, "Ruban déconnecté.") }
                    g.close()
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                val candidates = listOf(
                    UUID.fromString("0000fff3-0000-1000-8000-00805f9b34fb"),
                    UUID.fromString("0000ffe9-0000-1000-8000-00805f9b34fb")
                )
                val characteristic = g.services.flatMap { it.characteristics }.firstOrNull { ch ->
                    ch.uuid in candidates && (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0 ||
                        ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0)
                }
                connecting.remove(device.address)
                if (characteristic != null) connections[device.address] = Connection(g, characteristic)
                main.post {
                    onResult(characteristic != null,
                        if (characteristic != null) "Ruban connecté." else "Contrôleur détecté, mais caractéristique de commande inconnue.")
                }
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(appContext, false, callback)
            }
        } catch (e: SecurityException) {
            connecting.remove(device.address)
            onResult(false, "Autorisation Bluetooth manquante.")
        } catch (e: Exception) {
            connecting.remove(device.address)
            onResult(false, e.message ?: "Connexion impossible.")
        }
    }

    @SuppressLint("MissingPermission")
    fun setPower(on: Boolean) = send(byteArrayOf(0x7E, 0x04, 0x04, if (on) 0xF0.toByte() else 0x00.toByte(), 0x00, if (on) 0x01.toByte() else 0x00.toByte(), 0xFF.toByte(), 0x00, 0xEF.toByte()))

    @SuppressLint("MissingPermission")
    fun setColor(red: Int, green: Int, blue: Int) = send(byteArrayOf(
        0x7E, 0x07, 0x05, 0x03,
        red.coerceIn(0, 255).toByte(), green.coerceIn(0, 255).toByte(), blue.coerceIn(0, 255).toByte(),
        0x10, 0xEF.toByte()
    ))

    @SuppressLint("MissingPermission")
    fun setBrightness(value: Int) = send(byteArrayOf(
        0x7E, 0x04, 0x01, value.coerceIn(0, 100).toByte(), 0x00, 0x00, 0x00, 0x00, 0xEF.toByte()
    ))

    @SuppressLint("MissingPermission")
    private fun send(frame: ByteArray): Boolean {
        if (connections.isEmpty()) return false
        var sentAtLeastOnce = false
        connections.values.toList().forEach { connection ->
            val g = connection.gatt
            val characteristic = connection.characteristic
            val sent = try {
                if (Build.VERSION.SDK_INT >= 33) {
                    val mode = if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0)
                        BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    g.writeCharacteristic(characteristic, frame, mode) == BluetoothGatt.GATT_SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    characteristic.writeType = if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0)
                        BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    @Suppress("DEPRECATION")
                    characteristic.value = frame
                    @Suppress("DEPRECATION")
                    g.writeCharacteristic(characteristic)
                }
            } catch (_: SecurityException) { false }
            sentAtLeastOnce = sentAtLeastOnce || sent
        }
        return sentAtLeastOnce
    }

    fun isConnected(): Boolean = connections.isNotEmpty()

    @SuppressLint("MissingPermission")
    fun disconnect() {
        stopScan()
        connections.values.forEach {
            runCatching { it.gatt.disconnect() }
            runCatching { it.gatt.close() }
        }
        connections.clear()
        connecting.clear()
    }
}

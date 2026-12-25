package com.retailpos.app.share

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

data class PairedPrinter(
    val name: String,
    val address: String,
)

data class PrinterConfig(
    val name: String = "",
    val address: String = "",
    val paperWidth: ThermalPaperWidth = ThermalPaperWidth.MM58,
) {
    val isConfigured: Boolean get() = address.isNotBlank()
}

object BluetoothThermalPrinterHelper {
    private const val PREFS_NAME = "retailpos_printer_prefs"
    private const val KEY_NAME = "printer_name"
    private const val KEY_ADDRESS = "printer_address"
    private const val KEY_PAPER_MM = "paper_width_mm"

    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private const val CONNECT_TIMEOUT_MS = 10_000L
    private val printMutex = Mutex()

    fun loadConfig(context: Context): PrinterConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val name = prefs.getString(KEY_NAME, "").orEmpty()
        val address = prefs.getString(KEY_ADDRESS, "").orEmpty()
        val mm = prefs.getInt(KEY_PAPER_MM, ThermalPaperWidth.MM58.mm)
        val paperWidth = if (mm == ThermalPaperWidth.MM80.mm) ThermalPaperWidth.MM80 else ThermalPaperWidth.MM58
        return PrinterConfig(name = name, address = address, paperWidth = paperWidth)
    }

    fun saveConfig(context: Context, config: PrinterConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_NAME, config.name)
            .putString(KEY_ADDRESS, config.address)
            .putInt(KEY_PAPER_MM, config.paperWidth.mm)
            .apply()
    }

    fun hasConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun listPairedPrinters(context: Context): List<PairedPrinter> {
        if (!hasConnectPermission(context)) return emptyList()
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()
        return try {
            adapter.bondedDevices
                ?.map { device ->
                    val label = device.name?.takeIf { it.isNotBlank() } ?: device.address
                    PairedPrinter(name = label, address = device.address)
                }
                ?.sortedBy { it.name.lowercase() }
                ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun printBytes(
        context: Context,
        address: String,
        payload: ByteArray,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (address.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No Bluetooth thermal printer selected."))
        }
        if (!hasConnectPermission(context)) {
            return@withContext Result.failure(SecurityException("Bluetooth permission is required to print."))
        }
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ?: return@withContext Result.failure(IllegalStateException("Bluetooth is not available on this device."))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("Bluetooth is turned off. Turn on Bluetooth and try again."))
        }

        val device = try {
            adapter.getRemoteDevice(address)
        } catch (_: IllegalArgumentException) {
            return@withContext Result.failure(IllegalArgumentException("Saved printer address is invalid."))
        }

        var socket: BluetoothSocket? = null
        printMutex.withLock {
            try {
                runCatching { adapter.cancelDiscovery() }
                val targetSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket = targetSocket
                val connectError = AtomicReference<Throwable?>(null)
                try {
                    withTimeout(CONNECT_TIMEOUT_MS) {
                        coroutineScope {
                            val connectJob = launch(Dispatchers.IO) {
                                try {
                                    targetSocket.connect()
                                } catch (t: Throwable) {
                                    connectError.set(t)
                                }
                            }
                            try {
                                connectJob.join()
                            } finally {
                                if (!connectJob.isCompleted) {
                                    runCatching { targetSocket.close() }
                                }
                            }
                        }
                    }
                } catch (ex: TimeoutCancellationException) {
                    runCatching { targetSocket.close() }
                    return@withLock Result.failure(
                        IOException("Printer connection timed out. Check that it is powered on and nearby.", ex)
                    )
                }
                connectError.get()?.let { throw it }
                val out = targetSocket.outputStream
                val writeError = AtomicReference<Throwable?>(null)
                try {
                    withTimeout(CONNECT_TIMEOUT_MS) {
                        coroutineScope {
                            val writeJob = launch(Dispatchers.IO) {
                                try {
                                    out.write(payload)
                                    out.flush()
                                } catch (t: Throwable) {
                                    writeError.set(t)
                                }
                            }
                            try {
                                writeJob.join()
                            } finally {
                                if (!writeJob.isCompleted) {
                                    runCatching { targetSocket.close() }
                                }
                            }
                        }
                    }
                } catch (ex: TimeoutCancellationException) {
                    runCatching { targetSocket.close() }
                    return@withLock Result.failure(
                        IOException("Printer write timed out. Check that it is powered on and has paper.", ex)
                    )
                }
                writeError.get()?.let { throw it }
                delay(250L)
                Result.success(Unit)
            } catch (_: SecurityException) {
                Result.failure(SecurityException("Bluetooth permission was denied."))
            } catch (ex: IOException) {
                Result.failure(
                    IOException("Could not reach the printer. Check that it is powered on, paired, and nearby.", ex)
                )
            } finally {
                runCatching { socket?.close() }
            }
        }
    }
}

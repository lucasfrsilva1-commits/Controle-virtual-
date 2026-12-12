package com.controlevirtual

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import java.util.concurrent.Executors

/** Faz o celular virar teclado + mouse + controle de mídia Bluetooth. */
@SuppressLint("MissingPermission")
class HidController(private val ctx: Context, private val onState: (String) -> Unit) {

    companion object {
        private val DESC = intArrayOf(
            // Teclado (id 1)
            0x05, 0x01, 0x09, 0x06, 0xA1, 0x01, 0x85, 0x01,
            0x05, 0x07, 0x19, 0xE0, 0x29, 0xE7, 0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x08, 0x81, 0x02,
            0x95, 0x01, 0x75, 0x08, 0x81, 0x01,
            0x95, 0x06, 0x75, 0x08, 0x15, 0x00, 0x25, 0x65, 0x05, 0x07, 0x19, 0x00, 0x29, 0x65, 0x81, 0x00,
            0xC0,
            // Controle de mídia (id 2)
            0x05, 0x0C, 0x09, 0x01, 0xA1, 0x01, 0x85, 0x02,
            0x15, 0x00, 0x26, 0xFF, 0x03, 0x19, 0x00, 0x2A, 0xFF, 0x03, 0x75, 0x10, 0x95, 0x01, 0x81, 0x00,
            0xC0,
            // Mouse (id 3)
            0x05, 0x01, 0x09, 0x02, 0xA1, 0x01, 0x85, 0x03, 0x09, 0x01, 0xA1, 0x00,
            0x05, 0x09, 0x19, 0x01, 0x29, 0x03, 0x15, 0x00, 0x25, 0x01, 0x95, 0x03, 0x75, 0x01, 0x81, 0x02,
            0x95, 0x01, 0x75, 0x05, 0x81, 0x03,
            0x05, 0x01, 0x09, 0x30, 0x09, 0x31, 0x09, 0x38, 0x15, 0x81, 0x25, 0x7F, 0x75, 0x08, 0x95, 0x03, 0x81, 0x06,
            0xC0, 0xC0,
            // Energia do sistema (id 4)
            0x05, 0x01, 0x09, 0x80, 0xA1, 0x01, 0x85, 0x04,
            0x09, 0x81, 0x09, 0x82, 0x09, 0x83, 0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x03, 0x81, 0x06,
            0x95, 0x05, 0x81, 0x03,
            0xC0
        ).map { it.toByte() }.toByteArray()
    }

    private val exec = Executors.newSingleThreadExecutor()
    private var hid: BluetoothHidDevice? = null
    private var host: BluetoothDevice? = null
    private var registered = false
    var onReady: (() -> Unit)? = null

    val adapter: BluetoothAdapter? =
        (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    fun hostName(): String? = host?.name

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, reg: Boolean) {
            registered = reg
            onState(if (reg) "Pronto. Escolha o projetor." else "Não registrado")
            if (reg) onReady?.invoke()
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    host = device
                    onState("Conectado a " + (device.name ?: device.address))
                }
                BluetoothProfile.STATE_CONNECTING -> onState("Conectando...")
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (host?.address == device.address) host = null
                    onState("Desconectado")
                }
            }
        }
    }

    fun start() {
        val a = adapter
        if (a == null || !a.isEnabled) {
            onState("Ligue o Bluetooth do celular")
            return
        }
        a.getProfileProxy(ctx, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                val h = proxy as BluetoothHidDevice
                hid = h
                val sdp = BluetoothHidDeviceAppSdpSettings(
                    "Controle Virtual", "Teclado, mouse e controle", "Controle Virtual",
                    BluetoothHidDevice.SUBCLASS1_COMBO, DESC
                )
                try { h.registerApp(sdp, null, null, exec, callback) }
                catch (e: Exception) { onState("Erro ao registrar: " + e.message) }
            }

            override fun onServiceDisconnected(profile: Int) {
                hid = null
                registered = false
                onState("Serviço Bluetooth parou")
            }
        }, BluetoothProfile.HID_DEVICE)
    }

    fun stop() {
        try { hid?.unregisterApp() } catch (_: Exception) {}
        try { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid) } catch (_: Exception) {}
        hid = null
    }

    fun connect(d: BluetoothDevice) {
        try { hid?.connect(d) } catch (_: Exception) {}
    }

    fun disconnect() {
        val d = host ?: return
        try { hid?.disconnect(d) } catch (_: Exception) {}
    }

    private fun send(id: Int, data: ByteArray) {
        val h = hid ?: return
        val d = host ?: return
        try {
            if (!h.sendReport(d, id, data) && id == 1) onState("Falha ao enviar tecla")
        } catch (e: Exception) {
            onState("Erro ao enviar: " + e.message)
        }
    }

    // ---- teclado ----
    fun keyDown(code: Int, mod: Int = 0) {
        val b = ByteArray(8)
        b[0] = mod.toByte()
        b[2] = code.toByte()
        send(1, b)
    }

    fun keyUp() = send(1, ByteArray(8))

    fun tapKey(code: Int, mod: Int = 0) {
        exec.execute {
            keyDown(code, mod)
            Thread.sleep(25)
            keyUp()
            Thread.sleep(10)
        }
    }

    // ---- mídia / sistema ----
    fun consumerDown(usage: Int) = send(2, byteArrayOf((usage and 0xFF).toByte(), (usage shr 8).toByte()))
    fun consumerUp() = send(2, byteArrayOf(0, 0))
    fun tapConsumer(usage: Int) {
        exec.execute { consumerDown(usage); Thread.sleep(40); consumerUp() }
    }

    fun tapPower() {
        exec.execute { send(4, byteArrayOf(1)); Thread.sleep(80); send(4, byteArrayOf(0)) }
    }

    // ---- mouse ----
    fun mouse(buttons: Int, dx: Int, dy: Int, wheel: Int = 0) {
        send(3, byteArrayOf(
            buttons.toByte(), dx.coerceIn(-127, 127).toByte(),
            dy.coerceIn(-127, 127).toByte(), wheel.coerceIn(-127, 127).toByte()
        ))
    }

    fun click(button: Int) {
        exec.execute { mouse(button, 0, 0); Thread.sleep(40); mouse(0, 0, 0) }
    }

    // ---- texto ----
    fun typeText(s: String) {
        exec.execute {
            for (c in s) {
                val p = hidFor(c) ?: continue
                keyDown(p.first, p.second)
                Thread.sleep(20)
                keyUp()
                Thread.sleep(20)
            }
        }
    }

    private fun hidFor(c: Char): Pair<Int, Int>? {
        val shift = 0x02
        return when (c) {
            in 'a'..'z' -> Pair(0x04 + (c - 'a'), 0)
            in 'A'..'Z' -> Pair(0x04 + (c - 'A'), shift)
            in '1'..'9' -> Pair(0x1E + (c - '1'), 0)
            '0' -> Pair(0x27, 0)
            ' ' -> Pair(0x2C, 0)
            '\n' -> Pair(0x28, 0)
            '.' -> Pair(0x37, 0)
            ',' -> Pair(0x36, 0)
            '-' -> Pair(0x2D, 0)
            '/' -> Pair(0x38, 0)
            ';' -> Pair(0x33, 0)
            '\'' -> Pair(0x34, 0)
            '=' -> Pair(0x2E, 0)
            '!' -> Pair(0x1E, shift)
            '@' -> Pair(0x1F, shift)
            '#' -> Pair(0x20, shift)
            '$' -> Pair(0x21, shift)
            '%' -> Pair(0x22, shift)
            '&' -> Pair(0x24, shift)
            '*' -> Pair(0x25, shift)
            '(' -> Pair(0x26, shift)
            ')' -> Pair(0x27, shift)
            '_' -> Pair(0x2D, shift)
            '+' -> Pair(0x2E, shift)
            ':' -> Pair(0x33, shift)
            '"' -> Pair(0x34, shift)
            '?' -> Pair(0x38, shift)
            else -> null
        }
    }
}

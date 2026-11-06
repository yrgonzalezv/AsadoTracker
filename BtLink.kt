package com.example.asadotracker

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.Locale
import java.util.UUID

/**
 * Enlace Bluetooth Classic (RFCOMM seguro) entre dos teléfonos Android.
 *
 *  - Rol SENSOR : espera la conexión y emite la temperatura de la parrilla.
 *  - Rol MONITOR: se conecta al sensor, recibe la temperatura y le envía comandos (cambio de corte).
 *
 * Usa sockets "seguros": el enlace queda autenticado y cifrado por el emparejamiento Bluetooth.
 * El llamador debe tener concedido BLUETOOTH_CONNECT (Android 12+) antes de usar estas funciones.
 */
@SuppressLint("MissingPermission")
object BtLink {

    enum class Rol { NINGUNO, SENSOR, MONITOR }
    enum class Estado { DESCONECTADO, ESPERANDO, CONECTANDO, CONECTADO }

    private val UUID_APP: UUID = UUID.fromString("8f2c1d3e-5a47-4b6e-9c10-3a7d2b9e4f55")
    private const val MAX_LINEA = 64

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val candado = Any()

    private val _estado = MutableStateFlow(Estado.DESCONECTADO)
    val estado: StateFlow<Estado> = _estado

    private val _mensajes = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val mensajes: SharedFlow<String> = _mensajes

    private val _avisos = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val avisos: SharedFlow<String> = _avisos

    @Volatile
    var rol: Rol = Rol.NINGUNO
        private set

    @Volatile
    var dispositivoRemoto: String = ""
        private set

    @Volatile
    private var servidor: BluetoothServerSocket? = null

    @Volatile
    private var socket: BluetoothSocket? = null

    private var tarea: Job? = null

    /** Modo Sensor: queda esperando que el Monitor se conecte. */
    fun iniciarSensor(adaptador: BluetoothAdapter) {
        cerrar()
        rol = Rol.SENSOR
        _estado.value = Estado.ESPERANDO
        tarea = scope.launch {
            try {
                val srv = adaptador.listenUsingRfcommWithServiceRecord("AsadoTracker", UUID_APP)
                servidor = srv
                val cliente = srv.accept()
                cerrarServidor()
                atender(cliente)
            } catch (e: IOException) {
                if (isActive) fallo("No se pudo esperar la conexión")
            } catch (e: SecurityException) {
                if (isActive) fallo("Falta el permiso de Bluetooth")
            }
        }
    }

    /** Modo Monitor: se conecta a un teléfono ya emparejado que esté en Modo Sensor. */
    fun conectarMonitor(dispositivo: BluetoothDevice) {
        cerrar()
        rol = Rol.MONITOR
        _estado.value = Estado.CONECTANDO
        tarea = scope.launch {
            try {
                val s = dispositivo.createRfcommSocketToServiceRecord(UUID_APP)
                socket = s
                s.connect()
                atender(s)
            } catch (e: IOException) {
                if (isActive) fallo("No se pudo conectar. ¿El otro teléfono está en Modo Sensor?")
            } catch (e: SecurityException) {
                if (isActive) fallo("Falta el permiso de Bluetooth")
            }
        }
    }

    /** Envía una línea de texto al otro dispositivo. */
    fun enviar(linea: String) {
        val s = socket ?: return
        scope.launch {
            try {
                synchronized(candado) {
                    s.outputStream.write((linea + "\n").toByteArray(Charsets.UTF_8))
                    s.outputStream.flush()
                }
            } catch (e: IOException) {
                // El lector detecta el cierre y actualiza el estado.
            }
        }
    }

    fun cerrar() {
        tarea?.cancel()
        tarea = null
        cerrarSocket()
        cerrarServidor()
        rol = Rol.NINGUNO
        dispositivoRemoto = ""
        _estado.value = Estado.DESCONECTADO
    }

    private suspend fun atender(s: BluetoothSocket) {
        socket = s
        dispositivoRemoto = try {
            s.remoteDevice.name ?: s.remoteDevice.address
        } catch (e: SecurityException) {
            s.remoteDevice.address
        }
        _estado.value = Estado.CONECTADO
        try {
            val entrada = s.inputStream.bufferedReader()
            val linea = StringBuilder()
            var excedida = false
            while (true) {
                val c = entrada.read()
                if (c == -1) break
                when (c) {
                    '\n'.code -> {
                        if (!excedida && linea.isNotEmpty()) _mensajes.emit(linea.toString().trim())
                        linea.setLength(0)
                        excedida = false
                    }
                    '\r'.code -> Unit
                    else -> {
                        if (linea.length < MAX_LINEA) {
                            linea.append(c.toChar())
                        } else {
                            excedida = true
                        }
                    }
                }
            }
        } catch (e: IOException) {
            // Conexión cerrada por el otro dispositivo o por nosotros.
        } finally {
            val seguiaActiva = socket === s
            cerrarSocket()
            if (seguiaActiva) {
                rol = Rol.NINGUNO
                _estado.value = Estado.DESCONECTADO
                _avisos.tryEmit("Conexión Bluetooth cerrada")
            }
        }
    }

    private fun fallo(mensaje: String) {
        cerrarSocket()
        cerrarServidor()
        rol = Rol.NINGUNO
        dispositivoRemoto = ""
        _estado.value = Estado.DESCONECTADO
        _avisos.tryEmit(mensaje)
    }

    private fun cerrarSocket() {
        val s = socket
        socket = null
        try {
            s?.close()
        } catch (e: IOException) {
        }
    }

    private fun cerrarServidor() {
        val s = servidor
        servidor = null
        try {
            s?.close()
        } catch (e: IOException) {
        }
    }
}

/** Mensajes de texto del enlace. Se validan estrictamente antes de usarlos. */
object Protocolo {

    fun codificarTemp(temp: Float, corte: Corte): String =
        String.format(Locale.US, "T;%.1f;%s", temp, corte.name)

    fun codificarCorte(corte: Corte): String = "C;${corte.name}"

    fun leerTemp(linea: String): Pair<Float, Corte>? {
        val p = linea.split(';')
        if (p.size != 3 || p[0] != "T") return null
        val temp = p[1].toFloatOrNull() ?: return null
        if (temp.isNaN() || temp < 0f || temp > 300f) return null
        val corte = Corte.values().firstOrNull { it.name == p[2] } ?: return null
        return temp to corte
    }

    fun leerCorte(linea: String): Corte? {
        val p = linea.split(';')
        if (p.size != 2 || p[0] != "C") return null
        return Corte.values().firstOrNull { it.name == p[1] }
    }
}

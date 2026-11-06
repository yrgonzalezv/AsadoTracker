package com.example.asadotracker

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

/**
 * Conexión Bluetooth entre dos teléfonos:
 *  - Un teléfono en Modo Sensor (emite la temperatura de la parrilla).
 *  - El otro en Modo Monitor (elige el sensor entre los dispositivos emparejados).
 */
class ConexionActivity : AppCompatActivity() {

    private lateinit var tvEstado: TextView
    private lateinit var tvAyuda: TextView
    private lateinit var lista: ListView
    private lateinit var btnDesconectar: Button

    private var dispositivos: List<BluetoothDevice> = emptyList()
    private var accionPendiente: (() -> Unit)? = null

    private val pedirPermiso =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
            val accion = accionPendiente
            accionPendiente = null
            if (concedido) accion?.invoke() else toast("Se necesita el permiso de Bluetooth para conectar")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val usuario = usuarioOSalir() ?: return
        setContentView(R.layout.activity_conexion)

        findViewById<TextView>(R.id.tvParrilleroCon).text = "Parrillero: ${usuario.nombre}"
        tvEstado = findViewById(R.id.tvEstadoConexion)
        tvAyuda = findViewById(R.id.tvAyudaConexion)
        lista = findViewById(R.id.lvDispositivos)
        btnDesconectar = findViewById(R.id.btnDesconectar)

        findViewById<Button>(R.id.btnModoSensor).setOnClickListener {
            conPermiso { iniciarSensor() }
        }
        findViewById<Button>(R.id.btnModoMonitor).setOnClickListener {
            conPermiso { mostrarEmparejados() }
        }
        lista.setOnItemClickListener { _, _, posicion, _ ->
            dispositivos.getOrNull(posicion)?.let { conPermiso { conectar(it) } }
        }
        findViewById<Button>(R.id.btnIrMonitor).setOnClickListener {
            startActivity(Intent(this, MonitorActivity::class.java))
        }
        btnDesconectar.setOnClickListener {
            BtLink.cerrar()
            lista.visibility = View.GONE
        }
        findViewById<Button>(R.id.btnVolverCon).setOnClickListener { finish() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { BtLink.estado.collect { actualizarEstado(it) } }
                launch { BtLink.avisos.collect { toast(it) } }
            }
        }
    }

    /** En Android 12+ BLUETOOTH_CONNECT es un permiso de ejecución. */
    private fun conPermiso(accion: () -> Unit) {
        val necesitaPermiso = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        if (necesitaPermiso) {
            accionPendiente = accion
            pedirPermiso.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            accion()
        }
    }

    private fun adaptadorActivo(): BluetoothAdapter? {
        val adaptador = getSystemService(BluetoothManager::class.java)?.adapter
        if (adaptador == null) {
            toast("Este dispositivo no tiene Bluetooth")
            return null
        }
        if (!adaptador.isEnabled) {
            toast("Activa el Bluetooth e inténtalo de nuevo")
            return null
        }
        return adaptador
    }

    private fun iniciarSensor() {
        val adaptador = adaptadorActivo() ?: return
        lista.visibility = View.GONE
        BtLink.iniciarSensor(adaptador)
    }

    @SuppressLint("MissingPermission")
    private fun mostrarEmparejados() {
        val adaptador = adaptadorActivo() ?: return
        dispositivos = adaptador.bondedDevices.toList()
        if (dispositivos.isEmpty()) {
            toast("No hay dispositivos emparejados. Empareja el otro teléfono en Ajustes > Bluetooth")
            return
        }
        lista.adapter = ArrayAdapter(
            this, R.layout.spinner_item,
            dispositivos.map { "${it.name ?: "Sin nombre"}\n${it.address}" }
        )
        lista.visibility = View.VISIBLE
        tvAyuda.text = "Toca el teléfono que está en Modo Sensor para conectarte"
    }

    private fun conectar(dispositivo: BluetoothDevice) {
        BtLink.conectarMonitor(dispositivo)
        lista.visibility = View.GONE
    }

    private fun actualizarEstado(estado: BtLink.Estado) {
        val modo = when (BtLink.rol) {
            BtLink.Rol.SENSOR -> "Modo Sensor"
            BtLink.Rol.MONITOR -> "Modo Monitor"
            BtLink.Rol.NINGUNO -> "sin modo"
        }
        tvEstado.text = when (estado) {
            BtLink.Estado.DESCONECTADO -> "Estado: desconectado"
            BtLink.Estado.ESPERANDO -> "Estado: esperando que el Monitor se conecte…"
            BtLink.Estado.CONECTANDO -> "Estado: conectando…"
            BtLink.Estado.CONECTADO -> "Estado: conectado con ${BtLink.dispositivoRemoto} ($modo)"
        }
        btnDesconectar.isEnabled = estado != BtLink.Estado.DESCONECTADO
    }
}

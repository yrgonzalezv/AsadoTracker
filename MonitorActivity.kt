package com.example.asadotracker

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pantalla de monitoreo. Funciona en tres modos:
 *  - SENSOR : simula la temperatura y la envía por Bluetooth al Monitor.
 *  - MONITOR: recibe la temperatura por Bluetooth, la muestra, la registra y puede cambiar el corte del Sensor.
 *  - Local  : sin conexión, simula la temperatura en este mismo teléfono.
 */
class MonitorActivity : AppCompatActivity() {

    companion object {
        private const val KEY_CORTE = "corte"
        private const val KEY_TEMP = "temp"
        private const val TEMP_SIM_MIN = 110f
        private const val TEMP_SIM_MAX = 165f
        private const val INTERVALO_MS = 1500L
        private const val MAX_LECTURAS_GUARDADAS = 200
    }

    private lateinit var gauge: GaugeView
    private lateinit var tvEstado: TextView
    private lateinit var tvRango: TextView
    private lateinit var tvModo: TextView
    private lateinit var botones: Map<Corte, Button>

    private var corteActual = Corte.VACIO
    private var tempActual = Corte.VACIO.centro

    private val lecturas = mutableListOf<DatoTemp>()
    private var inicioSesion = 0L
    private var modoAnterior: BtLink.Rol? = null
    private val formatoHora = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val modo: BtLink.Rol
        get() = if (BtLink.estado.value == BtLink.Estado.CONECTADO) BtLink.rol else BtLink.Rol.NINGUNO

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val usuario = usuarioOSalir() ?: return
        setContentView(R.layout.activity_monitor)

        savedInstanceState?.let {
            corteActual = Corte.values().getOrElse(it.getInt(KEY_CORTE, 0)) { Corte.VACIO }
            tempActual = it.getFloat(KEY_TEMP, corteActual.centro)
        }

        findViewById<TextView>(R.id.tvParrilleroMon).text = "Parrillero: ${usuario.nombre}"
        gauge = findViewById(R.id.gauge)
        tvEstado = findViewById(R.id.tvEstado)
        tvRango = findViewById(R.id.tvRango)
        tvModo = findViewById(R.id.tvModo)

        botones = mapOf(
            Corte.VACIO to findViewById<Button>(R.id.btnVacio),
            Corte.COSTILLAR to findViewById<Button>(R.id.btnCostillar),
            Corte.ENTRANA to findViewById<Button>(R.id.btnEntrana)
        )
        botones.forEach { (corte, boton) ->
            boton.setOnClickListener { alElegirCorte(corte) }
        }

        findViewById<Button>(R.id.btnAlertas).setOnClickListener { toast(tvEstado.text.toString()) }
        findViewById<Button>(R.id.btnGuardar).setOnClickListener { guardarAsado() }
        findViewById<Button>(R.id.btnVolverMon).setOnClickListener { finish() }

        seleccionarCorte(corteActual)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { BtLink.mensajes.collect { procesarMensaje(it) } }
                launch { BtLink.estado.collect { actualizarModo() } }
                launch { BtLink.avisos.collect { toast(it) } }
                launch { bucleSimulacion() }
            }
        }
    }

    /** Cada 1,5 s genera una nueva lectura (Sensor y modo local); el Monitor solo espera datos por Bluetooth. */
    private suspend fun bucleSimulacion() {
        while (true) {
            delay(INTERVALO_MS)
            val modoActual = modo
            if (modoActual == BtLink.Rol.MONITOR) continue

            tempActual = siguienteTemperatura(tempActual)
            actualizarEstado(tempActual)
            if (modoActual == BtLink.Rol.SENSOR) {
                BtLink.enviar(Protocolo.codificarTemp(tempActual, corteActual))
            } else {
                registrarLectura(tempActual)
            }
        }
    }

    private fun procesarMensaje(linea: String) {
        when (modo) {
            BtLink.Rol.MONITOR -> Protocolo.leerTemp(linea)?.let { (temp, corte) ->
                if (corte != corteActual) seleccionarCorte(corte)
                tempActual = temp
                actualizarEstado(temp)
                registrarLectura(temp)
            }
            BtLink.Rol.SENSOR -> Protocolo.leerCorte(linea)?.let { seleccionarCorte(it) }
            BtLink.Rol.NINGUNO -> Unit
        }
    }

    private fun siguienteTemperatura(actual: Float): Float {
        val atraccion = (corteActual.centro - actual) * 0.12f
        val ruido = Random.nextFloat() * 10f - 5f
        return (actual + atraccion + ruido).coerceIn(TEMP_SIM_MIN, TEMP_SIM_MAX)
    }

    private fun alElegirCorte(corte: Corte) {
        seleccionarCorte(corte)
        if (modo == BtLink.Rol.MONITOR) BtLink.enviar(Protocolo.codificarCorte(corte))
    }

    private fun seleccionarCorte(corte: Corte) {
        corteActual = corte
        botones.forEach { (c, boton) ->
            val color = if (c == corte) {
                ContextCompat.getColor(this, R.color.ember)
            } else {
                Color.parseColor("#37474F")
            }
            boton.backgroundTintList = ColorStateList.valueOf(color)
        }
        tvRango.text = "Rango ideal para ${corte.nombre}: ${corte.tempMin} – ${corte.tempMax} °C"
        actualizarEstado(tempActual)
    }

    private fun actualizarEstado(temp: Float) {
        val (texto, colorRes) = when {
            temp < corteActual.tempMin ->
                "Fuego bajo para ${corteActual.nombre}: aviva las brasas" to R.color.cold
            temp > corteActual.tempMax ->
                "Fuego alto para ${corteActual.nombre}: ¡riesgo de quemar!" to R.color.fire
            else ->
                "Temperatura ideal para ${corteActual.nombre}" to R.color.ok
        }
        tvEstado.text = texto
        tvEstado.setTextColor(ContextCompat.getColor(this, colorRes))
        gauge.setTemperatura(temp)
    }

    private fun actualizarModo() {
        val actual = modo
        if (actual != modoAnterior) {
            lecturas.clear()
            inicioSesion = 0L
            modoAnterior = actual
        }
        tvModo.text = when (actual) {
            BtLink.Rol.MONITOR -> "Modo Monitor · recibiendo de ${BtLink.dispositivoRemoto}"
            BtLink.Rol.SENSOR -> "Modo Sensor · emitiendo a ${BtLink.dispositivoRemoto}"
            BtLink.Rol.NINGUNO -> "Modo local (simulación) · sin conexión Bluetooth"
        }
    }

    private fun registrarLectura(temp: Float) {
        if (lecturas.isEmpty()) inicioSesion = System.currentTimeMillis()
        lecturas.add(DatoTemp(formatoHora.format(Date()), temp.roundToInt()))
    }

    /** Guarda en Firebase Realtime Database el asado en curso con sus lecturas. */
    private fun guardarAsado() {
        if (modo == BtLink.Rol.SENSOR) {
            toast("El Sensor solo emite datos. Guarda el asado desde el Monitor")
            return
        }
        if (lecturas.isEmpty()) {
            toast("Aún no hay lecturas para guardar")
            return
        }

        val copia = lecturas.toList()
        val inicioOriginal = inicioSesion
        val minutos = ((System.currentTimeMillis() - inicioSesion) / 60_000L).toInt().coerceAtLeast(1)
        val promedio = copia.sumOf { it.temperatura } / copia.size
        val fecha = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(Date())
        val corte = corteActual.nombre
        val rut = Sesion.usuarioRut
        lecturas.clear()
        inicioSesion = 0L

        lifecycleScope.launch {
            val asado = AsadoItem("", fecha, corte, minutos, promedio)
            val resultado = consultar {
                AsadoRepo.insertarAsado(rut, asado, copia.muestrear(MAX_LECTURAS_GUARDADAS))
            }
            if (resultado.isSuccess) {
                toast("Asado guardado en Firebase")
            } else {
                // No se pierden las lecturas: se devuelven para poder reintentar.
                lecturas.addAll(0, copia)
                inicioSesion = inicioOriginal
                toast(MENSAJE_SIN_RED)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_CORTE, corteActual.ordinal)
        outState.putFloat(KEY_TEMP, tempActual)
    }
}

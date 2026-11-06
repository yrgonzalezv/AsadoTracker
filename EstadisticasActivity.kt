package com.example.asadotracker

import android.os.Bundle
import android.view.LayoutInflater
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class EstadisticasActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val usuario = usuarioOSalir() ?: return
        setContentView(R.layout.activity_estadisticas)

        findViewById<TextView>(R.id.tvParrilleroEst).text = "Parrillero: ${usuario.nombre}"
        findViewById<Button>(R.id.btnVolverEst).setOnClickListener { finish() }

        // Consulta a Firebase Realtime Database
        lifecycleScope.launch {
            val resultado = consultar {
                AsadoRepo.listarAsados(usuario.rut) to AsadoRepo.lecturasUltimoAsado(usuario.rut)
            }
            val (asados, lecturas) = resultado.getOrNull() ?: run {
                toast(MENSAJE_SIN_RED)
                return@launch
            }

            val cantidad = asados.size.coerceAtLeast(1)
            val minutosTotales = asados.sumOf { it.duracionMinutos }
            val tempPromedio = asados.sumOf { it.tempPromedio } / cantidad

            val metricas = listOf(
                "Total Asados" to asados.size.toString(),
                "Temperatura Promedio" to if (asados.isEmpty()) "—" else "$tempPromedio°C",
                "Tiempo Promedio" to DatosPrueba.formatearDuracion(minutosTotales / cantidad),
                "Tiempo Acumulado" to DatosPrueba.formatearDuracion(minutosTotales)
            )

            val lista = findViewById<LinearLayout>(R.id.listaMetricas)
            lista.removeAllViews()
            metricas.forEach { (etiqueta, valor) ->
                val fila = LayoutInflater.from(this@EstadisticasActivity)
                    .inflate(R.layout.item_dato, lista, false)
                fila.findViewById<TextView>(R.id.tvEtiqueta).text = etiqueta
                fila.findViewById<TextView>(R.id.tvValor).text = valor
                lista.addView(fila)
            }

            // Gráfica 1: duración promedio por corte (min)
            val porCorte = asados.groupBy { it.tipoCorte }
                .map { (corte, items) -> corte to items.map { it.duracionMinutos }.average().toFloat() }
            findViewById<BarChartView>(R.id.chart).setDatos(porCorte)

            // Gráfica 2: temperatura del último asado guardado (°C)
            findViewById<BarChartView>(R.id.chartTemp)
                .setDatos(lecturas.muestrear(6).map { it.hora to it.temperatura.toFloat() })
        }
    }
}

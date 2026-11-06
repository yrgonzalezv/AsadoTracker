package com.example.asadotracker

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch

class HistorialActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val usuario = usuarioOSalir() ?: return
        setContentView(R.layout.activity_historial)

        findViewById<TextView>(R.id.tvParrilleroHis).text = "Parrillero: ${usuario.nombre}"

        val tvVacio = findViewById<TextView>(R.id.tvVacioHis)
        val textoVacio = tvVacio.text.toString()
        tvVacio.text = "Cargando historial desde Firebase…"
        tvVacio.visibility = View.VISIBLE

        val recycler = findViewById<RecyclerView>(R.id.recyclerViewHistorial)
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.setHasFixedSize(true)

        lifecycleScope.launch {
            val resultado = consultar { AsadoRepo.listarAsados(usuario.rut) }
            val asados = resultado.getOrNull()
            if (asados == null) {
                tvVacio.text = MENSAJE_SIN_RED
                return@launch
            }
            recycler.adapter = AsadoAdapter(asados)
            tvVacio.text = textoVacio
            tvVacio.visibility = if (asados.isEmpty()) View.VISIBLE else View.GONE
        }

        findViewById<Button>(R.id.btnVolverHis).setOnClickListener { finish() }
    }
}

class AsadoAdapter(
    private val items: List<AsadoItem>
) : RecyclerView.Adapter<AsadoAdapter.AsadoViewHolder>() {

    class AsadoViewHolder(vista: View) : RecyclerView.ViewHolder(vista) {
        val tvCarne: TextView = vista.findViewById(R.id.tvCarne)
        val tvFecha: TextView = vista.findViewById(R.id.tvFecha)
        val tvTempFinal: TextView = vista.findViewById(R.id.tvTempFinal)
        val tvPuntos: TextView = vista.findViewById(R.id.tvPuntos)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AsadoViewHolder {
        val vista = LayoutInflater.from(parent.context).inflate(R.layout.item_asado, parent, false)
        return AsadoViewHolder(vista)
    }

    override fun onBindViewHolder(holder: AsadoViewHolder, position: Int) {
        val item = items[position]
        holder.tvCarne.text = item.tipoCorte
        holder.tvFecha.text = item.fecha
        holder.tvTempFinal.text = "${item.tempPromedio}°C"
        holder.tvPuntos.text = DatosPrueba.formatearDuracion(item.duracionMinutos)

        holder.itemView.setOnClickListener {
            it.context.toast(
                "${item.tipoCorte}: ${DatosPrueba.formatearDuracion(item.duracionMinutos)} " +
                    "a ${item.tempPromedio}°C promedio"
            )
        }
    }

    override fun getItemCount(): Int = items.size
}

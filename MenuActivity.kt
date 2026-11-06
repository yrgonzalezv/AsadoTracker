package com.example.asadotracker

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MenuActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val usuario = usuarioOSalir() ?: return
        setContentView(R.layout.activity_menu)

        findViewById<TextView>(R.id.tvParrillero).text = "Parrillero: ${usuario.nombre}"

        fun ir(id: Int, destino: Class<*>) =
            findViewById<Button>(id).setOnClickListener { startActivity(Intent(this, destino)) }

        ir(R.id.btnConectar, ConexionActivity::class.java)
        ir(R.id.btnMonitorear, MonitorActivity::class.java)
        ir(R.id.btnHistorial, HistorialActivity::class.java)
        ir(R.id.btnEstadisticas, EstadisticasActivity::class.java)
        ir(R.id.btnPerfil, PerfilActivity::class.java)

        findViewById<Button>(R.id.btnCerrarSesion).setOnClickListener {
            Sesion.cerrar()
            startActivity(
                Intent(this, LoginActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            finish()
        }
    }
}

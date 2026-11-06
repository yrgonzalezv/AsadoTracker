package com.example.asadotracker

import android.os.Bundle
import android.view.LayoutInflater
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class PerfilActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val usuario = usuarioOSalir() ?: return
        setContentView(R.layout.activity_perfil)

        findViewById<TextView>(R.id.tvParrilleroPer).text = "Parrillero: ${usuario.nombre}"

        val lista = findViewById<LinearLayout>(R.id.listaPerfil)
        listOf(
            "Rut" to Seguridad.formatearRut(usuario.rut),
            "Nombre" to usuario.nombre,
            "Apellido" to usuario.apellido,
            "Correo" to usuario.correo,
            "Cargo" to usuario.cargo,
            "Contraseña" to "•••••••• (protegida con PBKDF2)"
        ).forEach { (etiqueta, valor) ->
            val fila = LayoutInflater.from(this).inflate(R.layout.item_dato, lista, false)
            fila.findViewById<TextView>(R.id.tvEtiqueta).text = etiqueta
            fila.findViewById<TextView>(R.id.tvValor).text = valor
            lista.addView(fila)
        }

        findViewById<Button>(R.id.btnVolverPer).setOnClickListener { finish() }
    }
}

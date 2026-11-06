package com.example.asadotracker

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class RegistroActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_registro)

        val etRut = findViewById<EditText>(R.id.etRutReg)
        val etNombre = findViewById<EditText>(R.id.etNombre)
        val etApellido = findViewById<EditText>(R.id.etApellido)
        val etCorreo = findViewById<EditText>(R.id.etCorreo)
        val spCargo = findViewById<Spinner>(R.id.spCargo)
        val etPass = findViewById<EditText>(R.id.etPassReg)
        val etPassRep = findViewById<EditText>(R.id.etPassRep)
        val btnRegistrar = findViewById<Button>(R.id.btnRegistrar)

        spCargo.adapter = ArrayAdapter(
            this, R.layout.spinner_item, resources.getStringArray(R.array.cargos)
        )

        btnRegistrar.setOnClickListener {
            val rut = Seguridad.normalizarRut(etRut.text.toString())
            val nombre = etNombre.text.toString().trim()
            val apellido = etApellido.text.toString().trim()
            val correo = etCorreo.text.toString().trim().lowercase()
            val cargo = spCargo.selectedItem.toString()
            val pass = etPass.text.toString()
            val passRep = etPassRep.text.toString()

            val error: Pair<EditText, String>? = when {
                !Seguridad.rutValido(rut) -> etRut to "RUT inválido (ej: 12.345.678-5)"
                nombre.isEmpty() || nombre.length > 50 -> etNombre to "Ingresa tu nombre"
                apellido.isEmpty() || apellido.length > 50 -> etApellido to "Ingresa tu apellido"
                !Seguridad.correoValido(correo) -> etCorreo to "Correo inválido"
                !Seguridad.passwordValida(pass) -> etPass to "Mínimo 8 caracteres, con letras y números"
                pass != passRep -> etPassRep to "Las contraseñas no coinciden"
                else -> null
            }
            if (error != null) {
                error.first.error = error.second
                error.first.requestFocus()
                return@setOnClickListener
            }

            btnRegistrar.isEnabled = false
            val clave = pass.toCharArray()
            lifecycleScope.launch {
                val resultado = consultar {
                    AsadoRepo.registrarUsuario(rut, nombre, apellido, correo, cargo, clave)
                }
                clave.fill('\u0000')
                when (resultado.getOrNull()) {
                    true -> {
                        // Datos de ejemplo para poder demostrar historial y estadísticas.
                        consultar { AsadoRepo.sembrarDatosDemo(rut) }
                        toast("Cuenta creada. Ya puedes iniciar sesión")
                        finish()
                    }
                    false -> {
                        btnRegistrar.isEnabled = true
                        toast("El RUT o el correo ya están registrados")
                    }
                    null -> {
                        btnRegistrar.isEnabled = true
                        toast(MENSAJE_SIN_RED)
                    }
                }
            }
        }

        findViewById<Button>(R.id.btnVolver).setOnClickListener { finish() }
    }
}

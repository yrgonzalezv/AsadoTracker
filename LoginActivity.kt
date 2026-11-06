package com.example.asadotracker

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        val etRut = findViewById<EditText>(R.id.etRut)
        val etPassword = findViewById<EditText>(R.id.etPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)

        btnLogin.setOnClickListener {
            val espera = Seguridad.segundosBloqueo()
            if (espera > 0) {
                toast("Demasiados intentos fallidos. Espera $espera s")
                return@setOnClickListener
            }

            val rut = Seguridad.normalizarRut(etRut.text.toString())
            val password = etPassword.text.toString().toCharArray()
            if (rut.isEmpty() || password.isEmpty()) {
                toast("Ingresa tu RUT y tu contraseña")
                return@setOnClickListener
            }

            btnLogin.isEnabled = false
            lifecycleScope.launch {
                // Consulta a Firebase; el hash PBKDF2 se calcula fuera del hilo principal.
                val resultado = consultar { AsadoRepo.autenticar(rut, password) }
                password.fill('\u0000')
                btnLogin.isEnabled = true

                val usuario = resultado.getOrNull()
                when {
                    resultado.isFailure -> toast(MENSAJE_SIN_RED)
                    usuario != null -> {
                        Seguridad.registrarExito()
                        Sesion.iniciar(usuario)
                        etPassword.text.clear()
                        startActivity(Intent(this@LoginActivity, MenuActivity::class.java))
                    }
                    else -> {
                        Seguridad.registrarFallo()
                        toast("RUT o contraseña incorrectos")
                    }
                }
            }
        }

        findViewById<Button>(R.id.btnCrearCuenta).setOnClickListener {
            startActivity(Intent(this, RegistroActivity::class.java))
        }
    }
}

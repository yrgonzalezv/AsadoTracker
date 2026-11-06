package com.example.asadotracker

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CancellationException

/**
 * Sesión en memoria: no se guarda nada en disco, así que al cerrar la app
 * hay que volver a iniciar sesión (control de acceso).
 */
object Sesion {
    @Volatile
    private var actual: Usuario? = null

    /** RUT del usuario con sesión activa (clave de sus datos en Firebase). */
    val usuarioRut: String
        get() = actual?.rut ?: ""

    fun iniciar(usuario: Usuario) {
        actual = usuario
    }

    fun cerrar() {
        actual = null
        BtLink.cerrar()
    }

    fun usuario(): Usuario? = actual
}

/** Devuelve el usuario con sesión activa o redirige al login y devuelve null. */
fun AppCompatActivity.usuarioOSalir(): Usuario? {
    val usuario = Sesion.usuario()
    if (usuario == null) {
        startActivity(
            Intent(this, LoginActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }
    return usuario
}

fun Context.toast(mensaje: String) {
    Toast.makeText(this, mensaje, Toast.LENGTH_SHORT).show()
}

/** Ejecuta una operación de red y devuelve su resultado sin propagar errores (la cancelación sí se propaga). */
suspend fun <T> consultar(bloque: suspend () -> T): Result<T> =
    try {
        Result.success(bloque())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

const val MENSAJE_SIN_RED = "No se pudo conectar con Firebase. Revisa tu conexión a internet"

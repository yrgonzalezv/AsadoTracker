package com.example.asadotracker

import android.util.Base64
import android.util.Patterns
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Utilidades de seguridad:
 *  - Contraseñas nunca en texto plano: PBKDF2-HMAC-SHA256 + sal aleatoria por usuario.
 *  - Comparación en tiempo constante.
 *  - Validación de entradas y bloqueo temporal tras intentos fallidos.
 */
object Seguridad {

    private const val ITERACIONES = 120_000
    private const val BITS_CLAVE = 256
    private const val MAX_INTENTOS = 5
    private const val BLOQUEO_MS = 30_000L

    private var fallos = 0
    private var bloqueadoHasta = 0L

    fun generarSal(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hash(password: CharArray, sal: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, sal, ITERACIONES, BITS_CLAVE)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun codificar(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    fun decodificar(texto: String): ByteArray = Base64.decode(texto, Base64.NO_WRAP)

    fun coincide(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

    // ---------- Validaciones ----------

    fun normalizarRut(rut: String): String =
        rut.replace(".", "").replace("-", "").replace(" ", "").uppercase()

    fun formatearRut(limpio: String): String {
        if (limpio.length < 2) return limpio
        val cuerpo = limpio.dropLast(1)
        val conPuntos = cuerpo.reversed().chunked(3).joinToString(".").reversed()
        return "$conPuntos-${limpio.last()}"
    }

    /** Valida un RUT chileno normalizado (módulo 11). */
    fun rutValido(limpio: String): Boolean {
        if (limpio.length < 2) return false
        val cuerpo = limpio.dropLast(1)
        val dv = limpio.last()
        if (!cuerpo.all { it.isDigit() }) return false
        var suma = 0
        var multiplicador = 2
        for (c in cuerpo.reversed()) {
            suma += (c - '0') * multiplicador
            multiplicador = if (multiplicador == 7) 2 else multiplicador + 1
        }
        val resto = 11 - (suma % 11)
        val esperado = when (resto) {
            11 -> '0'
            10 -> 'K'
            else -> '0' + resto
        }
        return dv == esperado
    }

    fun correoValido(correo: String): Boolean = Patterns.EMAIL_ADDRESS.matcher(correo).matches()

    fun passwordValida(p: String): Boolean =
        p.length >= 8 && p.any { it.isDigit() } && p.any { it.isLetter() }

    // ---------- Bloqueo por intentos fallidos ----------

    fun segundosBloqueo(): Long =
        ((bloqueadoHasta - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)

    fun registrarFallo() {
        fallos++
        if (fallos >= MAX_INTENTOS) {
            bloqueadoHasta = System.currentTimeMillis() + BLOQUEO_MS
            fallos = 0
        }
    }

    fun registrarExito() {
        fallos = 0
    }
}

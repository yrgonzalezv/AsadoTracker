package com.example.asadotracker

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

data class Usuario(
    val rut: String,
    val nombre: String,
    val apellido: String,
    val correo: String,
    val cargo: String
)

/**
 * Acceso a Firebase Realtime Database (conexión TLS gestionada por el SDK).
 *
 * Estructura de datos:
 *   usuarios/{rut}          -> datos del usuario + sal + hash PBKDF2 de la contraseña
 *   correos/{correo}        -> índice para impedir correos repetidos
 *   asados/{rut}/{id}       -> resumen de cada asado (corte, fecha, duración, promedio)
 *   lecturas/{rut}/{id}     -> lecturas de temperatura de ese asado
 *
 * La contraseña nunca se envía ni se guarda en texto plano: solo la sal y el hash.
 */
object AsadoRepo {

    private const val TIMEOUT_MS = 10_000L
    private val FORMATO_RUT = Regex("^[0-9]{7,8}[0-9K]$")

    private val raiz by lazy { FirebaseDatabase.getInstance().reference }

    private suspend fun <T : Any> conTimeout(bloque: suspend () -> T): T =
        withTimeoutOrNull(TIMEOUT_MS) { bloque() }
            ?: throw IOException("Tiempo de espera agotado al consultar Firebase")

    private fun claveCorreo(correo: String) = correo.lowercase().replace(".", ",")

    // ---------------- Usuarios ----------------

    /** Devuelve true si se creó el usuario o false si el RUT o el correo ya existen. */
    suspend fun registrarUsuario(
        rut: String, nombre: String, apellido: String,
        correo: String, cargo: String, password: CharArray
    ): Boolean {
        val sal = Seguridad.generarSal()
        val hash = withContext(Dispatchers.Default) { Seguridad.hash(password, sal) }
        val claveCorreo = claveCorreo(correo)
        return conTimeout {
            val existeRut = raiz.child("usuarios").child(rut).get().await().exists()
            val existeCorreo = raiz.child("correos").child(claveCorreo).get().await().exists()
            if (existeRut || existeCorreo) {
                false
            } else {
                val datos = mapOf(
                    "usuarios/$rut" to mapOf(
                        "rut" to rut,
                        "nombre" to nombre,
                        "apellido" to apellido,
                        "correo" to correo,
                        "cargo" to cargo,
                        "salt" to Seguridad.codificar(sal),
                        "hash" to Seguridad.codificar(hash)
                    ),
                    "correos/$claveCorreo" to rut
                )
                raiz.updateChildren(datos).await()
                true
            }
        }
    }

    /** Valida RUT + contraseña. Devuelve el usuario o null si las credenciales no coinciden. */
    suspend fun autenticar(rut: String, password: CharArray): Usuario? {
        if (!FORMATO_RUT.matches(rut)) return null
        val snap = conTimeout { raiz.child("usuarios").child(rut).get().await() }
        val salTexto = snap.child("salt").value as? String
        val hashTexto = snap.child("hash").value as? String
        if (!snap.exists() || salTexto == null || hashTexto == null) {
            // Se calcula igual un hash para no revelar por tiempo si el RUT existe.
            withContext(Dispatchers.Default) { Seguridad.hash(password, ByteArray(16)) }
            return null
        }
        val esperado = Seguridad.decodificar(hashTexto)
        val calculado = withContext(Dispatchers.Default) {
            Seguridad.hash(password, Seguridad.decodificar(salTexto))
        }
        return if (Seguridad.coincide(esperado, calculado)) usuarioDesde(snap) else null
    }

    private fun usuarioDesde(s: DataSnapshot) = Usuario(
        rut = s.child("rut").value as? String ?: "",
        nombre = s.child("nombre").value as? String ?: "",
        apellido = s.child("apellido").value as? String ?: "",
        correo = s.child("correo").value as? String ?: "",
        cargo = s.child("cargo").value as? String ?: ""
    )

    // ---------------- Asados y lecturas ----------------

    private fun resumen(a: AsadoItem, lecturas: List<DatoTemp>) = mapOf(
        "fecha" to a.fecha,
        "tipoCorte" to a.tipoCorte,
        "duracionMin" to a.duracionMinutos,
        "tempPromedio" to a.tempPromedio,
        "timestamp" to ServerValue.TIMESTAMP,
        "lecturas" to lecturas.size
    )

    private fun lecturasComoMapa(lecturas: List<DatoTemp>) =
        lecturas.map { mapOf("hora" to it.hora, "temperatura" to it.temperatura) }

    /** Guarda un asado y sus lecturas en una sola escritura (todo o nada). */
    suspend fun insertarAsado(rut: String, asado: AsadoItem, lecturas: List<DatoTemp>) {
        val id = raiz.child("asados").child(rut).push().key ?: throw IOException("Sin clave")
        val datos = mutableMapOf<String, Any>("asados/$rut/$id" to resumen(asado, lecturas))
        if (lecturas.isNotEmpty()) datos["lecturas/$rut/$id"] = lecturasComoMapa(lecturas)
        conTimeout { raiz.updateChildren(datos).await() }
    }

    /** Historial del usuario, del más reciente al más antiguo (las claves push son cronológicas). */
    suspend fun listarAsados(rut: String): List<AsadoItem> {
        val snap = conTimeout { raiz.child("asados").child(rut).get().await() }
        return snap.children.map { s ->
            AsadoItem(
                id = s.key ?: "",
                fecha = s.child("fecha").value as? String ?: "",
                tipoCorte = s.child("tipoCorte").value as? String ?: "",
                duracionMinutos = (s.child("duracionMin").value as? Number)?.toInt() ?: 0,
                tempPromedio = (s.child("tempPromedio").value as? Number)?.toInt() ?: 0
            )
        }.reversed()
    }

    /** Lecturas de temperatura del asado más reciente del usuario. */
    suspend fun lecturasUltimoAsado(rut: String): List<DatoTemp> {
        val ultimo = conTimeout {
            raiz.child("asados").child(rut).orderByKey().limitToLast(1).get().await()
        }
        val id = ultimo.children.firstOrNull()?.key ?: return emptyList()
        val snap = conTimeout { raiz.child("lecturas").child(rut).child(id).get().await() }
        return snap.children.map { l ->
            DatoTemp(
                hora = l.child("hora").value as? String ?: "",
                temperatura = (l.child("temperatura").value as? Number)?.toInt() ?: 0
            )
        }
    }

    /** Carga los asados de ejemplo (del más antiguo al más nuevo para que el orden quede cronológico). */
    suspend fun sembrarDatosDemo(rut: String) {
        val datos = mutableMapOf<String, Any>()
        DatosPrueba.asados.reversed().forEach { a ->
            val id = raiz.child("asados").child(rut).push().key ?: return@forEach
            val lecturas = if (a.id == "1") DatosPrueba.evolucionTemp else emptyList()
            datos["asados/$rut/$id"] = resumen(a, lecturas)
            if (lecturas.isNotEmpty()) datos["lecturas/$rut/$id"] = lecturasComoMapa(lecturas)
        }
        conTimeout { raiz.updateChildren(datos).await() }
    }
}

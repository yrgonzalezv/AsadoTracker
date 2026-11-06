package com.example.asadotracker

data class AsadoItem(
    val id: String,
    val fecha: String,
    val tipoCorte: String,
    val duracionMinutos: Int,
    val tempPromedio: Int
)

data class DatoTemp(
    val hora: String,
    val temperatura: Int
)

/** Cortes soportados y su rango ideal de temperatura de parrilla (°C). */
enum class Corte(val nombre: String, val tempMin: Int, val tempMax: Int) {
    VACIO("Vacío", 130, 150),
    COSTILLAR("Costillar", 110, 130),
    ENTRANA("Entraña", 150, 165);

    val centro: Float get() = (tempMin + tempMax) / 2f
}

/** Datos de ejemplo que se cargan al crear una cuenta para poder demostrar historial y estadísticas. */
object DatosPrueba {

    val asados: List<AsadoItem> = listOf(
        AsadoItem("1", "01-11-2026 13:30", "Vacío", 155, 138),
        AsadoItem("2", "25-10-2026 14:00", "Costillar", 240, 121),
        AsadoItem("3", "18-10-2026 20:15", "Entraña", 40, 158),
        AsadoItem("4", "04-10-2026 13:45", "Vacío", 145, 136),
        AsadoItem("5", "27-09-2026 12:30", "Costillar", 255, 118),
        AsadoItem("6", "18-09-2026 21:00", "Entraña", 35, 160),
        AsadoItem("7", "06-09-2026 13:15", "Vacío", 160, 144),
        AsadoItem("8", "23-08-2026 14:30", "Costillar", 230, 124),
        AsadoItem("9", "09-08-2026 20:00", "Entraña", 45, 155)
    )

    /** Lecturas de ejemplo del asado más reciente (el primero de la lista). */
    val evolucionTemp: List<DatoTemp> = listOf(
        DatoTemp("13:30", 118),
        DatoTemp("13:50", 131),
        DatoTemp("14:10", 140),
        DatoTemp("14:30", 144),
        DatoTemp("14:50", 142),
        DatoTemp("15:10", 145),
        DatoTemp("15:30", 141),
        DatoTemp("15:50", 143)
    )

    fun formatearDuracion(minutos: Int): String {
        val h = minutos / 60
        val m = minutos % 60
        return when {
            h == 0 -> "$m min"
            m == 0 -> "$h h"
            else -> "$h h $m min"
        }
    }
}

/** Reduce una lista a como máximo [maximo] elementos repartidos de forma pareja. */
fun <T> List<T>.muestrear(maximo: Int): List<T> {
    if (maximo <= 0) return emptyList()
    if (size <= maximo) return this
    if (maximo == 1) return listOf(last())
    return List(maximo) { i -> this[(i.toLong() * (size - 1) / (maximo - 1)).toInt()] }
}

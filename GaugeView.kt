package com.example.asadotracker

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class GaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    companion object {
        const val TEMP_MIN = 0f
        const val TEMP_MAX = 300f
        private const val FIN_ZONA_BAJA = 100f
        private const val FIN_ZONA_IDEAL = 180f
        private const val ANGULO_INICIO = 180f
        private const val ANGULO_TOTAL = 180f

        private val COLOR_BAJA = Color.parseColor("#1E88E5")
        private val COLOR_IDEAL = Color.parseColor("#43A047")
        private val COLOR_ALTA = Color.parseColor("#D32F2F")
    }

    private data class Zona(val desde: Float, val hasta: Float, val color: Int)

    private val zonas = listOf(
        Zona(TEMP_MIN, FIN_ZONA_BAJA, COLOR_BAJA),
        Zona(FIN_ZONA_BAJA, FIN_ZONA_IDEAL, COLOR_IDEAL),
        Zona(FIN_ZONA_IDEAL, TEMP_MAX, COLOR_ALTA)
    )

    /** Última temperatura recibida (valor objetivo de la aguja). */
    var currentTemp: Float = 0f
        private set

    private var tempMostrada: Float = 0f
    private var animador: ValueAnimator? = null

    private val arcoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(26f)
        strokeCap = Paint.Cap.BUTT
    }
    private val agujaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = dp(4f)
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val centroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val centroInternoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#121212")
        style = Paint.Style.FILL
    }
    private val marcaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#BDBDBD")
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }
    private val valorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = sp(34f)
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    /** Mueve la aguja de forma fluida hasta la nueva temperatura. */
    fun setTemperatura(temp: Float) {
        val destino = temp.coerceIn(TEMP_MIN, TEMP_MAX)
        currentTemp = destino
        animador?.cancel()
        animador = ValueAnimator.ofFloat(tempMostrada, destino).apply {
            duration = 600L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                tempMostrada = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = resolveSize(dp(300f).toInt(), widthMeasureSpec)
        val h = resolveSize(dp(200f).toInt(), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val grosor = arcoPaint.strokeWidth
        val reservaTexto = height * 0.30f
        val cx = width / 2f
        val cy = height - reservaTexto
        val margen = dp(8f)
        val radio = min(width / 2f - grosor / 2f - margen, cy - grosor / 2f - margen)
        if (radio <= 0f) return

        val rect = RectF(cx - radio, cy - radio, cx + radio, cy + radio)

        zonas.forEach { zona ->
            arcoPaint.color = zona.color
            canvas.drawArc(
                rect,
                anguloDe(zona.desde),
                (zona.hasta - zona.desde) / (TEMP_MAX - TEMP_MIN) * ANGULO_TOTAL,
                false,
                arcoPaint
            )
        }

        val radioMarcas = radio - grosor / 2f - dp(14f)
        val altoTexto = marcaPaint.descent() - marcaPaint.ascent()
        listOf(TEMP_MIN, FIN_ZONA_BAJA, FIN_ZONA_IDEAL, TEMP_MAX).forEach { valor ->
            val rad = Math.toRadians(anguloDe(valor).toDouble())
            val x = cx + (radioMarcas * cos(rad)).toFloat()
            val y = cy + (radioMarcas * sin(rad)).toFloat() + altoTexto / 3f
            canvas.drawText(valor.roundToInt().toString(), x, y, marcaPaint)
        }

        val radAguja = Math.toRadians(anguloDe(tempMostrada).toDouble())
        val largoAguja = radio * 0.92f
        canvas.drawLine(
            cx, cy,
            cx + (largoAguja * cos(radAguja)).toFloat(),
            cy + (largoAguja * sin(radAguja)).toFloat(),
            agujaPaint
        )
        canvas.drawCircle(cx, cy, dp(10f), centroPaint)
        canvas.drawCircle(cx, cy, dp(4f), centroInternoPaint)

        valorPaint.color = colorDeZona(tempMostrada)
        val baseline = cy + reservaTexto * 0.68f
        canvas.drawText("${tempMostrada.roundToInt()} °C", cx, baseline, valorPaint)
    }

    override fun onDetachedFromWindow() {
        animador?.cancel()
        super.onDetachedFromWindow()
    }

    private fun anguloDe(temp: Float): Float =
        ANGULO_INICIO + ANGULO_TOTAL * (temp - TEMP_MIN) / (TEMP_MAX - TEMP_MIN)

    private fun colorDeZona(temp: Float): Int = when {
        temp < FIN_ZONA_BAJA -> COLOR_BAJA
        temp < FIN_ZONA_IDEAL -> COLOR_IDEAL
        else -> COLOR_ALTA
    }

    private fun dp(valor: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, valor, resources.displayMetrics)

    private fun sp(valor: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, valor, resources.displayMetrics)
}

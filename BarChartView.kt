package com.example.asadotracker

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var datosActuales: List<Pair<String, Float>> = emptyList()
    private var progreso = 1f
    private var animador: ValueAnimator? = null

    private val colorBarra = Color.parseColor("#D32F2F")
    private val colorMaximo = Color.parseColor("#FFB300")

    private val ejePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#BDBDBD")
        strokeWidth = dp(1.5f)
    }
    private val grillaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#44FFFFFF")
        strokeWidth = dp(1f)
    }
    private val barraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val valorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val etiquetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }
    private val ejeYTextoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#BDBDBD")
        textSize = sp(10f)
        textAlign = Paint.Align.RIGHT
    }

    /** Reemplaza los datos y redibuja el gráfico con una animación de crecimiento. */
    fun setDatos(nuevosDatos: List<Pair<String, Float>>) {
        datosActuales = nuevosDatos.toList()
        animador?.cancel()
        animador = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 700L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progreso = it.animatedValue as Float
                invalidate()
            }
            start()
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = resolveSize(dp(300f).toInt(), widthMeasureSpec)
        val h = resolveSize(dp(200f).toInt(), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val izq = dp(40f)
        val der = width - dp(12f)
        val tope = dp(24f)
        val base = height - dp(30f)
        if (der <= izq || base <= tope) return

        canvas.drawLine(izq, tope, izq, base, ejePaint)
        canvas.drawLine(izq, base, der, base, ejePaint)

        if (datosActuales.isEmpty()) {
            etiquetaPaint.textSize = sp(12f)
            canvas.drawText("Sin datos", (izq + der) / 2f, (tope + base) / 2f, etiquetaPaint)
            return
        }

        val maxDato = datosActuales.maxOf { it.second }.coerceAtLeast(1f)
        val paso = pasoRedondo(maxDato / 4f)
        val cantidadPasos = ceil(maxDato / paso).toInt().coerceAtLeast(1)
        val maxEscala = paso * cantidadPasos

        for (i in 0..cantidadPasos) {
            val valor = paso * i
            val y = base - (base - tope) * (valor / maxEscala)
            if (i > 0) canvas.drawLine(izq, y, der, y, grillaPaint)
            canvas.drawText(
                formatear(valor),
                izq - dp(6f),
                y - (ejeYTextoPaint.ascent() + ejeYTextoPaint.descent()) / 2f,
                ejeYTextoPaint
            )
        }

        val n = datosActuales.size
        val anchoSlot = (der - izq) / n
        val anchoBarra = anchoSlot * 0.55f

        etiquetaPaint.textSize = sp(11f)
        val anchoMaxEtiqueta = datosActuales.maxOf { etiquetaPaint.measureText(it.first) }
        if (anchoMaxEtiqueta > anchoSlot * 0.95f) {
            etiquetaPaint.textSize =
                (etiquetaPaint.textSize * anchoSlot * 0.95f / anchoMaxEtiqueta).coerceAtLeast(sp(8f))
        }

        datosActuales.forEachIndexed { i, (etiqueta, valor) ->
            val cx = izq + anchoSlot * i + anchoSlot / 2f
            val alto = (base - tope) * (valor / maxEscala) * progreso

            barraPaint.color = if (valor == maxDato) colorMaximo else colorBarra
            canvas.drawRoundRect(
                cx - anchoBarra / 2f, base - alto,
                cx + anchoBarra / 2f, base,
                dp(4f), dp(4f), barraPaint
            )
            canvas.drawText(formatear(valor), cx, base - alto - dp(4f), valorPaint)
            canvas.drawText(etiqueta, cx, base + dp(6f) - etiquetaPaint.ascent(), etiquetaPaint)
        }
    }

    override fun onDetachedFromWindow() {
        animador?.cancel()
        super.onDetachedFromWindow()
    }

    private fun pasoRedondo(x: Float): Float {
        val exponente = floor(log10(x.toDouble()))
        val base = 10.0.pow(exponente)
        val fraccion = x / base
        val redondeado = when {
            fraccion <= 1.0 -> 1.0
            fraccion <= 2.0 -> 2.0
            fraccion <= 5.0 -> 5.0
            else -> 10.0
        }
        return (redondeado * base).toFloat()
    }

    private fun formatear(valor: Float): String =
        if (valor == valor.roundToInt().toFloat()) valor.roundToInt().toString()
        else ((valor * 10).roundToInt() / 10f).toString()

    private fun dp(valor: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, valor, resources.displayMetrics)

    private fun sp(valor: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, valor, resources.displayMetrics)
}

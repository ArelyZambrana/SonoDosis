package com.arely.dosisruido.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.arely.dosisruido.domain.NTS_002_17
import com.arely.dosisruido.domain.TimelinePoint
import com.arely.dosisruido.domain.timeAxisStepMinutes
import com.google.android.material.color.MaterialColors
import kotlin.math.ceil
import kotlin.math.max

/**
 * Gráfico de la jornada por minuto, dibujado a mano para no sumar una librería. Dos modos:
 * [Mode.LEVEL] barras de nivel con la línea del criterio (85 dB(A)) y [Mode.DOSE] dosis acumulada con las
 * líneas del 50 % y el 100 %. Los minutos mayormente en bolsillo se dibujan más claros.
 */
class TimelineChartView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    enum class Mode { LEVEL, DOSE }

    var mode = Mode.LEVEL
        set(v) { field = v; invalidate() }

    private var points: List<TimelinePoint> = emptyList()

    fun setPoints(newPoints: List<TimelinePoint>) {
        points = newPoints
        invalidate()
    }

    private val density = resources.displayMetrics.density
    private val sp = density * resources.configuration.fontScale

    private fun color(attr: Int, fallback: Int) = MaterialColors.getColor(this, attr, fallback)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11 * sp }
    private val grid = Paint().apply { strokeWidth = 1 * density }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * density; strokeJoin = Paint.Join.ROUND }
    private val refLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f * density
        pathEffect = DashPathEffect(floatArrayOf(8 * density, 5 * density), 0f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (points.isEmpty()) return

        val onSurface = color(com.google.android.material.R.attr.colorOnSurface, 0xFF222222.toInt())
        val outline = color(com.google.android.material.R.attr.colorOutlineVariant, 0xFFCCCCCC.toInt())
        val primary = color(androidx.appcompat.R.attr.colorPrimary, 0xFF6750A4.toInt())
        val error = color(androidx.appcompat.R.attr.colorError, 0xFFB3261E.toInt())
        text.color = onSurface
        grid.color = outline

        val left = 38 * density
        val right = width - 8 * density
        val top = 8 * density
        val bottom = height - 22 * density
        val plotW = right - left
        val plotH = bottom - top

        // Escala vertical
        val (yMin, yMax, ticks) = when (mode) {
            Mode.LEVEL -> {
                val top10 = ceil(max(100.0, points.maxOf { it.maxDb } + 1) / 10) * 10
                Triple(40.0, top10, generateSequence(40.0) { it + 20 }.takeWhile { it <= top10 }.toList())
            }
            Mode.DOSE -> {
                val maxDose = max(110.0, points.maxOf { it.dosePct } * 1.1)
                val step = if (maxDose > 300) 100.0 else 50.0
                Triple(0.0, maxDose, generateSequence(0.0) { it + step }.takeWhile { it <= maxDose }.toList())
            }
        }
        fun y(v: Double) = (bottom - (v.coerceIn(yMin, yMax) - yMin) / (yMax - yMin) * plotH).toFloat()

        // Cuadrícula y etiquetas del eje vertical
        text.textAlign = Paint.Align.RIGHT
        for (t in ticks) {
            canvas.drawLine(left, y(t), right, y(t), grid)
            val label = if (mode == Mode.LEVEL) "%.0f".format(t) else "%.0f %%".format(t)
            canvas.drawText(label, left - 4 * density, y(t) + 4 * density, text)
        }

        // Etiquetas del eje de tiempo (tiempo transcurrido desde el inicio)
        val total = points.size
        val step = timeAxisStepMinutes(total)
        text.textAlign = Paint.Align.CENTER
        var m = 0
        while (m <= total) {
            val x = (left + m.toFloat() / total * plotW).toFloat()
            val label = if (step >= 60) "${m / 60} h" else "$m min"
            // La etiqueta de la última marca no debe salirse del borde derecho.
            val half = text.measureText(label) / 2
            canvas.drawText(label, x.coerceIn(left + half, right - half), height - 6 * density, text)
            m += step
        }

        when (mode) {
            Mode.LEVEL -> {
                val w = plotW / total
                val gap = if (w > 4 * density) 1 * density else 0f
                points.forEach { p ->
                    val c = when {
                        p.laeqDb >= NTS_002_17.criterionDb -> error
                        p.laeqDb >= NTS_002_17.criterionDb - 5 -> 0xFFE09100.toInt() // ámbar: cerca del criterio
                        else -> primary
                    }
                    bar.color = c
                    bar.alpha = if (p.mostlyInPocket) 110 else 255
                    val x0 = left + p.minute * w
                    canvas.drawRect(x0, y(p.laeqDb), x0 + w - gap, bottom, bar)
                }
                drawReference(canvas, left, right, y(NTS_002_17.criterionDb), error, "%.0f".format(NTS_002_17.criterionDb))
            }
            Mode.DOSE -> {
                val path = Path()
                val w = plotW / total
                path.moveTo(left, y(0.0))
                points.forEach { p -> path.lineTo(left + (p.minute + 1) * w, y(p.dosePct)) }
                line.color = primary
                canvas.drawPath(path, line)
                drawReference(canvas, left, right, y(50.0), onSurface, "50 %")
                drawReference(canvas, left, right, y(100.0), error, "100 %")
            }
        }
    }

    private fun drawReference(canvas: Canvas, left: Float, right: Float, y: Float, color: Int, label: String) {
        refLine.color = color
        canvas.drawLine(left, y, right, y, refLine)
        text.color = color
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText(label, right, y - 3 * density, text)
    }
}

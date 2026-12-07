package com.bluesteps.pedometer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.max

class StepsBarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var labels: List<String> = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    private var values: List<Int> = listOf(0, 0, 0, 0, 0, 0, 0)
    private var goal: Int = 10000

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val emptyBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#132238")
    }
    private val goalLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6600D2FF")
        strokeWidth = 3f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8BA3C2")
        textSize = 32f
        textAlign = Paint.Align.CENTER
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F1F7FF")
        textSize = 26f
        textAlign = Paint.Align.CENTER
    }
    private val barRect = RectF()

    fun setData(dayLabels: List<String>, stepValues: List<Int>, dailyGoal: Int) {
        labels = dayLabels
        values = stepValues
        goal = dailyGoal.coerceAtLeast(100)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (values.isEmpty() || width == 0 || height == 0) return

        val density = resources.displayMetrics.density
        labelPaint.textSize = 12f * density
        valuePaint.textSize = 10.5f * density

        val topPad = 26f * density
        val bottomPad = 28f * density
        val sidePad = 12f * density
        val chartHeight = (height - topPad - bottomPad).coerceAtLeast(1f)

        val maxVal = max(values.maxOrNull() ?: 0, goal).coerceAtLeast(1000)

        // Draw goal dashed line
        val goalY = topPad + chartHeight * (1f - (goal.toFloat() / maxVal.toFloat()))
        canvas.drawLine(sidePad, goalY, width - sidePad, goalY, goalLinePaint)

        val count = values.size
        val slotWidth = (width - sidePad * 2f) / count.toFloat()
        val barWidth = (slotWidth * 0.46f).coerceAtMost(32f * density)
        val radius = barWidth / 2.2f

        for (i in 0 until count) {
            val steps = values[i]
            val cx = sidePad + slotWidth * i + slotWidth / 2f

            // Background slot bar
            barRect.set(
                cx - barWidth / 2f,
                topPad,
                cx + barWidth / 2f,
                topPad + chartHeight
            )
            canvas.drawRoundRect(barRect, radius, radius, emptyBarPaint)

            // Actual value bar
            val ratio = (steps.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
            val barH = if (steps > 0) max(chartHeight * ratio, 6f * density) else 0f
            if (barH > 0f) {
                val top = topPad + chartHeight - barH
                barRect.set(cx - barWidth / 2f, top, cx + barWidth / 2f, topPad + chartHeight)
                val reached = steps >= goal
                barPaint.shader = if (reached) {
                    LinearGradient(
                        cx, top, cx, topPad + chartHeight,
                        Color.parseColor("#FF9500"),
                        Color.parseColor("#00D2FF"),
                        Shader.TileMode.CLAMP
                    )
                } else {
                    LinearGradient(
                        cx, top, cx, topPad + chartHeight,
                        Color.parseColor("#38E8FF"),
                        Color.parseColor("#0066CC"),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(barRect, radius, radius, barPaint)

                // Value label above bar
                val valText = StepUtils.formatCompact(steps)
                valuePaint.color = if (reached) Color.parseColor("#FFB347") else Color.parseColor("#B8D4F5")
                canvas.drawText(valText, cx, top - 6f * density, valuePaint)
            }

            // Day label below
            val lbl = labels.getOrElse(i) { "" }
            canvas.drawText(lbl, cx, height - 6f * density, labelPaint)
        }
    }
}

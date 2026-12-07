package com.bluesteps.pedometer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

class CircularProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var progressFraction: Float = 0f
    private var goalReached: Boolean = false

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#132238")
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#3300D2FF")
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val rect = RectF()

    fun setProgress(steps: Int, goal: Int) {
        val safeGoal = goal.coerceAtLeast(1)
        progressFraction = (steps.toFloat() / safeGoal.toFloat()).coerceIn(0f, 1f)
        goalReached = steps >= safeGoal
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width, height).toFloat()
        if (size <= 0f) return

        val strokeWidth = size * 0.085f
        val padding = strokeWidth * 1.1f

        trackPaint.strokeWidth = strokeWidth
        glowPaint.strokeWidth = strokeWidth * 1.65f
        progressPaint.strokeWidth = strokeWidth

        val left = (width - size) / 2f + padding
        val top = (height - size) / 2f + padding
        val right = left + size - padding * 2f
        val bottom = top + size - padding * 2f
        rect.set(left, top, right, bottom)

        // Draw track circle
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)

        val sweepAngle = 360f * progressFraction
        if (sweepAngle > 0.5f) {
            if (goalReached) {
                glowPaint.color = Color.parseColor("#33FF7A00")
                progressPaint.shader = LinearGradient(
                    left, top, right, bottom,
                    intArrayOf(
                        Color.parseColor("#00D2FF"),
                        Color.parseColor("#38E8FF"),
                        Color.parseColor("#FF9500")
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            } else {
                glowPaint.color = Color.parseColor("#2A00D2FF")
                progressPaint.shader = LinearGradient(
                    left, top, right, bottom,
                    intArrayOf(
                        Color.parseColor("#0077FF"),
                        Color.parseColor("#00D2FF"),
                        Color.parseColor("#38E8FF")
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }

            canvas.drawArc(rect, -90f, sweepAngle, false, glowPaint)
            canvas.drawArc(rect, -90f, sweepAngle, false, progressPaint)
        }
    }
}

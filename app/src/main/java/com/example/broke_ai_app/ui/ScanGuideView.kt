package com.example.broke_ai_app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PathEffect
import android.graphics.DashPathEffect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.example.broke_ai_app.R

class ScanGuideView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_gold)
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        pathEffect = DashPathEffect(floatArrayOf(8f * density, 6f * density), 0f)
    }
    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_gold)
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val rect = RectF(
            width * 0.14f,
            height * 0.16f,
            width * 0.86f,
            height * 0.76f
        )
        canvas.drawRoundRect(rect, 8f * density, 8f * density, guidePaint)
        val len = 24f * density
        drawCorner(canvas, rect.left, rect.top, len, 1, 1)
        drawCorner(canvas, rect.right, rect.top, len, -1, 1)
        drawCorner(canvas, rect.left, rect.bottom, len, 1, -1)
        drawCorner(canvas, rect.right, rect.bottom, len, -1, -1)
    }

    private fun drawCorner(canvas: Canvas, x: Float, y: Float, len: Float, xDir: Int, yDir: Int) {
        canvas.drawLine(x, y, x + (len * xDir), y, cornerPaint)
        canvas.drawLine(x, y, x, y + (len * yDir), cornerPaint)
    }
}

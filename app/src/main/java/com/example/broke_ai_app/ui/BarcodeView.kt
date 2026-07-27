package com.example.broke_ai_app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.example.broke_ai_app.R

class BarcodeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.ink_primary)
        strokeWidth = 1f
    }
    private val pattern = intArrayOf(2, 1, 4, 1, 1, 3, 3, 1, 2, 2, 1, 1)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        var x = 0f
        var i = 0
        while (x < width) {
            val barWidth = pattern[i % pattern.size] * resources.displayMetrics.density
            canvas.drawRect(x, 0f, (x + barWidth).coerceAtMost(width.toFloat()), height.toFloat(), paint)
            x += barWidth + (2f * resources.displayMetrics.density)
            i++
        }
    }
}

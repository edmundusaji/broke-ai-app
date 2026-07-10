package com.example.broke_ai_app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.example.broke_ai_app.R

class ReceiptPaperView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {
    private val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.receipt_paper)
        style = Paint.Style.FILL
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(70, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val path = Path()
    private val shadowPath = Path()

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        setPadding(
            paddingLeft + dp(22),
            paddingTop + dp(28),
            paddingRight + dp(22),
            paddingBottom + dp(24)
        )
    }

    override fun onDraw(canvas: Canvas) {
        buildPath(path, 0f, 0f, width.toFloat(), height.toFloat())
        buildPath(shadowPath, 0f, dp(8).toFloat(), width.toFloat(), height.toFloat() + dp(8))
        canvas.drawPath(shadowPath, shadowPaint)
        canvas.drawPath(path, paperPaint)
        super.onDraw(canvas)
    }

    private fun buildPath(target: Path, left: Float, top: Float, right: Float, bottom: Float) {
        val tooth = dp(10).toFloat()
        val half = tooth / 2f
        target.reset()
        target.moveTo(left, top + half)
        var x = left
        while (x < right) {
            target.lineTo((x + half).coerceAtMost(right), top)
            target.lineTo((x + tooth).coerceAtMost(right), top + half)
            x += tooth
        }
        target.lineTo(right, bottom - half)
        x = right
        while (x > left) {
            target.lineTo((x - half).coerceAtLeast(left), bottom)
            target.lineTo((x - tooth).coerceAtLeast(left), bottom - half)
            x -= tooth
        }
        target.close()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

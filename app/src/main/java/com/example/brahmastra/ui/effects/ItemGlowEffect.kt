package com.example.brahmastra.ui.effects

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

class ItemGlowEffect @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        
        val centerX = width / 2f
        val centerY = height / 2f
        val radius = width.coerceAtLeast(height) / 2f
        
        val colors = intArrayOf(
            Color.argb(50, 255, 255, 255),
            Color.argb(0, 255, 255, 255)
        )
        
        val shader = RadialGradient(
            centerX, centerY, radius,
            colors, null, Shader.TileMode.CLAMP
        )
        
        paint.shader = shader
        canvas.drawCircle(centerX, centerY, radius, paint)
    }
} 
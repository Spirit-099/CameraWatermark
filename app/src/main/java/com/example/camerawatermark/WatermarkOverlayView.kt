package com.example.camerawatermark

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View

class WatermarkOverlayView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var lines: List<String> = emptyList()
    private var config = WatermarkConfig()

    fun updateLines(newLines: List<String>, newConfig: WatermarkConfig) {
        lines = newLines
        config = newConfig
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        WatermarkRenderer.drawPreviewOverlay(canvas, width, height, config, lines)
    }
}

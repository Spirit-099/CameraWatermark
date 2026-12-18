package com.example.camerawatermark

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.TextPaint
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WatermarkRenderer {

    fun applyWatermarkToFile(imageFile: File, config: WatermarkConfig, locationLabel: String, plusCode: String, deviceName: String) {
        if (!config.enabled) return
        try {
            val original = BitmapFactory.decodeFile(imageFile.absolutePath) ?: return
            val result = original.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(result)
            val lines = buildLines(config, locationLabel, plusCode, deviceName)
            if (lines.isEmpty()) { result.recycle(); return }
            val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
                color = config.textColor
                textSize = result.width * config.textSizeRatio
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setShadowLayer(result.width * 0.004f, 0f, 0f, config.shadowColor)
            }
            drawLines(canvas, result, lines, config, paint)
            FileOutputStream(imageFile).use { out ->
                result.compress(Bitmap.CompressFormat.JPEG, 100, out)
            }
            original.recycle()
            result.recycle()
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun buildLines(config: WatermarkConfig, locationLabel: String, plusCode: String, deviceName: String): List<String> {
        val out = ArrayList<String>()
        if (config.showPlusCode && plusCode.isNotBlank()) out.add(plusCode)
        if (config.showLocation && locationLabel.isNotBlank()) out.add(locationLabel)
        if (config.showDateTime) {
            out.add(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date()))
        }
        if (config.showDeviceName && deviceName.isNotBlank()) out.add(deviceName)
        return out
    }

    private fun drawLines(canvas: Canvas, bitmap: Bitmap, lines: List<String>, config: WatermarkConfig, paint: TextPaint) {
        val margin = bitmap.width * config.marginRatio
        val lineHeight = paint.textSize * config.lineSpacing
        val blockHeight = lineHeight * lines.size
        val baseX: Float
        val startY: Float
        when (config.position) {
            WatermarkPosition.TOP_LEFT -> { baseX = margin; startY = margin + paint.textSize }
            WatermarkPosition.TOP_CENTER -> { baseX = bitmap.width / 2f; startY = margin + paint.textSize }
            WatermarkPosition.TOP_RIGHT -> { baseX = bitmap.width - margin; startY = margin + paint.textSize }
            WatermarkPosition.BOTTOM_LEFT -> { baseX = margin; startY = bitmap.height - margin - blockHeight + paint.textSize }
            WatermarkPosition.BOTTOM_CENTER -> { baseX = bitmap.width / 2f; startY = bitmap.height - margin - blockHeight + paint.textSize }
            WatermarkPosition.BOTTOM_RIGHT -> { baseX = bitmap.width - margin; startY = bitmap.height - margin - blockHeight + paint.textSize }
        }
        var y = startY
        for (line in lines) {
            val w = paint.measureText(line)
            val x = when (config.position) {
                WatermarkPosition.TOP_CENTER, WatermarkPosition.BOTTOM_CENTER -> baseX - w / 2f
                WatermarkPosition.TOP_RIGHT, WatermarkPosition.BOTTOM_RIGHT -> baseX - w
                else -> baseX
            }
            canvas.drawText(line, x, y, paint)
            y += lineHeight
        }
    }

    fun drawPreviewOverlay(canvas: Canvas, viewWidth: Int, viewHeight: Int, config: WatermarkConfig, lines: List<String>) {
        if (!config.enabled || lines.isEmpty()) return
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            color = config.textColor
            textSize = viewWidth * 0.035f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(6f, 0f, 0f, config.shadowColor)
        }
        val margin = viewWidth * 0.03f
        val lineHeight = paint.textSize * config.lineSpacing
        val blockHeight = lineHeight * lines.size
        val startY = when (config.position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_CENTER, WatermarkPosition.TOP_RIGHT -> margin + paint.textSize
            else -> viewHeight - margin - blockHeight + paint.textSize
        }
        var y = startY
        for (line in lines) {
            val w = paint.measureText(line)
            val x = when (config.position) {
                WatermarkPosition.TOP_CENTER, WatermarkPosition.BOTTOM_CENTER -> viewWidth / 2f - w / 2f
                WatermarkPosition.TOP_RIGHT, WatermarkPosition.BOTTOM_RIGHT -> viewWidth - margin - w
                else -> margin
            }
            canvas.drawText(line, x, y, paint)
            y += lineHeight
        }
    }
}

package com.example.camerawatermark

import android.graphics.Color

enum class WatermarkPosition {
    TOP_LEFT, TOP_CENTER, TOP_RIGHT,
    BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT
}

data class WatermarkConfig(
    val enabled: Boolean = true,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val textColor: Int = Color.WHITE,
    val shadowColor: Int = Color.BLACK,
    val textSizeRatio: Float = 0.026f,
    val marginRatio: Float = 0.02f,
    val lineSpacing: Float = 1.35f,
    val showDateTime: Boolean = true,
    val showLocation: Boolean = true,
    val showPlusCode: Boolean = true,
    val showDeviceName: Boolean = false
)

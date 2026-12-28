package com.kojo.assistant.ui.splash

/** All values in pixels. The K artwork is square, so kSize is its width and height. */
data class SplashLayout(val kSize: Float, val screenWidth: Float) {
    val letterHeight = kSize * 0.82f
    val unit = letterHeight / 80f
    val kGap = kSize * 0.2f
    val totalWidth = kSize + kGap + 256f * unit
    val startLeft = (screenWidth - kSize) / 2f
    val finalLeft = (screenWidth - totalWidth) / 2f

    companion object {
        fun fit(screenWidth: Float, maxKSize: Float) =
            SplashLayout(minOf(maxKSize, screenWidth * 0.78f / 3.824f), screenWidth)
    }
}

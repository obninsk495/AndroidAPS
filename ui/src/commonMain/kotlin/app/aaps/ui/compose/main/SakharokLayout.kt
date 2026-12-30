package app.aaps.ui.compose.main

/** All sizes are in dp, from the current window or sheet, never from a device model. */
internal object SakharokLayout {
    private fun scale(fontScale: Float) = fontScale.coerceAtLeast(1f)

    fun split(width: Float, height: Float, fontScale: Float, minWidth: Float): Boolean =
        width > height && width >= minWidth * scale(fontScale)

    fun columns(contentWidth: Float, fontScale: Float, glass: Boolean): Int {
        val cell = if (glass) 272f else 208f
        return if (contentWidth >= 2 * cell * scale(fontScale) + 8f) 2 else 1
    }

    fun stackedStyle(contentWidth: Float, fontScale: Float): Boolean =
        contentWidth < 232f * scale(fontScale)

    fun pinHeader(height: Float, bottomInset: Float, fontScale: Float, compact: Boolean, expanded: Boolean): Boolean =
        !compact && !expanded && height - bottomInset >= 520f * scale(fontScale)
}

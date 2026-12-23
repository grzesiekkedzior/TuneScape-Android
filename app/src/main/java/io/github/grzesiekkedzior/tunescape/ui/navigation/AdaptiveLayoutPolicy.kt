package io.github.grzesiekkedzior.tunescape.ui.navigation

/** Dimensions are in dp, after system insets and any occupied keyboard space. */
internal object AdaptiveLayoutPolicy {
    private const val MIN_CATALOG_WIDTH = 400f
    private const val MIN_PLAYER_WIDTH = 320f
    private const val MIN_HEIGHT = 340f

    private fun fontHeightAllowance(fontScale: Float) = 48f * (fontScale - 1f).coerceAtLeast(0f)

    /** A short phone window needs room for shared navigation and anchored transport. */
    fun isDualPane(width: Float, height: Float, fontScale: Float): Boolean =
        width >= MIN_CATALOG_WIDTH + MIN_PLAYER_WIDTH &&
            height >= MIN_HEIGHT + fontHeightAllowance(fontScale)

    /** Use one line for search and categories in short, wide compact windows. */
    fun usesCompactLandscapeControls(width: Float, unobscuredHeight: Float, fontScale: Float): Boolean =
        width >= 500f && unobscuredHeight < MIN_HEIGHT + fontHeightAllowance(fontScale)

    fun isShortKeyboardViewport(height: Float, fontScale: Float): Boolean =
        height < 300f + fontHeightAllowance(fontScale)

    fun hasRoomForCompactHeader(height: Float, fontScale: Float, stationSelected: Boolean): Boolean =
        !stationSelected && height >= 290f + fontHeightAllowance(fontScale)

    fun catalogWidth(width: Float): Float =
        (width * .60f).coerceIn(MIN_CATALOG_WIDTH, width - MIN_PLAYER_WIDTH)

    fun genreColumns(contentWidth: Float, fontScale: Float): Int {
        val textAdjustedWidth = contentWidth / fontScale.coerceAtLeast(1f)
        return when {
            textAdjustedWidth >= 820f -> 4
            textAdjustedWidth >= 600f -> 3
            else -> 2
        }
    }
}

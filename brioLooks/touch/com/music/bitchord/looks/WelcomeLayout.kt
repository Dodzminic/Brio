package com.music.bitchord.looks

/** Where the turntable and the words stand, in dp. The deck runs out of the picture on the left; its arm always stays in view. */
class WelcomeLayout(
    val deckX: Float,
    val deckY: Float,
    val deckWidth: Float,
    val deckHeight: Float,
    /** Words beside the deck, from [wordsX] on; below it otherwise. */
    val beside: Boolean,
    /** Below a tablet's deck the words stand left and the buttons right. */
    val twoColumns: Boolean,
    val wordsX: Float,
    val gutter: Int,
    val title: Int,
)

/** [shape] is the deck's width against its height. */
fun welcomeLayout(width: Float, height: Float, shape: Float): WelcomeLayout = when {
    // A tablet lying down: nearly the whole deck on the left, level with the words.
    width > height && height >= 560f && width >= 900f -> beside(width, height, shape, pane = 0.57f, tall = 0.80f, BrioTokens.SIZE_GUTTER_WIDE, BrioTokens.TYPE_TITLE_WIDE)
    // A small tablet or half a screen: the same, with less air.
    width > height && height >= 560f -> beside(width, height, shape, pane = 0.54f, tall = 0.80f, BrioTokens.SIZE_GUTTER, BrioTokens.TYPE_TITLE)
    // A phone lying down: the deck fills the height.
    width > height -> beside(width, height, shape, pane = 0.50f, tall = 0.98f, BrioTokens.SIZE_GUTTER, BrioTokens.TYPE_TITLE_SHORT)
    width >= 720f -> below(width, shape, wide = 1.2f, top = 28f, BrioTokens.SIZE_GUTTER_WIDE, BrioTokens.TYPE_TITLE_WIDE)
    width >= 600f -> below(width, shape, wide = 1.2f, top = 28f, BrioTokens.SIZE_GUTTER, BrioTokens.TYPE_TITLE)
    else -> below(width, shape, wide = 1.42f, top = 44f, BrioTokens.SIZE_GUTTER, if (width < 360f) BrioTokens.TYPE_TITLE_SHORT else BrioTokens.TYPE_TITLE)
}

private fun beside(width: Float, height: Float, shape: Float, pane: Float, tall: Float, gutter: Int, title: Int): WelcomeLayout {
    val edge = width * pane
    // On a nearly square window the pane decides, or the deck would hide its own record.
    val deckWidth = minOf(height * tall * shape, edge * 1.25f)
    return WelcomeLayout(edge - deckWidth, (height - deckWidth / shape) / 2, deckWidth, deckWidth / shape, true, false, edge + gutter, gutter, title)
}

private fun below(width: Float, shape: Float, wide: Float, top: Float, gutter: Int, title: Int): WelcomeLayout {
    val deckWidth = width * wide
    return WelcomeLayout(width * 0.96f - deckWidth, top, deckWidth, deckWidth / shape, false, width >= 720f, gutter.toFloat(), gutter, title)
}

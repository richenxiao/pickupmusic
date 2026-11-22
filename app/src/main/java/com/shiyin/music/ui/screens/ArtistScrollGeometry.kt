package com.shiyin.music.ui.screens

/** 把 LazyColumn 的首项布局偏移换算为写真顶部 padding 的实际滚动量。 */
internal fun artistScrolledPx(firstOffsetPx: Int, beforeContentPaddingPx: Int): Float =
    (-firstOffsetPx.toFloat() - beforeContentPaddingPx).coerceAtLeast(0f)

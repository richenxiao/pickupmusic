package com.shiyin.music.ui

/** 播放页手势事件：null = 继续拖动；非 null = 松手时的纵向速度。 */
internal data class PlayerSlideEvent(val endVelocityY: Float? = null)

package com.shiyin.music.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import com.shiyin.music.ui.theme.Motion
import kotlin.math.roundToInt

/**
 * 2026-12-11 解耦第 4 步（续3）：**名字-only 飞行渲染后端**。
 *
 * 同歌手页已折叠在顶部时，从播放页点名字只让名字飞到顶部居中：不进入 Entering
 * 相位、不重播整页、不动歌曲列表/折叠状态。独立于统一 Flight 引擎，逐字搬出。
 */
@Composable
internal fun NameOnlyFlightLayer(
    vm: com.shiyin.music.MainViewModel,
    hostOriginRoot: androidx.compose.ui.geometry.Offset,
    motionScale: Float,
) {
        // 2026-12-09 D②：名字-only 飞行 —— 同歌手页已折叠在顶部时，从播放页点名字
        // 只让名字从播放页位置飞到顶部居中，不进入 Entering 相位、不重播整页、
        // 不动歌曲列表/折叠状态。独立于统一 Flight 引擎，避免牵连其他元素。
        val nameOnly = vm.nameOnlyFlight
        var nameOnlyP by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
        androidx.compose.runtime.LaunchedEffect(nameOnly?.tick) {
            val req = nameOnly ?: return@LaunchedEffect
            nameOnlyP = 0f
            val totalMs = (Motion.FlightMs * motionScale).coerceAtLeast(1f)
            var startNs = -1L
            while (nameOnlyP < 1f) {
                val now = androidx.compose.runtime.withFrameNanos { it }
                if (startNs < 0) startNs = now
                nameOnlyP = ((now - startNs) / 1_000_000f / totalMs).coerceIn(0f, 1f)
            }
            androidx.compose.runtime.withFrameNanos { }
            vm.nameOnlyFlight = null
        }
        if (nameOnly != null) {
            val q = Motion.Standard.transform(nameOnlyP)
            val s = nameOnly.src
            val d = nameOnly.dst
            val left = s.rect.left + (d.rect.left - s.rect.left) * q - hostOriginRoot.x
            val top = s.rect.top + (d.rect.top - s.rect.top) * q - hostOriginRoot.y
            val fs = s.fontSizeSp + (d.fontSizeSp - s.fontSizeSp) * q
            val col = androidx.compose.ui.graphics.lerp(s.color, d.color, q)
            Box(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(left.roundToInt(), top.roundToInt()) }
                    .zIndex(9f),
            ) {
                androidx.compose.material3.Text(
                    nameOnly.text,
                    style = com.shiyin.music.ui.components.body(
                        fs,
                        androidx.compose.ui.text.font.FontWeight.SemiBold,
                        col,
                    ).copy(fontFamily = d.style?.fontFamily ?: s.style?.fontFamily),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
}

package com.shiyin.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.shiyin.music.ui.theme.LocalOrganic

/**
 * 统一滑块：按下时 thumb 放大 + 回弹，轨道加粗。
 *
 * 手感来源（**两个方向用不同曲线，这是关键**）：
 *  - 按下：90ms 快速放大 —— 必须"立刻跟手"，慢了会发黏；
 *  - 松手：spring 回弹 —— 带回弹才有"实体感"。
 * 两个方向若用同一条曲线，按下去会显得迟钝。
 *
 * 数值逻辑与 M3 Slider 完全一致，可直接替换现有 `Slider` 调用。
 *
 * ⚠️ 参数顺序坑：material3 1.3.2 的 `Slider` 里 `valueRange` 排在 `thumb`/`track`
 * **之后**（API 演进遗留），所以这里**全部用具名参数**传，避免顺序写错。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun OrganicSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    enabled: Boolean = true,
    /**
     * 未激活轨道的颜色。默认跟随主题的 `n300`；
     * 均衡器那处原本用的是更浅的 `n200`，传进来即可**保住原有观感**（换组件不掉色）。
     */
    inactiveTrackColor: androidx.compose.ui.graphics.Color? = null,
) {
    val c = LocalOrganic.current
    val inactive = inactiveTrackColor ?: c.n300
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val thumbScale by animateFloatAsState(
        targetValue = if (pressed) 1.35f else 1f,
        animationSpec = if (pressed) {
            tween(90)
        } else {
            spring(dampingRatio = 0.55f, stiffness = 700f)
        },
        label = "organicThumbScale",
    )

    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        colors = SliderDefaults.colors(
            thumbColor = c.accent,
            activeTrackColor = c.accent,
            inactiveTrackColor = inactive,
        ),
        interactionSource = interaction,
        steps = steps,
        thumb = {
            Box(
                Modifier
                    .graphicsLayer {
                        scaleX = thumbScale
                        scaleY = thumbScale
                    }
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(c.accent),
            )
        },
        track = { sliderState ->
            SliderDefaults.Track(
                sliderState = sliderState,
                // ⚠️ 只约束高度，**宽度交给父级**——写死宽度会让滑块变成固定宽度。
                modifier = Modifier.height(6.dp),
                colors = SliderDefaults.colors(
                    activeTrackColor = c.accent,
                    inactiveTrackColor = inactive,
                ),
                enabled = enabled,
            )
        },
        valueRange = valueRange,
    )
}

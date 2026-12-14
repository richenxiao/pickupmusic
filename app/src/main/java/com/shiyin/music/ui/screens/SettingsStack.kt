package com.shiyin.music.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.shiyin.music.FilesView
import com.shiyin.music.MainViewModel
import com.shiyin.music.ui.theme.LocalOrganic
import kotlinx.coroutines.flow.collectLatest

/**
 * 设置页连续转场（FlClash CardPageRoute 等价物，方案 B —— 2026-11-15 设计定稿）。
 *
 * FlClash 的设置页不是卡片变形，是"**同一条进度、整页位移、父页视差**"：
 *   新页 x = (1 - p)·W，旧页 x = -0.3W·p，旧页叠 10% 黑；
 *   进出用同一个临界阻尼弹簧（初速 ±9×距离），中途反向在当前值上续跑。
 *
 * 这里用常驻栈实现：栈内每层都留在组合里（滚动/开关/展开态天然保留，不需要
 * 重建 + 回填滚动），位移只写 graphicsLayer（不重排、不重组）。
 * 被 pop 的页在滑出期间由 filesNavPopped 保留渲染，动画落定后才移出。
 *
 * 探针：settings:stack —— 每层每帧的 p / depth / translationX / 层数。
 */
@Composable
fun SettingsStack(
    vm: MainViewModel,
) {
    val c = LocalOrganic.current
    // 滚动状态只在"设置"这次访问内有效：随 SettingsStack 一起离开组合，
    // 退出设置再进来从页首开始（不做跨访问的快照）。
    val scrollStates = remember { LinkedHashMap<String, ScrollState>() }
    val pages = vm.filesStack
    // 被 pop 的层：滑出动画期间继续渲染（p 1→0 时它是栈顶），落定后移出。
    var popped by remember { mutableStateOf<FilesView?>(null) }
    // p = 当前栈顶页的"就位进度"：1 = 完全就位；push 0→1；pop 1→0（被弹层滑出）。
    val p = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        var lastSeq = vm.filesNavSeq
        snapshotFlow { vm.filesNavSeq }.collectLatest { seq ->
            if (seq == lastSeq) return@collectLatest
            lastSeq = seq
            if (vm.filesNavDir > 0) {
                // push：被弹层即刻移出渲染（它已在滑出途中）；静息(p==1)从 0 起跑，
                // 打断一个进行中段的 pop 就在当前值上续跑（FlClash settleTo 同语义）。
                popped = null
                if (p.value >= 0.999f) p.snapTo(0f)
                p.animateTo(1f, spring(dampingRatio = 1f, stiffness = 380f))
            } else if (vm.filesNavDir < 0) {
                // pop：被弹层继续作为栈顶滑出。
                popped = vm.filesNavPopped
                p.animateTo(0f, spring(dampingRatio = 1f, stiffness = 380f))
                // 落定归一化：p=0 + popped 在屏外(x=W) ⇔ p=1 + popped 移出，逐像素同位。
                // 两笔必须落在同一帧：withFrameNanos 到下一帧动画相位再写；NonCancellable
                // 防止新导航事件把归一化打断在中途（popped 残留 / 错页一帧）。
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    androidx.compose.runtime.withFrameNanos { }
                    p.snapTo(1f)
                    popped = null
                }
            }
        }
    }

    val renderPages = if (popped != null) pages + popped!! else pages
    // 只渲染栈顶 4 层：更深的层被不透明页盖死，出栈时按 VM 状态重建即可。
    val shown = renderPages.takeLast(4)
    Box(Modifier.fillMaxSize()) {
        shown.forEachIndexed { i, page ->
            val depth = shown.lastIndex - i // 0 = 栈顶
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    translationX = when {
                        depth == 0 -> (1f - p.value) * size.width
                        else -> -0.3f * size.width * p.value
                    }
                    // 栈顶页转场期按进度收圆角（沿用旧 appear 的 18dp 观感，随 p 而不是独立表）
                    if (depth == 0 && p.value < 1f) {
                        shape = RoundedCornerShape(18.dp * (1f - p.value))
                        clip = true
                    }
                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                        // 探针同帧同 key 会去重 ⇒ 每层一个 key（d0=栈顶 d1=被盖页）。
                        com.shiyin.music.ui.AnimProbe.record(
                            "settings:stack:d$depth",
                            mapOf(
                                "p" to p.value,
                                "depth" to depth.toFloat(),
                                "tx" to translationX,
                                "n" to shown.size.toFloat(),
                            ),
                        )
                    }
                }.background(c.bg),
            ) {
                SettingsHost(vm, page, scrollStates)
                // 被盖页 10% 压暗，随同一 p（FlClash 的 10% 黑）
                if (depth > 0) {
                    Box(
                        Modifier.fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.10f * p.value)),
                    )
                }
            }
        }
    }
}
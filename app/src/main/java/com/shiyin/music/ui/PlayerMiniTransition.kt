package com.shiyin.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.shiyin.music.MainViewModel
import com.shiyin.music.ui.screens.PlayerScreen
import com.shiyin.music.ui.theme.Motion
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.shiyin.music.ui.components.ArtCache
import com.shiyin.music.ui.components.CoverArt
import com.shiyin.music.ui.components.CoverRatio
import com.shiyin.music.ui.components.FavIcon
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.coverPalette
import com.shiyin.music.ui.components.heading
import com.shiyin.music.ui.components.rememberAlbumArt
import com.shiyin.music.ui.components.shadowMd
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.Caprasimo
import com.shiyin.music.ui.theme.LocalOrganic
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale

/** 迷你栏锚点：转场前记录窗口坐标；转场一旦开始（anchorsFrozen）就不再跟随底栏移动。 */
fun Modifier.playerMiniAnchor(
    transition: PlayerMiniTransition,
    record: (Rect) -> Unit,
): Modifier = onGloballyPositioned { coords ->
    if (transition.anchorsFrozen) return@onGloballyPositioned
    val p = coords.positionInWindow()
    record(Rect(p.x, p.y, p.x + coords.size.width, p.y + coords.size.height))
}

/** 全屏播放页的容器只裁窗口、不做缩放/平移，positionInWindow 就是静止坐标。 */
fun Modifier.playerRestAnchor(
    transition: PlayerMiniTransition,
    record: (Rect) -> Unit,
): Modifier = onGloballyPositioned { coords ->
    val p = coords.positionInWindow()
    record(Rect(p.x, p.y, p.x + coords.size.width, p.y + coords.size.height))
}

/** MiniPlayer ↔ 全屏播放页的唯一时钟与实测端点。 */
class PlayerMiniTransition(
    val slide: Animatable<Float, AnimationVector1D>,
) {
    val progress: Float get() = (1f - slide.value).coerceIn(0f, 1f)

    var miniCard by mutableStateOf<Rect?>(null)
    var nav by mutableStateOf<Rect?>(null)
    var miniCover by mutableStateOf<Rect?>(null)
    var playerCover by mutableStateOf<Rect?>(null)
    var miniTitle by mutableStateOf<Rect?>(null)
    var playerTitle by mutableStateOf<Rect?>(null)
    var miniArtist by mutableStateOf<Rect?>(null)
    var playerArtist by mutableStateOf<Rect?>(null)
    var miniPlay by mutableStateOf<Rect?>(null)
    var playerPlay by mutableStateOf<Rect?>(null)
    var miniSpeaker by mutableStateOf<Rect?>(null)
    var playerSpeaker by mutableStateOf<Rect?>(null)
    var miniFav by mutableStateOf<Rect?>(null)
    var playerFav by mutableStateOf<Rect?>(null)

    /** 转场进行中冻结迷你端锚点，防止底栏下移把源矩形拖着走。 */
    var anchorsFrozen: Boolean = false
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun subRange(t: Float, start: Float, end: Float): Float =
    ((t - start) / (end - start)).coerceIn(0f, 1f)

/** 预览唯一时序：进入 400ms、退出 380ms、easeOutCubic；手势松手才用柔和弹簧。 */
internal val PlayerSettleSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 380f)
internal val PlayerEnterTween = tween<Float>(durationMillis = 400, easing = EaseOutCubic)
internal val PlayerExitTween = tween<Float>(durationMillis = 380, easing = EaseOutCubic)

/** 顶层唯一一份共享元素；原位元素在转场中只测量、不绘制。 */
@Composable
private fun BoxScope.SharedRect(
    transition: PlayerMiniTransition,
    source: Rect?,
    target: Rect?,
    z: Float,
    startScale: ((source: Rect, target: Rect) -> Float)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    if (source == null || target == null || target.width <= 0f || target.height <= 0f) return
    val density = LocalDensity.current
    Box(
        Modifier
            .requiredSize(with(density) { target.width.toDp() }, with(density) { target.height.toDp() })
            .graphicsLayer {
                val p = transition.progress
                translationX = lerp(source.left, target.left, p)
                translationY = lerp(source.top, target.top, p)
                val s = lerp(startScale?.invoke(source, target) ?: (source.width / target.width), 1f, p)
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(0f, 0f)
                alpha = if (p < 0.999f) 1f else 0f
            }
            .zIndex(z),
        content = content,
    )
}

/**
 * 扁平四层中的第 4 层：五个共享元素各只有这一份绘制，层级不受页面容器裁切影响。
 * 封面 z=8，播放 z=7，其余 z=6；封面会真实遮住途中经过的文字。
 */
@Composable
fun PlayerMiniTransitionOverlay(
    vm: MainViewModel,
    transition: PlayerMiniTransition,
) {
    val c = LocalOrganic.current
    val track = vm.trackById(vm.player.currentId) ?: return
    val density = LocalDensity.current
    val coverTarget = transition.playerCover
    Box(Modifier.fillMaxSize()) {
        transition.miniCard?.let { card ->
            val duration = if (vm.player.displayDurationMs() > 0) vm.player.displayDurationMs() else track.durationMs
            val fraction = if (duration > 0) (vm.player.displayPositionMs().toFloat() / duration).coerceIn(0f, 1f) else 0f
            Box(
                Modifier
                    .requiredSize(with(density) { card.width.toDp() }, with(density) { card.height.toDp() })
                    .graphicsLayer {
                        val p = transition.progress
                        translationX = card.left
                        translationY = card.top
                        alpha = 1f - subRange(p, 0.05f, 0.45f)
                    }
                    .background(c.surface, RoundedCornerShape(12.dp))
                    .zIndex(0.5f),
            )
            Box(
                Modifier
                    .requiredSize(with(density) { (card.width - 20.dp.toPx()).toDp() }, 2.5.dp)
                    .graphicsLayer {
                        val p = transition.progress
                        translationX = card.left + 10.dp.toPx()
                        translationY = card.bottom - 2.5.dp.toPx()
                        alpha = 1f - subRange(p, 0f, 0.22f)
                    }
                    .clip(RoundedCornerShape(2.dp))
                    .zIndex(1f),
            ) {
                Box(Modifier.fillMaxSize().background(c.text.copy(alpha = 0.14f)))
                Box(Modifier.fillMaxSize(fraction).background(c.accent))
            }
        }

        SharedRect(transition, transition.miniSpeaker, transition.playerSpeaker, z = 6f) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                OIcon(Lucide.Speaker, 21.dp, c.n600)
            }
        }
        SharedRect(transition, transition.miniFav, transition.playerFav, z = 6f) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                FavIcon(vm.isFav(track.id), 30.dp, c.n500)
            }
        }
        if (transition.miniPlay != null && transition.playerPlay != null) {
            val mini = transition.miniPlay!!
            val target = transition.playerPlay!!
            Box(
                Modifier
                    .requiredSize(with(density) { target.width.toDp() }, with(density) { target.height.toDp() })
                    .graphicsLayer {
                        val p = transition.progress
                        val s = lerp(mini.width / target.width, 1f, p)
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = s
                        scaleY = s
                        translationX = lerp(mini.left, target.left, p)
                        translationY = lerp(mini.top, target.top, p)
                        alpha = if (p < 0.999f) 1f else 0f
                    }
                    .zIndex(7f)
                    .shadowMd(CircleShape)
                    .clip(CircleShape)
                    .background(c.accent),
                contentAlignment = Alignment.Center,
            ) {
                OIcon(
                    if (vm.player.isPlaying) Lucide.Pause else Lucide.Play,
                    28.dp,
                    Color.White,
                    modifier = if (vm.player.isPlaying) Modifier else Modifier.offset(x = 2.dp),
                )
            }
        }
        SharedRect(transition, transition.miniTitle, transition.playerTitle, z = 6f, startScale = { _, _ -> 13.5f / 24f }) {
            Text(
                track.title,
                style = heading(24).copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            )
        }
        SharedRect(transition, transition.miniArtist, transition.playerArtist, z = 6f, startScale = { _, _ -> 11.5f / 14.5f }) {
            Text(
                track.artist,
                style = body(14.5f, FontWeight.Normal, c.n600),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            )
        }
        SharedRect(transition, transition.miniCover, transition.playerCover, z = 8f) {
            // 与静态页保持同一份封面裁切逻辑；外层只负责统一缩放，禁止拉成非等比。
            val art = rememberAlbumArt(track, ArtCache.AlbumCoverDp)
            val (bg, fg) = coverPalette(track.paletteIndex)
            val ratio = art?.let { CoverRatio.ratioOf(it.width, it.height) }
            val slotRatio = CoverRatio.slotRatio(ratio)
            val showFitPad = ratio != null && slotRatio != null && ratio != slotRatio
            val barColor = if (c.isDark) Color.Black else Color.White
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        shadowElevation = 14.dp.toPx()
                        clip = true
                        shape = RoundedCornerShape(lerp(8f, 16f, transition.progress).dp)
                    }
                    .background(if (art == null) bg else if (showFitPad) barColor else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                if (art != null) {
                    Image(
                        art, null, Modifier.fillMaxSize(),
                        contentScale = if (showFitPad) ContentScale.Fit else ContentScale.Crop,
                    )
                } else {
                    Text(track.initial, color = fg, fontFamily = Caprasimo, fontSize = ((coverTarget?.height ?: 0f) / density.density * 0.36f).sp)
                }
            }
        }
    }
}

/**
 * 第 3 层：播放页本体。它必须直接挂在 AppRoot 的根级 Box 里，拿完整窗口约束；
 * 底部导航/迷你栏只是它下面的兄弟层，绝不能通过 padding/Column 约束它的高度。
 */
@Composable
fun PlayerMiniOverlay(
    vm: MainViewModel,
    transition: PlayerMiniTransition,
) {
    val scope2 = rememberCoroutineScope()
    val slide = transition.slide
    val slideMutator = remember { MutatorMutex() }
    val slideScrollState = remember {
        object : ScrollScope {
            var pixels = 0f
            override fun scrollBy(pixels: Float): Float {
                this.pixels += pixels
                return pixels
            }
        }
    }
    fun closePlayerNow() {
        vm.playerOpen = false
        vm.sleepMenu = false
        vm.playerFlightFading = false
        vm.playerCoverHidden = false
        transition.anchorsFrozen = false
    }
    val slideEvents = remember { Channel<PlayerSlideEvent>(Channel.CONFLATED) }

    LaunchedEffect(Unit) {
        for (event in slideEvents) {
            slideMutator.mutateWith(
                slideScrollState,
                priority = androidx.compose.foundation.MutatePriority.UserInput,
            ) {
                val delta = slideScrollState.pixels
                slideScrollState.pixels = 0f
                if (delta != 0f) {
                    slide.snapTo((slide.value + delta).coerceIn(0f, 1f))
                }
                val velocityY = event.endVelocityY ?: return@mutateWith
                if (slide.value > 0.28f || velocityY > 1500f) {
                    slide.animateTo(1f, PlayerSettleSpring)
                    closePlayerNow()
                } else {
                    slide.animateTo(0f, PlayerSettleSpring)
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        slideMutator.mutateWith(slideScrollState) {
            transition.anchorsFrozen = true
            slide.snapTo(1f)
            slide.animateTo(0f, PlayerEnterTween)
        }
    }

    val sheetOnFlightClock = vm.playerCoverHidden &&
        !vm.playerReturnToExistingDetail && !vm.artistReturnFlight && Flight.key != null
    val sheetFadeAnim by animateFloatAsState(
        targetValue = if (vm.playerCoverHidden && !sheetOnFlightClock) 0f else 1f,
        animationSpec = tween(
            (Motion.FlightMs * Motion.PlayerSheetContentFadeF).toInt(),
            easing = Motion.Standard,
        ),
        label = "playerOverlayFade",
    )
    val sheetFade: Float = if (sheetOnFlightClock) {
        (1f - Flight.sub(0f, Motion.EnterBgDurF)).coerceIn(0f, 1f)
    } else {
        sheetFadeAnim
    }
    LaunchedEffect(sheetFade, sheetOnFlightClock) {
        Diag.d(
            "FlyDebug",
            "playerOverlay fade=$sheetFade coverHidden=${vm.playerCoverHidden} flightClock=$sheetOnFlightClock",
        )
        if (vm.playerCoverHidden && sheetFade <= 0.001f && !sheetOnFlightClock) {
            Diag.d("FlyDebug", "playerOverlay CLOSE")
            closePlayerNow()
        }
    }
    LaunchedEffect(sheetOnFlightClock) {
        if (!sheetOnFlightClock) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { Flight.t }.first { it >= 1f }
        if (vm.playerCoverHidden) {
            Diag.d("FlyDebug", "playerOverlay CLOSE landed")
            closePlayerNow()
        }
    }

    SideEffect {
        vm.playerExitRequest = {
            scope2.launch {
                slideMutator.mutateWith(slideScrollState) {
                    slide.animateTo(1f, PlayerExitTween)
                    closePlayerNow()
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (vm.playerExitRequest != null) vm.playerExitRequest = null
            vm.playerOverlayTranslateY = 0f
        }
    }
    BackHandler {
        when {
            vm.lyricsOn -> vm.requestLyricsExit()
            vm.pMenuView != null -> vm.pMenuView =
                if (vm.pMenuView == "timer-custom") "timer"
                else if (vm.pMenuView == "timer" || vm.pMenuView == "speed" ||
                    vm.pMenuView == "key" || vm.pMenuView == "karaoke") "root"
                else null
            vm.sleepMenu -> vm.sleepMenu = false
            else -> vm.requestPlayerExit()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .zIndex(0f)
            .testTag("player.overlay")
            .pointerInput(vm.lyricsOn, vm.pMenuView, vm.sleepMenu) {
                if (vm.lyricsOn || vm.pMenuView != null || vm.sleepMenu) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    if (!vm.playerScrollAtTop) return@awaitEachGesture
                    val vt = VelocityTracker()
                    vt.addPosition(down.uptimeMillis, down.position)
                    var y = down.position.y
                    var acc = 0f
                    var started = false
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        vt.addPosition(ch.uptimeMillis, ch.position)
                        val d = ch.position.y - y
                        y = ch.position.y
                        if (!ch.pressed) break
                        if (!started) {
                            acc += d
                            if (kotlin.math.abs(acc) > viewConfiguration.touchSlop) {
                                if (acc < 0f) break
                                started = true
                                ch.consume()
                            }
                            continue
                        }
                        ch.consume()
                        val h = size.height.coerceAtLeast(1)
                        slideScrollState.scrollBy(d / h)
                        slideEvents.trySend(PlayerSlideEvent())
                    }
                    if (!started) return@awaitEachGesture
                    val vy = vt.calculateVelocity().y
                    slideEvents.trySend(PlayerSlideEvent(endVelocityY = vy))
                }
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = sheetFade
                    AnimProbe.record(
                        "player:overlay",
                        mapOf(
                            "slide" to transition.slide.value,
                            "alpha" to sheetFade,
                        ),
                    )
                }
                // 容器只做"窗口裁切"，不做缩放/平移 —— 这样 PlayerScreen 里
                // playerRestAnchor 量到的 positionInWindow 恒为静止坐标，共享元素端点不漂移。
                // 视觉上与预览一致：圆角窗口从迷你卡矩形扩到全屏（预览里 chrome 在 p<0.42
                // 全透明，缩放内容本来看不见，所以裁窗口与缩放的可见效果相同，但锚点稳定）。
                .drawWithContent {
                    val p = transition.progress
                    val card = transition.miniCard
                    val morphing = card != null && !vm.playerCoverHidden &&
                        !vm.playerFlightFading && p < 0.999f
                    if (morphing && card != null) {
                        val left = card.left * (1f - p)
                        val top = card.top * (1f - p)
                        val right = card.right + (size.width - card.right) * p
                        val bottom = card.bottom + (size.height - card.bottom) * p
                        val corner = 12.dp.toPx() * (1f - p)
                        clipPath(
                            Path().apply {
                                addRoundRect(RoundRect(left, top, right, bottom, corner, corner))
                            },
                        ) {
                            this@drawWithContent.drawContent()
                        }
                        AnimProbe.record(
                            "player:morph",
                            mapOf("p" to p, "l" to left, "t" to top, "r" to right, "b" to bottom),
                        )
                    } else {
                        // p>=0.999 / 静止展开态：完全不裁，画到窗口最底端。
                        drawContent()
                    }
                }
                .background(LocalOrganic.current.bg),
        ) {
            PlayerScreen(vm, transition)
            if (vm.lyricsOn) {
                com.shiyin.music.ui.screens.LyricsMorphOverlay(
                    vm, vm.morph, interactive = true,
                )
            }
            // ToastHost 由 AppRoot 根级单独叠加（保持它原有私有实现不外泄）。
        }
    }
}

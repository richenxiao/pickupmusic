package com.shiyin.music.ui.screens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.ai.AgentAttachment
import com.shiyin.music.data.ai.AgentAttachmentFactory
import com.shiyin.music.data.ai.AgentThinkingLevel
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.clickableNoRipple
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.LocalOrganic
import com.shiyin.music.ui.theme.Motion

private val AgentAccent = Color(0xFFB96B36)

private data class AgentPalette(
    val pageBackground: Color,
    val controlSurface: Color,
    val iconSurface: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val controlBorder: Color,
    val menuDivider: Color,
    val sliderTrack: Color,
)

private val AgentLightPalette = AgentPalette(
    pageBackground = Color(0xFFF5EBDD),
    controlSurface = Color(0xFFF9F3EA),
    iconSurface = Color(0xFFEBE0D0),
    primaryText = Color(0xFF2C221B),
    secondaryText = Color(0xFF7A6A58),
    controlBorder = Color(0xFFE5D7C3),
    menuDivider = Color(0xFFE8DDD0),
    sliderTrack = Color(0xFFEFE6D8),
)

private val AgentDarkPalette = AgentPalette(
    pageBackground = Color(0xFF211D18),
    controlSurface = Color(0xFF2B2620),
    iconSurface = Color(0xFF474238),
    primaryText = Color(0xFFF2E9DA),
    secondaryText = Color(0xFFC0B6A5),
    controlBorder = Color(0xFF645C50),
    menuDivider = Color(0xFF474238),
    sliderTrack = Color(0xFF474238),
)

@Composable
private fun agentPalette(): AgentPalette = if (LocalOrganic.current.isDark) AgentDarkPalette else AgentLightPalette

internal val agentPageBackground: Color
    @Composable get() = agentPalette().pageBackground

@Composable
internal fun AgentComposer(
    vm: MainViewModel,
    focusRequester: FocusRequester,
    attachmentMenuOpen: Boolean,
    onToggleAttachmentMenu: () -> Unit,
    onComposerTop: (Float) -> Unit,
    onPlusCenter: (androidx.compose.ui.geometry.Offset) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val plusRotation by animateFloatAsState(
        targetValue = if (attachmentMenuOpen) 45f else 0f,
        animationSpec = tween(200, easing = Motion.Standard),
        label = "agentAttachmentPlus",
    )
    val send = {
        if ((vm.agentDraft.isNotBlank() || vm.agentDraftAttachments.isNotEmpty()) &&
            !vm.agentRunning && !vm.agentAttachmentBusy
        ) {
            vm.sendAgentMessage(vm.agentDraft)
            vm.agentDraft = ""
            keyboard?.hide()
        }
    }

    val palette = agentPalette()
    Column(
        Modifier.fillMaxWidth().background(palette.pageBackground)
            .onGloballyPositioned { onComposerTop(it.boundsInRoot().top) }
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
    ) {
        // 附件条只在真实有待发内容/处理中出现；不占输入胶囊的常驻高度。
        if (vm.agentDraftAttachments.isNotEmpty() || vm.agentAttachmentBusy) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp, top = 2.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (att in vm.agentDraftAttachments) {
                    AgentAttachmentChip(att, onRemove = { vm.removeAgentAttachment(att.id) })
                }
                if (vm.agentAttachmentBusy) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = AgentAccent)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().requiredHeight(56.dp)
                .clip(RoundedCornerShape(26.dp)).background(palette.pageBackground)
                .border(1.dp, palette.controlBorder, RoundedCornerShape(26.dp))
                .padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 「+」保持纯图标、无圆形底色；颜色与发送键的焦糖棕统一。
            Box(
                Modifier.size(38.dp)
                    .onGloballyPositioned { onPlusCenter(it.boundsInRoot().center) }
                    .clickableNoRipple(enabled = !vm.agentAttachmentBusy) {
                        onToggleAttachmentMenu()
                    },
                contentAlignment = Alignment.Center,
            ) {
                OIcon(
                    Lucide.Plus, 23.dp, palette.secondaryText,
                    Modifier.graphicsLayer { rotationZ = plusRotation },
                )
            }
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = vm.agentDraft,
                onValueChange = { vm.agentDraft = it },
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                textStyle = body(15f, color = palette.primaryText),
                singleLine = true,
                cursorBrush = SolidColor(AgentAccent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) { inner() }
                },
            )
            Spacer(Modifier.width(8.dp))
            if (vm.agentRunning) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(AgentAccent)
                        .clickable { vm.stopAgent() },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(11.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
                }
            } else {
                val canSend = (vm.agentDraft.isNotBlank() || vm.agentDraftAttachments.isNotEmpty()) &&
                    !vm.agentAttachmentBusy
                Box(
                    Modifier.size(36.dp).clip(CircleShape)
                        .background(if (canSend) AgentAccent else palette.iconSurface)
                        .clickable(enabled = canSend) { send() },
                    contentAlignment = Alignment.Center,
                ) {
                    OIcon(Lucide.ArrowUp, 19.dp, if (canSend) Color.White else palette.secondaryText)
                }
            }
        }
    }
}

@Composable
internal fun AgentAttachmentOverlay(
    open: Boolean,
    selected: AgentThinkingLevel,
    onSelect: (AgentThinkingLevel) -> Unit,
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onPhotos: () -> Unit,
    onDocument: () -> Unit,
    composerTop: Float,
    plusCenter: androidx.compose.ui.geometry.Offset,
) {
    var rendered by remember { mutableStateOf(open) }
    if (!open && !rendered) return
    val density = LocalDensity.current
    val palette = agentPalette()
    val dark = LocalOrganic.current.isDark
    val scale = remember { androidx.compose.animation.core.Animatable(0.78f) }
    val alpha = remember { androidx.compose.animation.core.Animatable(0f) }
    var panelBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var overlayBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val origin = remember(panelBounds, plusCenter) {
        val r = panelBounds
        if (r != null && r.width > 0f && r.height > 0f && plusCenter.isSpecified) {
            androidx.compose.ui.graphics.TransformOrigin(
                (plusCenter.x - r.left) / r.width,
                (plusCenter.y - r.top) / r.height,
            )
        } else {
            androidx.compose.ui.graphics.TransformOrigin(0.09f, 1.08f)
        }
    }

    androidx.activity.compose.BackHandler(enabled = open) { onDismiss() }

    LaunchedEffect(open) {
        if (open) {
            rendered = true
            if (alpha.value == 0f) scale.snapTo(0.78f)
            // 等面板完成一次布局拿到真实 bounds，再按「+」圆心做缩放。
            snapshotFlow { panelBounds }
                .first { it != null }
            launch {
                scale.animateTo(1f, tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            }
            alpha.animateTo(1f, tween(99, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
        } else if (rendered) {
            launch {
                scale.animateTo(0.78f, tween(210, easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)))
            }
            // 前 40% 保持完全不透明，后 60% 再淡出。
            alpha.snapTo(1f)
            delay(84)
            alpha.animateTo(0f, tween(126, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
            rendered = false
        }
    }

    if (!rendered) return
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { overlayBounds = it.boundsInRoot() },
    ) {
        // 全透明遮罩：只负责点空白关闭，不抢焦点、不动键盘。
        Box(Modifier.fillMaxSize().clickableNoRipple(onClick = onDismiss))
        val bottomPad = if (overlayBounds != null && !composerTop.isNaN()) {
            with(density) {
                val gap = 8.dp.toPx()
                ((overlayBounds!!.bottom - composerTop) + gap).coerceAtLeast(0f).toDp()
            }
        } else {
            80.dp
        }
        Box(
            Modifier.fillMaxSize().padding(start = 12.dp, bottom = bottomPad),
            contentAlignment = Alignment.BottomStart,
        ) {
            Column(
                Modifier.width(304.dp)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                        this.alpha = alpha.value
                        transformOrigin = origin
                    }
                    .onGloballyPositioned { panelBounds = it.boundsInRoot() }
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (dark) palette.controlSurface else Color(0xFFFBF6EE))
                    .border(
                        1.dp,
                        if (dark) palette.controlBorder else Color(0xFFCFC0A6),
                        RoundedCornerShape(20.dp),
                    )
                    .padding(10.dp),
            ) {
                AgentAttachmentMenuRow(Lucide.Camera, "拍照", onCamera)
                AgentAttachmentMenuRow(Lucide.Photo, "照片", onPhotos)
                AgentAttachmentMenuRow(Lucide.FileText, "文件", onDocument)
                Spacer(Modifier.padding(vertical = 9.dp).fillMaxWidth().height(1.dp).background(palette.menuDivider))
                Text(
                    "思考强度",
                    style = body(14f, androidx.compose.ui.text.font.FontWeight.Bold, palette.primaryText),
                    modifier = Modifier.padding(start = 8.dp, bottom = 10.dp, top = 2.dp),
                )
                com.shiyin.music.ui.components.ThreeStopSegmentedControl(
                    labels = AgentThinkingLevel.entries.map { it.label },
                    selectedIndex = selected.ordinal,
                    onSelect = { onSelect(AgentThinkingLevel.fromOrdinal(it)) },
                    trackColor = palette.sliderTrack,
                    selectedColor = AgentAccent,
                    selectedTextColor = Color.White,
                    unselectedTextColor = palette.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun AgentAttachmentMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val palette = agentPalette()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
            .clickableNoRipple(onClick = onClick).padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(palette.iconSurface), contentAlignment = Alignment.Center) {
            OIcon(icon, 19.dp, palette.primaryText)
        }
        Text(label, style = body(14.5f, androidx.compose.ui.text.font.FontWeight.Medium, palette.primaryText), maxLines = 1)
    }
}

@Composable
internal fun AgentUserMessage(
    msg: MainViewModel.AgentMessage,
    enabled: Boolean,
    onEdit: () -> Unit,
) {
    Column(
        Modifier.widthIn(max = 300.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickableNoRipple(enabled = enabled, onClick = onEdit),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val images = msg.attachments.filter { it.kind == AgentAttachment.Kind.IMAGE }
        val documents = msg.attachments.filter { it.kind != AgentAttachment.Kind.IMAGE }
        if (images.size == 1) {
            AgentImageAttachment(images.first(), large = true)
        } else if (images.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (image in images) AgentImageAttachment(image, large = false)
            }
        }
        for (document in documents) AgentDocumentAttachment(document)
        if (msg.text.isNotBlank()) {
            Box(
                Modifier.clip(RoundedCornerShape(18.dp)).background(AgentAccent)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(msg.text, style = body(14f, color = Color.White))
            }
        }
    }
}

@Composable
private fun AgentImageAttachment(att: AgentAttachment, large: Boolean) {
    val palette = agentPalette()
    val bitmap = remember(att.thumbDataUrl) {
        att.thumbDataUrl?.let { AgentAttachmentFactory.bitmapFromDataUrl(it) }
    }
    if (bitmap != null) {
        val maxWidth = if (large) 240.dp else 132.dp
        val maxHeight = if (large) 280.dp else 160.dp
        val width = with(LocalDensity.current) { bitmap.width.toDp() }
        val height = with(LocalDensity.current) { bitmap.height.toDp() }
        val ratio = minOf(maxWidth / width, maxHeight / height, 1f)
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = att.displayName,
            modifier = Modifier.width(width * ratio).height(height * ratio)
                .clip(RoundedCornerShape(16.dp)),
            contentScale = ContentScale.Fit,
        )
    } else {
        Box(
            Modifier.size(112.dp).clip(RoundedCornerShape(16.dp)).background(palette.iconSurface),
            contentAlignment = Alignment.Center,
        ) { OIcon(Lucide.Photo, 26.dp, palette.secondaryText) }
    }
}

@Composable
private fun AgentDocumentAttachment(att: AgentAttachment) {
    val palette = agentPalette()
    Row(
        Modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(16.dp))
            .background(palette.controlSurface).border(1.dp, palette.controlBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(palette.iconSurface), contentAlignment = Alignment.Center) {
            OIcon(Lucide.FileText, 18.dp, AgentAccent)
        }
        Text(
            att.displayName,
            style = body(13f, androidx.compose.ui.text.font.FontWeight.Medium, palette.primaryText),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 184.dp),
        )
    }
}

@Composable
private fun AgentAttachmentChip(att: AgentAttachment, onRemove: () -> Unit) {
    val palette = agentPalette()
    Box(Modifier.padding(top = 5.dp, end = 5.dp)) {
        Box(
            Modifier.height(50.dp).clip(RoundedCornerShape(12.dp))
                .background(palette.controlSurface).border(1.dp, palette.controlBorder, RoundedCornerShape(12.dp))
                .padding(6.dp),
        ) {
            if (att.kind == AgentAttachment.Kind.IMAGE) {
                val bitmap = remember(att.thumbDataUrl) {
                    att.thumbDataUrl?.let { AgentAttachmentFactory.bitmapFromDataUrl(it) }
                }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = att.displayName,
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                        OIcon(Lucide.Photo, 19.dp, palette.secondaryText)
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    OIcon(Lucide.FileText, 21.dp, AgentAccent)
                    Text(
                        att.displayName,
                        style = body(12f, color = palette.primaryText),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 126.dp),
                    )
                }
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape)
                .background(palette.secondaryText).clickableNoRipple(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) { OIcon(Lucide.Close, 11.dp, Color.White) }
    }
}

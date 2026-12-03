package com.shiyin.music.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.ai.AgentAttachment
import com.shiyin.music.data.ai.AgentAttachmentFactory
import com.shiyin.music.data.ai.AgentThinkingLevel
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.Motion
import kotlin.math.roundToInt

private val AgentPageBackground = Color(0xFFF5EBDD)
private val AgentControlSurface = Color(0xFFF9F3EA)
private val AgentAccent = Color(0xFFB96B36)
private val AgentIconSurface = Color(0xFFEBE0D0)
private val AgentPrimaryText = Color(0xFF2C221B)
private val AgentSecondaryText = Color(0xFF7A6A58)
private val AgentControlBorder = Color(0xFFE5D7C3)
private val AgentMenuDivider = Color(0xFFE8DDD0)
private val AgentSliderTrack = Color(0xFFEFE6D8)

/** 本页按给定浅色规格绘制；不带动全局主题与夜间模式。 */
internal val agentPageBackground: Color get() = AgentPageBackground

@Composable
internal fun AgentComposer(vm: MainViewModel, focusRequester: FocusRequester) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var menuOpen by remember { mutableStateOf(false) }
    val plusRotation by animateFloatAsState(
        targetValue = if (menuOpen) 45f else 0f,
        animationSpec = tween(180, easing = Motion.Standard),
        label = "agentAttachmentPlus",
    )
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(4),
    ) { uris -> uris.forEach { vm.addAgentAttachment(context, it, isPdf = false) } }
    val cameraPicker = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) {
        if (it != null) vm.addAgentPhoto(context, it)
    }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) vm.addAgentDocument(context, it)
    }
    val send = {
        if ((vm.agentDraft.isNotBlank() || vm.agentDraftAttachments.isNotEmpty()) &&
            !vm.agentRunning && !vm.agentAttachmentBusy
        ) {
            vm.sendAgentMessage(vm.agentDraft)
            vm.agentDraft = ""
            keyboard?.hide()
        }
    }

    Column(
        Modifier.fillMaxWidth().background(AgentPageBackground)
            .navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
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
                .clip(RoundedCornerShape(26.dp)).background(AgentControlSurface)
                .border(1.dp, AgentControlBorder, RoundedCornerShape(26.dp))
                .padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(38.dp).clip(CircleShape)
                    .clickable(enabled = !vm.agentAttachmentBusy) { menuOpen = !menuOpen },
                contentAlignment = Alignment.Center,
            ) {
                OIcon(
                    Lucide.Plus, 23.dp, AgentPrimaryText,
                    Modifier.graphicsLayer { rotationZ = plusRotation },
                )
            }
            BasicTextField(
                value = vm.agentDraft,
                onValueChange = { vm.agentDraft = it },
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                textStyle = body(15f, color = AgentPrimaryText),
                singleLine = true,
                cursorBrush = SolidColor(AgentAccent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (vm.agentDraft.isEmpty()) {
                            Text(
                                "发消息...",
                                style = body(15f, color = AgentSecondaryText),
                                maxLines = 1,
                            )
                        }
                        inner()
                    }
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
                        .background(if (canSend) AgentAccent else AgentIconSurface)
                        .clickable(enabled = canSend) { send() },
                    contentAlignment = Alignment.Center,
                ) {
                    OIcon(Lucide.ArrowUp, 19.dp, if (canSend) Color.White else AgentSecondaryText)
                }
            }
        }
    }
    if (menuOpen) {
        AgentAttachmentMenu(
            selected = vm.agentThinkingLevel,
            onSelect = { vm.agentThinkingLevel = it },
            onDismiss = { menuOpen = false },
            onCamera = { menuOpen = false; cameraPicker.launch(null) },
            onPhotos = {
                menuOpen = false
                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onDocument = {
                menuOpen = false
                documentPicker.launch(
                    arrayOf(
                        "application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "text/plain", "text/markdown", "text/csv", "text/x-java-source",
                        "application/json", "application/xml", "application/octet-stream",
                    ),
                )
            },
        )
    }
}

@Composable
private fun AgentAttachmentMenu(
    selected: AgentThinkingLevel,
    onSelect: (AgentThinkingLevel) -> Unit,
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onPhotos: () -> Unit,
    onDocument: () -> Unit,
) {
    val density = LocalDensity.current
    val margin = with(density) { 12.dp.roundToPx() }
    Popup(
        alignment = Alignment.BottomStart,
        offset = IntOffset(margin, with(density) { (-80).dp.roundToPx() }),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            Modifier.width(304.dp).shadow(10.dp, RoundedCornerShape(22.dp), clip = false)
                .clip(RoundedCornerShape(22.dp)).background(AgentControlSurface)
                .border(1.dp, AgentControlBorder, RoundedCornerShape(22.dp))
                .padding(10.dp),
        ) {
            AgentAttachmentMenuRow(Lucide.Camera, "拍照", onCamera)
            AgentAttachmentMenuRow(Lucide.Photo, "照片", onPhotos)
            AgentAttachmentMenuRow(Lucide.FileText, "文件", onDocument)
            Spacer(Modifier.padding(vertical = 9.dp).fillMaxWidth().height(1.dp).background(AgentMenuDivider))
            Text(
                "深度思考",
                style = body(14f, androidx.compose.ui.text.font.FontWeight.Bold, AgentPrimaryText),
                modifier = Modifier.padding(start = 8.dp, bottom = 10.dp, top = 2.dp),
            )
            Row(
                Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp))
                    .background(AgentSliderTrack).padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (level in AgentThinkingLevel.entries) {
                    val active = level == selected
                    val background by animateColorAsState(
                        if (active) AgentAccent else Color.Transparent,
                        animationSpec = tween(180), label = "thinkingLevelBackground",
                    )
                    val foreground by animateColorAsState(
                        if (active) Color.White else AgentSecondaryText,
                        animationSpec = tween(180), label = "thinkingLevelForeground",
                    )
                    Box(
                        Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(10.dp))
                            .background(background).clickable { onSelect(level) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            level.label,
                            style = body(
                                11.5f,
                                if (active) androidx.compose.ui.text.font.FontWeight.Bold
                                else androidx.compose.ui.text.font.FontWeight.Medium,
                                foreground,
                            ),
                            maxLines = 1,
                        )
                    }
                }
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
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(AgentIconSurface), contentAlignment = Alignment.Center) {
            OIcon(icon, 19.dp, AgentPrimaryText)
        }
        Text(label, style = body(14.5f, androidx.compose.ui.text.font.FontWeight.Medium, AgentPrimaryText), maxLines = 1)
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
            .clickable(enabled = enabled, onClick = onEdit),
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
            Modifier.size(112.dp).clip(RoundedCornerShape(16.dp)).background(AgentIconSurface),
            contentAlignment = Alignment.Center,
        ) { OIcon(Lucide.Photo, 26.dp, AgentSecondaryText) }
    }
}

@Composable
private fun AgentDocumentAttachment(att: AgentAttachment) {
    Row(
        Modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(16.dp))
            .background(AgentControlSurface).border(1.dp, AgentControlBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(AgentIconSurface), contentAlignment = Alignment.Center) {
            OIcon(Lucide.FileText, 18.dp, AgentAccent)
        }
        Text(
            att.displayName,
            style = body(13f, androidx.compose.ui.text.font.FontWeight.Medium, AgentPrimaryText),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 184.dp),
        )
    }
}

@Composable
private fun AgentAttachmentChip(att: AgentAttachment, onRemove: () -> Unit) {
    Box(Modifier.padding(top = 5.dp, end = 5.dp)) {
        Box(
            Modifier.height(50.dp).clip(RoundedCornerShape(12.dp))
                .background(AgentControlSurface).border(1.dp, AgentControlBorder, RoundedCornerShape(12.dp))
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
                        OIcon(Lucide.Photo, 19.dp, AgentSecondaryText)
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
                        style = body(12f, color = AgentPrimaryText),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 126.dp),
                    )
                }
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape)
                .background(AgentSecondaryText).clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) { OIcon(Lucide.Close, 11.dp, Color.White) }
    }
}

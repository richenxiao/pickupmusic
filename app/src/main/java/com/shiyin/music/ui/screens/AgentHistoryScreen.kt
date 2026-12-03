package com.shiyin.music.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.ai.AgentHistoryGroups
import com.shiyin.music.data.db.AgentConversationEntity
import com.shiyin.music.ui.components.DialogAction
import com.shiyin.music.ui.components.DialogActionsRow
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.PillButton
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.heading
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.LocalOrganic

/** 对话历史：短任务标题、全文搜索、日期分组与批量置顶/删除。 */
@Composable
internal fun AgentHistoryDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val c = LocalOrganic.current
    LaunchedEffect(Unit) { vm.loadAgentConversations() }
    var renameFor by remember { mutableStateOf<String?>(null) }
    var deleteFor by remember { mutableStateOf<Set<String>?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var query by remember { mutableStateOf("") }
    val now = remember(vm.agentConversations) { System.currentTimeMillis() }
    val filtered = vm.agentConversations.filter { AgentHistoryGroups.matches(it, query) }
    val groups = remember(filtered, now) { AgentHistoryGroups.grouped(filtered, now) }

    Dialog(
        onDismissRequest = { if (selecting) { selecting = false; selected = emptySet() } else onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(Modifier.fillMaxSize().background(c.bg)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 8.dp).statusBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(c.surface).clickable {
                        if (selecting) { selecting = false; selected = emptySet() } else onDismiss()
                    }, contentAlignment = Alignment.Center,
                ) { OIcon(if (selecting) Lucide.Close else Lucide.ChevronLeft, 20.dp, c.text) }
                Text(if (selecting) "选择对话" else "对话历史", style = heading(20), modifier = Modifier.weight(1f))
                AnimatedContent(
                    targetState = selecting,
                    transitionSpec = {
                        fadeIn(tween(160)) + scaleIn(tween(160), initialScale = 0.92f) togetherWith
                            fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.92f)
                    },
                    label = "historyTopAction",
                ) { isSelecting ->
                    if (!isSelecting && vm.agentConversations.isNotEmpty()) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(c.surface)
                                .clickable { selecting = true; selected = emptySet() },
                            contentAlignment = Alignment.Center,
                        ) { OIcon(Lucide.SlidersBold, 19.dp, c.text) }
                    } else {
                        Box(Modifier.size(40.dp))
                    }
                }
            }
            BasicTextField(
                value = query, onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                singleLine = true, textStyle = body(14f, color = c.text), cursorBrush = SolidColor(c.accent),
                decorationBox = { inner ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surface)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OIcon(Lucide.Search, 19.dp, c.n500)
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Text("搜索对话内容…", style = body(14f, color = c.n500))
                            inner()
                        }
                    }
                },
            )
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(if (query.isBlank()) "还没有历史对话" else "没有找到相关对话", style = body(13f, color = c.n500))
                }
            } else {
                AnimatedVisibility(
                    visible = true,
                    modifier = Modifier.weight(1f),
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(120)),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                    ) {
                    for ((section, conversations) in groups) {
                        item(key = "section:$section") {
                            Text(section, style = body(13f, FontWeight.SemiBold, c.n500), modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
                        }
                        itemsIndexed(conversations, key = { _, conv -> conv.id }) { _, conv ->
                            HistoryRow(
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(220),
                                    fadeOutSpec = tween(140),
                                ),
                                conv = conv, query = query, selecting = selecting, checked = conv.id in selected,
                                onClick = {
                                    if (selecting) selected = if (conv.id in selected) selected - conv.id else selected + conv.id
                                    else vm.openAgentConversation(conv.id)
                                },
                                onPin = { vm.toggleAgentConversationPinned(conv.id) },
                                onRename = { renameFor = conv.id }, onDelete = { deleteFor = setOf(conv.id) },
                            )
                        }
                    }
                    }
                }
            }
            AnimatedVisibility(
                visible = selecting,
                enter = slideInVertically(tween(220)) { it / 3 } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(180)) { it / 3 } + fadeOut(tween(140)),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PillButton(
                        if (selected.any { id -> vm.agentConversations.firstOrNull { it.id == id }?.pinned != 1 }) "置顶" else "取消置顶",
                        onClick = { if (selected.isNotEmpty()) { vm.setAgentConversationsPinned(selected); selecting = false; selected = emptySet() } },
                        bg = if (selected.isEmpty()) c.n300 else c.accent, textColor = c.bg, borderColor = null,
                    )
                    PillButton(
                        "删除", onClick = { if (selected.isNotEmpty()) deleteFor = selected.toSet() },
                        bg = if (selected.isEmpty()) c.n300 else c.a700, textColor = c.bg, borderColor = null,
                    )
                }
            }
        }
    }

    renameFor?.let { id ->
        val conv = vm.agentConversations.firstOrNull { it.id == id }
        var name by remember(id) { mutableStateOf(conv?.title ?: "") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { renameFor = null }, containerColor = c.surface,
            title = { Text("重命名对话", style = body(15f, FontWeight.ExtraBold, c.text)) },
            text = {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.accent,
                        focusedBorderColor = c.accent, unfocusedBorderColor = c.divider,
                    ),
                )
            },
            confirmButton = {
                DialogActionsRow(listOf(
                    DialogAction("取消") { renameFor = null },
                    DialogAction("保存", emphasized = true) { vm.renameAgentConversation(id, name); renameFor = null },
                ))
            },
        )
    }
    deleteFor?.let { ids ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteFor = null }, containerColor = c.surface,
            title = { Text(if (ids.size == 1) "删除这段对话？" else "删除 ${ids.size} 段对话？", style = body(15f, FontWeight.ExtraBold, c.text)) },
            text = { Text("对话内容及其附件会一并删除，不可撤销。", style = body(12.5f, color = c.n600)) },
            confirmButton = {
                DialogActionsRow(listOf(
                    DialogAction("取消") { deleteFor = null },
                    DialogAction("删除", emphasized = true) {
                        vm.deleteAgentConversations(ids); selecting = false; selected = emptySet(); deleteFor = null
                    },
                ))
            },
        )
    }
}

@Composable
private fun HistoryRow(
    modifier: Modifier = Modifier,
    conv: AgentConversationEntity,
    query: String,
    selecting: Boolean,
    checked: Boolean,
    onClick: () -> Unit,
    onPin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = LocalOrganic.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selecting) {
            Box(
                Modifier.size(22.dp).clip(CircleShape)
                    .border(1.5.dp, if (checked) c.accent else c.n400, CircleShape)
                    .background(if (checked) c.accent else androidx.compose.ui.graphics.Color.Transparent),
                contentAlignment = Alignment.Center,
            ) { if (checked) OIcon(Lucide.CheckBold, 13.dp, androidx.compose.ui.graphics.Color.White) }
        }
        Column(Modifier.weight(1f)) {
            Text(conv.title, style = body(15f, FontWeight.SemiBold, c.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val snippet = AgentHistoryGroups.snippet(conv, query)
            if (snippet != null) {
                Text(
                    remember(snippet, query) { AgentHistoryGroups.highlight(snippet, query, c.text) },
                    style = body(12f, color = c.n500), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 5.dp),
                )
            }
            Text(
                java.text.SimpleDateFormat("M月d日 HH:mm", java.util.Locale.CHINA).format(java.util.Date(conv.updatedAt)),
                style = body(10.5f, color = c.n500), modifier = Modifier.padding(top = 3.dp),
            )
        }
        if (!selecting) {
            Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onPin), contentAlignment = Alignment.Center) {
                OIcon(if (conv.pinned == 1) Lucide.PinFilled else Lucide.Pin, 15.dp, if (conv.pinned == 1) c.accent else c.n500)
            }
            Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onRename), contentAlignment = Alignment.Center) {
                OIcon(Lucide.Pencil, 14.dp, c.n500)
            }
            Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onDelete), contentAlignment = Alignment.Center) {
                OIcon(Lucide.Trash, 14.dp, c.n500)
            }
        }
    }
}

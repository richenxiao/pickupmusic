package com.shiyin.music.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.Crossfade
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.ai.AgentEngine
import com.shiyin.music.data.ai.ChartCurves
import com.shiyin.music.data.ai.LlmClient
import com.shiyin.music.data.ai.LlmProviderConfig
import com.shiyin.music.data.ai.blendCurves
import com.shiyin.music.data.ai.resampleTo
import com.shiyin.music.ui.components.AgentLogoThinking
import com.shiyin.music.ui.components.EqBars
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.OrganicSwitch
import com.shiyin.music.ui.components.PasswordField
import com.shiyin.music.ui.components.clickableNoRipple
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.heading
import com.shiyin.music.ui.components.shadowMd
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.LocalOrganic
import com.shiyin.music.ui.theme.Motion
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * v1.3.10: 模型「选择题」卡片(参照 Claude 的选择弹窗,移动端适配)。
 *
 * 结构(自上而下):标题行(问题左对齐加粗 + 右侧关闭) / 选项行(圆角方块数字徽章 + 文字,
 * 行间细分隔线,按下时 accent 描边 + 略深底色) / 「其他」出口行(铅笔 + 占位文字 + 跳过)。
 *
 * 刻意的取舍:
 * - **单问题单组**,不做分页(定稿 定调;schema 也只支持一个 question)。
 * - 「其他」出口**始终存在**——模型给的选项再周全也可能没覆盖用户的真实想法,
 *   只有封闭选项会把用户卡死。
 * - 移动端没有键盘 ↑↓ 导航,所以"高亮"落在**按下态**(手指按住哪行哪行亮),
 *   不引入桌面端的焦点模型。
 * - 强调色一律取主题 accent,不引入新的蓝。
 */
@Composable
private fun AgentClarifyCard(
    question: String,
    options: List<String>,
    notes: List<String> = emptyList(),
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    onOther: () -> Unit,
) {
    val c = LocalOrganic.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .shadowMd(RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .padding(vertical = 6.dp),
    ) {
        // 标题行:问题 + 关闭(× = 跳过这次选择)
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(question, style = body(14f, FontWeight.Bold, c.text), modifier = Modifier.weight(1f))
            Box(
                Modifier.size(30.dp).clip(CircleShape).clickable { onDismiss() },
                contentAlignment = Alignment.Center,
            ) { OIcon(Lucide.Close, 16.dp, c.n600) }
        }
        // 选项:整行可点;按下态 = accent 描边 + 略深底色 + 徽章反色
        options.forEachIndexed { i, opt ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(c.divider))
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (pressed) c.a100 else androidx.compose.ui.graphics.Color.Transparent)
                    .border(
                        1.5.dp,
                        if (pressed) c.accent else androidx.compose.ui.graphics.Color.Transparent,
                        RoundedCornerShape(10.dp),
                    )
                    .clickable(interactionSource = interaction, indication = null) { onPick(opt) }
                    .padding(horizontal = 10.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (pressed) c.accent else c.n200),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${i + 1}",
                        style = body(
                            11.5f,
                            FontWeight.Bold,
                            if (pressed) androidx.compose.ui.graphics.Color.White else c.n700,
                        ),
                    )
                }
                // v1.3.15:主文本 + 副文案(推荐卡里是"为什么挑这首";没有理由时给专辑名)。
                // 点选的仍是 [opt];副文案只是给人看的,不参与发送,所以放在第二行而不是拼进
                // 同一个字符串 —— 否则点选发出的消息会带上理由,变成一句没法执行的怪话。
                Column(Modifier.weight(1f)) {
                    Text(opt, style = body(14f, FontWeight.Normal, c.text))
                    notes.getOrNull(i)?.takeIf { it.isNotBlank() }?.let { note ->
                        Text(
                            note,
                            style = body(11.5f, FontWeight.Normal, c.n500),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        // 「其他」出口:点它把焦点交给真正的输入框(卡片留着,问题还能看见)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (c.isDark) c.n100 else Color(0xFFE7DEC8))
                .clickableNoRipple { onOther() }
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            OIcon(Lucide.Pencil, 15.dp, c.n600)
            Text(
                "其他/我自己说",
                style = body(13.5f, FontWeight.Normal, c.n500),
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (c.isDark) c.n200 else Color(0xFFE0D2BA))
                    .clickableNoRipple { onDismiss() }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) { Text("跳过", style = body(12f, FontWeight.Bold, c.n700)) }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** v1.3.9: THINKING/TOOL 阶段的实时耗时（"思考中 · 3s"）。0 秒算启动中,显示 0.0。 */
@Composable
private fun rememberElapsedSeconds(active: Boolean): Long {
    var startMs by remember { mutableStateOf(0L) }
    var elapsedSec by remember { mutableStateOf(0L) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        startMs = System.currentTimeMillis()
        while (true) {
            elapsedSec = (System.currentTimeMillis() - startMs) / 1000
            kotlinx.coroutines.delay(500)
        }
    }
    return elapsedSec
}

/**
 * v1.2.2 Agent: 独立对话页。
 *
 * 布局: 顶栏(返回/标题/右上设置齿轮) + 对话消息列表(用户气泡右侧/Agent 气泡左侧 +
 * Agent 消息下方内嵌独立步骤面板) + 底部输入框。
 *
 * 数据由 MainViewModel 持有(agentMessages/agentRunning/agentTotalTokens)。
 */
@Composable
fun AgentScreen(vm: MainViewModel) {
    val c = LocalOrganic.current
    // v1.3.3: 输入内容直接读写 VM 草稿(agentDraft)——执行中可继续码字,离开页面再回来不丢。
    val input = vm.agentDraft
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    var openDropdown by remember { mutableStateOf<AgentDropdown?>(null) }
    val clarifyFocus = remember { FocusRequester() }
    // 附件面板：状态与选择器放在页面层，面板作为整页覆盖层浮在输入框上方。
    var attachMenuOpen by remember { mutableStateOf(false) }
    var composerTopPx by remember { mutableStateOf(Float.NaN) }
    var plusCenterPx by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Unspecified) }
    val attachCtx = androidx.compose.ui.platform.LocalContext.current
    val attachImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(4),
    ) { uris -> uris.forEach { vm.addAgentAttachment(attachCtx, it, isPdf = false) } }
    val attachCameraPicker = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) {
        if (it != null) vm.addAgentPhoto(attachCtx, it)
    }
    val attachDocumentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) vm.addAgentDocument(attachCtx, it)
    }
    val greetingAlpha by animateFloatAsState(
        targetValue = if (openDropdown == AgentDropdown.Models) 0.25f else 1f,
        animationSpec = tween(200, easing = Motion.Standard),
        label = "agentGreetingPanelFade",
    )
    BackHandler(enabled = openDropdown != null) { openDropdown = null }

    // 打开页时刷新累计 tokens
    LaunchedEffect(Unit) { vm.refreshAgentTokens() }
    // 只跟踪真实手势，不把程序自动滚动误判为用户上滑。
    var followOutput by remember { mutableStateOf(true) }
    var userDragging by remember { mutableStateOf(false) }
    var lastListPosition by remember { mutableStateOf(0 to 0) }
    val outputItemCount = vm.agentMessages.size + if (vm.agentClarify != null) 1 else 0
    fun nearOutputBottom(): Boolean {
        val info = listState.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull() ?: return true
        return last.index >= outputItemCount - 1 &&
            last.offset + last.size <= info.viewportEndOffset + 96
    }
    suspend fun scrollToOutputBottom() {
        if (outputItemCount == 0) return
        listState.scrollToItem(outputItemCount - 1, scrollOffset = Int.MAX_VALUE)
    }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collect { position ->
            if (userDragging) {
                val movedUp = position.first < lastListPosition.first ||
                    (position.first == lastListPosition.first && position.second < lastListPosition.second)
                if (movedUp) followOutput = false
                if (nearOutputBottom()) followOutput = true
            }
            lastListPosition = position
        }
    }
    LaunchedEffect(outputItemCount) {
        val lastUserIndex = vm.agentMessages.indexOfLast { it.role == "user" }
        // 空会话（从侧边栏首次进入/会话被清空）时 lastUserIndex 与 outputItemCount-1
        // 同为 -1，相等判据会把 -1 当合法下标传给 animateScrollToItem →
        // "Index should be non-negative" 直接闪退（2026-12-06 模拟器实测）。
        if (lastUserIndex >= 0 && lastUserIndex == outputItemCount - 1) {
            followOutput = true
            // 新提问先置顶，给回复留出生长空间；不在前几个字时瞬间跳到底。
            listState.animateScrollToItem(lastUserIndex)
        } else if (followOutput) {
            scrollToOutputBottom()
        }
    }
    // 打字机完成比 agentRunning=false 晚：静态署名挂载后再确认一次终态。
    val lastMsg = vm.agentMessages.lastOrNull()
    var finalContentReady by remember { mutableStateOf(false) }
    var finalScrollDone by remember { mutableStateOf(false) }
    LaunchedEffect(lastMsg?.text, lastMsg?.thinking, lastMsg?.processHistory?.size, vm.agentRunning, finalContentReady) {
        if (!finalContentReady) finalScrollDone = false
        if (followOutput && lastMsg?.role == "agent") {
            if (finalContentReady && !finalScrollDone) {
                // 等 LOGO 与操作行完成布局后只确认一次，之后绝不持续抢占用户滚动。
                androidx.compose.runtime.withFrameNanos { }
                scrollToOutputBottom()
                finalScrollDone = true
            } else if (!finalContentReady && outputItemCount > 0) {
                listState.animateScrollToItem(outputItemCount - 1, scrollOffset = Int.MAX_VALUE)
            }
        }
    }
    // v1.3.3: 键盘弹出时对话内容也要"顶上去"——列表高度被 imePadding 压缩后,
    // 最新消息会落在可视区外被键盘遮住;监听 IME inset 变化自动滚到底,内容保持可见。
    // 用 scrollToItem(瞬移)不用 animateScrollToItem——动画会让内容"追上去",
    // 视觉上变成"输入框先动、内容后动"两拍卡顿(实测反馈的正是这个)。
    val imeBottom = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)
    LaunchedEffect(imeBottom, vm.agentMessages.size) {
        if (imeBottom > 0 && vm.agentMessages.isNotEmpty()) {
            scrollToOutputBottom()
        }
    }

    // v1.3.4 修"键盘弹出后列表与输入框之间隔一大块空白":外层 Column 的 imePadding
    // 已经把整页(列表+输入框)一体上移了,列表 contentPadding 又绑了一次 IME 高度
    // ——双重 padding = 消息与输入框之间凭空多出一整块键盘高度的空白。contentPadding
    // 恒定小间距即可,同步移动全部交给外层那一个 imePadding。
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(agentPageBackground).imePadding()) {
        // 顶栏
        Row(
            // v1.3.12(实测反馈"各页返回键位置乱、与板块不对齐"):拾光 Agent 所有层级
            // 统一用 **20dp** 左内边距(与全站设置子页一致),页头与内容同一条左基线。
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
                .statusBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(c.surface).clickable {
                vm.closeAgent()
            }, contentAlignment = Alignment.Center) {
                OIcon(Lucide.ChevronLeft, 20.dp, c.text)
            }
            // v1.6 顶栏改版:标题吃弹性空间(右侧模型区有宽度上限,长模型名走省略号,
            // 不会把标题挤扁或顶偏);「新对话/历史/设置」三个圆钮收进最右的「⋮」。
            Text("拾光Agent", style = heading(22), maxLines = 1, modifier = Modifier.weight(1f))
            // 模型选择区与「⋮」是**两个独立入口**——模型切换不进更多菜单。
            AgentModelSelector(
                vm = vm,
                open = openDropdown == AgentDropdown.Models,
                onOpenChange = { openDropdown = if (it) AgentDropdown.Models else null },
            )
            AgentMoreMenu(
                vm = vm,
                open = openDropdown == AgentDropdown.More,
                onOpenChange = { openDropdown = if (it) AgentDropdown.More else null },
            )
        }

        // 对话列表
        // v1.3.4: contentPadding 不再叠加 IME(见上方注释——一体上移由外层 imePadding
        // 承担,这里恒定小间距,消除"列表与输入框之间一大块空白")。
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        userDragging = true
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                        userDragging = false
                        if (nearOutputBottom()) followOutput = true
                    }
                },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(vm.agentMessages) { idx, msg ->
                AgentBubble(
                    msg, vm, isLast = idx == vm.agentMessages.lastIndex, index = idx,
                    onFinalContentReady = if (idx == vm.agentMessages.lastIndex) {
                        { finalContentReady = it }
                    } else null,
                )
            }
            vm.agentClarify?.let { cq ->
                item(key = "agent-clarify") {
                    AgentClarifyCard(
                        question = cq.question,
                        options = cq.options,
                        notes = cq.optionNotes,
                        onPick = { vm.chooseAgentClarify(it) },
                        onDismiss = { vm.dismissAgentClarify() },
                        onOther = { clarifyFocus.requestFocus(); keyboard?.show() },
                    )
                }
            }
            if (vm.agentMessages.isEmpty()) {
                item {
                    // v1.3.13:本会话的欢迎语序号——首次进空态随机取一次,之后固定
                    // (新鲜感跨会话,不在一次会话里跳来跳去)。
                    val greetingIdx = remember {
                        if (vm.agentGreetingIndex < 0) {
                            vm.agentGreetingIndex = kotlin.random.Random.nextInt(AGENT_GREETINGS.size)
                        }
                        vm.agentGreetingIndex
                    }
                    // 恢复 11 月 22 日前的空态布局；排版与问候语保持同一套历史实现。
                    Column(
                        Modifier.fillParentMaxHeight().fillMaxWidth().padding(horizontal = 32.dp)
                            .graphicsLayer { alpha = greetingAlpha },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.weight(1f))
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(agentBrandRes(c.isDark)),
                            contentDescription = null,
                            modifier = Modifier.size(76.dp),
                        )
                        Spacer(Modifier.height(11.dp))
                        TypewriterGreeting(
                            lines = AGENT_GREETINGS[greetingIdx % AGENT_GREETINGS.size],
                            played = vm.agentGreetingPlayed,
                            onPlayed = { vm.agentGreetingPlayed = true },
                        )
                        Spacer(Modifier.weight(1.3f))
                    }
                }
            }
        }

        // v1.3.2: 默认回复建议(从专辑页 Agent 入口进来时给出,点一条即发送)
        if (vm.agentSuggestions.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp).imePadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (s in vm.agentSuggestions) {
                    // v1.3.3: 建议按钮用主题橙色——点它会以"用户"身份发出指令,
                    // 视觉上应与用户消息同源,不是 agent 的米白。
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(c.a200)
                            .clickable(enabled = !vm.agentRunning) {
                                vm.sendAgentMessage(s)
                                vm.clearAgentSuggestions()
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(s, style = body(12.5f, FontWeight.Bold, c.a800))
                    }
                }
            }
        }

        // 选择卡是对话流里的真实输出项，不能悬浮在列表外却让用户以为没有响应。

        AgentComposer(
            vm, clarifyFocus,
            attachmentMenuOpen = attachMenuOpen,
            onToggleAttachmentMenu = { attachMenuOpen = !attachMenuOpen },
            onComposerTop = { composerTopPx = it },
            onPlusCenter = { plusCenterPx = it },
        )
    }
    AgentAttachmentOverlay(
        open = attachMenuOpen,
        selected = vm.agentThinkingLevel,
        onSelect = { vm.agentThinkingLevel = it },
        onDismiss = { attachMenuOpen = false },
        onCamera = { attachMenuOpen = false; attachCameraPicker.launch(null) },
        onPhotos = {
            attachMenuOpen = false
            attachImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onDocument = {
            attachMenuOpen = false
            attachDocumentPicker.launch(
                arrayOf(
                    "application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "text/plain", "text/markdown", "text/csv", "text/x-java-source",
                    "application/json", "application/xml", "application/octet-stream",
                ),
            )
        },
        composerTop = composerTopPx,
        plusCenter = plusCenterPx,
    )
    }
    AgentPageTransition(visible = vm.agentSettingsOpen) {
        AgentSettingsDialog(vm) { vm.agentSettingsOpen = false }
    }
    AgentPageTransition(visible = vm.agentHistoryOpen) {
        AgentHistoryDialog(vm) { vm.agentHistoryOpen = false }
    }
    // v1.3.11:「拾光记忆」管理页 —— 由 Agent 设置页进入(同域,不分家)。
    // 声明在设置弹窗**之后** → 盖在它上面;页内返回只关这一层,退回设置页。
    // v1.3.14:「Agent 诊断样本」页 —— 由 Agent 设置页进入(同域,不分家)
    if (vm.agentDiagOpen) {
        Dialog(
            onDismissRequest = { vm.agentDiagOpen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
                AgentDiagScreen(vm) { vm.agentDiagOpen = false }
            }
        }
    }
    if (vm.agentMemoryScreenOpen) {
        Dialog(
            onDismissRequest = { vm.agentMemoryScreenOpen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            // §34:页面自己处理 Insets(状态栏/导航栏),**不硬编码顶部间距**。
            // 之前这里只有 background(c.bg),内容会顶到状态栏上(真机实测的 bug)。
            Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
                MemoryScreen(vm) { vm.agentMemoryScreenOpen = false }
            }
        }
    }
}

/**
 * v1.3.0 Agent 设置面板(右上齿轮触发)。全屏 Dialog。
 *
 * - 联网搜索:仅 Tavily API Key 输入框,不写多余提示。
 * - 大模型:供应商做成 chip 按钮组(预设 DeepSeek/OpenRouter/智谱/通义 + 已存自定义 +
 *   添加自定义)。点 chip 展开该供应商配置(API Key + 官网链接[仅自定义] + 模型下拉),
 *   模型下拉项由 GET {baseUrl}/models 运行时拉取(预设模型名易过时,如 deepseek-chat 已停用)。
 * - 使用统计:累计 token(prompt / completion)。
 *
 * 编辑态本地缓存,点「保存」才落库;激活切换即时生效。
 */
@Composable
private fun AgentPageTransition(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(tween(200, easing = Motion.Standard)) { it / 6 } +
            fadeIn(tween(160, easing = Motion.Standard)),
        exit = slideOutHorizontally(tween(160, easing = Motion.QuickExit)) { it / 8 } +
            fadeOut(tween(120)),
    ) { content() }
}

@Composable
private fun AgentSettingsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val c = LocalOrganic.current
    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.accent,
        focusedBorderColor = c.accent, unfocusedBorderColor = c.divider,
    )
    var providers by remember(vm.llmProviders) {
        mutableStateOf(vm.llmProviders.map { it.copy() })
    }
    var tavily by remember(vm.tavilyApiKey) { mutableStateOf(vm.tavilyApiKey) }
    // 当前展开配置的供应商 key(null=都不展开)。点 chip 切换。
    var expandedKey by remember { mutableStateOf<String?>(null) }
    // v1.3.5: 脏检查——tavily 或任一供应商配置与打开时不同才出现保存键(用户
    // 定调:平时右下角一直挂着"保存"很怪;只在编辑后出现)。激活切换是即时生效
    // 的独立动作,不算编辑。
    val dirty = tavily.trim() != vm.tavilyApiKey.trim() || providers != vm.llmProviders

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
    ) {
        Column(Modifier.fillMaxSize().background(c.bg)) {
            // 顶栏
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
                    .statusBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(c.surface).clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) { OIcon(Lucide.ChevronLeft, 20.dp, c.text) }
                Text("拾光Agent 设置", style = heading(20), modifier = Modifier.weight(1f))
                // v22: 保存移到顶栏右上。原来挂在滚动内容的最底部 —— 改了 API Key 之后
                // 要一路滚到底才能保存（展开「使用统计」面板时尤其明显），而且它看起来
                // 像页面正文的一部分而不是动作按钮。顶栏固定可见，不用滚。
                if (dirty) {
                    TextButton(onClick = {
                        vm.setTavilyKey(tavily.trim())
                        vm.setLlmProviders(providers.withDefaultCustomNames())
                        onDismiss()
                    }) { Text("保存", style = body(14f, FontWeight.Bold, c.accent)) }
                }
            }

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // ── 联网搜索 ──
                SettingsSection("联网搜索") {
                    PasswordField(
                        value = tavily, onValueChange = { tavily = it },
                        label = "Tavily API Key", placeholder = "tavily.ai 的 API Key",
                    )
                }

                // ── 大模型 ──
                SettingsSection("大模型") {
                    // 供应商 chip 按钮组(CCS 式):横向流式排列,选中即展开配置。
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (p in providers) {
                            val selected = p.key == expandedKey
                            val active = p.key == vm.llmActiveProvider
                            ProviderChip(
                                text = p.displayName.ifBlank {
                                    if (p.key.startsWith("custom-")) defaultCustomName(p.key) else p.key
                                },
                                selected = selected,
                                active = active,
                                onClick = { expandedKey = if (selected) null else p.key },
                            )
                        }
                        // 添加自定义供应商 chip
                        ProviderChip(
                            text = "+ 自定义",
                            selected = false,
                            active = false,
                            onClick = {
                                // v1.3.3b review#A2: key 取现有自定义里最大编号+1,不随
                                // 删除回收——删"自定义1"再建若又生成 custom-1 会与存留的
                                // custom-1 撞 key(激活/查找都按 key,撞车指错供应商)。
                                val n = (providers.mapNotNull { p ->
                                    p.key.removePrefix("custom-").toIntOrNull()
                                }.maxOrNull() ?: 0) + 1
                                val nk = "custom-$n"
                                // v1.3.3: baseUrl 默认空(不预填 https://)——用户粘完整
                                // 链接时不必先删前缀;LlmConfig 规范化时自动补协议头。
                                providers = providers + LlmProviderConfig(nk, "", "", "", "")
                                expandedKey = nk
                            },
                        )
                    }
                    // 当前展开的供应商配置卡片
                    val exIdx = providers.indexOfFirst { it.key == expandedKey }
                    if (exIdx >= 0) {
                        ProviderConfigCard(
                            provider = providers[exIdx],
                            isActive = providers[exIdx].key == vm.llmActiveProvider,
                            // v1.3.3b review#A3: 激活时先落当前编辑态——只切 active 不保存
                            // 就退出的话,Agent 会用"新 key + 旧残缺配置"调用而失败。
                            onActivate = {
                                vm.setLlmProviders(providers.withDefaultCustomNames())
                                vm.setLlmActiveProvider(providers[exIdx].key)
                            },
                            onKeyChange = { v ->
                                providers = providers.toMutableList().also { it[exIdx] = it[exIdx].copy(apiKey = v) }
                            },
                            onModelChange = { v ->
                                providers = providers.toMutableList().also { it[exIdx] = it[exIdx].copy(model = v) }
                            },
                            onBaseUrlChange = if (providers[exIdx].key.startsWith("custom-")) ({ v ->
                                providers = providers.toMutableList().also { it[exIdx] = it[exIdx].copy(baseUrl = v) }
                            }) else null,
                            onNameChange = if (providers[exIdx].key.startsWith("custom-")) ({ v ->
                                providers = providers.toMutableList().also { it[exIdx] = it[exIdx].copy(displayName = v) }
                            }) else null,
                            onDelete = if (providers[exIdx].key.startsWith("custom-")) ({
                                providers = providers.filterIndexed { i, _ -> i != exIdx }
                                expandedKey = null
                            }) else null,
                            tfColors = tfColors,
                        )
                    }
                }

                // ── 对话显示(v1.3.12) ─────────────────────────────────────────────
                // 真机实测:"思考链默认是展开的,应该在设置能够选择默认收起。"
                SettingsSection("对话") {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { vm.setAgentThinkingCollapsed(!vm.agentThinkingCollapsed) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("思考过程默认收起", style = body(14f, FontWeight.Medium, c.text))
                        }
                        OrganicSwitch(vm.agentThinkingCollapsed) {
                            vm.setAgentThinkingCollapsed(!vm.agentThinkingCollapsed)
                        }
                    }
                    // v1.4.0: 用户自选的「强制联网搜索」。模型知识面有限时会凭记忆猜出
                    // 错的歌手/专辑/年份，而用户分辨不出来；打开后这类内容一律先搜再答。
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { vm.setAgentForceSearch(!vm.agentForceSearch) }
                            .padding(top = 10.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("强制联网搜索", style = body(14f, FontWeight.Medium, c.text))
                        }
                        OrganicSwitch(vm.agentForceSearch) {
                            vm.setAgentForceSearch(!vm.agentForceSearch)
                        }
                    }
                }

                // ── Agent 诊断样本(v1.3.14)─────────────────────────────────────────
                // 排查用:logcat 在本机被系统抑制、使用日志只记成败,出了"模型没按格式回"
                // 这类问题只有这里能看。
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface)
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { vm.refreshAgentDiag(); vm.agentDiagOpen = true }
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OIcon(Lucide.Info, 19.dp, c.n700)
                        Column(Modifier.weight(1f)) {
                            Text("Agent 诊断样本", style = body(14.5f, FontWeight.SemiBold, c.text))
                            Text(
                                "看最近几次 Agent 任务卡在哪一步(含对话内容)",
                                style = body(12f, FontWeight.Normal, c.n600),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        OIcon(Lucide.ChevronRight, 18.dp, c.n500)
                    }
                }

                // ── 拾光记忆(v1.3.12) ─────────────────────────────────────────────
                // 定调:功能区只有一个「拾光记忆」,**不要再套一层"记忆 → 拾光记忆"**
                // 的重复层级。所以这里不给 SettingsSection 标题,直接做成一个独立设置项。
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface)
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                vm.ensureMemoriesLoaded()
                                vm.agentMemoryScreenOpen = true
                            }
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OIcon(Lucide.Brain, 19.dp, c.n700)
                        Column(Modifier.weight(1f)) {
                            Text("拾光记忆", style = body(14.5f, FontWeight.SemiBold, c.text))
                            Text(
                                "管理拾光长期记住的关于你的信息",
                                style = body(12f, FontWeight.Normal, c.n600),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        OIcon(Lucide.ChevronRight, 18.dp, c.n500)
                    }
                }

                // ── 使用统计:Token 使用趋势面板 ──
                // v1.3.6 重做(按用户设计稿):圆角数据卡片;左上标题;右上**下拉单选框**选
                // 时间范围;核心趋势图:双 Y 轴(左=Token 量,右=成本估算),输入/输出/缓存命中
                // 三条平滑曲线带半透明面积填充,成本用虚线;底部图例。
                // v22 修正:改为包在 SettingsSection 里 —— 原来它是裸放的一张 16dp/灰底卡片，
                // 与「联网搜索」「大模型」两段的 20dp/白底 + 段落标题完全不是一套语言，
                // 视觉上像"大模型"段的附属物。
                SettingsSection("使用统计") { TokenTrendPanel(vm) }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    val c = LocalOrganic.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = body(13f, FontWeight.ExtraBold, c.text).copy(letterSpacing = 0.5.sp))
        content()
    }
}

/** 供应商 chip:选中(展开配置)高亮 accent;激活(当前用于 Agent)带橙点。
 *  v1.3.6: 激活的 chip 整颗变橙(不止橙点——定调"哪个中间商在用,一眼看到");
 *  同时选中+激活时用描边区分(橙底白字 + 白描边)。 */
/** 自定义供应商未填名称时的默认名——只做占位与保存兜底，不作为输入框真实值。 */
private fun defaultCustomName(key: String): String = "自定义 ${key.removePrefix("custom-")}"

/** 保存前才把空名称落成默认名；编辑期间输入框允许保持空白。 */
private fun List<LlmProviderConfig>.withDefaultCustomNames(): List<LlmProviderConfig> = map { p ->
    if (p.key.startsWith("custom-") && p.displayName.isBlank()) {
        p.copy(displayName = defaultCustomName(p.key))
    } else p
}

@Composable
private fun ProviderChip(text: String, selected: Boolean, active: Boolean, onClick: () -> Unit) {
    val c = LocalOrganic.current
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                when {
                    selected -> c.accent
                    active -> c.a200
                    else -> c.bg
                }
            )
            .then(if (active && selected) Modifier.border(1.dp, androidx.compose.ui.graphics.Color.White, RoundedCornerShape(999.dp)) else Modifier)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // 激活点保留(非选中态的白点在浅橙底上仍醒目;选中态文字白,点冗余但无害)
        if (active) Text("●", style = body(10f, FontWeight.Bold, if (selected) androidx.compose.ui.graphics.Color.White else c.accent))
        Text(
            text,
            style = body(12.5f, FontWeight.Bold,
                when {
                    selected -> androidx.compose.ui.graphics.Color.White
                    active -> c.a800
                    else -> c.text
                },
            ),
        )
    }
}

/**
 * 供应商配置卡片(点 chip 后展开)。含 API Key、官网链接(仅自定义)、模型下拉。
 * 模型下拉项:[LlmClient.listModels] 运行时 GET {baseUrl}/models 拉取;失败回退手输。
 */
// ── v1.6 顶栏右侧:模型选择区 + 更多菜单 ──────────────────────────────────────
private enum class AgentDropdown { Models, More }

/**
 * 带完整退场动画的顶栏 Popup。expanded=false 只把 targetState 置为 false，
 * 等 currentState 同步为 false（退场结束）后才把 Popup 移出组合；不能直接用
 * DropdownMenu 的条件组合，否则 expanded=false 时内容会立刻消失。
 */
@Composable
private fun AgentAnimatedPopup(
    open: Boolean,
    onDismiss: () -> Unit,
    anchor: LayoutCoordinates?,
    alignEnd: Boolean,
    content: @Composable () -> Unit,
) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = open
    if (!visible.currentState && !visible.targetState) return

    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val gapPx = with(density) { 8.dp.roundToPx() }
    val marginPx = with(density) { 16.dp.roundToPx() }
    val anchorBounds = anchor?.takeIf { it.isAttached }?.boundsInWindow()
    val provider = remember(anchorBounds, alignEnd, gapPx, marginPx, configuration) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBoundsFromPopup: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val bounds = anchorBounds
                val x = if (bounds == null) {
                    windowSize.width - popupContentSize.width - marginPx
                } else if (alignEnd) {
                    bounds.right.roundToInt() - popupContentSize.width
                } else {
                    bounds.left.roundToInt()
                }.coerceIn(marginPx, (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx))
                val top = bounds?.bottom?.roundToInt()?.plus(gapPx) ?: marginPx
                val y = if (top + popupContentSize.height <= windowSize.height - marginPx) {
                    top
                } else {
                    ((bounds?.top?.roundToInt() ?: windowSize.height) - gapPx - popupContentSize.height)
                        .coerceAtLeast(marginPx)
                }
                return IntOffset(x, y)
            }
        }
    }
    val transition = rememberTransition(visible, label = "agentDropdown")
    val scale by transition.animateFloat(
        transitionSpec = {
            if (false isTransitioningTo true) tween(200, easing = Motion.Standard)
            else tween(120, easing = Motion.QuickExit)
        },
        label = "agentDropdownScale",
        targetValueByState = { if (it) 1f else 0.92f },
    )
    val exitScale by transition.animateFloat(
        transitionSpec = {
            if (false isTransitioningTo true) tween(0)
            else tween(120, easing = Motion.QuickExit)
        },
        label = "agentDropdownExitScale",
        targetValueByState = { if (it) 1f else 0.96f },
    )
    val translateY by transition.animateFloat(
        transitionSpec = {
            if (false isTransitioningTo true) tween(200, easing = Motion.Standard)
            else tween(120, easing = Motion.QuickExit)
        },
        label = "agentDropdownTranslate",
        targetValueByState = { if (it) 0f else with(density) { -4.dp.toPx() } },
    )
    val exitTranslateY by transition.animateFloat(
        transitionSpec = {
            if (false isTransitioningTo true) tween(0)
            else tween(120, easing = Motion.QuickExit)
        },
        label = "agentDropdownExitTranslate",
        targetValueByState = { 0f },
    )
    val alpha by transition.animateFloat(
        transitionSpec = { tween(120, easing = LinearEasing) },
        label = "agentDropdownAlpha",
    ) { if (it) 1f else 0f }
    // Enter 从 .92 起；Exit 只回到 .96，二者不能用同一个末端 scale。
    val displayScale = if (visible.targetState) scale else exitScale

    Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Box(
            Modifier.graphicsLayer {
                this.alpha = alpha
                scaleX = displayScale
                scaleY = displayScale
                translationY = if (visible.targetState) translateY else exitTranslateY
                transformOrigin = TransformOrigin(if (alignEnd) 1f else 0f, 0f)
                clip = true
            },
        ) { content() }
    }
}

@Composable
private fun AgentPopupSurface(
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val c = LocalOrganic.current
    Box(
        modifier
            .shadow(12.dp, shape, clip = false)
            .clip(shape)
            .background(c.surface),
    ) { content() }
}

/**
 * 顶栏右侧的**模型选择区**:供应商名在上、当前模型名在下,右侧下拉箭头。
 *
 * 与最右的「⋮」是**两个独立交互入口**——模型切换不塞进更多菜单。
 *
 * 列表获取**复用设置页那一条链路**,不另造:同一支 `LlmClient.listModels`(GET
 * {baseUrl}/models)、同一套空 Key 拦截与失败文案;选中后走同一个
 * `setLlmProviders` 落库 ⇒ 改的是真实配置,不只是界面文字。
 */
@Composable
private fun AgentModelSelector(
    vm: MainViewModel,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
) {
    val c = LocalOrganic.current
    val active = vm.llmProviders.firstOrNull { it.key == vm.llmActiveProvider }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fetched by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val scope = rememberCoroutineScope()
    val pillWidthDp = with(LocalDensity.current) {
        anchor?.takeIf { it.isAttached }?.size?.width?.toDp() ?: 0.dp
    }
    // 面板宽度不再与胶囊严格一致：胶囊只有 ≤168dp，若面板同宽，长模型名
    // 全部截断成「sensenova-…」看不出彼此。面板下限 232dp，上限屏宽-32。
    val panelWidth = maxOf(if (pillWidthDp > 0.dp) pillWidthDp else 168.dp, 232.dp)
        .coerceAtMost(LocalConfiguration.current.screenWidthDp.dp - 32.dp)

    /** 拉取可用模型列表——与设置页 ProviderConfigCard.fetchModels 同一逻辑与文案。 */
    fun fetch() {
        val p = active ?: return
        if (p.apiKey.isBlank()) { error = "请先填 API Key"; return }
        loading = true; error = null
        fetched = true
        scope.launch {
            val list = LlmClient.listModels(p)
            loading = false
            if (list.isEmpty()) {
                // 不清空旧 models：失败可重试，且不能让用户丢失现有可选列表。
                error = if (models.isEmpty()) "获取失败，请检查 Key 和网络" else "获取失败，点此重试"
            } else {
                models = list
            }
        }
    }

    /** 选中即落库:重建列表交给 setLlmProviders(与设置页改模型同一条路径)。 */
    fun pick(m: String) {
        val p = active ?: return
        vm.setLlmProviders(vm.llmProviders.map { if (it.key == p.key) it.copy(model = m) else it })
        scope.launch {
            delay(120)
            onOpenChange(false)
        }
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = tween(200, easing = Motion.Standard),
        label = "agentModelChevron",
    )
    val refreshRotation = rememberInfiniteTransition(label = "agentModelRefresh").let { transition ->
        if (loading) {
            transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing)),
                label = "agentModelRefreshRotation",
            ).value
        } else 0f
    }
    Box {
        Row(
            Modifier
                .onGloballyPositioned { anchor = it }
                .widthIn(max = 168.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(c.surface)
                .graphicsLayer { alpha = if (vm.agentRunning) 0.5f else 1f }
                .clickable(enabled = !vm.agentRunning) {
                    onOpenChange(!open)
                    if (!open && !fetched && !loading) fetch()
                }
                .padding(start = 12.dp, end = 9.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(
                    active?.displayName?.takeIf { it.isNotBlank() }
                        ?: active?.let { if (it.key.startsWith("custom-")) defaultCustomName(it.key) else null }
                        ?: "未选择供应商",
                    style = body(9.5f, FontWeight.SemiBold, c.n500),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Crossfade(
                    targetState = active?.model?.takeIf { it.isNotBlank() } ?: "未选择模型",
                    animationSpec = tween(150),
                    label = "agentModelLabel",
                ) { model ->
                    Text(
                        model,
                        style = body(12.5f, FontWeight.ExtraBold, c.text),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            OIcon(
                Lucide.ChevronDown, 16.dp, c.text,
                Modifier.graphicsLayer { rotationZ = chevronRotation },
            )
        }
        AgentAnimatedPopup(
            open = open,
            onDismiss = { onOpenChange(false) },
            anchor = anchor,
            alignEnd = false,
        ) {
            AgentPopupSurface(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.width(panelWidth)
                    .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp),
            ) {
                Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().requiredHeight(44.dp).padding(start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("切换模型", style = body(13f, FontWeight.ExtraBold, c.text), modifier = Modifier.weight(1f))
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).clickable(enabled = !loading) { fetch() },
                            contentAlignment = Alignment.Center,
                        ) {
                            OIcon(
                                Lucide.RefreshCw, 20.dp, c.accent,
                                Modifier.graphicsLayer { rotationZ = refreshRotation },
                            )
                        }
                    }
                    Column(
                        Modifier.weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        if (loading && models.isEmpty()) {
                            Text(
                                "获取中…",
                                style = body(10.5f, FontWeight.Normal, c.n500),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                        if (error != null) {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !loading) { fetch() }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    error ?: "",
                                    style = body(12f, FontWeight.SemiBold, c.n600),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        for (m in models) {
                            AgentModelRow(
                                label = m,
                                active = active?.model == m,
                                onClick = { pick(m) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentModelRow(label: String, active: Boolean, onClick: () -> Unit) {
    val c = LocalOrganic.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) c.a200 else Color.Transparent)
            .clickable(onClick = onClick)
            .requiredHeight(44.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = body(
                15f,
                if (active) FontWeight.Bold else FontWeight.SemiBold,
                when {
                    active -> if (c.isDark) c.a800 else Color(0xFF5A2808)
                    c.isDark -> c.n700
                    else -> Color(0xFF5C4F3E)
                },
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (active) {
            Spacer(Modifier.width(12.dp))
            OIcon(
                Lucide.Check, 18.dp,
                if (c.isDark) c.a600 else Color(0xFFA85A25),
            )
        }
    }
}

/**
 * 顶栏最右的「⋮」:新建对话 / 历史记录 / 设置。
 * 三项都接**原有入口**(只是把三个圆钮收进来),业务行为一字未改——其中「新建对话」
 * 保留原先"对话进行中不可点"的约束。
 */
@Composable
private fun AgentMoreMenu(
    vm: MainViewModel,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
) {
    val c = LocalOrganic.current
    var anchor by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val rotation by animateFloatAsState(
        targetValue = if (open) 90f else 0f,
        animationSpec = tween(200, easing = Motion.Standard),
        label = "agentMoreRotation",
    )
    Box {
        Box(
            Modifier.size(38.dp).onGloballyPositioned { anchor = it }
                .clip(CircleShape).background(c.surface)
                .clickable { onOpenChange(!open) },
            contentAlignment = Alignment.Center,
        ) {
            OIcon(Lucide.MoreVertical, 18.dp, c.text, Modifier.graphicsLayer { rotationZ = rotation })
        }
        AgentAnimatedPopup(
            open = open,
            onDismiss = { onOpenChange(false) },
            anchor = anchor,
            alignEnd = true,
        ) {
            AgentPopupSurface(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.width(200.dp),
            ) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    MoreMenuRow(
                        Lucide.Plus, "新建对话",
                        enabled = !vm.agentRunning && vm.agentMessages.isNotEmpty(),
                    ) {
                        onOpenChange(false); vm.newAgentConversation()
                    }
                    MoreMenuRow(Lucide.History, "历史记录") {
                        onOpenChange(false); vm.agentHistoryOpen = true
                    }
                    MoreMenuRow(Lucide.Download, "导出调试记录", enabled = !vm.agentRunning && vm.agentMessages.isNotEmpty()) {
                        onOpenChange(false); vm.exportAgentDebugChat()
                    }
                    Box(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                            .height(1.dp).background(if (c.isDark) c.divider else Color(0xFFD2C2A6)),
                    )
                    MoreMenuRow(Lucide.Settings, "设置") {
                        onOpenChange(false); vm.openAgentSettings()
                    }
                }
            }
        }
    }
}

/** 更多菜单的一行：保留 48dp 点击高度；禁用只降到 40% 透明，不隐藏。 */
@Composable
private fun MoreMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = LocalOrganic.current
    Row(
        Modifier
            .fillMaxWidth()
            .requiredHeight(48.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OIcon(icon, 20.dp, c.text)
        Text(label, style = body(14f, FontWeight.SemiBold, c.text))
    }
}

@Composable
private fun ProviderConfigCard(
    provider: LlmProviderConfig,
    isActive: Boolean,
    onActivate: () -> Unit,
    onKeyChange: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onBaseUrlChange: ((String) -> Unit)?,
    /** v1.3.1: 仅自定义供应商可改显示名(chip 上的按钮文字随它变)。 */
    onNameChange: ((String) -> Unit)?,
    onDelete: (() -> Unit)?,
    tfColors: androidx.compose.material3.TextFieldColors,
) {
    val c = LocalOrganic.current
    val scope = rememberCoroutineScope()
    // 运行时拉取的模型列表 + 加载/错误态
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var loadingModels by remember { mutableStateOf(false) }
    var modelsError by remember { mutableStateOf<String?>(null) }
    var modelsMenuOpen by remember { mutableStateOf(false) }

    fun fetchModels() {
        if (provider.apiKey.isBlank()) { modelsError = "请先填 API Key"; return }
        loadingModels = true; modelsError = null
        scope.launch {
            val list = LlmClient.listModels(provider)
            loadingModels = false
            if (list.isEmpty()) modelsError = "获取失败,请检查 Key 和网络"
            else { models = list; modelsMenuOpen = true }
        }
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.bg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 头:激活切换 + 删除
        // v1.3.3: "设为当前"做成明显的实心描边按钮(非激活=橙描边橙字,激活=橙底白字),
        // 之前藏在角落不显眼。
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // v22: 未配置时按钮本来就禁用，但原来点了没反应、看不出禁用态 —— 补降透明度。
            val canActivate = provider.isConfigured
            val btnAlpha = if (canActivate) 1f else 0.45f
            Box(
                Modifier.clip(RoundedCornerShape(999.dp))
                    .then(
                        if (isActive) Modifier.background(c.accent.copy(alpha = btnAlpha))
                        else Modifier.border(width = 1.5.dp, color = c.accent.copy(alpha = btnAlpha), shape = RoundedCornerShape(999.dp)),
                    )
                    .clickable(enabled = canActivate) { onActivate() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (isActive) "✓ 当前使用" else "使用该源",
                    style = body(12f, FontWeight.Bold,
                        (if (isActive) androidx.compose.ui.graphics.Color.White else c.accent).copy(alpha = btnAlpha)),
                )
            }
            Spacer(Modifier.weight(1f))
            if (!provider.isConfigured) {
                Text("未配置", style = body(10f, FontWeight.Normal, c.n500))
            }
            if (onDelete != null) {
                // v22: 删除是破坏性操作 —— 原来一个 28dp 图标紧贴"未配置"文字、点了直接删，
                // 极易误触且不可撤销。这里留出间距 + 二次确认。
                var confirmDelete by remember { mutableStateOf(false) }
                Spacer(Modifier.size(8.dp))
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(c.surface)
                        .clickable { confirmDelete = true },
                    contentAlignment = Alignment.Center,
                ) { OIcon(Lucide.Trash, 14.dp, c.n500) }
                if (confirmDelete) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { confirmDelete = false },
                        containerColor = c.surface,
                        title = {
                        Text("删除「${provider.displayName.ifBlank { defaultCustomName(provider.key) }}」？", style = body(15f, FontWeight.ExtraBold, c.text))
                        },
                        text = {
                            Text(
                                "该供应商的 API Key 与模型设置会一并删除，不可撤销。",
                                style = body(12.5f, FontWeight.Normal, c.n600),
                            )
                        },
                        confirmButton = {
                            com.shiyin.music.ui.components.DialogActionsRow(
                                listOf(
                                    com.shiyin.music.ui.components.DialogAction("取消") { confirmDelete = false },
                                    com.shiyin.music.ui.components.DialogAction("删除", emphasized = true) {
                                        confirmDelete = false
                                        onDelete()
                                    },
                                )
                            )
                        },
                    )
                }
            }
        }
        // v1.3.1: 自定义供应商显示名(点 chip 展开的就是它,允许起好认的名字如"公司代理")。
        if (onNameChange != null) {
            OutlinedTextField(
                value = provider.displayName,
                onValueChange = onNameChange,
                label = { Text("名称", style = body(12f, FontWeight.Normal, c.n600)) },
                placeholder = {
                    Text(
                        if (provider.key.startsWith("custom-")) defaultCustomName(provider.key) else "",
                        style = body(14f, FontWeight.Normal, c.n500),
                    )
                },
                singleLine = true, modifier = Modifier.fillMaxWidth(), colors = tfColors,
            )
        }
        // v1.3.1: API Key 密文保管(•••• 遮蔽 + 眼睛切换),与 Tavily Key 同一组件。
        PasswordField(
            value = provider.apiKey, onValueChange = onKeyChange,
            label = "API Key", placeholder = "sk-...",
        )
        if (onBaseUrlChange != null) {
            OutlinedTextField(
                value = provider.baseUrl,
                onValueChange = onBaseUrlChange,
                label = { Text("官网链接 (baseUrl, 含 /v1)", style = body(12f, FontWeight.Normal, c.n600)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(), colors = tfColors,
            )
        }
        // 模型下拉:点击触发 GET /models 拉取,成功后弹出菜单选择;也支持手输。
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = provider.model,
                onValueChange = onModelChange,
                label = { Text("模型", style = body(12f, FontWeight.Normal, c.n600)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = tfColors,
            )
            Box {
                Box(
                    Modifier.padding(start = 8.dp).size(42.dp).clip(CircleShape).background(c.surface)
                        .clickable { fetchModels() },
                    contentAlignment = Alignment.Center,
                ) { OIcon(Lucide.RefreshCw, 16.dp, c.accent) }
                // v1.3.6c: 菜单底色跟主题(M3 默认是浅色 surface,dark 模式下白得刺眼)
                androidx.compose.material3.DropdownMenu(
                    modelsMenuOpen, { modelsMenuOpen = false },
                    containerColor = c.surface,
                ) {
                    for (m in models) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(m, style = body(12f, FontWeight.Normal, c.text)) },
                            onClick = { onModelChange(m); modelsMenuOpen = false },
                        )
                    }
                }
            }
        }
        if (loadingModels) Text("获取中…", style = body(10f, FontWeight.Normal, c.n500))
        if (modelsError != null) Text(modelsError!!, style = body(10f, FontWeight.Normal, c.n500))
    }
}

@Composable
private fun AgentBubble(
    msg: MainViewModel.AgentMessage,
    vm: MainViewModel,
    isLast: Boolean = false,
    index: Int = -1,
    onFinalContentReady: ((Boolean) -> Unit)? = null,
) {
    val c = LocalOrganic.current
    val isUser = msg.role == "user"
    // 一次性入场标记:播过就置位——LazyColumn 回收重组后不再重播,历史消息保持静止。
    var entrancePlayed by rememberSaveable { mutableStateOf(false) }
    val playEntrance = msg.animateEntrance && !entrancePlayed
    // v1.3.5: 点击用户消息 → 装回输入框改写重发(历史保留,不删对话——旧版 rewind
    // 删对话,用户点一下气泡"整段消失")。
    val keyboard = LocalSoftwareKeyboardController.current
    // v1.3.3: 去掉气泡入场动画——LazyColumn 滑动回收后重进会重播展开动画,气泡以
    // 0 高度出现再撑开,与相邻气泡视觉重叠("叠在一起");改为静态渲染,尺寸恒定。
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        // v1.3.5: 步骤面板回到气泡内(底部固定任务清单组件已撤——定调:状态
        // 跟着对话走,聊天流里逐行看;清单概念是给"开发过程"看的,不是 app UI)。
        // v1.3.9(选项2): 动态 Logo 是状态记录的前缀——同一时刻只出现在一处：
        // 有步骤在执行(TOOL/SEARCH)时归步骤块,否则归思考块(THINKING)。
        val stepsLive = !isUser && msg.steps?.isNotEmpty() == true &&
            vm.agentRunning && isLast && msg.text.isBlank()
        // v1.3.11:记忆运行状态只挂在最新一条 Agent 消息下(与落款 Logo 同一约定:发下一条就换地方)。
        // **一轮最多一行**:相位在同一条上更新(MemoryTraceFlow.uiRows 保证),不并列显示历史状态。
        val memTrace = if (!isUser && isLast) vm.agentMemoryTrace else null
        // 有过程流时,记忆状态并入流程的第一步(同一左基线、同一折叠);
        // 没有过程流(纯对话轮)才独立成行。
        if (memTrace != null && msg.processHistory.isEmpty()) {
            Column(Modifier.padding(bottom = 2.dp).widthIn(max = 320.dp)) {
                MemoryTraceRow(memTrace, c)
            }
        }
        if (!isUser && msg.steps?.isNotEmpty() == true && msg.processHistory.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (stepsLive) {
                    AgentLogoThinking(size = 54.dp, speedMultiplier = 2f)
                    Spacer(Modifier.width(8.dp))
                }
                Column(Modifier.padding(bottom = 2.dp).widthIn(max = 320.dp)) {
                    // v1.4.0: 按语义排序后再渲染——「思考」在上、「联网搜索」在下。
                    // 底层 steps 是**按加入顺序**追加的，搜索往往先于思考被 upsert，
                    // 不排序就会出现"搜索在上、思考在下"（真机实测反馈）。
                    for (s in msg.steps.sortedBy { stepOrder(it.id) }) StepRow(s, c)
                }
            }
        }
        if (!isUser && msg.processHistory.isNotEmpty() && (msg.text.isBlank() || playEntrance)) {
            val last = msg.processHistory.lastOrNull()
            val title = when {
                msg.lyrics != null -> "查找并写入《${msg.lyrics.title}》歌词"
                last?.label?.isNotBlank() == true -> last.label
                else -> "理解你的需求"
            }
            AgentProcessFlow(
                history = msg.processHistory,
                live = vm.agentRunning && isLast,
                liveThinking = msg.thinking,
                liveThinkingMs = msg.thinkingMs,
                defaultCollapsed = vm.agentThinkingCollapsed,
                showDetails = msg.text.isBlank(),
                animateEntrance = playEntrance,
                title = title,
                memoryTrace = memTrace,
                onOpenUrl = vm::openExternalUrl,
            )
        }
        if (!isUser && !msg.thinking.isNullOrBlank() && msg.text.isBlank() && msg.processHistory.isEmpty()) {
            ThinkingBlock(
                msg.thinking,
                // live = 这一轮**真的还在跑**。只看 text.isBlank 会把"轮次已结束但正文
                // 没写出来"的残留消息永远渲染成思考中——秒表自增一小时(真机实测)。
                live = msg.text.isBlank() && vm.agentRunning && isLast,
                thinkingMs = msg.thinkingMs,
                showLogo = !stepsLive,
                // v1.3.12:设置里可要求"思考过程默认收起"
                defaultCollapsed = vm.agentThinkingCollapsed,
            )
        }
        if (msg.text.isNotBlank() || msg.attachments.isNotEmpty()) {
            if (isUser) {
                AgentUserMessage(
                    msg = msg,
                    enabled = !vm.agentRunning,
                    onEdit = {
                        vm.prepareAgentMessageEdit(index)
                        keyboard?.show()
                    },
                )
            } else {
                // v1.3.9: 顺序修正(定调)——**思考链在上、最终输出在下**。
                // 之前是 [已思考] → [正文] → [查看执行过程],正文被夹在中间;
                // 现在:先思考块(已思考 / 查看执行过程 + 展开记录),再正文。
                val showProcessHistory = msg.processHistory.isNotEmpty() && !playEntrance
                if (showProcessHistory) {
                    val last = msg.processHistory.lastOrNull()
                    val title = when {
                        msg.lyrics != null -> "查找并写入《${msg.lyrics.title}》歌词"
                        last?.label?.isNotBlank() == true -> last.label
                        else -> "理解你的需求"
                    }
                    AgentProcessFlow(
                        history = msg.processHistory,
                        live = false,
                        liveThinking = msg.thinking,
                        liveThinkingMs = msg.thinkingMs,
                        defaultCollapsed = vm.agentThinkingCollapsed,
                        showDetails = false,
                        animateEntrance = false,
                        title = title,
                        memoryTrace = memTrace,
                        onOpenUrl = vm::openExternalUrl,
                    )
                }

                // v1.3.8: Agent 回复内容(最终输出——在思考链之下)
                // v1.3.13:打字机还在吐字时**不算完成** —— 否则【复制】【重试】与署名 Logo
                // 会在正文还没吐完时就冒出来(真机实测)。打字机与 agentRunning 是解耦的
                // (见 AgentReplyText 的 v1.3.9 注释),所以这里必须单独听它是否还在打字。
                var typingNow by remember { mutableStateOf(false) }
                val replyState = remember { MutableTransitionState(!playEntrance) }
                LaunchedEffect(playEntrance) {
                    if (playEntrance) {
                        delay(550)
                        replyState.targetState = true
                        // 等过程区收起动画(550ms 停顿 + 420ms 收起)走完再标记播完——
                        // 提前标记会把进行中的过程流换成静态实例,收起动画被切断。
                        delay(470)
                        entrancePlayed = true
                    }
                }
                AnimatedVisibility(
                    visibleState = replyState,
                    enter = fadeIn(tween(450)) + androidx.compose.animation.slideInVertically(
                        animationSpec = tween(450, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                        initialOffsetY = { 30 },
                    ),
                ) {
                    AgentReplyText(
                        msg.text,
                        streaming = vm.agentRunning && isLast && !isUser && !playEntrance,
                        isLast = isLast,
                        onTypingChanged = { typingNow = it },
                        lyrics = msg.lyrics?.takeIf { it.success && it.savedText.isNotBlank() },
                    )
                }

                // 最终答案仍在输出：动态 LOGO 位于正文下方，随文字增长自然下移。
                // 模型结束且逐字输出追平后，才切换成静态署名；思考阶段绝不提前署名。
                val isExecuting = (vm.agentRunning && isLast) || (isLast && typingNow)
                val hasContent = msg.text.isNotBlank()
                val finalReady = hasContent && !isExecuting && replyState.isIdle && replyState.currentState
                LaunchedEffect(finalReady) { onFinalContentReady?.invoke(finalReady) }

                when {
                    isExecuting && hasContent -> {
                        AgentLogoThinking(
                            size = 60.dp,
                            speedMultiplier = 2f,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    // 每条回复都保留相同的操作行；两个图标使用同尺寸触控框与视觉边界。
                    hasContent -> {
                        Column {
                            Row(
                                Modifier.padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                                // 30→36dp:复制/重试是高频操作,30dp 触控目标偏小。
                                Box(
                                    Modifier.size(36.dp).clip(CircleShape)
                                        .clickable {
                                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(msg.text))
                                            vm.showToast("已复制", null)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    // Copy 图形的有效笔画中心略靠上；下移 1dp 与 RefreshCw 对齐。
                                    OIcon(Lucide.Copy, 18.dp, c.n500, Modifier.offset(y = 1.dp))
                                }
                                Box(
                                    Modifier.size(36.dp).clip(CircleShape)
                                        .clickable(enabled = !vm.agentRunning) { vm.retryAgentMessage(index) },
                                    contentAlignment = Alignment.Center,
                                ) { OIcon(Lucide.RefreshCw, 18.dp, c.n500) }
                            }
                            if (isLast) {
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(agentBrandRes(c.isDark)),
                                    contentDescription = null,
                                    // v1.3.15: 44→60dp(署名标偏小),并**贴近上方操作栏**
                                    // (6→2dp:实测反馈署名离复制/重试太远)。与生成中的静止标
                                    // 同尺寸,署名出现时不再有大小跳变。
                                    // drawable 已按裁剪视口重生成,盒子多大图案就多大。
                                    // 左缘与消息列对齐(x=0);思考中胶囊的 Logo 也对齐到这里。
                                    modifier = Modifier.padding(top = 2.dp).size(60.dp),
                                )
                            }
                        }
                    }
                    // THINKING/TOOL 状态：无内容但执行中（由占位气泡/步骤面板处理，这里不显示）
                }
            }
        } else if (!isUser && msg.steps.isNullOrEmpty() && msg.thinking.isNullOrBlank() &&
            // v1.3.11:记忆状态**进行中**时不再叠通用占位气泡——光流那行本身就是加载指示,
            // 两个动画同时出现会互相打架(与"同一时刻只一处动态 Logo"同一条规矩)。
            // 终态(已保存/未找到)则允许与"思考中"并存:一个说记忆的结局,一个说还在生成。
            vm.agentMemoryTrace?.running != true &&
            // 有过程流时呼吸圆点就是加载指示,不再叠"思考中"气泡;轮次结束后
            // 空正文的残留消息也不许永远显示"思考中 · Ns"(真机实测秒表自增不停)。
            msg.processHistory.isEmpty() &&
            vm.agentRunning && isLast
        ) {
            // v1.3.9: 占位气泡（THINKING 进入态：思考链尚未流回之前）
            // 动态 Logo 40dp + "思考中 · Xs"(随实际耗时增长的计时器，规格要求)。
            val c2 = c
            var elapsedSec by remember { mutableStateOf(0) }
            LaunchedEffect(Unit) {
                while (true) { kotlinx.coroutines.delay(1000); elapsedSec++ }
            }
            Row(
                Modifier
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c2.bg)
                    // v1.3.9: start=0——Logo 左缘对齐到消息列(与署名 Logo 同一垂直线),
                    // 定调"加载 Logo 对齐署名 Logo 的位置"。
                    .padding(start = 0.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // v1.3.15: 尺寸 40→60dp、速度与"执行中"统一为 2x(实测反馈:刚发命令时的
                // 思考中比执行中**慢一半**,同一个 Logo 前后换了节奏。原因就是这处用默认 1f、
                // 步骤面板那处传 2f,文件里的注释还写着"平时 1f"—— 视觉上就是两档速度)。
                // 与 ThinkingBlock 内的 Logo 始终保持同尺寸、同速:占位气泡到思考块的切换
                // 不应有任何大小/速度跳变。
                AgentLogoThinking(size = 54.dp, speedMultiplier = 2f)
                Text(
                    // v1.3.9: Kotlin 字符串模板——"$elapsedSec" 后接中文须 ${} 包住变量名。
                    "思考中 · ${elapsedSec}s",
                    style = body(12f, FontWeight.Bold, c2.n600),
                )
            }
        }
        // v1.3.5: 消息级"本次 N tokens"删除(定调:用量不在对话里报,统计曲线
        // 挪到 Agent 设置页)。
    }
}

/**
 * v1.3.3: 思考链块(按用户设计规格三态)——放回复上方,先思考后说话。
 *  live 态: 胶囊显示 reasoning 尾部字幕(新内容右侧滑入感) + 呼吸圆点(40%-90%,
 *           1.5-2s ease-in-out 循环),不是通用 loading 圈。
 *  完成态: 折叠为"已思考 X 秒"(耗时本身有信息量),高度收缩 200-250ms ease-out。
 *  展开态: reasoning 按语义分段(转折词分段),段落间细分隔线,expandVertically
 *          200ms FastOutSlowIn。v1.3.4: live 期间也可点开(边思考边看,定调
 *          "点击之后它就展开了"才是正常产品逻辑,不再等完成才给点)。
 *  卡住降级: live 超过 9s 无新内容(由外部不再更新触发不了,内部用 LaunchedEffect
 *          监测 thinking 文本静止时长)→ 文案切"仍在思考…"。
 */
/**
 * v1.3.9: 思考中秒表（规格：THINKING 状态文字 =「思考中 · Ns」，随实际耗时增长）。
 * 自计时——挂上就每秒自增，不依赖外部传值。
 */
@Composable
private fun AgentElapseText(running: Boolean, cText: androidx.compose.ui.graphics.Color) {
    var sec by remember { mutableStateOf(0) }
    if (running) {
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(1000)
                sec++
            }
        }
    }
    Text(
        "思考中（用时 ${sec} 秒）",
        style = body(12f, FontWeight.Bold, cText),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ThinkingBlock(
    thinking: String,
    live: Boolean,
    thinkingMs: Long = 0L,
    /** v1.3.9: 动态 Logo 是否归本块显示（TOOL 阶段的步骤块已占用时为 false，避免两个动画同时出现）。 */
    showLogo: Boolean = true,
    /** v1.3.12:设置「思考过程默认收起」——开了就不再自动摊开(仍可手点展开)。 */
    defaultCollapsed: Boolean = false,
    /** 新过程流内不带底色框；旧的独立思考块保留原样式。 */
    frameless: Boolean = false,
) {
    val c = LocalOrganic.current
    // v1.3.5: live 态默认展开(定调:思考中就摊开看,像 ChatGPT 的 reasoning
    // 流);回复出来(live=false)自动折叠成"已思考 X 秒"。用户手动点开/收起过
    // (manualToggle)就尊重手选,不再自动切。
    // v1.3.12:设置里可改为"默认收起"(defaultCollapsed)——那时连 live 也不自动摊开。
    var expanded by remember { mutableStateOf(live && !defaultCollapsed) }
    var manualToggle by remember { mutableStateOf(false) }
    LaunchedEffect(live) {
        if (!manualToggle) expanded = live && !defaultCollapsed
    }
    // live 态:最近一次 thinking 变化的时间——静止超 9s 显示"仍在思考…"
    var stalled by remember { mutableStateOf(false) }
    if (live) {
        LaunchedEffect(thinking) {
            stalled = false
            kotlinx.coroutines.delay(9000)
            stalled = true
        }
    }
    Column(Modifier.widthIn(max = 320.dp)) {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .then(if (frameless) Modifier else Modifier.background(c.bg))
                .clickable {
                    manualToggle = true
                    expanded = !expanded
                }
                // v1.3.9: start=0——live 态 Logo 左缘对齐消息列(与署名 Logo 同线)。
                .padding(start = 0.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // v1.3.9: live 态用动态品牌标志替换呼吸圆点（规格：THINKING = 动态 Logo +
            // 实际耗时计时）；右侧加「思考中 · Ns」秒表。
            if (live) {
                if (showLogo) com.shiyin.music.ui.components.AgentLogoThinking(size = 54.dp, speedMultiplier = 2f)
                AgentElapseText(running = true, cText = c.n600)
            } else {
                Text(
                    "已思考（用时 ${(thinkingMs / 1000).coerceAtLeast(1)} 秒）",
                    style = body(12f, FontWeight.Bold, c.n600),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            // v1.3.4: live 也给展开箭头(方向随展开态),提示可点。
            OIcon(if (expanded) Lucide.ChevronUp else Lucide.ChevronDown, 12.dp, c.n600)
        }
        // 展开态(P6):叙述性文字保持**连续段落**,不做项目符号、不按转折词切断。
        androidx.compose.animation.AnimatedVisibility(
            visible = expanded,
            enter = androidx.compose.animation.expandVertically(
                animationSpec = tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            ) + androidx.compose.animation.fadeIn(tween(200)),
            exit = androidx.compose.animation.shrinkVertically(
                animationSpec = tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            ) + androidx.compose.animation.fadeOut(tween(150)),
        ) {
            // v1.3.12 真机 bug:思考正文原来是个**不设限的 Text** —— 越写越长,长到超出屏幕
            // 之后就"卡住"了,新内容落在看不见的地方(用户:"并没有像成熟产品一样旧文向上,
            // 露出新的思考内容")。现在:限高 168dp + 自己滚 + **内容变长就把视口钉到底部**
            // (旧文向上、新文始终露出),与 Claude / DeepSeek 的阅读方式一致。
            val thinkScroll = rememberScrollState()
            androidx.compose.runtime.LaunchedEffect(live) {
                androidx.compose.runtime.snapshotFlow { thinkScroll.maxValue }
                    .collect { max ->
                        // 只在进行中跟随:用户往上翻看历史时不要抢他的位置
                        if (live && max > 0) thinkScroll.scrollTo(max)
                    }
            }
            Box(
                Modifier
                    .padding(top = 4.dp, start = 19.dp, end = 10.dp, bottom = 4.dp)
                    .heightIn(max = 168.dp)
                    .verticalScroll(thinkScroll),
            ) {
                Text(
                    thinking,
                    style = body(11.5f, FontWeight.Normal, c.n500).copy(lineHeight = 17.sp),
                )
            }
        }
    }
}

/** 真实过程流：顶部状态点与所有动作图标共享同一左基线，不套外框。 */
@Composable
private fun AgentProcessFlow(
    history: List<MainViewModel.ProcessStep>,
    live: Boolean,
    liveThinking: String?,
    liveThinkingMs: Long,
    defaultCollapsed: Boolean,
    showDetails: Boolean = true,
    animateEntrance: Boolean = false,
    title: String = "理解你的需求",
    /** 记忆状态并入流程的第一步(同一左基线/同一结构),不再单独散在流程上方。 */
    memoryTrace: com.shiyin.music.data.memory.MemoryTrace? = null,
    onOpenUrl: (String) -> Unit = {},
) {
    val c = LocalOrganic.current
    // 摘要标题 = 当前任务 + 思考耗时(「写入歌词 · 已思考 2.4 秒」风格);
    // 进行中不追加(呼吸圆点已表达"在跑","已思考"是完成态措辞)。
    // 整轮耗时为空时退用过程记录里思考步骤的实际耗时;两者都没有就不显示(不编造)。
    val thinkMs = liveThinkingMs.takeIf { it > 0 }
        ?: history.filter { it.type == "thinking" }.sumOf { it.durationMs }
    val shownTitle = if (!live && thinkMs > 0) {
        val seconds = "%.1f".format(thinkMs / 1000f)
        if (title == "已思考" || title == "思考过程") "执行过程"
        else "$title · 已思考 $seconds 秒"
    } else {
        title
    }
    // 手动展开/收起优先:null=跟随自动(进行中展开、完成停顿后收起);一旦用户点过,
    // 以用户选择为准,立即响应——不能再走 550ms 的自动延迟。
    var manualOverride by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val detailsVisible = manualOverride ?: showDetails
    Column(Modifier.padding(bottom = 2.dp).widthIn(max = 320.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { manualOverride = !(manualOverride ?: showDetails) },
        ) {
            ProcessFlowDot(live)
            Text(
                shownTitle,
                style = body(12f, FontWeight.Medium, c.n600),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        val detailsState = remember {
            MutableTransitionState(!animateEntrance || showDetails)
        }
        // 自动收起只发生一次:完成入场(animateEntrance)且正文落钉后,停顿 550ms 再收。
        LaunchedEffect(animateEntrance) {
            if (animateEntrance && !showDetails) {
                delay(550)
                if (manualOverride == null) detailsState.targetState = false
            }
        }
        LaunchedEffect(detailsVisible) {
            if (!animateEntrance || manualOverride != null) {
                detailsState.targetState = detailsVisible
            }
        }
        AnimatedVisibility(
            visibleState = detailsState,
            enter = expandVertically(tween(420)) + fadeIn(tween(300)),
            exit = shrinkVertically(tween(420)) + fadeOut(tween(280)),
        ) {
            Column {
                if (memoryTrace != null) MemoryTraceRow(memoryTrace, c)
                if (live && !liveThinking.isNullOrBlank()) {
                    ProcessRecordRow(
                        MainViewModel.ProcessStep(
                            type = "thinking", label = "思考过程", durationMs = liveThinkingMs,
                            status = "RUNNING", detail = liveThinking,
                        ),
                        c, onOpenUrl,
                    )
                }
                history.forEach { step -> ProcessRecordRow(step, c, onOpenUrl) }
            }
        }
    }
}

@Composable
private fun ProcessFlowDot(live: Boolean) {
    val c = LocalOrganic.current
    val sage = if (c.isDark) Color(0xFF9CAD94) else Color(0xFF6B8269)
    if (!live) {
        Box(Modifier.size(13.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(sage))
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "processPulse")
    val alpha by transition.animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "processPulseAlpha",
    )
    val scale by transition.animateFloat(
        0.8f, 1.15f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "processPulseScale",
    )
    Box(Modifier.size(13.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(7.dp).graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale }
            .clip(CircleShape).background(c.accent))
    }
}

@Composable
private fun SavedLyricsPreview(lyrics: AgentEngine.LyricsImportOutcome) {
    val c = LocalOrganic.current
    var expanded by rememberSaveable(lyrics.mediaId, lyrics.savedText) { mutableStateOf(false) }
    val arrow by animateFloatAsState(if (expanded) 180f else 0f, tween(300), label = "lyricsArrow")
    val lines = remember(lyrics.savedText) {
        runCatching { com.shiyin.music.data.lyrics.LrcParser.parse(lyrics.savedText).lines.map { it.text } }
            .getOrElse { lyrics.savedText.lines() }
    }
    val collapsedCount = 5
    val lineStyle = body(12.5f, FontWeight.Normal, c.text).copy(lineHeight = 17.sp)
    // 箭头叠在容器右下角(不占整行高度,省出的纵向空间多显示一行歌词);
    // 最底行文字右侧让出 40dp,不与箭头重叠。前 5 行两种状态都常驻,展开只追加
    // 其余行——高度动画全程无内容跳变。
    Box(
        Modifier
            .padding(top = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (c.isDark) c.bg else Color(0xFFF2EAD8)),
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)) {
            Text(
                lyrics.title,
                style = body(12.5f, FontWeight.Bold, c.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            lines.take(collapsedCount).forEachIndexed { i, line ->
                Text(
                    line,
                    style = lineStyle,
                    maxLines = if (expanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (i == lines.take(collapsedCount).lastIndex &&
                        (!expanded || lines.size <= collapsedCount)
                    ) {
                        Modifier.padding(end = 40.dp)
                    } else {
                        Modifier
                    },
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(360)) + fadeIn(tween(300)),
                exit = shrinkVertically(tween(360)) + fadeOut(tween(240)),
            ) {
                Column {
                    lines.drop(collapsedCount).forEachIndexed { i, line ->
                        Text(
                            line,
                            style = lineStyle,
                            modifier = if (i == lines.drop(collapsedCount).lastIndex) {
                                Modifier.padding(end = 40.dp)
                            } else {
                                Modifier
                            },
                        )
                    }
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .size(40.dp)
                .clip(CircleShape)
                .clickable { expanded = !expanded }
                .semantics { contentDescription = if (expanded) "收起歌词" else "展开歌词" },
            contentAlignment = Alignment.Center,
        ) {
            OIcon(
                Lucide.ChevronDown, 18.dp, c.n600,
                modifier = Modifier.graphicsLayer { rotationZ = arrow },
            )
        }
    }
}

/** v1.3.3: Agent 回复文本——流式已由 VM 逐段写入 msg.text,这里不再本地模拟打字机;
 *  尾部光标(▍)随文本存在,流完自然消失。
 * v1.3.5: 真逐字打字机——VM 侧 onContent 是全量串,一整段一整段跳(实测反馈"像
 * 一段动画渲染出来,不是一个字一个字吐")。这里维护显示游标:每 ~30ms 吐 1-2
 * 个字符平滑追赶全量文本;流结束时一次性追平(不拖泥带水)。CJK 与拉丁都按
 * 字符数推进(视觉节奏一致性够用)。
 */
@Composable
private fun AgentReplyText(
    text: String,
    streaming: Boolean,
    isLast: Boolean,
    /** v1.3.13:打字机是否还在吐字 —— 气泡据此把"操作栏 / 署名 Logo"推迟到真正完成。 */
    onTypingChanged: (Boolean) -> Unit = {},
    lyrics: AgentEngine.LyricsImportOutcome? = null,
) {
    val c = LocalOrganic.current
    // v1.3.9 打字机修复(真机实测"最终回答瞬间输出"):技能类回复的正文是**一次性**
    // 写入的,`agentRunning` 几乎立刻翻 false——只按 streaming 判断,动画还没跑就已结束。
    // 现在:首帧决定起点(流式中从 0 开始;历史消息直接整段),末条消息**持续跑到追平**
    // 为止(与 agentRunning 解耦),不再中途被"瞬间补全"截断。
    var shownCount by remember { mutableStateOf(if (streaming) 0 else text.length) }
    LaunchedEffect(text, isLast) {
        if (!isLast) {
            shownCount = text.length
            onTypingChanged(false)
            return@LaunchedEffect
        }
        if (shownCount >= text.length) {
            // 已经追平(或本来就没有要吐的字)→ 空闲
            onTypingChanged(false)
            return@LaunchedEffect
        }
        onTypingChanged(true)
        val breaker = java.text.BreakIterator.getCharacterInstance()
        breaker.setText(text)
        while (shownCount < text.length) {
            val next = breaker.following(shownCount)
            if (next == java.text.BreakIterator.DONE) break
            shownCount = next
            kotlinx.coroutines.delay(45)
        }
        onTypingChanged(false)
    }
    val shown = text.take(shownCount)

    // v1.5.0 末(2026-10-24): markdown 渲染收口到全 App 唯一出口 MarkdownLiteText。
    // 此前这里是一套私有 parseMarkdown(只有行内三种格式),块级记号(##、-、```)
    // 全部原样露出 —— 需求复报「拾光回复没有正常渲染 markdown」就是它。
    // 字号/行高按原气泡观感(13.5sp/20sp);未闭合记号由 MarkdownLite.spans 保持原样,
    // 打字机流式吐字不会闪烁。

    Box(
        Modifier
            .widthIn(max = 320.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (c.isDark) c.surface else Color(0xFFE7DEC8))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Column {
            com.shiyin.music.ui.components.MarkdownLiteText(
                shown,
                textColor = c.text,
                baseSize = 13.5f,
                baseLineHeight = 20f,
                monoBackground = null,
            )
            if (lyrics != null && shownCount >= text.length) {
                SavedLyricsPreview(lyrics)
            }
        }
    }
}

// ── v1.3.13: 空态欢迎语(打字机) ──────────────────────────────────────────────
/**
 * 欢迎语文案池。调性:她是**陪你听歌的人**,不是客服。
 *
 * 不写"有什么我能帮你的"(通用助手腔)、不列功能清单、不催输入;
 * 也**不替用户安排下一步**("慢慢挑""不着急"那类预设动作的说法一律弃用)。
 * 排版硬约束(需求要求):**每行都短到能独占一行**,否则窄屏上第二行会被挤成一两个字;
 * 颜文字只出现在行尾、且整组跟着这一行(靠显式分行 + softWrap=false 保证不被拆开),
 * 取值来自 [com.shiyin.music.data.ai.KaomojiPolicy] 的同一份清单(UI 与模型输出不许漂移),
 * 只在情绪点略高的两条用;不用也不是缺陷——不写死有或无。
 */
private val AGENT_GREETINGS: List<List<String>> = listOf(
    // ── 一行(短) ──
    listOf("今天想听点什么？"),
    listOf("唱片都在架上。"),
    listOf("嗯，我在。 (｡・ω・｡)"),
    listOf("今晚想听哪一张？ ( ´ ▽ ` )"),
    // ── 两行(长) ──
    listOf("要不要听点什么？", "你决定，我播放。"),
    listOf("要不要一起，", "把这张专辑从头听到尾？"),
    listOf("音乐都整理好了", "想听歌，还是随便聊聊？"),
    listOf("架上的唱片都整理好了。", "想从哪一张开始？"),
    listOf("你想找的那首，", "也许就躺在架上第三排。"),
    listOf("有想听的专辑吗？", "没有的话，我挑一张。"),
    listOf("今天想听抒情一点的，", "还是想听燥一点的？"),
    listOf("听歌，还是聊聊天？", "我都在这儿。"),
)

/** 欢迎语候选字号：从大到小试，取每一行都能独占一行的最大值。 */
private val GREETING_SIZES = listOf(24, 22, 20, 18, 16)

private const val GREETING_BASE_DELAY_MS = 45L

/** 首字延迟:静默这一段正是"她在想"的来源(参考 Claude / ChatGPT 官网的节奏)。 */
private const val GREETING_INITIAL_DELAY_MS = 400L

/** 末尾做渐入的字素数——再大就整段淡入、失去逐字感。 */
private const val GREETING_ALPHA_RAMP = 4

private val GREETING_PAUSE_STRONG = setOf("。", "！", "？", "…", "!", "?", "\n")
private val GREETING_PAUSE_WEAK = setOf("，", "、", "；", "：", ",", ";", ":")

/**
 * 行尾"悬挂"的全角标点：这些字符的墨迹只占右半格，排版步进却是整格。
 * 居中时按半格计算，视觉上才是正的（等价于负外边距）。半角标点〔假名颜文字常用〕不在此列。
 */
private val GREETING_TRAILING_PUNCT = setOf('。', '，', '、', '；', '：', '！', '？')

/** 标点停顿:弱标点约 4 倍字速(换气),强标点/换行约 7 倍(一句说完)。 */
private fun greetingPauseAfter(grapheme: String): Long = when (grapheme) {
    in GREETING_PAUSE_STRONG -> 320L
    in GREETING_PAUSE_WEAK -> 190L
    else -> GREETING_BASE_DELAY_MS
}

/**
 * 11 月 22 日前的打字机排版：只用一个普通字符串的多行 Text 显示已播放前缀。
 * 文本框按完整最长行量宽并由容器居中；每行也在屏幕中轴上居中。
 * 会话状态保证重进后整段常显，不重播。
 */
@Composable
private fun TypewriterGreeting(
    lines: List<String>,
    played: Boolean,
    onPlayed: () -> Unit,
    initialDelayMs: Long = GREETING_INITIAL_DELAY_MS,
) {
    val c = LocalOrganic.current
    val full = remember(lines) { lines.joinToString("\n") }
    var shown by rememberSaveable(full) { mutableIntStateOf(if (played) full.length else 0) }
    var skip by remember { mutableStateOf(false) }

    LaunchedEffect(full, played) {
        if (played || shown >= full.length) {
            shown = full.length
            onPlayed()
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(initialDelayMs)
        val breaker = java.text.BreakIterator.getCharacterInstance()
        breaker.setText(full)
        var i = 0
        while (i < full.length) {
            if (skip) break
            val next = breaker.following(i)
            if (next == java.text.BreakIterator.DONE) break
            val emitted = full.substring(i, next)
            i = next
            shown = i
            kotlinx.coroutines.delay(greetingPauseAfter(emitted))
        }
        shown = full.length
        onPlayed()
    }

    val shownText = full.take(shown)

    Column(
        Modifier.fillMaxWidth().clickableNoRipple { skip = true },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val measurer = rememberTextMeasurer()
            val availPx = with(LocalDensity.current) { maxWidth.toPx() }
            val probe = heading(GREETING_SIZES.first())
            val size = remember(lines, availPx, probe) {
                GREETING_SIZES.firstOrNull { s ->
                    val style = probe.copy(fontSize = s.sp)
                    lines.all { line ->
                        measurer.measure(AnnotatedString(line), style = style)
                            .size.width.toFloat() <= availPx
                    }
                } ?: GREETING_SIZES.last()
            }
            val style = probe.copy(fontSize = size.sp, lineHeight = 34.sp)
            // 2026-12-08 用户："最后一行末尾的中文标点（全角问号、句号）占了一整个字符的宽度，
            // 导致文字视觉上偏左" —— 全角标点的字形只占右半格（左侧是留白），按步进宽居中
            // 会让整行墨迹左偏。这里改为**按墨迹居中**：行尾全角标点只按半格参与居中，
            // 相当于给尾部标点一个负外边距，让它悬出半个字宽。
            val fullLayouts = remember(lines, style) {
                lines.map { measurer.measure(AnnotatedString(it), style = style) }
            }
            val widestPx = fullLayouts.maxOf { it.size.width }
            val lineHPx = fullLayouts.first().size.height.toFloat()
            val columnWDp = with(LocalDensity.current) { widestPx.toDp() }
            val visibleParts = shownText.split("\n")
            // 已打出的前缀单独量一遍；与整行文本相同时复用整行的测量结果。
            val visibleLayouts = visibleParts.mapIndexed { i, text ->
                if (i < fullLayouts.size && text == lines[i]) fullLayouts[i]
                else measurer.measure(AnnotatedString(text), style = style)
            }
            val density = LocalDensity.current
            val punctShift = remember(style, density) {
                // 全角标点步进 = 1em，墨迹却挤在左半格 → 右半格是白。把它按"半格宽"
                // 参与居中（用户说的"压缩一半"），等效整行右移 1/4 em。
                with(density) { style.fontSize.toPx() } / 4f
            }
            val canvasH = with(density) { (visibleLayouts.size * lineHPx).toDp() }
            Canvas(
                Modifier
                    .width(columnWDp)
                    .height(canvasH)
                    .clearAndSetSemantics {
                        contentDescription = lines.joinToString(" ")
                    },
            ) {
                val canvasW = this.size.width
                visibleLayouts.forEachIndexed { i, layout ->
                    // 以**整行**的末字判断（不是已播放前缀）：打字过程中该行位置就按最终
                    // 版式定金，标点打出来时不会再突然跳一格。
                    val target = lines.getOrNull(i).orEmpty()
                    val hasTrailingPunct = target.isNotEmpty() &&
                        target.last() in GREETING_TRAILING_PUNCT
                    val lineW = layout.size.width.toFloat()
                    // 无标点：整行居中；有标点：按"标点只占半格"居中（墨迹真正的居中）。
                    val x = (canvasW - lineW) / 2f + if (hasTrailingPunct) punctShift else 0f
                    drawText(layout, topLeft = Offset(x, i * lineHPx))
                }
            }
        }
    }
}

/**
 * v1.3.15:删掉问候语尾部的**逐字渐入**(原实现:末尾 4 个字素 0.35→1 alpha)。
 * 实测反馈"打字到倒数第三个字时有打光效果,显示并不好"—— 打字机本身已经把"正在写"讲清楚了,
 * 再给尾字加一道由浅到深的光只会让那两个字看起来像没渲染出来。现在所有字素同色,写出来即完整。
 */

/** v1.3.9(P6): 动作类型 → 图标。换图标就是"这是一条新类型的记录"的信号。 */
private fun processTypeIcon(type: String) = when {
    type == "thinking" || type == "intent" -> Lucide.Brain
    type == "web" || type.contains("fetch") || type.contains("lyrics") -> Lucide.Globe
    type.contains("library") -> Lucide.Search
    type.contains("save") || type.contains("write") -> Lucide.FileText
    type.contains("skill") -> Lucide.Sparkles
    else -> Lucide.Box
}

/**
 * K-B（2026-10-27）：折叠区里**单条**的"错峰入场"。
 *
 * 移植自 `docs/FlClash一镜到底实现分析.md` §10.1 的 `UnfoldEntryTransition`：
 *  · **离中央最近的最先淡入**（`distance` 越小 `start` 越小），不是按 index 顺序；
 *  · **单控制器**（父级一个 [Animatable] 驱动 0..1）+ 每项自算 Interval —— 不用 N 个 Animatable；
 *  · 每项同时带一点向上滑入（`translationY` 从负值归零）。
 *
 * ⚠️ `progress.value` 只在 `graphicsLayer { }` 的 lambda 里读：那是**绘制期**读取，
 * 每帧只重绘、**不重组**（本项目 `LyricsScreen` 里多处同一经验）。
 *
 * @param progress 0..1，由父级一个 Animatable 驱动（展开时 0 → 1）。
 * @param index 该条在列表中的下标。@param visibleCount 列表条目总数。
 */
@Composable
private fun UnfoldEntry(
    progress: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    index: Int,
    visibleCount: Int,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.graphicsLayer {
            val half = visibleCount / 2f
            val distance = if (half <= 0f) 0f else kotlin.math.abs(half - index - 0.5f) / half
            val fadeLen = 0.5f                       // 每项各自的淡入长度（占 progress 的比例）
            val start = minOf(1f, distance) * (1f - fadeLen)
            val p = progress.value
            alpha = ((p - start) / fadeLen).coerceIn(0f, 1f)
            translationY = -(1f - p) * (index + 0.5f) * 40f   // px（≈13dp@3x），越靠后的条滑得越远
        }
    ) { content() }
}

/**
 * v1.3.9(P6): 单条中间过程记录 ——「类型图标 + 单行极简状态文字」；
 * 有展开内容时另起一行、只缩进一层，叙述性文字保持连续段落（不拆项目符号）。
 * 所有记录共用同一左基线，条数增加不加深层级。
 */
@Composable
private fun ProcessRecordRow(
    step: MainViewModel.ProcessStep,
    c: com.shiyin.music.ui.theme.OrganicColors,
    onOpenUrl: (String) -> Unit = {},
) {
    val tint = when {
        step.type == "thinking" -> c.accent
        step.status == "RUNNING" -> c.accent
        step.status == "FAILED" -> c.n400
        else -> c.n600
    }
    val detail = step.detail ?: step.summary
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OIcon(processTypeIcon(step.type), 13.dp, tint)
            Text(
                step.label + if (step.durationMs >= 1000) " · ${step.durationMs / 1000}s" else "",
                style = body(12f, FontWeight.Normal, if (step.status == "RUNNING") c.text else c.n700),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        // 说明/调用细节直接跟在步骤标题下方(紧凑多行),不再藏进逐行点击展开;
        // 超长内容(如完整思考链)限高自滚,进行中时钉在底部让新内容始终露出。
        if (!detail.isNullOrBlank()) {
            val detailScroll = rememberScrollState()
            if (step.status == "RUNNING") {
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    androidx.compose.runtime.snapshotFlow { detailScroll.maxValue }
                        .collect { max -> if (max > 0) detailScroll.scrollTo(max) }
                }
            }
            Box(
                Modifier
                    .padding(start = 19.dp, end = 4.dp, top = 1.dp, bottom = 4.dp)
                    .heightIn(max = 160.dp)
                    .verticalScroll(detailScroll),
            ) {
                Text(
                    detail,
                    style = body(11.5f, FontWeight.Normal, c.n600).copy(lineHeight = 17.sp),
                )
            }
        }
        step.sources.forEach { source ->
            Text(
                source.title.ifBlank { source.url.substringAfter("://").substringBefore('/') },
                style = body(11.5f, FontWeight.Normal, c.n600).copy(lineHeight = 17.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 19.dp, top = 1.dp, bottom = 3.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onOpenUrl(source.url) }
                    .semantics { contentDescription = "打开来源网页：${source.title}" },
            )
        }
    }
}

private fun stepOrder(id: String): Int = when (id) {
    "intent" -> 0   // 思考
    "web" -> 1      // 联网搜索
    else -> 2       // 其余（媒体/播放/记忆等）保持原有相对顺序
}

@Composable
private fun StepRow(s: AgentEngine.Step, c: com.shiyin.music.ui.theme.OrganicColors) {
    // v1.3.9(P6): 行首换成**动作类型图标**(与折叠区同一套图标语言),不再用 ✓/✗ 字符——
    // 类型一眼可辨,状态靠颜色(进行中=accent / 完成=n700 / 失败=n400)。
    val tint = when (s.status) {
        AgentEngine.StepStatus.RUNNING -> c.accent
        AgentEngine.StepStatus.DONE -> c.n700
        AgentEngine.StepStatus.FAILED -> c.n400
        else -> c.n500
    }
    val animatedTint by animateColorAsState(tint, animationSpec = tween(250), label = "stepTint")
    // v1.4.0: 步骤行可展开——思考行展开是推理文本，搜索行展开是检索到的资料。
    // 没有 detail 的行保持原样（不可点、无箭头）。
    val hasDetail = !s.detail.isNullOrBlank()
    var expanded by remember(s.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .then(if (hasDetail) Modifier.clickable { expanded = !expanded } else Modifier)
                .padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OIcon(processTypeIcon(s.id), 13.dp, animatedTint)
            Text(
                // FAILED 行内直接带出失败原因(错误码/网络异常),不只给一个叉
                if (s.status == AgentEngine.StepStatus.FAILED && !s.error.isNullOrBlank()) "${s.label}（${s.error}）" else s.label,
                style = body(12f, FontWeight.Normal, if (s.status == AgentEngine.StepStatus.DONE) c.n700 else c.text),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (hasDetail) {
                OIcon(if (expanded) Lucide.ChevronUp else Lucide.ChevronDown, 12.dp, c.n500)
            }
            if (s.status == AgentEngine.StepStatus.RUNNING) {
                Box(Modifier.width(14.dp)) { EqBars(playing = true, barMaxHeight = 10.dp) }
            }
        }
        if (expanded && hasDetail) {
            Text(
                s.detail!!,
                style = body(11.5f, FontWeight.Normal, c.n600).copy(lineHeight = 16.sp),
                modifier = Modifier.padding(start = 19.dp, top = 2.dp, bottom = 4.dp),
            )
        }
    }
}

/**
 * v1.3.11:「记忆」状态的运行反馈行 —— 记忆中 / 记忆已保存 / 记忆保存失败 /
 * 正在回忆 / 已找到记忆 / 未找到相关记忆 / 回忆失败。
 *
 * 为什么要它:记忆出问题时从对话里看不出断在哪一步(没存?存失败?没检索到?检索异常?
 * 没注入?注入了没用?)。这一行把**真实状态**摆出来,让问题可判断。
 *
 * 视觉规格(定调):
 *  - **进行中** → 文案上有一道**从左向右流动的光**。实现:把文字渲进自己的离屏层
 *    (CompositingStrategy.Offscreen),再用 `SrcAtop` 把渐变色带只染在**已有笔画**上
 *    —— 效果是"光流过字面",而不是一条通用 loading 圈。与步骤行的音浪条刻意区分开:
 *    一眼能分出"记忆在动"与"工具在跑"。
 *  - **终态** → 完全静止,一帧动画都不留(状态真假不能靠动画装)。
 *  - 颜色与步骤行同一套语言:进行中 accent / 成功 n700 / 失败 n400。
 */
@Composable
private fun MemoryTraceRow(
    trace: com.shiyin.music.data.memory.MemoryTrace,
    c: com.shiyin.music.ui.theme.OrganicColors,
) {
    val phase = trace.phase
    val tint = when (phase) {
        com.shiyin.music.data.memory.MemoryTrace.Phase.SAVED,
        com.shiyin.music.data.memory.MemoryTrace.Phase.FOUND -> c.n700
        com.shiyin.music.data.memory.MemoryTrace.Phase.SAVE_FAILED,
        com.shiyin.music.data.memory.MemoryTrace.Phase.RECALL_FAILED -> c.n400
        // 未找到相关记忆不是错误,用中性色(与"失败"区分开)
        com.shiyin.music.data.memory.MemoryTrace.Phase.NOT_FOUND -> c.n500
        else -> c.accent
    }
    val animatedTint by animateColorAsState(tint, animationSpec = tween(250), label = "memTint")
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OIcon(Lucide.Brain, 13.dp, animatedTint)
        if (trace.running) {
            // 光流:0→1 线性循环(等速,像光扫过;不用缓动,缓动会显得"呼吸")
            val transition = rememberInfiniteTransition(label = "memFlow")
            val sweep by transition.animateFloat(
                0f, 1f,
                infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
                label = "memSweep",
            )
            Text(
                trace.label,
                style = body(12f, FontWeight.Normal, c.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    // 离屏层:让下面的 SrcAtop 只与本行文字混色,不吃到气泡背景
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val band = size.width * 0.45f
                        val x = -band + (size.width + band) * sweep
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, animatedTint, Color.Transparent),
                                startX = x,
                                endX = x + band,
                            ),
                            blendMode = BlendMode.SrcAtop,
                        )
                    },
            )
        } else {
            Text(
                trace.label,
                style = body(12f, FontWeight.Normal, if (tint == c.n700) c.n700 else c.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}


/**
 * v1.3.6: Token 使用趋势面板(用户设计稿)——"数据监控面板"层次:
 *  - 卡片容器:c.n200(light=米白卡/dark=深棕卡,跟随主题翻转——首版用 n900 在
 *    light 下近黑、dark 下翻白,两模式全错,用户实怒"跟主题不搭";主题的 ramp
 *    是双向翻转的,深浅必须取语义中点色,不是 n900)
 *  - 头行:左"Token 使用趋势"标题(c.text),右**下拉单选框**选时间范围
 *    (当天/3天/7天/14天/30天)
 *  - 双 Y 轴:左=Token 数(顶/中/零刻度),右=成本¥
 *  - 曲线组:输入/输出/缓存命中=平滑曲线(cubic 中点法)+半透明面积;
 *    成本=虚线(dashPathEffect,右轴度量)
 *  - X 轴时间轴;底部图例。成本:输入$0.5/M、输出$1.5/M 折¥估算。
 *  暂不做模型维度(用户注明)。
 */
@Composable
private fun TokenTrendPanel(vm: MainViewModel) {
    val c = LocalOrganic.current
    var rangeDays by remember { mutableStateOf(7) }
    // v1.3.10 A19: 一次拉齐(曲线/合计/功能榜/累计同窗口同刻,不各查各的)
    var snap by remember { mutableStateOf<com.shiyin.music.data.ai.UsageSnapshot?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(rangeDays) {
        snap = com.shiyin.music.data.ai.TokenUsageStore.snapshot(ctx, rangeDays)
    }
    // 曲线配色(accent 橙 + 主题灰阶——两主题下都可读)
    val inColor = c.accent
    val outColor = c.n700
    val cacheColor = c.n500
    val costColor = c.a700
    // v22: 成本改走 TokenPricing。原来这里写死 `(in*0.5 + out*1.5)/1e6*7.2`，
    // 注释却声称"按激活供应商价表估算"—— 实际没读任何价表、汇率也写死，
    // 且**缓存命中的 token 一分钱都没算进成本**。
    val providerKey = vm.llmActiveProvider
    val providerName = vm.llmProviders.firstOrNull { it.key == providerKey }?.let {
        it.displayName.ifBlank { if (it.key.startsWith("custom-")) defaultCustomName(it.key) else providerKey }
    } ?: providerKey
    fun costOf(inTok: Long, outTok: Long, cacheTok: Long): Double =
        com.shiyin.music.data.ai.TokenPricing.estimateCny(providerKey, inTok, outTok, cacheTok)
    val rangeLabel = com.shiyin.music.data.ai.TokenUsageWindow.rangeLabel(rangeDays)

    Column(
        // v22: 内层数据卡改用 c.bg（与供应商配置卡同一套语言）。外层段落卡片与标题
        // 由 SettingsSection 提供，所以这里不再自带灰底与重复标题。
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.bg)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 头行:范围选择
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("时间范围", style = body(11.5f, FontWeight.Normal, c.n600))
            Spacer(Modifier.weight(1f))
            var rangeOpen by remember { mutableStateOf(false) }
            Box {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(c.divider)
                        .clickable { rangeOpen = true }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(rangeLabel, style = body(11f, FontWeight.Bold, c.text))
                    OIcon(Lucide.ChevronDown, 12.dp, c.n600)
                }
                // v1.3.6c: 范围选择菜单底色跟主题(dark 下 M3 默认白底刺眼)
                androidx.compose.material3.DropdownMenu(
                    rangeOpen, { rangeOpen = false },
                    containerColor = c.surface,
                ) {
                    for (d in listOf(1, 3, 7, 14, 30)) {
                        val lab = when (d) { 1 -> "当天"; else -> "${d}天" }
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(lab, style = body(12f, if (d == rangeDays) FontWeight.ExtraBold else FontWeight.Normal, if (d == rangeDays) c.accent else c.text)) },
                            onClick = { rangeDays = d; rangeOpen = false },
                        )
                    }
                }
            }
        }
        if (snap == null) {
            Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                Text("加载中…", style = body(11f, FontWeight.Normal, c.n500))
            }
            return@Column
        }
        val s = snap!!
        // v22: 缓存命中是**输入 token 的子集**（prompt_tokens_details.cached_tokens），
        // 不能与输入相加 —— 原来的 in+out+cache 属于重复计数。判断"有无数据"看输入+输出即可。
        if (!s.hasData) {
            Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                Text("暂无使用记录", style = body(11f, FontWeight.Normal, c.n500))
            }
            return@Column
        }
        val data = s.daily

        // ── 合计区(v1.3.10 A19 按用户"太空泛/准度不够"重做)────────────────────
        // 联网调研成熟产品(OpenAI/Anthropic 控制台、Cursor 的 Usage、OpenRouter Activity)
        // 的共识:对**非工程师用户**要钱的数字在前、token 在后;必须有**归因**(哪个功能在花)
        // 与**可核对的量**(调用次数、平均每次);缓存要当成"省了多少"而不是一条灰线。
        val sumIn = s.sumInput
        val sumOut = s.sumOutput
        val sumCache = s.sumCache
        val sumCost = costOf(sumIn, sumOut, sumCache)
        val calls = s.callsInRange
        val avgCost = if (calls > 0) sumCost / calls else 0.0
        val hitRate = if (sumIn > 0) sumCache * 100.0 / sumIn else 0.0
        val saved = com.shiyin.music.data.ai.TokenPricing.cacheSavingsCny(providerKey, sumIn, sumCache)
        val allCost = costOf(s.allTimeInput, s.allTimeOutput, 0L)

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            // 钱在前:普通用户关心的是花了多少,而不是 token 是什么。
            Text("¥${trimCost(sumCost)}", style = body(21f, FontWeight.ExtraBold, c.accent))
            Text(
                " ${rangeLabel}估算",
                style = body(9.5f, FontWeight.Bold, c.n500),
                modifier = Modifier.padding(bottom = 3.dp),
            )
            Spacer(Modifier.weight(1f))
            // 调用次数让上面的钱可被核对(如 6 次 × 约 ¥0.007)
            Text(
                if (calls > 0) "${calls} 次调用 · 平均每次 ¥${trimCost(avgCost)}"
                else "无调用记录",
                style = body(10f, FontWeight.Bold, c.n600),
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
        // token 明细退居第二行(想知道细节的人往下看)
        Text(
            // ⚠️ 模板里的变量一律用 ${} —— Kotlin 里 CJK 也是合法标识符字符,
            // "$sumIn字" 会被当成变量名。
            "输入 ${shortTok(sumIn)} · 输出 ${shortTok(sumOut)}" +
                (if (sumCache > 0)
                    " · 缓存命中 ${"%.0f".format(hitRate)}%（省约 ¥${trimCost(saved)}）"
                else ""),
            style = body(10.5f, FontWeight.Bold, c.text),
        )
        Text(
            "累计至今 输入 ${shortTok(s.allTimeInput)} · 输出 ${shortTok(s.allTimeOutput)} ≈ ¥${trimCost(allCost)}",
            style = body(10f, FontWeight.Normal, c.n600),
        )
        // 把"约 ¥x"是按什么价算的写出来，避免成本曲线变成黑箱。
        Text(
            "成本为估算（$providerName）：${com.shiyin.music.data.ai.TokenPricing.assumptionText(providerKey)}",
            style = body(9.5f, FontWeight.Normal, c.n500),
        )

        // v22: 按天聚合时"当天"只有今天一个数据点，画不出趋势 —— 原来会渲染出一条退化
        // 的空路径（图表看着是空白）。这种情况直接把上面的合计当结论，不再画图。
        if (rangeDays <= 1) {
            Text(
                "「当天」按天聚合只有今天一个数据点，画不出趋势；上方即今日用量。",
                style = body(10.5f, FontWeight.Normal, c.n500),
            )
            TokenFeatureBreakdown(s.bySkill, providerKey)
            return@Column
        }

        // ── 双 Y 轴趋势图 ──
        val maxTok = data.maxOf { maxOf(it.input, it.output, it.cache) }.coerceAtLeast(1L)
        val maxCost = data.maxOf { costOf(it.input, it.output, it.cache) }.coerceAtLeast(0.01)
        // v1.3.10 A19(需求要求):切换时间范围导致数据变化时,曲线要**过渡渲染**,不能硬切。
        // 点数本来是变的(1/3/7/14/30),形状无从对应 —— 所以先把每条曲线**线性重采样到
        // 统一分辨率**(48 点)再逐点插值,于是"点数变化"也变成一次平滑形变。
        // 归一化用**目标**上限:轴刻度立刻显示新范围(数字不跳),曲线在归一化空间里过渡。
        val chartN = 48
        val targetCurves = ChartCurves(
            inp = resampleTo(data.map { it.input.toFloat() / maxTok }, chartN),
            out = resampleTo(data.map { it.output.toFloat() / maxTok }, chartN),
            cache = resampleTo(data.map { it.cache.toFloat() / maxTok }, chartN),
            cost = resampleTo(
                data.map { (costOf(it.input, it.output, it.cache) / maxCost).toFloat() }, chartN,
            ),
        )
        var fromCurves by remember { mutableStateOf<ChartCurves?>(null) }
        var toCurves by remember { mutableStateOf(targetCurves) }
        val morph = remember { androidx.compose.animation.core.Animatable(1f) }
        // 用"汇总值"当键:同一范围里数字变了(比如新用了 token)也重跑动画,不然画面会停旧数据。
        val chartKey = listOf(rangeDays, data.size, s.sumInput, s.sumOutput, s.sumCache)
        LaunchedEffect(chartKey) {
            // 起点 = **此刻正在显示的画面**(不是上一份目标)。这样快速连点范围时
            // 不会先跳回旧目标再过渡,而是从当前形状继续morph。
            val displayed = fromCurves?.let { blendCurves(it, toCurves, morph.value) }
            if (displayed == null) {
                // 首次显示:直接到位,不做"从零长出来"的动画
                toCurves = targetCurves
                morph.snapTo(1f)
                return@LaunchedEffect
            }
            fromCurves = displayed
            toCurves = targetCurves
            morph.snapTo(0f)
            morph.animateTo(
                1f,
                androidx.compose.animation.core.tween(
                    420, easing = androidx.compose.animation.core.FastOutSlowInEasing,
                ),
            )
        }
        val curves = fromCurves?.let { blendCurves(it, toCurves, morph.value) } ?: toCurves
        // v1.3.10 A19: X 轴起点改用**本地天**标签(TokenUsageWindow),与分桶同一套算术 ——
        // 原来拿 now-(days-1)*86400000 直接格式化,天边界是 UTC 的,标签会与曲线错一天。
        val xLabelStart = com.shiyin.music.data.ai.TokenUsageWindow.dayLabel(s.dayRange.first(), s.tzOffsetMs)
        val xLabelEnd = if (rangeDays == 1) "现在" else "今天"

        // v1.3.10 A19(实测反馈):手指在图上移动时,每个位置都要能读到"那一天用了多少"。
        // null = 没在触摸;否则 = 命中的**原始数据天序号**(不是重采样后的下标——数值必须是
        // 真实某天的数字,不能是插值出来的)。
        var hoverIdx by remember { mutableStateOf<Int?>(null) }
        // 150→250dp(用户:"使用统计在页面最后面的板块,变高也没有任何问题""线太不圆润了,
        // 估计就是设置的太矮了")。纵向空间多了,同样的数据点铺开后曲线明显更舒展。
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(250.dp)
                .pointerInput(data.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat()
                        fun idxAt(x: Float): Int = if (data.size <= 1) 0
                        else ((x / w) * (data.size - 1)).roundToInt().coerceIn(0, data.size - 1)
                        hoverIdx = idxAt(down.position.x)
                        // 只有"横向为主"的拖动才接管(纵向留给外层滚动,否则设置页在这块
                        // 区域会滑不动);判定为纵向就收起卡片并把事件让出去。
                        var tookOver = false
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            val dx = kotlin.math.abs(ch.position.x - down.position.x)
                            val dy = kotlin.math.abs(ch.position.y - down.position.y)
                            if (!ch.pressed) break
                            if (!tookOver && dx > viewConfiguration.touchSlop && dx > dy) tookOver = true
                            if (!tookOver && dy > viewConfiguration.touchSlop && dy >= dx) {
                                hoverIdx = null
                                break
                            }
                            if (tookOver) {
                                ch.consume()
                                hoverIdx = idxAt(ch.position.x)
                            }
                        }
                        hoverIdx = null
                    }
                },
        ) {
            val padTop = 8.dp
            // v1.3.10 A19:底部留白 14→18dp —— X 轴日期字号从 8.5 提到 10sp,原来的
            // 14dp 塞不下(会与绘图区下沿贴死)。
            val chartH = maxHeight - padTop - 18.dp
            // 刻度标签的行位必须**与网格线对齐**:Canvas 里网格线在 plotH-usable*(i/4)
            // (usable=plotH*0.9,5 条线),即自上而下 10% / 32.5% / 55% / 77.5% / 100%。
            // 所以标签列只占 [10% .. 100%] 这一段(高度 90%),而不是 fillMaxHeight()——
            // 原来占满整个 Box,最下方的 "0"/"¥0" 落到 X 轴日期那一行上,两组小字正好
            // 叠在一起(真机实测"字体重叠了数字")。
            val axisTop = chartH * 0.1f
            val axisSpan = chartH * 0.9f
            Canvas(Modifier.fillMaxWidth().height(chartH).padding(top = padTop)) {
                // 重采样后固定 chartN 点 → x 均匀铺满(morph 过程中点数不变,曲线才连得上)
                val plotW = size.width
                val plotH = size.height
                val stepX = plotW / (chartN - 1).toFloat()
                val usable = plotH * 0.9f
                // v1.3.10 A19:3 条 → 5 条网格线(4 等分)。图变高后 3 条太疏,
                // 读数只能靠两端;5 条给到 1/4 刻度,配 5 个刻度标签。
                for (i in 0..4) {
                    val y = plotH - usable * (i / 4f)
                    // v1.3.6: 网格线用主题文字色低透明(两主题自动可读;硬编码 White
                    // 在 light 米白卡上不可见)。
                    drawLine(
                        color = c.text.copy(alpha = 0.12f),
                        start = Offset(0f, y), end = Offset(plotW, y),
                        strokeWidth = 1.dp.toPx() * 0.6f,
                    )
                }
                fun smoothPath(pts: List<Offset>): androidx.compose.ui.graphics.Path {
                    val p = androidx.compose.ui.graphics.Path()
                    p.moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]; val cur = pts[i]
                        val midX = (prev.x + cur.x) / 2f
                        p.cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                    }
                    return p
                }
                fun areaPath(pts: List<Offset>): androidx.compose.ui.graphics.Path {
                    val p = smoothPath(pts)
                    p.lineTo(pts.last().x, plotH)
                    p.lineTo(pts.first().x, plotH)
                    p.close()
                    return p
                }
                fun yOfNorm(v: Float) = plotH - usable * v
                fun pts(series: FloatArray) =
                    (0 until chartN).map { i -> Offset(i * stepX, yOfNorm(series[i])) }
                val inPts = pts(curves.inp)
                val outPts = pts(curves.out)
                val cachePts = pts(curves.cache)
                drawPath(areaPath(inPts), inColor.copy(alpha = 0.20f))
                drawPath(areaPath(outPts), outColor.copy(alpha = 0.16f))
                drawPath(smoothPath(inPts), inColor, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                drawPath(smoothPath(outPts), outColor, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                if (curves.cache.any { it > 0.0005f }) {
                    drawPath(smoothPath(cachePts), cacheColor, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
                }
                drawPath(
                    smoothPath(pts(curves.cost)), costColor,
                    style = Stroke(
                        1.8.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                    ),
                )
                // v1.3.15:在**真实数据点**位置画圆点(当天 1、3 天 3、7 天 7 个点)。
                // 为什么必须标:"按天聚合"的采样本来就少,画之前又被线性重采样到 48 个点 ——
                // 于是 3 个采样看起来像一条平滑的持续上升趋势,用户(以及外部模型)据此误判成
                // "上下文在不断膨胀、每次都在重复发送"。标出真实点位,"这是 N 个采样"一目了然,
                // 不会再被读成连续趋势。点多时(14/30 天)不标,免得串成糖葫芦。
                val realN = data.size
                if (realN in 2..14 && realN < chartN) {
                    val dotR = 2.4.dp.toPx()
                    for (i in 0 until realN) {
                        // 反解 resampleTo 的线性映射:第 i 个真实点落在第 si 个采样位上(四舍五入)
                        val si = ((i * (chartN - 1) + (realN - 1) / 2) / (realN - 1)).coerceIn(0, chartN - 1)
                        val dotX = si * stepX
                        fun dot(series: FloatArray, dotColor: Color, r: Float) {
                            val dotY = yOfNorm(series[si])
                            // 先铺一圈底色再画点:压在两条曲线交叠处也读得出来
                            drawCircle(color = c.surface, radius = r + 1.2.dp.toPx(), center = Offset(dotX, dotY))
                            drawCircle(color = dotColor, radius = r, center = Offset(dotX, dotY))
                        }
                        dot(curves.inp, inColor, dotR)
                        dot(curves.out, outColor, dotR)
                        if (curves.cache.any { it > 0.0005f }) dot(curves.cache, cacheColor, dotR * 0.8f)
                    }
                }
                // v1.3.10 A19:手指位置的十字准线 + 各序列圆点。
                // 圆点取**当前正在绘制的曲线**在该处的值(而非原始值单独归一化)——
                // 这样 morph 过程中圆点始终贴在线上,不会飘到线外。
                hoverIdx?.let { hi ->
                    val n = data.size
                    val fx = if (n > 1) hi.toFloat() / (n - 1) else 0.5f
                    val x = fx * plotW
                    drawLine(
                        color = c.text.copy(alpha = 0.30f),
                        start = Offset(x, 0f), end = Offset(x, plotH),
                        strokeWidth = 1.dp.toPx(),
                    )
                    fun curveAt(a: FloatArray): Float {
                        val t = if (n > 1) fx * (chartN - 1) else (chartN - 1) / 2f
                        val i0 = t.toInt().coerceIn(0, chartN - 1)
                        val i1 = (i0 + 1).coerceAtMost(chartN - 1)
                        return a[i0] + (a[i1] - a[i0]) * (t - i0)
                    }
                    fun dot(a: FloatArray, col: androidx.compose.ui.graphics.Color) {
                        val cy = yOfNorm(curveAt(a).coerceIn(0f, 1f))
                        drawCircle(col, radius = 4.dp.toPx(), center = Offset(x, cy))
                        drawCircle(c.bg, radius = 1.8.dp.toPx(), center = Offset(x, cy))
                    }
                    dot(curves.inp, inColor)
                    dot(curves.out, outColor)
                    if (curves.cache.any { it > 0.0005f }) dot(curves.cache, cacheColor)
                    dot(curves.cost, costColor)
                }
            }
            // 左 Y 轴(Token 刻度)。字号 8→10sp:8sp 在手机上几乎读不出来,
            // 实测反馈"XY 轴没有任何内容"有一部分就是字太小看不清。
            // 5 档刻度(与 4 等分的 5 条网格线一一对应)。
            Column(
                Modifier.padding(top = padTop + axisTop).height(axisSpan),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(shortTok(maxTok), style = body(10f, FontWeight.Bold, c.n700))
                Text(shortTok(maxTok * 3 / 4), style = body(10f, FontWeight.Bold, c.n600))
                Text(shortTok(maxTok / 2), style = body(10f, FontWeight.Bold, c.n600))
                Text(shortTok(maxTok / 4), style = body(10f, FontWeight.Bold, c.n600))
                Text("0", style = body(10f, FontWeight.Bold, c.n600))
            }
            // 右 Y 轴(成本刻度)
            Column(
                Modifier.align(androidx.compose.ui.Alignment.TopEnd)
                    .padding(top = padTop + axisTop).height(axisSpan),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("¥" + trimCost(maxCost), style = body(10f, FontWeight.Bold, costColor.copy(alpha = 0.95f)))
                Text("¥" + trimCost(maxCost * 3 / 4), style = body(10f, FontWeight.Bold, costColor.copy(alpha = 0.9f)))
                Text("¥" + trimCost(maxCost / 2), style = body(10f, FontWeight.Bold, costColor.copy(alpha = 0.9f)))
                Text("¥" + trimCost(maxCost / 4), style = body(10f, FontWeight.Bold, costColor.copy(alpha = 0.9f)))
                Text("¥0", style = body(10f, FontWeight.Bold, costColor.copy(alpha = 0.9f)))
            }
            // X 轴日期(底部)
            Row(
                Modifier.align(androidx.compose.ui.Alignment.BottomStart).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(xLabelStart, style = body(10f, FontWeight.Bold, c.n600))
                Text(xLabelEnd, style = body(10f, FontWeight.Bold, c.n600))
            }
            // v1.3.10 A19:触摸位置的数据卡(用户参考图:每个位置都要能读到该时间下的用量)。
            // 显示的是**真实某天**的原始数字,不是重采样后的插值。
            hoverIdx?.let { rawIdx ->
                val hi = rawIdx.coerceIn(0, data.size - 1)
                val d = data[hi]
                val n = data.size
                val fx = if (n > 1) hi.toFloat() / (n - 1) else 0.5f
                val tipW = 156.dp
                // 准线在右半边时把卡片放左侧(否则会出界);再统一夹进可视区。
                val rawX = if (fx > 0.55f) maxWidth * fx - tipW - 8.dp else maxWidth * fx + 8.dp
                val tipX = rawX.coerceIn(0.dp, (maxWidth - tipW).coerceAtLeast(0.dp))
                Column(
                    Modifier
                        .offset(x = tipX, y = padTop)
                        .width(tipW)
                        .shadowMd(RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surface)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        com.shiyin.music.data.ai.TokenUsageWindow.dayLabel(
                            s.dayRange.getOrElse(hi) { s.dayRange.last() }, s.tzOffsetMs,
                        ),
                        style = body(11.5f, FontWeight.ExtraBold, c.text),
                    )
                    UsageTipRow(inColor, "输入", "%,d".format(d.input))
                    UsageTipRow(outColor, "输出", "%,d".format(d.output))
                    if (d.cache > 0) UsageTipRow(cacheColor, "缓存命中", "%,d".format(d.cache))
                    UsageTipRow(costColor, "成本", "¥" + trimCost(costOf(d.input, d.output, d.cache)))
                }
            }
        }
        // 图例:曲线色块 + 成本虚线段
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(inColor))
                Text("输入 Token", style = body(9.5f, FontWeight.Bold, c.n500))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(outColor))
                Text("输出 Token", style = body(9.5f, FontWeight.Bold, c.n500))
            }
            if (curves.cache.any { it > 0.0005f }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(cacheColor))
                    Text("缓存命中", style = body(9.5f, FontWeight.Bold, c.n500))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                androidx.compose.foundation.Canvas(Modifier.size(16.dp, 2.dp)) {
                    drawLine(
                        costColor, Offset(0f, size.height / 2), Offset(size.width, size.height / 2),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                    )
                }
                Text("成本（估算）", style = body(9.5f, FontWeight.Bold, c.n500))
            }
        }
        // ── 功能明细:哪个功能在花钱 ──
        TokenFeatureBreakdown(s.bySkill, providerKey)
    }
}

/** v1.3.10 A19:趋势图数据卡里的一行 —— 色点 + 名称 + 数值(与曲线同色,便于对号入座)。 */
@Composable
private fun UsageTipRow(
    color: androidx.compose.ui.graphics.Color,
    label: String,
    value: String,
) {
    val c = LocalOrganic.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, style = body(10.5f, FontWeight.Bold, c.n600))
        Text(
            value,
            style = body(10.5f, FontWeight.Bold, c.text),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * v1.3.10 A19: 用量按**功能**归因的明细列表。
 *
 * 为什么加这个:原来面板只有一根总量曲线 —— 用户看不出"钱花在哪",这正是"太空泛"。
 * 联网调研里每篇讲 LLM 成本可视化的文章都把"归因(per-feature/per-endpoint)"列为首要
 * 指标:没有归因,总量只是个令人焦虑的陌生数字;有了归因,用户能立刻做出判断
 * ("原来是歌词翻译在花,那我少翻几首")。
 *
 * 每行:功能名 · 占比条 · 成本 · token 量。占比按**成本**而非 token 算——
 * 输出 token 比输入贵 3-4 倍,按 token 算会把"贵但量小的功能"显示得无关紧要。
 */
@Composable
private fun TokenFeatureBreakdown(
    bySkill: List<com.shiyin.music.data.db.SkillUsage>,
    providerKey: String,
) {
    if (bySkill.isEmpty()) return
    val c = LocalOrganic.current
    fun costOf(u: com.shiyin.music.data.db.SkillUsage): Double =
        com.shiyin.music.data.ai.TokenPricing.estimateCny(providerKey, u.inputTokens, u.outputTokens, u.cacheTokens)
    val total = bySkill.sumOf { costOf(it) }.coerceAtLeast(0.000001)
    val maxCost = bySkill.maxOf { costOf(it) }.coerceAtLeast(0.000001)
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text("功能明细", style = body(11.5f, FontWeight.ExtraBold, c.text).copy(letterSpacing = 0.3.sp))
        for (u in bySkill) {
            val cost = costOf(u)
            val share = cost / total
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    com.shiyin.music.data.ai.TokenUsageWindow.skillLabel(u.skill),
                    style = body(10.5f, FontWeight.Bold, c.text),
                    modifier = Modifier.width(74.dp),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                // 占比条(相对最大功能,便于横向比较;右侧数字是实际占比)
                Box(
                    Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(999.dp)).background(c.divider),
                ) {
                    Box(
                        Modifier.fillMaxHeight()
                            .fillMaxWidth((cost / maxCost).toFloat().coerceIn(0.03f, 1f))
                            .clip(RoundedCornerShape(999.dp)).background(c.accent.copy(alpha = 0.85f)),
                    )
                }
                Text(
                    " ¥${trimCost(cost)} · ${"%.0f".format(share * 100)}% · ${u.calls}次",
                    style = body(9.5f, FontWeight.Bold, c.n600),
                    modifier = Modifier.width(104.dp),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** token 数短写:1.2k / 3.4M。 */
private fun shortTok(v: Long): String = when {
    v >= 1_000_000 -> "%.1fM".format(v / 1_000_000f)
    v >= 1000 -> "%.1fk".format(v / 1000f)
    else -> "$v"
}

/** v1.3.8: 品牌标按主题选盘面变体（浅色=米白盘 agent_brand，深色=黑胶盘 agent_brand_dark）。 */
private fun agentBrandRes(isDark: Boolean): Int =
    if (isDark) com.shiyin.music.R.drawable.agent_brand_dark else com.shiyin.music.R.drawable.agent_brand

/** 成本短写:¥0.032(≥100 显示 ¥3.2)。 */
private fun trimCost(v: Double): String = when {
    v >= 100 -> "%.1f".format(v)
    v >= 1 -> "%.2f".format(v)
    else -> "%.3f".format(v)
}


// 输入栏、附件菜单与用户图文气泡统一在 AgentComposer.kt；本文件保留对话流与设置。

package com.shiyin.music

/** 同一轮联网操作合并为一个过程块：标题过渡到最新查询，已检索内容留在同一块里。 */
internal fun beginOrReuseAgentWebEvent(
    events: List<MainViewModel.ProcessStep>,
    label: String,
    nowMs: Long,
): List<MainViewModel.ProcessStep> {
    val index = events.indexOfLast { it.type == "web" }
    if (index < 0) {
        return events + MainViewModel.ProcessStep(
            id = "web", type = "web", label = label, status = "RUNNING", startedAtMs = nowMs,
        )
    }
    return events.toMutableList().also { it[index] = it[index].copy(label = label, status = "RUNNING") }
}

/** 同类型工具可能连续执行，只能按稳定事件编号更新对应调用。 */
internal fun finishAgentProcessEvent(
    events: List<MainViewModel.ProcessStep>,
    id: String,
    status: String,
    startedAtMs: Long,
    nowMs: Long,
    summary: String? = null,
    detail: String? = null,
    sources: List<com.shiyin.music.data.ai.TavilyService.SearchSource> = emptyList(),
): List<MainViewModel.ProcessStep> {
    val index = events.indexOfLast { it.id == id && it.status == "RUNNING" }
    if (index < 0) return events
    val old = events[index]
    return events.toMutableList().also {
        it[index] = old.copy(
            status = status,
            durationMs = (nowMs - startedAtMs).coerceAtLeast(0),
            summary = summary ?: old.summary,
            detail = detail ?: old.detail,
            sources = sources.ifEmpty { old.sources },
        )
    }
}

/** 回合无论成功、失败还是取消，都不能把运行项带进下一轮。 */
internal fun finalizeAgentProcessEvents(
    events: List<MainViewModel.ProcessStep>,
    startedAt: Map<String, Long>,
    success: Boolean,
    nowMs: Long,
): List<MainViewModel.ProcessStep> = events.map { event ->
    if (event.status != "RUNNING") return@map event
    event.copy(
        label = if (event.type == "thinking" || event.label == "正在思考" || event.label == "思考中") {
            if (success) "已思考" else "已停止思考"
        } else event.label,
        status = if (success) "DONE" else "FAILED",
        durationMs = (nowMs - (startedAt[event.id] ?: event.startedAtMs.takeIf { it > 0 } ?: nowMs)).coerceAtLeast(0),
    )
}

/** 手动停止只改运行项：思考不再显示“正在”，耗时按开始时间结算。 */
internal fun stopAgentProcessEvents(
    events: List<MainViewModel.ProcessStep>,
    nowMs: Long,
): List<MainViewModel.ProcessStep> = events.map { event ->
    if (event.status != "RUNNING") return@map event
    val started = event.startedAtMs.takeIf { it > 0 } ?: nowMs
    event.copy(
        label = if (event.type == "thinking" || event.label == "正在思考") "已停止思考" else event.label,
        status = "FAILED",
        durationMs = (nowMs - started).coerceAtLeast(0),
    )
}

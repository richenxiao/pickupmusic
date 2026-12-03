package com.shiyin.music.data.ai

/**
 * 拾光对话的五档深度思考。
 *
 * OpenAI 兼容端点没有通用的五档推理开关；通用且实际生效的是输出预算
 * （推理模型的 reasoning 也计入 max_tokens）。因此档位映射到真实请求预算，
 * 不向不支持私有字段的供应商发送 reasoning_effort 等参数。
 */
enum class AgentThinkingLevel(val label: String, val maxTokens: Int) {
    Low("Low", 2048),
    Medium("Medium", 4096),
    High("High", 6144),
    XHigh("XHigh", 8192),
    Max("Max", 12288),
    ;

    companion object {
        fun fromOrdinal(value: Int): AgentThinkingLevel =
            entries.getOrElse(value) { Medium }
    }
}

/** 文档正文只随当前请求发送，气泡与历史保持用户实际输入的原话。 */
fun agentAttachmentRequestText(
    text: String,
    attachments: List<AgentAttachment>,
): String {
    val documents = attachments.filter { !it.textContent.isNullOrBlank() }
    val visualPayload = attachments.any { it.pageDataUrls.isNotEmpty() }
    val restoredLabels = attachments.filter {
        it.pageDataUrls.isEmpty() && it.textContent.isNullOrBlank()
    }
    return buildString {
        append(text)
        if (!visualPayload && restoredLabels.isNotEmpty()) {
            append(restoredLabels.joinToString("、", prefix = "\n[附件: ", postfix = "]") {
                it.historyLabel()
            })
        }
        for (document in documents) {
            append("\n\n[文件「")
            append(document.displayName)
            append("」正文]\n")
            append(document.textContent)
        }
    }
}

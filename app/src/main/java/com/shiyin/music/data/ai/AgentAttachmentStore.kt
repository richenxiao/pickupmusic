package com.shiyin.music.data.ai

import android.content.Context
import android.util.Base64
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** 发送载荷存私有文件，Room 只存路径；重试与历史重开都能恢复真正的附件内容。 */
object AgentAttachmentStore {
    private fun dir(context: Context): File = File(context.filesDir, "agent_attachments").apply { mkdirs() }
    private fun baseName(id: String): String = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
    private fun payloadFile(context: Context, id: String) = File(dir(context), "${baseName(id)}.json")
    private fun thumbFile(context: Context, id: String) = File(dir(context), "${baseName(id)}.jpg")

    fun persist(context: Context, attachment: AgentAttachment): AgentAttachment {
        val key = baseName(attachment.id)
        require(key.isNotBlank()) { "附件标识无效" }
        val payload = JSONObject().apply {
            put("version", 1)
            put("pages", JSONArray(attachment.pageDataUrls))
            if (attachment.textContent != null) put("text", attachment.textContent)
        }
        writeAtomically(payloadFile(context, key), payload.toString().toByteArray())
        val thumb = attachment.thumbDataUrl?.let(::decodeDataUrl)
        if (thumb != null) writeAtomically(thumbFile(context, key), thumb)
        return attachment.copy(pageDataUrls = emptyList(), textContent = null, thumbDataUrl = null)
    }

    /** 只恢复重试所需的大载荷；普通历史上下文仍使用短附件标签。 */
    fun restore(context: Context, attachment: AgentAttachment): AgentAttachment {
        if (attachment.pageDataUrls.isNotEmpty() || attachment.textContent != null) return attachment
        val file = payloadFile(context, attachment.id)
        if (!file.isFile) return attachment
        return runCatching {
            val root = JSONObject(file.readText())
            val pages = root.optJSONArray("pages") ?: JSONArray()
            AgentAttachment(
                id = attachment.id, kind = attachment.kind, displayName = attachment.displayName,
                mimeType = attachment.mimeType, sizeBytes = attachment.sizeBytes,
                pageDataUrls = List(pages.length()) { pages.getString(it) },
                pageCount = attachment.pageCount, thumbDataUrl = attachment.thumbDataUrl,
                textContent = if (root.has("text")) root.getString("text") else null,
            )
        }.getOrDefault(attachment)
    }

    fun thumbnail(context: Context, attachment: AgentAttachment): String? {
        attachment.thumbDataUrl?.let { return it }
        val bytes = runCatching { thumbFile(context, attachment.id).takeIf { it.isFile }?.readBytes() }.getOrNull()
            ?: return null
        return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun hasPayload(context: Context, attachment: AgentAttachment): Boolean =
        attachment.pageDataUrls.isNotEmpty() || attachment.textContent != null || payloadFile(context, attachment.id).isFile

    fun delete(context: Context, id: String) {
        payloadFile(context, id).delete()
        thumbFile(context, id).delete()
    }

    private fun decodeDataUrl(dataUrl: String): ByteArray? = runCatching {
        Base64.decode(dataUrl.substringAfter("base64,"), Base64.DEFAULT)
    }.getOrNull()

    private fun writeAtomically(file: File, bytes: ByteArray) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(bytes)
        if (file.exists() && !file.delete()) error("附件更新失败")
        if (!tmp.renameTo(file)) error("附件保存失败")
    }
}

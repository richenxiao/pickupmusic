package com.shiyin.music.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * v1.4.x：拾光 Agent 的附件（图片 / PDF / 文本类文档）。
 *
 * 设计要点：
 * - **发送即转图**：PDF 不指望供应商支持 document 块（DeepSeek/智谱/通义/sensenova
 *   的 OpenAI 兼容端点都只认 image_url），统一用 PdfRenderer 把前 [PDF_MAX_PAGES] 页
 *   渲染成 JPEG，与图片走同一条 image_url 通道。
 * - **文本类文档**（TXT/代码/Markdown/CSV 与 DOCX）直接提取纯文本，随 userText 发送，
 *   不占视觉通道。DOCX 只剥 word/document.xml 的标签（zip+正则，不引第三方库）。
 * - **体积闸**：base64 有 ~1.37 倍膨胀，单附件压完仍超过 [MAX_PAYLOAD_BYTES] 就拒收
 *   （用户可见原因，不静默丢）——上下文窗口与 token 费用都扛不住整本扫描件。
 * - **历史可重试**：发送载荷存应用私有文件，Room 只保留元数据；重启后可恢复。
 *   历史上下文本体仍只放附件短标签，避免每轮重复发送大图。
 */
data class AgentAttachment(
    val id: String,
    val kind: Kind,
    /** 展示名：文档=文件名；图片=「图片」+序号由 UI 决定。 */
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    /** 发送用载荷：图片 1 项；PDF 每页 1 项（均为 data:image/jpeg;base64,…）；TEXT 恒空。 */
    val pageDataUrls: List<String>,
    /** PDF 总页数（渲染只取前几页）；其他恒 1。 */
    val pageCount: Int = 1,
    /** 气泡/附件条缩略图（小尺寸 dataUrl，~256px）。 */
    val thumbDataUrl: String? = null,
    /** TEXT 类附件的正文（随 userText 发送；不入库、不进历史）。 */
    val textContent: String? = null,
) {
    enum class Kind { IMAGE, PDF, TEXT }

    val payloadBytes: Int get() = pageDataUrls.sumOf { it.length } + (textContent?.length ?: 0)

    /** 历史对话里的文字降级（附件本体不进上下文）。 */
    fun historyLabel(): String = when (kind) {
        Kind.IMAGE -> "图片「$displayName」"
        Kind.PDF -> "PDF「$displayName」（共${pageCount}页，已附前${pageDataUrls.size}页）"
        Kind.TEXT -> "文件「$displayName」"
    }
}

object AgentAttachmentFactory {
    /** 最长边（发送给视觉模型的图）；再大纯属烧 token。 */
    private const val MAX_EDGE = 1568
    private const val THUMB_EDGE = 256
    private const val JPEG_QUALITY = 85
    private const val PDF_MAX_PAGES = 3

    /** 单附件 base64 上限（≈3MB 二进制）。 */
    private const val MAX_PAYLOAD_BYTES = 4_200_000

    sealed class Result {
        data class Ok(val attachment: AgentAttachment) : Result()
        data class Rejected(val reason: String) : Result()
    }

    suspend fun fromImageUri(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        runCatching {
            val (name, size) = queryMeta(context, uri)
            val bmp = decodeBounded(context, uri, MAX_EDGE)
                ?: return@runCatching Result.Rejected("这张图读不出来（格式不支持或已损坏）")
            val dataUrl = toJpegDataUrl(bmp, JPEG_QUALITY)
            if (dataUrl.length > MAX_PAYLOAD_BYTES) {
                return@runCatching Result.Rejected("图片太大（压缩后仍超过 3MB），换一张小点的")
            }
            val thumb = toJpegDataUrl(bmp.scaledTo(THUMB_EDGE), 70)
            runCatching { bmp.recycle() }
            Result.Ok(
                AgentAttachment(
                    id = UUID.randomUUID().toString(),
                    kind = AgentAttachment.Kind.IMAGE,
                    displayName = name ?: "图片",
                    mimeType = context.contentResolver.getType(uri) ?: "image/*",
                    sizeBytes = size,
                    pageDataUrls = listOf(dataUrl),
                    thumbDataUrl = thumb,
                ),
            )
        }.getOrElse { Result.Rejected("读取图片失败：${it.message ?: it.javaClass.simpleName}") }
    }

    suspend fun fromPdfUri(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        runCatching {
            val (name, size) = queryMeta(context, uri)
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: return@runCatching Result.Rejected("这个 PDF 打不开")
            pfd.use { fd ->
                val renderer = PdfRenderer(fd)
                renderer.use { r ->
                    val total = r.pageCount
                    if (total <= 0) return@runCatching Result.Rejected("这个 PDF 没有页面")
                    val pages = mutableListOf<String>()
                    var thumb: String? = null
                    val take = minOf(total, PDF_MAX_PAGES)
                    for (i in 0 until take) {
                        val page = r.openPage(i)
                        val scale = MAX_EDGE.toFloat() / page.width
                        val w = MAX_EDGE
                        val h = (page.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        // PDF 透明背景先垫白，转 JPEG 才不会变黑底。
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        page.close()
                        val dataUrl = toJpegDataUrl(bmp, JPEG_QUALITY)
                        if (i == 0) thumb = toJpegDataUrl(bmp.scaledTo(THUMB_EDGE), 70)
                        bmp.recycle()
                        if (dataUrl.length > MAX_PAYLOAD_BYTES) {
                            return@runCatching Result.Rejected("PDF 第 ${i + 1} 页太大（扫描件分辨率过高）")
                        }
                        pages += dataUrl
                        if (pages.sumOf { it.length } > MAX_PAYLOAD_BYTES * 2) {
                            return@runCatching Result.Rejected("这个 PDF 页内容太多，拆开发或截图关键页")
                        }
                    }
                    Result.Ok(
                        AgentAttachment(
                            id = UUID.randomUUID().toString(),
                            kind = AgentAttachment.Kind.PDF,
                            displayName = name ?: "文档.pdf",
                            mimeType = "application/pdf",
                            sizeBytes = size,
                            pageDataUrls = pages,
                            pageCount = total,
                            thumbDataUrl = thumb,
                        ),
                    )
                }
            }
        }.getOrElse { Result.Rejected("读取 PDF 失败：${it.message ?: it.javaClass.simpleName}") }
    }

    /** 文本类附件的正文上限（字符）——超出截断并标注，不整本塞进上下文。 */
    private const val MAX_TEXT_CHARS = 24_000

    /**
     * 拍照入口的 Bitmap 直接进管线（不经过 URI）。
     * TakePicturePreview 给的是缩略图，尺寸小也在可发范围。
     */
    fun fromBitmap(context: Context, bitmap: Bitmap): Result {
        return runCatching {
            val bmp = bitmap.scaledTo(MAX_EDGE)
            val dataUrl = toJpegDataUrl(bmp, JPEG_QUALITY)
            if (dataUrl.length > MAX_PAYLOAD_BYTES) {
                return@runCatching Result.Rejected("这张照片太大，发不出去")
            }
            val thumb = toJpegDataUrl(bmp.scaledTo(THUMB_EDGE), 70)
            Result.Ok(
                AgentAttachment(
                    id = UUID.randomUUID().toString(),
                    kind = AgentAttachment.Kind.IMAGE,
                    displayName = "拍摄的照片",
                    mimeType = "image/jpeg",
                    sizeBytes = dataUrl.length.toLong(),
                    pageDataUrls = listOf(dataUrl),
                    thumbDataUrl = thumb,
                ),
            )
        }.getOrElse { Result.Rejected("处理照片失败：${it.message ?: it.javaClass.simpleName}") }
    }

    /**
     * 文本类文档（txt/md/代码/csv/log 与 docx）。docx = zip + word/document.xml，
     * 用正则剥标签取纯文本；其余按文本直读。
     */
    suspend fun fromDocumentUri(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        runCatching {
            val (name, size) = queryMeta(context, uri)
            val display = name ?: "文档"
            val lower = display.lowercase()
            val text = when {
                lower.endsWith(".docx") -> extractDocxText(context, uri)
                else -> readTextBounded(context, uri)
            } ?: return@runCatching Result.Rejected("这个文件读不出来")
            if (text.isBlank()) return@runCatching Result.Rejected("文件里没有可读的文字")
            val trimmed = if (text.length > MAX_TEXT_CHARS) {
                text.take(MAX_TEXT_CHARS) + "\n…（内容过长，已截断）"
            } else text
            Result.Ok(
                AgentAttachment(
                    id = UUID.randomUUID().toString(),
                    kind = AgentAttachment.Kind.TEXT,
                    displayName = display,
                    mimeType = context.contentResolver.getType(uri) ?: "text/plain",
                    sizeBytes = size,
                    pageDataUrls = emptyList(),
                    textContent = trimmed,
                ),
            )
        }.getOrElse { Result.Rejected("读取文件失败：${it.message ?: it.javaClass.simpleName}") }
    }

    private fun readTextBounded(context: Context, uri: Uri): String? {
        context.contentResolver.openInputStream(uri)?.use { ins ->
            val bytes = ins.readBytes().take(MAX_TEXT_CHARS * 3).toByteArray()
            return String(bytes, Charsets.UTF_8)
        }
        return null
    }

    /** docx：zip 里 word/document.xml，剥 XML 标签得纯文本（段落边界换成换行）。 */
    private fun extractDocxText(context: Context, uri: Uri): String? {
        context.contentResolver.openInputStream(uri)?.use { ins ->
            val zis = java.util.zip.ZipInputStream(ins)
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name == "word/document.xml") {
                    val xml = zis.readBytes().toString(Charsets.UTF_8)
                    return xml
                        .replace(Regex("</w:p>"), "\n")
                        .replace(Regex("<[^>]+>"), "")
                        .replace(Regex("&amp;"), "&").replace(Regex("&lt;"), "<")
                        .replace(Regex("&gt;"), ">").replace(Regex("&quot;"), "\"")
                        .replace(Regex("\n{3,}"), "\n\n")
                        .trim()
                }
                zis.closeEntry()
            }
        }
        return null
    }

    private fun queryMeta(context: Context, uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cur ->
                if (cur.moveToFirst()) {
                    val ni = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = cur.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = cur.getString(ni)
                    if (si >= 0) size = cur.getLong(si)
                }
            }
        }
        return name to size
    }

    /** 带 inSampleSize 的有界解码：先量尺寸再按目标边长降采样，避免原图直接进内存。 */
    private fun decodeBounded(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val ow = bounds.outWidth; val oh = bounds.outHeight
        if (ow <= 0 || oh <= 0) return null
        var sample = 1
        while (ow / (sample * 2) >= maxEdge && oh / (sample * 2) >= maxEdge) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        return raw.scaledTo(maxEdge)
    }

    private fun Bitmap.scaledTo(maxEdge: Int): Bitmap {
        val longer = maxOf(width, height)
        if (longer <= maxEdge) return this
        val scale = maxEdge.toFloat() / longer
        val w = (width * scale).toInt().coerceAtLeast(1)
        val h = (height * scale).toInt().coerceAtLeast(1)
        val out = Bitmap.createScaledBitmap(this, w, h, true)
        if (out != this && !isRecycled) recycle()
        return out
    }

    private fun toJpegDataUrl(bmp: Bitmap, quality: Int): String {
        val bos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, bos)
        return "data:image/jpeg;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    /** 从 dataUrl 还原 Bitmap（气泡缩略展示用）。 */
    fun bitmapFromDataUrl(dataUrl: String): Bitmap? = runCatching {
        val idx = dataUrl.indexOf("base64,")
        if (idx < 0) return null
        val bytes = Base64.decode(dataUrl.substring(idx + 7), Base64.NO_WRAP)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}

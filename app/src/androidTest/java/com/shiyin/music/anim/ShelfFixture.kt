package com.shiyin.music.anim

import android.content.Context

/**
 * 2026-12-13：给「同一歌手名下很多张专辑」造确定性曲库的 MediaStore 夹具。
 *
 * 为什么需要：横向专辑栏（artist_album_rail）、纵向展开列表（artist_album_full_list）
 * 都只有在歌手作品多到要滚动时才测得到"进入前在哪、返回后是否回到那一眼"。
 * 模拟器真实曲库里每位歌手最多 2 张专辑——列表根本不用滚动，T3 之前因此红在
 * "样本不足"。这里往 MediaStore 写 [count] 首**同歌手、不同专辑**的单曲 MP3
 * （真实 ID3v2.3 字节，走原扫描路径），用完由 [delete] 清干净，不污染其他用例。
 */
object ShelfFixture {
    const val ARTIST = "ZZSHELFARTIST"
    const val DATE_ADDED = 1_900_000_001L
    fun albumName(i: Int) = "ZZABL%02d".format(i)

    private const val RELATIVE_PATH = "Music/ZZShelf"

    private fun id3Frame(id: String, payload: ByteArray): ByteArray {
        val n = payload.size
        return id.toByteArray(Charsets.ISO_8859_1) +
            byteArrayOf((n shr 24).toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte()) +
            byteArrayOf(0, 0) + payload
    }

    private fun buildMp3(title: String, album: String): ByteArray {
        fun text(s: String) = byteArrayOf(3) + s.toByteArray(Charsets.UTF_8)
        val frames = id3Frame("TIT2", text(title)) +
            id3Frame("TPE1", text(ARTIST)) +
            id3Frame("TALB", text(album)) +
            id3Frame("TRCK", text("1"))
        val tagSize = frames.size + 1024
        val header = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0,
            ((tagSize shr 21) and 0x7F).toByte(), ((tagSize shr 14) and 0x7F).toByte(),
            ((tagSize shr 7) and 0x7F).toByte(), (tagSize and 0x7F).toByte(),
        )
        val frame = ByteArray(417).also {
            it[0] = 0xFF.toByte(); it[1] = 0xFB.toByte(); it[2] = 0x90.toByte(); it[3] = 0x00
        }
        val out = java.io.ByteArrayOutputStream()
        out.write(header); out.write(frames); out.write(ByteArray(1024))
        repeat(20) { out.write(frame) }
        return out.toByteArray()
    }

    /** 幂等铺夹具：先删同名歌手旧条目，再逐张插入。 */
    fun seed(ctx: Context, count: Int) {
        val resolver = ctx.contentResolver
        val coll = android.provider.MediaStore.Audio.Media
            .getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
        delete(ctx)
        for (i in 0 until count) {
            val album = albumName(i)
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Audio.Media.DISPLAY_NAME, "zz_shelf_$i.mp3")
                put(android.provider.MediaStore.Audio.Media.TITLE, "ZZT$i")
                put(android.provider.MediaStore.Audio.Media.ARTIST, ARTIST)
                put(android.provider.MediaStore.Audio.Media.ALBUM, album)
                put(android.provider.MediaStore.Audio.Media.ALBUM_ARTIST, ARTIST)
                put(android.provider.MediaStore.Audio.Media.TRACK, 1)
                put(android.provider.MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(android.provider.MediaStore.Audio.Media.RELATIVE_PATH, RELATIVE_PATH)
                put(android.provider.MediaStore.Audio.Media.IS_MUSIC, 1)
                put(android.provider.MediaStore.Audio.Media.DATE_ADDED, DATE_ADDED + i)
                put(android.provider.MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(coll, values)
                ?: throw AssertionError("夹具插入 MediaStore 失败 (album=$album)")
            resolver.openOutputStream(uri)?.use { it.write(buildMp3("ZZT$i", album)) }
                ?: throw AssertionError("夹具写不出字节流 (album=$album)")
            resolver.update(uri, android.content.ContentValues().apply {
                put(android.provider.MediaStore.Audio.Media.IS_PENDING, 0)
            }, null, null)
        }
    }

    fun delete(ctx: Context) {
        runCatching {
            ctx.contentResolver.delete(
                android.provider.MediaStore.Audio.Media
                    .getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY),
                "${android.provider.MediaStore.Audio.Media.ARTIST}=?",
                arrayOf(ARTIST),
            )
        }
    }
}

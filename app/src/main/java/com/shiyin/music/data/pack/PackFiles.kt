package com.shiyin.music.data.pack

import java.io.File
import java.security.MessageDigest

/** 资源包下载/落盘/校验的通用小工具（Kuromoji 与 UVR 共用，状态机各自独立）。 */
object PackFiles {

    fun sha256(file: File): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(1 shl 16).use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    /** 十六进制、大小写不敏感。 */
    fun verifySha256(file: File, expectedHex: String): Boolean {
        if (!file.isFile) return false
        val got = sha256(file) ?: return false
        return got.equals(expectedHex, ignoreCase = true)
    }

    fun dirBytes(dir: File): Long {
        if (!dir.isDirectory) return 0L
        var n = 0L
        dir.listFiles()?.forEach { if (it.isFile) n += it.length() }
        return n
    }

    /** 删目录/文件；返回是否已不存在。 */
    fun deleteQuietly(target: File): Boolean {
        if (!target.exists()) return true
        runCatching {
            if (target.isDirectory) target.deleteRecursively() else target.delete()
        }
        return !target.exists()
    }

    /**
     * 用已验证的新目录原子替换旧目录。
     * 同盘 rename；失败时尽量把旧目录放回，调用方必须把 false 当失败处理。
     */
    fun replaceDir(staging: File, target: File): Boolean {
        val old = File(target.parentFile, target.name + ".old")
        deleteQuietly(old)
        if (target.exists() && !target.renameTo(old)) return false
        if (!staging.renameTo(target)) {
            if (old.exists() && !target.exists()) old.renameTo(target)
            return false
        }
        deleteQuietly(old)
        return true
    }
}
package com.shiyin.music.data.audio

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import com.shiyin.music.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 只描述能从源文件或系统音轨确认的信息；解码器输出 PCM 宽度不是源位深。 */
data class AudioTechnicalInfo(
    val codec: String = "",
    val bitDepth: Int? = null,
    val sampleRate: Int? = null,
    val bitrate: Int? = null,
    val bitrateIsAverage: Boolean = false,
    val channels: Int? = null,
    val bpm: Int? = null,
) {
    fun badges(): List<String> = buildList {
        if (codec.isNotBlank()) add(codec)
        bitDepth?.let { add("${it}bit") }
        sampleRate?.let { add(formatSampleRate(it)) }
        bitrate?.let { add(if (bitrateIsAverage) "≈${it / 1000}kbps" else "${it / 1000}kbps") }
        channels?.takeIf { it > 2 }?.let { add("${it}声道") }
        if (isEmpty()) add("未识别")
    }
}

fun formatSampleRate(rate: Int): String =
    if (rate % 1000 == 0) "${rate / 1000}kHz" else "%.1fkHz".format(rate / 1000.0)

fun parseFlacStreamInfo(bytes: ByteArray): Pair<Int, Int>? {
    if (bytes.size < 42 || !bytes.copyOfRange(0, 4).contentEquals("fLaC".toByteArray())) return null
    // STREAMINFO starts after fLaC + 4-byte metadata block header; packed 20/12/3/5 bits.
    val offset = 18
    val packed = ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xffffffffL
    val sampleRate = (packed ushr 12).toInt()
    val bitDepth = (((packed ushr 4) and 0x1fL) + 1L).toInt()
    return sampleRate.takeIf { it > 0 }?.let { it to bitDepth }
}

object AudioTechnicalInfoReader {
    suspend fun read(context: Context, track: Track): AudioTechnicalInfo = withContext(Dispatchers.IO) {
        var result = AudioTechnicalInfo()
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, track.uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("audio/")) continue
                val rate = format.runCatching { getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrNull()
                val bitrate = format.runCatching { getInteger(MediaFormat.KEY_BIT_RATE) }.getOrNull()
                val channels = format.runCatching { getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrNull()
                val codec = when {
                    mime == "audio/flac" || track.dataPath.endsWith(".flac", true) -> "FLAC"
                    mime.contains("mp4a") || track.dataPath.endsWith(".aac", true) -> "AAC"
                    mime == "audio/mpeg" || track.dataPath.endsWith(".mp3", true) -> "MP3"
                    mime.contains("alac") || track.dataPath.endsWith(".alac", true) -> "ALAC"
                    mime.contains("opus") -> "OPUS"
                    track.dataPath.endsWith(".wav", true) -> "WAV"
                    track.dataPath.endsWith(".dsf", true) || track.dataPath.endsWith(".dff", true) -> "DSD"
                    else -> track.dataPath.substringAfterLast('.', "").uppercase()
                }
                result = AudioTechnicalInfo(codec, null, rate, bitrate, false, channels)
                break
            }
        } catch (_: Exception) {
        } finally {
            runCatching { extractor.release() }
        }
        val path = track.dataPath
        if (path.endsWith(".flac", true)) {
            runCatching {
                java.io.File(path).inputStream().use { input ->
                    val header = ByteArray(42)
                    var total = 0
                    while (total < header.size) {
                        val n = input.read(header, total, header.size - total)
                        if (n < 0) break
                        total += n
                    }
                    if (total == header.size) parseFlacStreamInfo(header)?.let { (rate, depth) ->
                        result = result.copy(codec = "FLAC", sampleRate = rate, bitDepth = depth)
                    }
                }
            }
        }
        val averageBitrate = if (result.bitrate == null && track.durationMs > 0L && track.sizeBytes > 0L)
            (track.sizeBytes * 8_000L / track.durationMs).toInt() else null
        result.copy(
            bitrate = result.bitrate ?: averageBitrate,
            bitrateIsAverage = result.bitrate == null && averageBitrate != null,
            bpm = readBpmTag(path),
        )
    }

    /** 只从 ID3v2 TBPM / FLAC Vorbis BPM 读取；读不到返回 null，不猜。 */
    private fun readBpmTag(path: String): Int? = runCatching {
        val bytes = java.io.File(path).inputStream().use { it.readNBytes(256 * 1024) }
        when {
            bytes.size > 10 && bytes.copyOfRange(0, 4).contentEquals("fLaC".toByteArray()) -> {
                val text = String(bytes, Charsets.ISO_8859_1)
                Regex("(?im)^(?:BPM|TBPM)=([0-9]{1,3})\\s*$").find(text)?.groupValues?.get(1)?.toIntOrNull()
            }
            bytes.size > 10 && bytes[0].toInt() == 0x49 && bytes[1].toInt() == 0x44 && bytes[2].toInt() == 0x33 -> {
                val pos = Regex("(?i)TBPM").find(String(bytes, Charsets.ISO_8859_1))?.range?.last
                if (pos == null) null else {
                    val start = pos + 5
                    String(bytes, start.coerceAtMost(bytes.size), (bytes.size - start).coerceIn(0, 4))
                        .filter { it.isDigit() }.take(3).toIntOrNull()
                }
            }
            else -> null
        }
    }.getOrNull()?.takeIf { it in 1..400 }
}

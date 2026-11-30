package com.shiyin.music.data.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.shiyin.music.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/** 当前曲目的 BPM：标签优先，无标签时按需轻量测算并缓存。 */
object BpmEstimator {
    private const val TARGET_RATE = 11_025
    private const val SAMPLE_SECONDS = 20
    private const val MAX_SAMPLES = TARGET_RATE * SAMPLE_SECONDS
    private val memory = object : LinkedHashMap<String, Int>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>?) = size > 32
    }

    fun cacheKey(track: Track): String = "track:${track.id}"

    fun cached(context: Context, key: String): Int? = synchronized(memory) {
        memory[key] ?: context.getSharedPreferences("bpm_cache", Context.MODE_PRIVATE)
            .getInt(key, 0).takeIf { it in 1..400 }?.also { memory[key] = it }
    }

    fun put(context: Context, key: String, bpm: Int) {
        synchronized(memory) { memory[key] = bpm }
        context.getSharedPreferences("bpm_cache", Context.MODE_PRIVATE).edit().putInt(key, bpm).apply()
    }

    suspend fun estimate(context: Context, track: Track): Int? = withContext(Dispatchers.Default) {
        val key = cacheKey(track)
        cached(context, key)?.let { return@withContext it }
        val decoded = decodeMiddle(context, track) ?: return@withContext null
        estimateFromPcm(decoded.first, decoded.second)?.also { put(context, key, it) }
    }

    /** 纯算法：100Hz 能量包络 + 正差分 + 自相关，结果折叠到 65..175。 */
    fun estimateFromPcm(samples: FloatArray, sampleRate: Int): Int? {
        if (samples.size < sampleRate || sampleRate <= 0) return null
        val frame = (sampleRate / 100).coerceAtLeast(1)
        val frames = samples.size / frame
        if (frames < 200) return null
        val energy = FloatArray(frames) { i ->
            var sum = 0f
            val start = i * frame
            for (j in start until start + frame) { val v = samples[j]; sum += v * v }
            kotlin.math.sqrt(sum / frame)
        }
        val onset = FloatArray(frames) { i -> if (i == 0) 0f else (energy[i] - energy[i - 1]).coerceAtLeast(0f) }
        val mean = onset.average().toFloat()
        for (i in onset.indices) onset[i] = (onset[i] - mean).coerceAtLeast(0f)
        val minLag = (60.0 * 100 / 175).roundToInt().coerceAtLeast(1)
        val maxLag = (60.0 * 100 / 65).roundToInt().coerceAtMost(frames / 2)
        var bestLag = 0
        var best = 0.0
        for (lag in minLag..maxLag) {
            var s = 0.0
            for (i in 0 until frames - lag) s += onset[i] * onset[i + lag]
            if (s > best) { best = s; bestLag = lag }
        }
        if (bestLag == 0) return null
        var bpm = (60.0 * 100 / bestLag).roundToInt()
        while (bpm < 65) bpm *= 2
        while (bpm > 175) bpm = (bpm / 2.0).roundToInt()
        return bpm.takeIf { it in 65..175 }
    }

    private fun decodeMiddle(context: Context, track: Track): Pair<FloatArray, Int>? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, track.uri, null)
            val audioTrack = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(audioTrack)
            val inputFormat = extractor.getTrackFormat(audioTrack)
            val duration = inputFormat.runCatching { getLong(MediaFormat.KEY_DURATION) }.getOrDefault(track.durationMs * 1000L)
            extractor.seekTo((duration * 0.35).toLong(), MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()
            val out = FloatArray(MAX_SAMPLES)
            var outSize = 0
            var sourceRate = 0
            var channels = 1
            var floatPcm = false
            val info = MediaCodec.BufferInfo()
            val deadlineUs = extractor.sampleTime.coerceAtLeast(0L) + SAMPLE_SECONDS * 1_000_000L
            var inputDone = false
            var guard = 0
            while (outSize < MAX_SAMPLES && guard++ < 4000) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = decoder.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                when (val outIdx = decoder.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = decoder.outputFormat
                        sourceRate = f.runCatching { getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(0)
                        channels = f.runCatching { getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(1).coerceAtLeast(1)
                        floatPcm = f.runCatching { getInteger(MediaFormat.KEY_PCM_ENCODING) }.getOrNull() == 4
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outIdx >= 0) {
                        if (sourceRate == 0) {
                            sourceRate = decoder.outputFormat.runCatching { getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(44_100)
                            channels = decoder.outputFormat.runCatching { getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(2).coerceAtLeast(1)
                        }
                        val buf = decoder.getOutputBuffer(outIdx)
                        if (buf != null && info.size > 0) {
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            if (floatPcm) buf.order(ByteOrder.nativeOrder())
                            else buf.order(ByteOrder.nativeOrder())
                            val step = (sourceRate / TARGET_RATE).coerceAtLeast(1)
                            var frameNo = 0
                            while (buf.remaining() >= (if (floatPcm) 4 * channels else 2 * channels) && outSize < MAX_SAMPLES) {
                                var sum = 0f
                                repeat(channels) {
                                    sum += if (floatPcm) buf.float else buf.short / 32768f
                                }
                                if (frameNo % step == 0) out[outSize++] = sum / channels
                                frameNo++
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || info.presentationTimeUs > deadlineUs) break
                    }
                }
            }
            if (sourceRate == 0 || outSize < 2000) return null
            return out.copyOf(outSize) to (sourceRate / (sourceRate / TARGET_RATE).coerceAtLeast(1))
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}

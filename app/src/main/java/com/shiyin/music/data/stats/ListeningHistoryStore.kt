package com.shiyin.music.data.stats

import androidx.room.withTransaction
import com.shiyin.music.data.db.AppDatabase
import com.shiyin.music.data.db.PlayEventEntity
import com.shiyin.music.data.db.PlaySessionRefEntity
import com.shiyin.music.data.split.PlayKind
import java.time.ZoneId
import java.util.UUID

/** 一次播放尝试的内存身份；只有达到 PlaySessionTracker 的有效门槛才交给 store 落库。 */
class ListeningHistoryStore(
    private val db: AppDatabase,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val sessions = java.util.concurrent.ConcurrentHashMap<Long, PendingSession>()

    data class PendingSession(
        val key: String,
        val trackId: Long,
        val startedAt: Long,
        var countedAt: Long? = null,
    )

    fun start(sessionId: Long, trackId: Long, now: Long = System.currentTimeMillis()) {
        sessions[sessionId] = PendingSession(UUID.randomUUID().toString(), trackId, now)
    }

    suspend fun saveProgress(
        sessionId: Long,
        trackId: Long,
        playedDurationMs: Long,
        durationSec: Int,
        albumId: Long,
        kind: String,
        now: Long = System.currentTimeMillis(),
    ): PlayEventEntity? {
        val pending = sessions[sessionId] ?: return null
        if (pending.trackId != trackId || playedDurationMs <= 0L) return null
        return db.withTransaction {
            val dao = db.dao()
            val ref = dao.playSessionRef(pending.key)
            val countedAt = pending.countedAt ?: now.also { pending.countedAt = it }
            val existingEvent = ref?.let { dao.playEvent(it.eventId) }
            val previousMs = existingEvent?.playedDurationMs?.coerceAtLeast(0L) ?: 0L
            val previousSlices = ref?.let { dao.listeningDaySlicesForEvent(it.eventId) }.orEmpty()
            val deltaMs = (playedDurationMs - previousMs).coerceAtLeast(0L)
            val missingMs = if (existingEvent != null) deltaMs else (playedDurationMs - previousSlices.sumOf { it.playedDurationMs }).coerceAtLeast(0L)
            val eventId = ref?.eventId ?: run {
                val id = dao.insertPlayEvent(
                    PlayEventEntity(
                        mediaId = trackId,
                        playedAt = countedAt,
                        startedAt = pending.startedAt,
                        durationSec = durationSec,
                        playedSec = (playedDurationMs / 1000L).toInt(),
                        playedDurationMs = playedDurationMs,
                        albumId = albumId,
                        completed = true,
                        kind = kind,
                    ),
                )
                dao.bindPlaySession(PlaySessionRefEntity(pending.key, id))
                id
            }
            val event = PlayEventEntity(
                id = eventId,
                mediaId = trackId,
                playedAt = countedAt,
                startedAt = pending.startedAt,
                durationSec = durationSec,
                playedSec = (playedDurationMs / 1000L).toInt(),
                playedDurationMs = playedDurationMs,
                albumId = albumId,
                completed = true,
                kind = kind,
            )
            dao.finalizePlayEvent(eventId, event.playedSec, playedDurationMs)
            if (missingMs > 0L) {
                val slices = intervalDaySlices(ListeningInterval(now - missingMs, missingMs), zone).map { (date, ms) ->
                    val dayKey = date.year * 10_000 + date.monthValue * 100 + date.dayOfMonth
                    com.shiyin.music.data.db.ListeningDaySliceEntity(eventId, dayKey, ms, now)
                }
                dao.addListeningDaySlices(slices)
            }
            event
        }
    }

    suspend fun rebuildMissingDaySlices() {
        db.withTransaction {
            val dao = db.dao()
            dao.completedTrackEvents().forEach { event ->
                val saved = dao.listeningDaySlicesForEvent(event.id).sumOf { it.playedDurationMs }
                val duration = playedMillis(event)
                if (saved == 0L && duration > 0L) {
                    dao.saveListeningDaySlices(daySlicesForEvent(event, event.playedAt, zone))
                }
            }
        }
    }
}

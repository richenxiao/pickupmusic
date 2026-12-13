package com.shiyin.music.data.ai

import com.google.gson.JsonParser

/** 「AI 排时间」的模型输出解析与本地专辑匹配；网络与数据库不进入这层。 */
object AlbumDateResponse {
    data class Result(
        val datesByAlbumKey: Map<String, String>,
        val unresolvedNames: List<String>,
    )

    /** albums = albumKey / albumId / 本地显示名；未识别项保留给调用方明确反馈。 */
    fun parse(raw: String, albums: List<Triple<String, Long, String>>): Result {
        val byName = mutableMapOf<String, String>()
        runCatching {
            val root = JsonParser.parseString(
                com.shiyin.music.data.firstBalancedJsonObject(normalizeJson(raw)) ?: "",
            ).asJsonObject
            root.getAsJsonArray("albums")?.forEach { element ->
                val item = element?.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
                val name = item.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: return@forEach
                val date = item.get("date")?.takeIf { it.isJsonPrimitive }?.asString ?: return@forEach
                val iso = normalizeDate(date) ?: return@forEach
                byName[canon(name)] = iso
            }
        }
        val resolved = linkedMapOf<String, String>()
        val unresolved = mutableListOf<String>()
        for ((key, _, name) in albums) {
            val normalized = canon(name)
            val date = byName[normalized] ?: byName.entries.firstOrNull { (candidate, _) ->
                normalized.isNotEmpty() && candidate.isNotEmpty() &&
                    (candidate.contains(normalized) || normalized.contains(candidate))
            }?.value
            if (date == null) unresolved += name else resolved[key] = date
        }
        return Result(resolved, unresolved)
    }

    /** 年/月可只给已知部分；拒绝非法月份、日期以及 2025-13 这类前缀误命中。 */
    internal fun normalizeDate(raw: String): String? {
        val match = Regex("""^(\d{4})(?:-(\d{1,2})(?:-(\d{1,2}))?)?$""").find(raw.trim()) ?: return null
        val year = match.groupValues[1].toInt()
        val month = match.groupValues[2].ifEmpty { "1" }.toInt()
        val day = match.groupValues[3].ifEmpty { "1" }.toInt()
        if (year !in 1000..2999 || month !in 1..12) return null
        val maxDay = java.time.YearMonth.of(year, month).lengthOfMonth()
        if (day !in 1..maxDay) return null
        return "%04d-%02d-%02d".format(year, month, day)
    }

    internal fun canon(raw: String): String = raw
        .replace(Regex("[(（\\[【].*?[)）\\]】]"), "")
        .replace(Regex("""\s+"""), "")
        .lowercase()

    private fun normalizeJson(raw: String): String = buildString(raw.length) {
        for (ch in raw) when (ch) {
            '｛' -> append('{'); '｝' -> append('}')
            '“', '”', '＂' -> append('"')
            '，' -> append(','); '：' -> append(':')
            in '０'..'９' -> append('0' + (ch.code - '０'.code))
            else -> append(ch)
        }
    }
}

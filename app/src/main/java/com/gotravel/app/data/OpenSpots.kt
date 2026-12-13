package com.gotravel.app.data

import android.content.Context
import org.json.JSONObject
import java.io.BufferedReader

/**
 * 开放景区数据（assets/spots-open.jsonl，一行一个地点）。
 *
 * 数据来源：mapi.aabb.live 开放 API（免费、无需 Key），底层为
 * OpenStreetMap（ODbL 1.0）、Wikidata（CC0）、中文维基百科（CC BY-SA 4.0）
 * 与文化和旅游部公开名录；坐标为 GCJ-02，可直接与高德底图对齐。
 *
 * 字段压缩成短键以控制包体：n 名称 / c 城市 / y 纬度 / x 经度 / k 类别 /
 * v 建议停留分钟 / p 门票 / a 行政区划 / g 标签 / u 唯一号。
 *
 * 全国 15 万条，用 NDJSON + 流式解析 + 分批写库，避免一次性吃掉上百兆内存。
 */
object OpenSpots {

    private const val ASSET = "spots-open.jsonl"

    /** 一次写库的批量，兼顾内存与事务开销 */
    private const val CHUNK = 4000

    /**
     * 把资产里的景点灌进数据库。
     * @return 实际写入条数；版本已是最新时返回 0
     */
    suspend fun importInto(
        context: Context,
        db: GoTravelDatabase,
        version: Int,
        keyVer: String,
        existing: Set<String>
    ): Int {
        val prefs = context.getSharedPreferences("gotravel_seed", Context.MODE_PRIVATE)
        if (prefs.getInt(keyVer, 0) >= version) return 0

        val seen = existing.toHashSet()
        var total = 0
        var batch = ArrayList<PoEntity>(CHUNK)

        context.assets.open(ASSET).bufferedReader().use { reader: BufferedReader ->
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) continue
                val poi = runCatching { parseLine(line) }.getOrNull() ?: continue
                if (!seen.add(poi.city + "|" + poi.name)) continue
                batch.add(poi)
                if (batch.size >= CHUNK) {
                    db.poDao().insertAll(batch)
                    total += batch.size
                    batch = ArrayList(CHUNK)
                }
            }
        }
        if (batch.isNotEmpty()) {
            db.poDao().insertAll(batch)
            total += batch.size
        }
        prefs.edit().putInt(keyVer, version).apply()
        return total
    }

    private fun parseLine(line: String): PoEntity? {
        val o = JSONObject(line)
        val name = o.optString("n").trim()
        val city = o.optString("c").trim()
        if (name.isEmpty() || city.isEmpty()) return null
        val lat = o.optDouble("y", 0.0)
        val lng = o.optDouble("x", 0.0)
        if (lat == 0.0 || lng == 0.0) return null

        val uid = o.optString("u").trim()
        val id = if (uid.isNotEmpty()) "open-$uid" else "open-$city-${name.hashCode()}"

        val tags = ArrayList<String>(3)
        o.optJSONArray("g")?.let { g ->
            for (j in 0 until g.length()) g.optString(j).takeIf { it.isNotEmpty() }?.let { tags.add(it) }
        }
        val price = o.optString("p").takeIf { it.isNotEmpty() && it != "null" }

        return PoEntity(
            id = id,
            name = name,
            city = city,
            lat = lat,
            lng = lng,
            category = o.optString("k").ifEmpty { "sight" },
            openTime = null,
            closeTime = null,
            closedDays = null,
            visitMinutes = o.optInt("v", 90),
            price = price,
            address = o.optString("a"),
            tags = tags,
            coverImage = null,
            source = "open",
            verified = true
        )
    }
}

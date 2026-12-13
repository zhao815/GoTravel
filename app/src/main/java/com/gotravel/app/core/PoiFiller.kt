package com.gotravel.app.core

import com.amap.api.services.core.AMapException
import com.amap.api.services.core.PoiItem
import com.amap.api.services.poisearch.PoiResult
import com.amap.api.services.poisearch.PoiSearch
import com.gotravel.app.data.PoEntity
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * 从高德 POI 分类接口补全「美食 / 住宿」。
 * 景区数据有开放接口，餐饮住宿只能走地图厂商的分类检索，所以必须有 Key 才能拉。
 * 只写本地库，不上传，不缓存 Key。
 */
object PoiFiller {

    const val TYPE_FOOD = "050000"   // 餐饮服务
    const val TYPE_HOTEL = "100000"  // 住宿服务

    private const val PAGE_SIZE = 25

    fun typeOf(category: String): String? = when (category) {
        "food" -> TYPE_FOOD
        "hotel" -> TYPE_HOTEL
        else -> null
    }

    /**
     * @param pages 抓几页（每页 25 条），4 页≈100 个地点
     */
    suspend fun fetch(context: android.content.Context, city: String, type: String, pages: Int = 4): List<PoEntity> {
        val out = ArrayList<PoEntity>(pages * PAGE_SIZE)
        val seen = HashSet<String>()
        for (page in 1..pages) {
            val items = searchPage(context, city, type, page) ?: break
            if (items.isEmpty()) break
            for (p in items) {
                val name = p.title?.trim().orEmpty()
                val point = p.latLonPoint ?: continue
                if (name.isEmpty() || !seen.add(name)) continue
                out += PoEntity(
                    id = "amap-" + type.takeLast(2) + "-" + city + "-" + name.hashCode(),
                    name = name,
                    city = city,
                    lat = point.latitude,
                    lng = point.longitude,
                    category = if (type == TYPE_FOOD) "food" else "hotel",
                    openTime = null,
                    closeTime = null,
                    closedDays = null,
                    visitMinutes = 60,
                    price = null,
                    address = p.snippet?.trim().orEmpty().ifEmpty { city },
                    tags = listOf(if (type == TYPE_FOOD) "美食" else "住宿"),
                    coverImage = null,
                    source = "amap",
                    verified = true
                )
            }
        }
        return out
    }

    private suspend fun searchPage(
        context: android.content.Context,
        city: String,
        type: String,
        page: Int
    ): List<PoiItem>? = withTimeoutOrNull(12_000) {
        suspendCancellableCoroutine<List<PoiItem>?> { cont ->
            val query = PoiSearch.Query("", type, city).apply {
                pageSize = PAGE_SIZE
                pageNum = page
                cityLimit = true
            }
            val search = PoiSearch(context, query)
            search.setOnPoiSearchListener(object : PoiSearch.OnPoiSearchListener {
                override fun onPoiSearched(result: PoiResult?, code: Int) {
                    if (!cont.isActive) return
                    cont.resume(
                        if (code == AMapException.CODE_AMAP_SUCCESS) {
                            result?.pois?.toList().orEmpty()
                        } else null
                    )
                }

                override fun onPoiItemSearched(item: PoiItem?, code: Int) {}
            })
            runCatching { search.searchPOIAsyn() }.onFailure { cont.resume(null) }
        }
    } ?: emptyList()
}

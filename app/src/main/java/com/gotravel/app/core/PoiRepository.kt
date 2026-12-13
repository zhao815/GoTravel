package com.gotravel.app.core

import com.gotravel.app.data.CommentEntity
import com.gotravel.app.data.GeoPoint
import com.gotravel.app.data.GoTravelDatabase
import com.gotravel.app.data.NearbyItem
import com.gotravel.app.data.PoEntity
import com.gotravel.app.data.PoiItem
import com.gotravel.app.data.PostEntity

class PoiRepository(private val db: GoTravelDatabase) {

    suspend fun pois(categories: Set<String>): List<PoiItem> {
        val all = if (categories.isEmpty()) db.poDao().allVerified() else db.poDao().byCategories(categories.toList())
        return decorate(all)
    }

    /** 单个城市的地点：全国 15 万条，绝不能再整表进内存 */
    suspend fun poisForCity(city: String): List<PoiItem> = decorate(db.poDao().byCity(city))

    suspend fun countsByCity(): Map<String, Int> = db.poDao().countsByCity()

    // 地点可能上万条，帖子/评论一次性取出来在内存里归组，避免逐点查库
    private suspend fun decorate(all: List<PoEntity>): List<PoiItem> {
        if (all.isEmpty()) return emptyList()
        val postsByPoi = db.postDao().allPublished().groupBy { it.poiId }
        val commentsByPoi = db.commentDao().allWithPoi().groupBy { it.poiId }
        return all.map { poi ->
            toItem(poi, postsByPoi[poi.id].orEmpty(), commentsByPoi[poi.id].orEmpty())
        }
    }

    // 评分与建议停留都由「大家发的帖子 + 评论」综合算出，不再手工设置：
    // 评分 = 所有打分（帖子星级 + 评论星级）的平均，保留一位小数；
    // 建议停留 = 所有反馈时长的中位数；没有任何反馈时退回地点自带的估算值。
    private suspend fun toItem(poi: PoEntity): PoiItem =
        toItem(poi, db.postDao().publishedByPoi(poi.id), db.commentDao().byPoi(poi.id))

    private fun toItem(poi: PoEntity, posts: List<PostEntity>, comments: List<CommentEntity>): PoiItem {
        val ratings = posts.mapNotNull { it.rating.takeIf { r -> r in 1..5 } } +
            comments.mapNotNull { it.rating?.takeIf { r -> r in 1..5 } }
        val stays = (posts.mapNotNull { it.stayMinutes } + comments.mapNotNull { it.stayMinutes })
            .filter { it in 1..1440 }
            .sorted()
        return PoiItem(
            poi = if (stays.isEmpty()) poi else poi.copy(visitMinutes = stays.median()),
            rating = if (ratings.isEmpty()) null else (Math.round(ratings.average() * 10) / 10.0),
            postCount = posts.size
        )
    }

    private fun List<Int>.median(): Int =
        if (size % 2 == 1) this[size / 2] else (this[size / 2 - 1] + this[size / 2]) / 2

    suspend fun poiById(id: String): PoiItem? {
        val poi = db.poDao().byId(id) ?: return null
        return toItem(poi)
    }

    suspend fun poisByIds(ids: List<String>): List<PoiItem> =
        ids.mapNotNull { id -> db.poDao().byId(id) }.map { toItem(it) }

    suspend fun nearby(category: String, lat: Double, lng: Double, excludeId: String): List<NearbyItem> {
        val pois = db.poDao().nearby(category, lat, lng, excludeId, 3)
        return pois.map { NearbyItem(it, haversineKm(GeoPoint(lat, lng), GeoPoint(it.lat, it.lng))) }
    }

    suspend fun addUserPoi(
        name: String,
        city: String,
        category: String,
        lat: Double,
        lng: Double,
        address: String,
        visitMinutes: Int
    ): PoEntity {
        val poi = PoEntity(
            id = "user-${System.currentTimeMillis()}",
            name = name.trim(),
            city = city,
            lat = lat,
            lng = lng,
            category = category,
            openTime = null,
            closeTime = null,
            closedDays = null,
            visitMinutes = visitMinutes,
            price = null,
            address = address.trim(),
            tags = emptyList(),
            coverImage = null,
            source = "user",
            verified = true
        )
        db.poDao().insertOne(poi)
        return poi
    }

    suspend fun setVisitMinutes(id: String, minutes: Int) = db.poDao().updateVisitMinutes(id, minutes)
}

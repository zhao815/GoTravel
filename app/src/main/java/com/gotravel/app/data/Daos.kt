package com.gotravel.app.data

interface PoDao {
    suspend fun insertAll(pois: List<PoEntity>)

    suspend fun insertOne(poi: PoEntity)

    suspend fun updateVisitMinutes(id: String, minutes: Int)

    suspend fun allVerified(): List<PoEntity>

    /** 只取某个城市的地点，全国 15 万条时不能全量进内存 */
    suspend fun byCity(city: String): List<PoEntity>

    /** 每个城市的地点数量，用于城市面板上的角标 */
    suspend fun countsByCity(): Map<String, Int>

    suspend fun byId(id: String): PoEntity?

    suspend fun byCategories(categories: List<String>): List<PoEntity>

    suspend fun nearby(category: String, lat: Double, lng: Double, excludeId: String, limit: Int): List<PoEntity>
}

interface PostDao {
    suspend fun insert(post: PostEntity): Long

    suspend fun publishedByPoi(poiId: String): List<PostEntity>

    /** 一次取出全部已发布帖子，用于大批量地点列表的评分/停留统计（避免逐点查询） */
    suspend fun allPublished(): List<PostEntity>

    suspend fun byId(id: String): PostEntity?

    suspend fun updateStatus(id: String, status: PostStatus)

    suspend fun publishedCount(poiId: String): Int

    suspend fun avgRating(poiId: String): Double?
}

interface CommentDao {
    suspend fun insert(comment: CommentEntity): Long

    suspend fun byPost(postId: String): List<CommentEntity>

    suspend fun countByPost(postId: String): Int

    suspend fun byPoi(poiId: String): List<CommentEntity>

    /** 一次取出全部带 pois 归属的评论，用于批量统计 */
    suspend fun allWithPoi(): List<CommentEntity>

    suspend fun countByPoi(poiId: String): Int
}

interface TripDao {
    suspend fun upsert(trip: TripEntity)

    suspend fun active(userId: String): TripEntity?

    /** 按行程 id 取（行程按城市分条存，id = trip-guest-城市） */
    suspend fun byId(id: String): TripEntity?

    suspend fun clear(userId: String)
}

interface MatrixCacheDao {
    suspend fun put(entity: MatrixCacheEntity)

    suspend fun get(key: String, freshBefore: Long): MatrixCacheEntity?
}

interface LegDao {
    suspend fun getMany(keys: List<String>, freshBefore: Long): Map<String, LegEntity>

    suspend fun putAll(legs: List<LegEntity>)
}

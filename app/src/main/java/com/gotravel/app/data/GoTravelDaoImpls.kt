package com.gotravel.app.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun List<String>.encodePipe(): String = joinToString("|")

internal fun String?.decodePipeList(): List<String> =
    this?.split("|")?.filter { it.isNotEmpty() } ?: emptyList()

internal fun Cursor.stringOrNull(column: String): String? {
    val i = getColumnIndexOrThrow(column)
    return if (isNull(i)) null else getString(i)
}

internal fun Cursor.intOrNull(column: String): Int? {
    val i = getColumnIndexOrThrow(column)
    return if (isNull(i)) null else getInt(i)
}

internal fun Cursor.longOrNull(column: String): Long? {
    val i = getColumnIndexOrThrow(column)
    return if (isNull(i)) null else getLong(i)
}

internal fun Cursor.doubleOrNull(column: String): Double? {
    val i = getColumnIndexOrThrow(column)
    return if (isNull(i)) null else getDouble(i)
}

internal fun Cursor.boolOrNull(column: String): Boolean? {
    val i = getColumnIndexOrThrow(column)
    return if (isNull(i)) null else getInt(i) != 0
}

internal fun Cursor.toPoEntity(): PoEntity = PoEntity(
    id = getString(getColumnIndexOrThrow("id")),
    name = getString(getColumnIndexOrThrow("name")),
    city = getString(getColumnIndexOrThrow("city")),
    lat = getDouble(getColumnIndexOrThrow("lat")),
    lng = getDouble(getColumnIndexOrThrow("lng")),
    category = getString(getColumnIndexOrThrow("category")),
    openTime = stringOrNull("openTime"),
    closeTime = stringOrNull("closeTime"),
    closedDays = stringOrNull("closedDays"),
    visitMinutes = intOrNull("visitMinutes"),
    price = stringOrNull("price"),
    address = getString(getColumnIndexOrThrow("address")),
    tags = stringOrNull("tags").decodePipeList(),
    coverImage = stringOrNull("coverImage"),
    source = getString(getColumnIndexOrThrow("source")),
    verified = boolOrNull("verified") ?: false
)

internal fun PoEntity.toContentValues(): ContentValues = ContentValues().apply {
    put("id", id)
    put("name", name)
    put("city", city)
    put("lat", lat)
    put("lng", lng)
    put("category", category)
    put("openTime", openTime)
    put("closeTime", closeTime)
    put("closedDays", closedDays)
    put("visitMinutes", visitMinutes)
    put("price", price)
    put("address", address)
    put("tags", tags.encodePipe())
    put("coverImage", coverImage)
    put("source", source)
    put("verified", if (verified) 1 else 0)
}

internal fun Cursor.toPostEntity(): PostEntity = PostEntity(
    id = getString(getColumnIndexOrThrow("id")),
    poiId = getString(getColumnIndexOrThrow("poiId")),
    authorId = getString(getColumnIndexOrThrow("authorId")),
    content = getString(getColumnIndexOrThrow("content")),
    images = stringOrNull("images").decodePipeList(),
    rating = getInt(getColumnIndexOrThrow("rating")),
    createdAt = getLong(getColumnIndexOrThrow("createdAt")),
    likeCount = getInt(getColumnIndexOrThrow("likeCount")),
    status = PostStatus.fromCode(stringOrNull("status")),
    stayMinutes = intOrNull("stayMinutes"),
    cost = intOrNull("cost"),
    costKind = stringOrNull("costKind")
)

internal fun PostEntity.toContentValues(): ContentValues = ContentValues().apply {
    put("id", id)
    put("poiId", poiId)
    put("authorId", authorId)
    put("content", content)
    put("images", images.encodePipe())
    put("rating", rating)
    put("createdAt", createdAt)
    put("likeCount", likeCount)
    put("status", status.code)
    put("stayMinutes", stayMinutes)
    put("cost", cost)
    put("costKind", costKind)
}

internal fun Cursor.toCommentEntity(): CommentEntity = CommentEntity(
    id = getString(getColumnIndexOrThrow("id")),
    postId = getString(getColumnIndexOrThrow("postId")),
    authorId = getString(getColumnIndexOrThrow("authorId")),
    content = getString(getColumnIndexOrThrow("content")),
    createdAt = getLong(getColumnIndexOrThrow("createdAt")),
    parentId = stringOrNull("parentId"),
    poiId = stringOrNull("poiId"),
    rating = intOrNull("rating"),
    stayMinutes = intOrNull("stayMinutes"),
    cost = intOrNull("cost"),
    costKind = stringOrNull("costKind")
)

internal fun CommentEntity.toContentValues(): ContentValues = ContentValues().apply {
    put("id", id)
    put("postId", postId)
    put("authorId", authorId)
    put("content", content)
    put("createdAt", createdAt)
    put("parentId", parentId)
    put("poiId", poiId)
    put("rating", rating)
    put("stayMinutes", stayMinutes)
    put("cost", cost)
    put("costKind", costKind)
}

internal fun Cursor.toTripEntity(): TripEntity = TripEntity(
    id = getString(getColumnIndexOrThrow("id")),
    userId = getString(getColumnIndexOrThrow("userId")),
    city = getString(getColumnIndexOrThrow("city")),
    startType = getString(getColumnIndexOrThrow("startType")),
    startPoiId = stringOrNull("startPoiId"),
    startLat = doubleOrNull("startLat"),
    startLng = doubleOrNull("startLng"),
    startName = stringOrNull("startName"),
    poiIds = stringOrNull("poiIds").decodePipeList(),
    updatedAt = getLong(getColumnIndexOrThrow("updatedAt"))
)

internal fun TripEntity.toContentValues(): ContentValues = ContentValues().apply {
    put("id", id)
    put("userId", userId)
    put("city", city)
    put("startType", startType)
    put("startPoiId", startPoiId)
    put("startLat", startLat)
    put("startLng", startLng)
    put("startName", startName)
    put("poiIds", poiIds.encodePipe())
    put("updatedAt", updatedAt)
}

internal fun Cursor.toMatrixCacheEntity(): MatrixCacheEntity = MatrixCacheEntity(
    key = getString(getColumnIndexOrThrow("key")),
    matrixJson = getString(getColumnIndexOrThrow("matrixJson")),
    createdAt = getLong(getColumnIndexOrThrow("createdAt"))
)

internal fun MatrixCacheEntity.toContentValues(): ContentValues = ContentValues().apply {
    put("key", key)
    put("matrixJson", matrixJson)
    put("createdAt", createdAt)
}

private const val TABLE_POIS = "pois"
private const val TABLE_POSTS = "posts"
private const val TABLE_COMMENTS = "comments"
private const val TABLE_TRIPS = "trips"
private const val TABLE_MATRIX_CACHE = "matrix_cache"
private const val TABLE_LEG_CACHE = "leg_cache"

internal class PoDaoImpl(private val db: GoTravelDatabase) : PoDao {

    override suspend fun insertAll(pois: List<PoEntity>) = withContext(Dispatchers.IO) {
        val sdb = db.writableDatabase
        sdb.beginTransaction()
        try {
            for (p in pois) {
                sdb.insertWithOnConflict(TABLE_POIS, null, p.toContentValues(), SQLiteDatabase.CONFLICT_REPLACE)
            }
            sdb.setTransactionSuccessful()
        } finally {
            sdb.endTransaction()
        }
    }

    override suspend fun insertOne(poi: PoEntity) {
        withContext(Dispatchers.IO) {
            db.writableDatabase.insertWithOnConflict(
                TABLE_POIS, null, poi.toContentValues(), SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    override suspend fun updateVisitMinutes(id: String, minutes: Int) {
        withContext(Dispatchers.IO) {
            db.writableDatabase.execSQL(
                "UPDATE $TABLE_POIS SET visitMinutes = ? WHERE id = ?",
                arrayOf(minutes, id)
            )
        }
    }

    override suspend fun allVerified(): List<PoEntity> = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery("SELECT * FROM $TABLE_POIS WHERE verified = 1", null)
            .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toPoEntity()) } }
    }

    override suspend fun byCity(city: String): List<PoEntity> = withContext(Dispatchers.IO) {
        // 建议停留时长最能反映景点分量（5A 240 分、4A 150 分…），先用它排，
        // 让没人发过帖的城市也能把大景点排在前面，而不是按名字首字节乱序
        db.readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_POIS WHERE verified = 1 AND city = ? " +
                // 景点/公园优先，美食住宿压到后面（酒店停留 8 小时不该顶掉清源山）
                "ORDER BY CASE WHEN category IN ('hotel','food') THEN 1 ELSE 0 END, " +
                "IFNULL(visitMinutes, 60) DESC, " +
                // 同分时中文名优先，避免 OSM 里的英文/编号名顶到前面
                "CASE WHEN name GLOB '*[一-龥]*' THEN 0 ELSE 1 END, name",
            arrayOf(city)
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toPoEntity()) } }
    }

    override suspend fun countsByCity(): Map<String, Int> = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT city, COUNT(*) FROM $TABLE_POIS WHERE verified = 1 GROUP BY city", null
        ).use { cursor ->
            buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getInt(1)) }
        }
    }

    override suspend fun byId(id: String): PoEntity? = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery("SELECT * FROM $TABLE_POIS WHERE id = ?", arrayOf(id))
            .use { cursor -> if (cursor.moveToFirst()) cursor.toPoEntity() else null }
    }

    override suspend fun byCategories(categories: List<String>): List<PoEntity> = withContext(Dispatchers.IO) {
        val placeholders = categories.joinToString(",") { "?" }
        val args = arrayOfNulls<String>(categories.size)
        categories.forEachIndexed { i, v -> args[i] = v }
        db.readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_POIS WHERE verified = 1 AND category IN ($placeholders) ORDER BY name",
            args
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toPoEntity()) } }
    }

    override suspend fun nearby(
        category: String,
        lat: Double,
        lng: Double,
        excludeId: String,
        limit: Int
    ): List<PoEntity> = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_POIS WHERE verified = 1 AND category = ? AND id != ? " +
                "ORDER BY ((lat - ?) * (lat - ?) + (lng - ?) * (lng - ?)) LIMIT ?",
            arrayOf(
                category, excludeId,
                lat.toString(), lat.toString(), lng.toString(), lng.toString(),
                limit.toString()
            )
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toPoEntity()) } }
    }
}

internal class PostDaoImpl(private val db: GoTravelDatabase) : PostDao {

    override suspend fun insert(post: PostEntity): Long = withContext(Dispatchers.IO) {
        db.writableDatabase.insertWithOnConflict(
            TABLE_POSTS, null, post.toContentValues(), SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    override suspend fun publishedByPoi(poiId: String): List<PostEntity> = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_POSTS WHERE poiId = ? AND status = 'published' ORDER BY createdAt DESC",
            arrayOf(poiId)
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toPostEntity()) } }
    }

    override suspend fun allPublished(): List<PostEntity> = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_POSTS WHERE status = 'published' ORDER BY createdAt DESC", null
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toPostEntity()) } }
    }

    override suspend fun byId(id: String): PostEntity? = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery("SELECT * FROM $TABLE_POSTS WHERE id = ?", arrayOf(id))
            .use { cursor -> if (cursor.moveToFirst()) cursor.toPostEntity() else null }
    }

    override suspend fun updateStatus(id: String, status: PostStatus) {
        withContext(Dispatchers.IO) {
            val cv = ContentValues().apply { put("status", status.code) }
            db.writableDatabase.update(TABLE_POSTS, cv, "id = ?", arrayOf(id))
        }
    }

    override suspend fun publishedCount(poiId: String): Int = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_POSTS WHERE poiId = ? AND status = 'published'",
            arrayOf(poiId)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
    }

    override suspend fun avgRating(poiId: String): Double? = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT IFNULL(ROUND(AVG(rating), 1), -1) FROM $TABLE_POSTS WHERE poiId = ? AND status = 'published'",
            arrayOf(poiId)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getDouble(0) else null }
    }
}

internal class CommentDaoImpl(private val db: GoTravelDatabase) : CommentDao {

    override suspend fun insert(comment: CommentEntity): Long = withContext(Dispatchers.IO) {
        db.writableDatabase.insertWithOnConflict(
            TABLE_COMMENTS, null, comment.toContentValues(), SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    override suspend fun byPost(postId: String): List<CommentEntity> = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_COMMENTS WHERE postId = ? ORDER BY createdAt ASC",
            arrayOf(postId)
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toCommentEntity()) } }
    }

    override suspend fun countByPost(postId: String): Int = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_COMMENTS WHERE postId = ?",
            arrayOf(postId)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
    }

    override suspend fun byPoi(poiId: String): List<CommentEntity> = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_COMMENTS WHERE poiId = ? ORDER BY createdAt ASC",
            arrayOf(poiId)
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toCommentEntity()) } }
    }

    override suspend fun allWithPoi(): List<CommentEntity> = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_COMMENTS WHERE poiId IS NOT NULL AND poiId != '' ORDER BY createdAt ASC", null
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toCommentEntity()) } }
    }

    override suspend fun countByPoi(poiId: String): Int = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_COMMENTS WHERE poiId = ?",
            arrayOf(poiId)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
    }
}

internal class TripDaoImpl(private val db: GoTravelDatabase) : TripDao {

    override suspend fun upsert(trip: TripEntity) {
        withContext(Dispatchers.IO) {
            db.writableDatabase.insertWithOnConflict(
                TABLE_TRIPS, null, trip.toContentValues(), SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    override suspend fun active(userId: String): TripEntity? = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_TRIPS WHERE userId = ? ORDER BY updatedAt DESC LIMIT 1",
            arrayOf(userId)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.toTripEntity() else null }
    }

    override suspend fun byId(id: String): TripEntity? = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_TRIPS WHERE id = ? LIMIT 1",
            arrayOf(id)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.toTripEntity() else null }
    }

    override suspend fun clear(userId: String) {
        withContext(Dispatchers.IO) {
            db.writableDatabase.delete(TABLE_TRIPS, "userId = ?", arrayOf(userId))
        }
    }
}

internal class MatrixCacheDaoImpl(private val db: GoTravelDatabase) : MatrixCacheDao {

    override suspend fun put(entity: MatrixCacheEntity) {
        withContext(Dispatchers.IO) {
            db.writableDatabase.insertWithOnConflict(
                TABLE_MATRIX_CACHE, null, entity.toContentValues(), SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    override suspend fun get(key: String, freshBefore: Long): MatrixCacheEntity? = withContext(Dispatchers.IO) {
        db.readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_MATRIX_CACHE WHERE key = ? AND createdAt > ?",
            arrayOf(key, freshBefore.toString())
        ).use { cursor -> if (cursor.moveToFirst()) cursor.toMatrixCacheEntity() else null }
    }
}

internal class LegDaoImpl(private val db: GoTravelDatabase) : LegDao {

    override suspend fun getMany(keys: List<String>, freshBefore: Long): Map<String, LegEntity> =
        withContext(Dispatchers.IO) {
            if (keys.isEmpty()) return@withContext emptyMap()
            val out = LinkedHashMap<String, LegEntity>(keys.size)
            val sdb = db.readableDatabase
            keys.distinct().chunked(400).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                val args = chunk.toMutableList()
                args.add(freshBefore.toString())
                sdb.rawQuery(
                    "SELECT key, km, minutes, createdAt FROM leg_cache " +
                            "WHERE key IN ($placeholders) AND createdAt > ?",
                    args.toTypedArray()
                ).use { c ->
                    while (c.moveToNext()) {
                        out[c.getString(0)] = LegEntity(
                            key = c.getString(0), km = c.getDouble(1),
                            minutes = c.getDouble(2), createdAt = c.getLong(3)
                        )
                    }
                }
            }
            out
        }

    override suspend fun putAll(legs: List<LegEntity>) = withContext(Dispatchers.IO) {
        if (legs.isEmpty()) return@withContext
        val sdb = db.writableDatabase
        sdb.beginTransaction()
        try {
            for (l in legs) {
                val cv = ContentValues().apply {
                    put("key", l.key)
                    put("km", l.km)
                    put("minutes", l.minutes)
                    put("createdAt", l.createdAt)
                }
                sdb.insertWithOnConflict(TABLE_LEG_CACHE, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            sdb.setTransactionSuccessful()
        } finally {
            sdb.endTransaction()
        }
    }
}

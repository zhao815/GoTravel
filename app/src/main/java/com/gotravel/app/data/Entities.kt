package com.gotravel.app.data

enum class PostStatus(val code: String) {
    PENDING("pending"),
    PUBLISHED("published"),
    HIDDEN("hidden");

    companion object {
        fun fromCode(code: String?): PostStatus =
            entries.firstOrNull { it.code == code } ?: PUBLISHED
    }
}

data class PoEntity(
    val id: String,
    val name: String,
    val city: String,
    val lat: Double,
    val lng: Double,

    val category: String,
    val openTime: String?,
    val closeTime: String?,

    val closedDays: String?,

    val visitMinutes: Int?,

    val price: String?,
    val address: String,
    val tags: List<String>,

    val coverImage: String?,
    val source: String,
    val verified: Boolean
)

data class PostEntity(
    val id: String,
    val poiId: String,
    val authorId: String,
    val content: String,
    val images: List<String>,
    val rating: Int,
    val createdAt: Long,
    val likeCount: Int,
    val status: PostStatus,

    val stayMinutes: Int? = null,

    val cost: Int? = null,

    val costKind: String? = null
)

data class CommentEntity(
    val id: String,
    val postId: String,
    val authorId: String,
    val content: String,
    val createdAt: Long,
    val parentId: String?,

    val poiId: String? = null,

    val rating: Int? = null,
    val stayMinutes: Int? = null,

    val cost: Int? = null,

    val costKind: String? = null
)

data class CommentStats(
    val count: Int = 0,
    val stayCount: Int = 0,
    val medianStayMinutes: Int? = null,
    val ratingCount: Int = 0,
    val avgRating: Double? = null,
    val costCount: Int = 0,
    val medianCost: Int? = null,
    val costKind: String? = null
)

data class TripEntity(
    val id: String,
    val userId: String,
    val city: String,

    val startType: String,
    val startPoiId: String?,
    val startLat: Double?,
    val startLng: Double?,
    val startName: String?,

    val poiIds: List<String>,
    val updatedAt: Long
)

data class MatrixCacheEntity(
    val key: String,
    val matrixJson: String,
    val createdAt: Long
)

data class LegEntity(
    val key: String,
    val km: Double,
    val minutes: Double,
    val createdAt: Long
)

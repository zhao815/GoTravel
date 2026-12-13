package com.gotravel.app.data

data class PoiItem(
    val poi: PoEntity,
    val rating: Double?,
    val postCount: Int
)

data class CommentItem(val comment: CommentEntity)

data class NearbyItem(val poi: PoEntity, val distanceKm: Double)

enum class StartSource { CURRENT, IN_TRIP, MANUAL }

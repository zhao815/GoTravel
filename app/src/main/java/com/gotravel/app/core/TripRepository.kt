package com.gotravel.app.core

import com.gotravel.app.data.GoTravelDatabase
import com.gotravel.app.data.StartSource
import com.gotravel.app.data.TripEntity

/**
 * 行程按城市分开存：北京一条、深圳一条，互不干扰。
 * 早期版本只有一条全局行程（id=trip-guest，city 写死深圳），load 时会把它认领到对应城市。
 */
class TripRepository(private val db: GoTravelDatabase) {

    private val userId = "guest"

    data class TripState(
        val poiIds: List<String>,
        val start: StartChoice
    )

    data class StartChoice(
        val source: StartSource,
        val poiId: String? = null,
        val lat: Double? = null,
        val lng: Double? = null,
        val name: String? = null
    )

    private fun tripId(city: String) = "trip-guest-$city"

    private suspend fun find(city: String): TripEntity? {
        db.tripDao().byId(tripId(city))?.let { return it }
        // 兼容旧版单条行程：city 对得上才认领
        val legacy = db.tripDao().byId(LEGACY_ID) ?: return null
        return if (legacy.city == city) legacy else null
    }

    suspend fun load(city: String): TripState {
        val trip = find(city)
        val start = if (trip == null) StartChoice(StartSource.MANUAL, null, null, null, null) else
            StartChoice(
                source = runCatching { StartSource.valueOf(trip.startType) }.getOrDefault(StartSource.MANUAL),
                poiId = trip.startPoiId,
                lat = trip.startLat,
                lng = trip.startLng,
                name = trip.startName
            )
        return TripState(poiIds = trip?.poiIds ?: emptyList(), start = start)
    }

    suspend fun save(city: String, state: TripState) {
        val trip = TripEntity(
            id = tripId(city),
            userId = userId,
            city = city,
            startType = state.start.source.name,
            startPoiId = state.start.poiId,
            startLat = state.start.lat,
            startLng = state.start.lng,
            startName = state.start.name,
            poiIds = state.poiIds,
            updatedAt = System.currentTimeMillis()
        )
        db.tripDao().upsert(trip)
    }

    /** @return 该城行程里的地点数 */
    suspend fun togglePoi(city: String, poiId: String): Int {
        val state = load(city)
        val next = if (poiId in state.poiIds) state.poiIds - poiId else state.poiIds + poiId
        save(city, state.copy(poiIds = next))
        return next.size
    }

    suspend fun removePoi(city: String, poiId: String) {
        val state = load(city)
        save(city, state.copy(poiIds = state.poiIds - poiId))
    }

    suspend fun saveOrder(city: String, poiIds: List<String>) {
        val state = load(city)
        save(city, state.copy(poiIds = poiIds))
    }

    suspend fun reorder(city: String, from: Int, to: Int) {
        val state = load(city)
        val list = state.poiIds.toMutableList()
        if (from !in list.indices || to !in list.indices || from == to) return
        val item = list.removeAt(from)
        list.add(to, item)
        save(city, state.copy(poiIds = list))
    }

    private companion object {
        const val LEGACY_ID = "trip-guest"
    }
}

package com.gotravel.app.core

import com.gotravel.app.data.GeoPoint
import com.gotravel.app.data.LegDao
import com.gotravel.app.data.LegEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class Leg(val meters: Double, val seconds: Double)

data class MatrixResult(val km: DoubleArray, val minutes: DoubleArray, val road: Boolean)

interface DistanceMatrixProvider {
    suspend fun matrix(points: List<GeoPoint>): MatrixResult
}

internal fun haversineKm(a: GeoPoint, b: GeoPoint): Double {
    val r = 6371.0
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val s0 = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2).pow(2)
    // 浮点误差可能让 s 略大于 1，直接 sqrt(1-s) 会得到 NaN，先夹紧
    val s = s0.coerceIn(0.0, 1.0)
    return 2 * r * atan2(sqrt(s), sqrt(1 - s))
}

class StraightLineMatrixProvider : DistanceMatrixProvider {
    override suspend fun matrix(points: List<GeoPoint>): MatrixResult {
        val n = points.size
        val km = DoubleArray(n * n)
        val min = DoubleArray(n * n)
        for (i in 0 until n) for (j in i + 1 until n) {
            val d = haversineKm(points[i], points[j])
            km[i * n + j] = d; km[j * n + i] = d
            val m = d / 30.0 * 60.0
            min[i * n + j] = m; min[j * n + i] = m
        }
        return MatrixResult(km, min, road = false)
    }
}

private data class PairKey(val i: Int, val j: Int, val key: String)

class AmapMatrixProvider(
    private val legDao: LegDao,
    private val parallel: Int = 4,
    private val ttlMs: Long = 24 * 60 * 60 * 1000L
) : DistanceMatrixProvider {

    override suspend fun matrix(points: List<GeoPoint>): MatrixResult = withContext(Dispatchers.IO) {
        val n = points.size
        if (n <= 1) return@withContext MatrixResult(DoubleArray(1), DoubleArray(1), true)

        val pairs = ArrayList<PairKey>((n * (n - 1)) / 2)
        for (i in 0 until n) for (j in i + 1 until n) {
            pairs.add(PairKey(i, j, legKey(points[i], points[j])))
        }

        val cutoff = System.currentTimeMillis() - ttlMs
        val cached = legDao.getMany(pairs.map { it.key }.distinct(), cutoff)

        val km = DoubleArray(n * n)
        val min = DoubleArray(n * n)
        var road = true

        val missing = ArrayList<PairKey>()
        for (p in pairs) {
            val hit = cached[p.key]
            if (hit != null) {
                km[p.i * n + p.j] = hit.km; km[p.j * n + p.i] = hit.km
                min[p.i * n + p.j] = hit.minutes; min[p.j * n + p.i] = hit.minutes
            } else {
                missing.add(p)
            }
        }

        val fresh = ArrayList<LegEntity>(missing.size)
        if (missing.isNotEmpty()) {
            val ctx = appContextForCheck()
            val canUseAmap = ctx != null && AmapService.hasKey(ctx)
            if (!canUseAmap) road = false

            val sem = Semaphore(parallel.coerceAtLeast(1))
            val legs = coroutineScope {
                missing.map { p ->
                    async {
                        sem.withPermit {
                            val leg = if (canUseAmap) AmapService.drivingLeg(points[p.i], points[p.j]) else null
                            p to leg
                        }
                    }
                }.awaitAll()
            }
            for ((p, leg) in legs) {
                if (leg != null && leg.meters > 0) {
                    km[p.i * n + p.j] = leg.meters / 1000.0
                    km[p.j * n + p.i] = leg.meters / 1000.0
                    val minutes = leg.seconds / 60.0
                    min[p.i * n + p.j] = minutes
                    min[p.j * n + p.i] = minutes
                    fresh.add(
                        LegEntity(
                            key = p.key,
                            km = leg.meters / 1000.0,
                            minutes = minutes,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                } else {
                    road = false
                    val d = haversineKm(points[p.i], points[p.j])
                    km[p.i * n + p.j] = d; km[p.j * n + p.i] = d
                    val m = d / 30.0 * 60.0
                    min[p.i * n + p.j] = m; min[p.j * n + p.i] = m
                }
            }
            if (fresh.isNotEmpty()) legDao.putAll(fresh)
        }

        // 兜底：任何 NaN / 无穷大的距离换成直线距离，避免影响排序
        for (i in 0 until n) for (j in 0 until n) {
            if (i == j) continue
            val k = i * n + j
            if (km[k].isNaN() || km[k].isInfinite()) {
                val d = haversineKm(points[i], points[j])
                km[k] = d
                min[k] = d / 30.0 * 60.0
                road = false
            }
            if (min[k].isNaN() || min[k].isInfinite()) {
                min[k] = km[k] / 30.0 * 60.0
                road = false
            }
        }

        MatrixResult(km, min, road)
    }

    private fun legKey(a: GeoPoint, b: GeoPoint): String {
        val ka = "%.5f,%.5f".format(a.lat, a.lng)
        val kb = "%.5f,%.5f".format(b.lat, b.lng)
        return if (ka <= kb) "$ka>$kb" else "$kb>$ka"
    }

    private fun appContextForCheck() = com.gotravel.app.AppContainer.appContext
}

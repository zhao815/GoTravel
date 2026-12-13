package com.gotravel.app.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.amap.api.services.core.AMapException
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.help.Inputtips
import com.amap.api.services.help.InputtipsQuery
import com.amap.api.services.route.DriveRouteResult
import com.amap.api.services.route.BusRouteResult
import com.amap.api.services.route.RideRouteResult
import com.amap.api.services.route.RouteSearch
import com.amap.api.services.route.WalkRouteResult
import com.gotravel.app.data.GeoPoint
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLEncoder
import kotlin.coroutines.resume

enum class TravelMode(val t: Int) {
    DRIVING(0),
    TAXI(0),
    TRANSIT(1),
    WALKING(2),

    /** 1=公交 2=步行 3=骑行；高德把自行车、电动车、摩托都走骑行接口，只是估算速度不同 */
    BICYCLE(3),
    EBIKE(3),
    MOTORBIKE(3)
}

data class Tip(val name: String, val address: String, val point: GeoPoint?)

/** 公共交通方案：lines 是按乘坐顺序的线路名，如 ["地铁4号线", "地铁2号线"] */
data class TransitPlan(
    val lines: List<String>,
    val minutes: Int,
    val meters: Double,
    val walkMeters: Double
) {
    val transfers: Int get() = (lines.size - 1).coerceAtLeast(0)
}

object AmapService {

    private const val SOURCE = "gotravel"

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun hasKey(context: Context): Boolean = runCatching {
        AmapKeyStore.hasKey(context)
    }.getOrDefault(false)

    suspend fun drivingLeg(a: GeoPoint, b: GeoPoint, timeoutMs: Long = 9_000): Leg? {
        val ctx = appContext ?: return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Leg?> { cont ->
                val query = RouteSearch.DriveRouteQuery(
                    RouteSearch.FromAndTo(
                        LatLonPoint(a.lat, a.lng),
                        LatLonPoint(b.lat, b.lng)
                    ),
                    RouteSearch.DrivingDefault,
                    null, null, null
                )
                val search = RouteSearch(ctx)
                search.setRouteSearchListener(object : RouteSearch.OnRouteSearchListener {
                    override fun onDriveRouteSearched(result: DriveRouteResult?, code: Int) {
                        if (!cont.isActive) return
                        val path = result?.paths?.firstOrNull()
                        if (code == AMapException.CODE_AMAP_SUCCESS && path != null && path.distance > 0) {
                            cont.resume(
                                Leg(
                                    meters = path.distance.toDouble(),
                                    seconds = maxOf(path.duration.toDouble(), 1.0)
                                )
                            )
                        } else {
                            cont.resume(null)
                        }
                    }

                    override fun onBusRouteSearched(result: BusRouteResult?, code: Int) {}
                    override fun onWalkRouteSearched(result: WalkRouteResult?, code: Int) {}
                    override fun onRideRouteSearched(result: RideRouteResult?, code: Int) {}
                })
                search.calculateDriveRouteAsyn(query)
            }
        }
    }

    /**
     * 两点之间的公共交通方案（地铁 + 公交），返回按顺序的线路名。
     * 城市名必填，高德按城市检索公交线网；同城行程直接用当前城市。
     */
    suspend fun transitLeg(
        a: GeoPoint,
        b: GeoPoint,
        city: String,
        timeoutMs: Long = 8_000
    ): TransitPlan? {
        val ctx = appContext ?: return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<TransitPlan?> { cont ->
                val query = RouteSearch.BusRouteQuery(
                    RouteSearch.FromAndTo(
                        LatLonPoint(a.lat, a.lng),
                        LatLonPoint(b.lat, b.lng)
                    ),
                    RouteSearch.BusDefault,
                    city,
                    0
                )
                val search = RouteSearch(ctx)
                search.setRouteSearchListener(object : RouteSearch.OnRouteSearchListener {
                    override fun onBusRouteSearched(result: BusRouteResult?, code: Int) {
                        if (!cont.isActive) return
                        val path = result?.paths?.minByOrNull { it.duration }
                        if (code != AMapException.CODE_AMAP_SUCCESS || path == null || path.duration <= 0) {
                            cont.resume(null)
                            return
                        }
                        val lines = ArrayList<String>()
                        path.steps.orEmpty().forEach { step ->
                            val line = step.busLines?.firstOrNull()?.busLineName?.trim()
                            if (!line.isNullOrEmpty() && (lines.isEmpty() || lines.last() != line)) {
                                lines.add(line)
                            }
                        }
                        cont.resume(
                            TransitPlan(
                                lines = lines,
                                minutes = (path.duration / 60).toInt(),
                                meters = path.distance.toDouble(),
                                walkMeters = path.walkDistance.toDouble()
                            )
                        )
                    }

                    override fun onDriveRouteSearched(result: DriveRouteResult?, code: Int) {}
                    override fun onWalkRouteSearched(result: WalkRouteResult?, code: Int) {}
                    override fun onRideRouteSearched(result: RideRouteResult?, code: Int) {}
                })
                search.calculateBusRouteAsyn(query)
            }
        }
    }

    suspend fun inputTips(keyword: String, city: String = "深圳"): List<Tip> {
        val ctx = appContext ?: return emptyList()
        return withTimeoutOrNull(6_000) {
            suspendCancellableCoroutine<List<Tip>> { cont ->
                val search = Inputtips(ctx, InputtipsQuery(keyword, city))
                search.setInputtipsListener { tips, code ->
                    if (!cont.isActive) return@setInputtipsListener
                    if (code != AMapException.CODE_AMAP_SUCCESS || tips == null) {
                        cont.resume(emptyList())
                    } else {
                        cont.resume(
                            tips.mapNotNull { t ->
                                val p = t.point ?: return@mapNotNull null
                                Tip(t.name ?: "", t.address ?: "", GeoPoint(p.latitude, p.longitude))
                            }
                        )
                    }
                }
                search.requestInputtipsAsyn()
            }
        } ?: emptyList()
    }

    fun openNavigation(
        context: Context,
        from: GeoPoint?,
        fromName: String,
        to: GeoPoint,
        toName: String,
        mode: TravelMode
    ): Boolean {
        val app = buildString {
            append("amapuri://route/plan/?sourceApplication=").append(SOURCE)
            append("&dev=0&t=").append(mode.t)
            if (from != null) {
                append("&slat=").append(from.lat).append("&slon=").append(from.lng)
                append("&sname=").append(enc(fromName))
            }
            append("&dlat=").append(to.lat).append("&dlon=").append(to.lng)
            append("&dname=").append(enc(toName))
        }
        val web = buildString {
            append("https://uri.amap.com/navigation?callnative=1&src=").append(SOURCE)
            if (from != null) {
                append("&from=").append(from.lng).append(",").append(from.lat)
                append(",").append(enc(fromName))
            }
            append("&to=").append(to.lng).append(",").append(to.lat).append(",").append(enc(toName))
            append("&mode=").append(
                when (mode) {
                    TravelMode.DRIVING, TravelMode.TAXI -> "car"
                    TravelMode.TRANSIT -> "bus"
                    TravelMode.WALKING -> "walk"
                    TravelMode.BICYCLE, TravelMode.EBIKE, TravelMode.MOTORBIKE -> "ride"
                }
            )
        }
        return launch(context, app) || launch(context, web)
    }

    fun openPointNavigation(context: Context, point: GeoPoint, name: String): Boolean {
        val app = "androidamap://navi?sourceApplication=$SOURCE&poiname=${enc(name)}" +
                "&lat=${point.lat}&lon=${point.lng}&dev=0&style=2"
        val web = "https://uri.amap.com/marker?position=${point.lng},${point.lat}" +
                "&name=${enc(name)}&src=$SOURCE&callnative=1"
        return launch(context, app) || launch(context, web)
    }

    private fun launch(context: Context, uri: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

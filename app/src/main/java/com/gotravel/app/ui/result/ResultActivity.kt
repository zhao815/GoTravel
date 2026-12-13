package com.gotravel.app.ui.result

import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.PolylineOptions
import com.google.android.material.button.MaterialButton
import com.gotravel.app.AppContainer
import com.gotravel.app.R
import com.gotravel.app.core.AmapService
import com.gotravel.app.core.DayPlan
import com.gotravel.app.core.MatrixResult
import com.gotravel.app.core.PlanPoint
import com.gotravel.app.core.PlanRow
import com.gotravel.app.core.RoutePlanner
import com.gotravel.app.core.RowState
import com.gotravel.app.core.TravelMode
import com.gotravel.app.core.TransitPlan
import com.gotravel.app.core.TspCore
import com.gotravel.app.data.GeoPoint
import com.gotravel.app.data.PoiItem
import com.gotravel.app.ui.util.MarkerBitmaps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ResultActivity : AppCompatActivity() {

    private lateinit var mapView: MapView
    private var aMap: AMap? = null

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: RouteAdapter
    private lateinit var summary: TextView
    private lateinit var statDistance: TextView
    private lateinit var statPoints: TextView
    private lateinit var statTime: TextView
    private lateinit var banner: TextView
    private lateinit var btnRestore: MaterialButton
    private lateinit var loadingBox: View
    private lateinit var loadingProgress: ProgressBar
    private lateinit var loadingText: TextView
    private lateinit var btnRetry: MaterialButton

    private var matrix: MatrixResult? = null
    /** 当前出行方式对应的矩阵（切换模式后重排/恢复必须用它，否则时间按驾车算） */
    private var activeMatrix: MatrixResult? = null
    private var points: List<PlanPoint> = emptyList()
    private var startName: String = "起点"
    private var startGeo: GeoPoint = GeoPoint(22.5405, 113.9440)
    private var recommended: IntArray = IntArray(0)
    private var current: IntArray = IntArray(0)
    private var planResult: com.gotravel.app.core.PlanResult? = null
    private var travelMode = TravelMode.DRIVING
    private var city = "深圳"

    /** 公共交通换乘线路缓存：起终点坐标 → 方案；transitAsked 记已请求过的段 */
    private val transitCache = HashMap<String, TransitPlan>()
    private val transitAsked = HashSet<String>()
    private var transitLoading = false
    private var transitJob: kotlinx.coroutines.Job? = null

    /** 打卡记录：poiId -> 打卡时间戳，存在 SharedPreferences，不动数据库 */
    private val visited = HashMap<String, Long>()
    private lateinit var visitedPrefs: android.content.SharedPreferences

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.result_page)

        mapView = findViewById(R.id.result_map)
        if (amapKeyReady()) {
            mapView.onCreate(savedInstanceState)
            mapReady = true
            aMap = runCatching { mapView.map }.getOrNull()
            aMap?.uiSettings?.isZoomControlsEnabled = false
            aMap?.uiSettings?.isTiltGesturesEnabled = false
        } else {
            mapView.visibility = View.GONE
        }

        findViewById<MaterialButton>(R.id.btn_back).setOnClickListener { finish() }

        recycler = findViewById(R.id.route_recycler)
        summary = findViewById(R.id.summary)
        statDistance = findViewById(R.id.stat_distance)
        statPoints = findViewById(R.id.stat_points)
        statTime = findViewById(R.id.stat_time)
        banner = findViewById(R.id.banner)
        btnRestore = findViewById(R.id.btn_restore)
        loadingBox = findViewById(R.id.loading_box)
        loadingProgress = findViewById(R.id.loading_progress)
        loadingText = findViewById(R.id.loading_text)
        btnRetry = findViewById(R.id.btn_retry)

        adapter = RouteAdapter(
            onNav = { row, next -> navigate(row, next) },
            onToggleVisited = { row -> toggleVisited(row) },
            onOpen = { row -> openPoi(row) }
        )
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter
        attachDrag()

        findViewById<View>(R.id.mode_row).setOnClickListener { v ->
            com.gotravel.app.ui.util.Haptics.tap(v)
            showModeSheet()
        }
        btnRetry.setOnClickListener { v ->
            com.gotravel.app.ui.util.Haptics.tap(v)
            load()
        }
        btnRestore.setOnClickListener { v ->
            com.gotravel.app.ui.util.Haptics.confirm(v)
            restoreRecommended()
        }

        startName = intent.getStringExtra(EXTRA_START_NAME).orEmpty().ifBlank { "起点" }
        city = intent.getStringExtra(EXTRA_CITY).orEmpty().ifBlank { "深圳" }
        startGeo = GeoPoint(
            intent.getDoubleExtra(EXTRA_START_LAT, 22.5405),
            intent.getDoubleExtra(EXTRA_START_LNG, 113.9440)
        )

        visitedPrefs = getSharedPreferences("trip_visited", MODE_PRIVATE)
        loadVisited()

        updateModeRow()
        load()
    }

    private fun loadVisited() {
        val raw = visitedPrefs.getString("map", "").orEmpty()
        visited.clear()
        raw.split(";").forEach { pair ->
            val parts = pair.split(":")
            if (parts.size == 2) {
                val id = parts[0].trim()
                val at = parts[1].trim().toLongOrNull() ?: return@forEach
                if (id.isNotEmpty()) visited[id] = at
            }
        }
    }

    private fun saveVisited() {
        val raw = visited.entries.joinToString(";") { "${it.key}:${it.value}" }
        visitedPrefs.edit().putString("map", raw).apply()
    }

    private fun toggleVisited(row: PlanRow) {
        val id = row.point?.id ?: return
        com.gotravel.app.ui.util.Haptics.tap(window.decorView)
        if (visited.containsKey(id)) {
            visited.remove(id)
        } else {
            visited[id] = System.currentTimeMillis()
        }
        saveVisited()
        adapter.notifyDataSetChanged()
        updateSummary()
    }

    private fun openPoi(row: PlanRow) {
        val id = row.point?.id ?: return
        com.gotravel.app.ui.util.Haptics.tap(window.decorView)
        startActivity(
            android.content.Intent(this, com.gotravel.app.ui.detail.DetailActivity::class.java).apply {
                putExtra(com.gotravel.app.ui.detail.DetailActivity.EXTRA_POI_ID, id)
            }
        )
    }

    private fun load() {
        val ids = intent.getStringExtra(EXTRA_POI_IDS).orEmpty()
            .split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (ids.isEmpty()) {
            showError("没有可排的点位，先回地图挑几个")
            return
        }
        showLoading()

        scope.launch {
            try {
                val items = withContext(Dispatchers.IO) {
                    AppContainer.ensureSeeded()
                    AppContainer.poiRepository.poisByIds(ids)
                }
                if (items.isEmpty()) {
                    showError("点位不存在了，请回地图重新挑")
                    return@launch
                }
                val keep = items.filter { item ->
                    val out = FloatArray(1)
                    android.location.Location.distanceBetween(
                        startGeo.lat, startGeo.lng, item.poi.lat, item.poi.lng, out
                    )
                    out[0] > 100f
                }.ifEmpty { items }
                points = keep.map { it.toPlanPoint() }

                val all = listOf(startGeo) + points.map { GeoPoint(it.lat, it.lng) }
                val m = withContext(Dispatchers.IO) { AppContainer.matrixProvider.matrix(all) }
                matrix = m
                activeMatrix = modeMatrix(m, travelMode)

                recommended = recommendedOrder()
                current = recommended.copyOf()
                planResult = RoutePlanner.reflow(m, startName, points, recommended)

                render()
                hideLoading()
            } catch (e: Exception) {
                android.util.Log.e("ResultActivity", "load failed", e)
                showError(e.message ?: "路线计算失败")
            }
        }
    }

    private fun recommendedOrder(): IntArray {
        val m = matrix ?: return IntArray(0)
        val geo = points.size + 1
        val hotelPos = points.indices.filter { points[it].category == "hotel" }
        if (hotelPos.isEmpty()) return TspCore.solve(m.km, geo, 0)

        val out = arrayListOf(0)
        var startNode = 0
        var cursor = 0
        for (h in hotelPos) {
            val seg = (cursor until h).toList()
            if (seg.isNotEmpty()) out.addAll(solveSegment(m, startNode, seg, geo))
            out.add(h + 1)
            startNode = h + 1
            cursor = h + 1
        }
        val tail = (cursor until points.size).toList()
        if (tail.isNotEmpty()) out.addAll(solveSegment(m, startNode, tail, geo))
        return out.toIntArray()
    }

    private fun solveSegment(m: MatrixResult, startNode: Int, seg: List<Int>, geo: Int): List<Int> {
        val nodes = listOf(startNode) + seg.map { it + 1 }
        val k = nodes.size
        val sub = DoubleArray(k * k)
        for (i in 0 until k) {
            for (j in 0 until k) {
                sub[i * k + j] = m.km[nodes[i] * geo + nodes[j]]
            }
        }
        return TspCore.solve(sub, k, 0).drop(1).map { nodes[it] }
    }

    private fun render() {
        val plan = planResult ?: return
        adapter.rows = plan.rows
        adapter.notifyDataSetChanged()
        updateSummary()
        banner.visibility = if (plan.road) View.GONE else View.VISIBLE
        drawRoute(current)
        refreshTransit()
    }

    /** 只拿平面坐标做 key，顺序变了也能复用之前查到的方案 */
    private fun legKey(a: GeoPoint, b: GeoPoint): String =
        String.format(java.util.Locale.US, "%.5f,%.5f|%.5f,%.5f", a.lat, a.lng, b.lat, b.lng)

    private fun geoOf(row: PlanRow): GeoPoint? =
        row.point?.let { GeoPoint(it.lat, it.lng) } ?: startGeo

    /**
     * 公共交通模式才查换乘线路：按已经定好的顺序，给相邻每段各请求一次高德公交方案，
     * 只做展示用，不参与排序；没有 Key 或非公共交通模式直接跳过。
     */
    private fun refreshTransit() {
        if (travelMode != TravelMode.TRANSIT || !amapKeyReady()) {
            transitLoading = false
            adapter.notifyDataSetChanged()
            return
        }
        val rows = planResult?.rows ?: return
        val pending = ArrayList<Pair<Int, Pair<GeoPoint, GeoPoint>>>()
        for (i in rows.indices) {
            if (rows[i].legKm <= 0) continue
            val next = rows.getOrNull(i + 1) ?: continue
            val a = geoOf(rows[i]) ?: continue
            val b = geoOf(next) ?: continue
            val key = legKey(a, b)
            if (key !in transitAsked) pending.add(i to (a to b))
        }
        transitLoading = pending.isNotEmpty()
        if (transitLoading) adapter.notifyDataSetChanged()
        if (pending.isEmpty()) return

        transitJob?.cancel()
        transitJob = scope.launch {
            for ((index, pair) in pending) {
                val key = legKey(pair.first, pair.second)
                val plan = runCatching {
                    AmapService.transitLeg(pair.first, pair.second, city)
                }.getOrNull()
                // 查到了才记下来，失败的下次进页面还能再试
                if (plan != null) {
                    transitCache[key] = plan
                    transitAsked.add(key)
                }
                if (travelMode != TravelMode.TRANSIT) return@launch
                if (index < adapter.itemCount) adapter.notifyItemChanged(index)
            }
            transitLoading = false
            adapter.notifyDataSetChanged()
        }
    }

    private fun updateSummary() {
        val plan = planResult ?: return
        val totalMinutes = plan.days.sumOf { it.totalMinutes }
        statDistance.text = String.format(java.util.Locale.CHINA, "%.1f", plan.totalKm)
        statPoints.text = points.size.toString()
        statTime.text = RoutePlanner.formatDuration(totalMinutes)
        val doneCount = points.count { visited.containsKey(it.id) }
        val total = points.size
        summary.text = when {
            total > 0 && doneCount >= total -> getString(R.string.result_all_done)
            doneCount > 0 -> getString(
                R.string.result_summary_progress, doneCount, total, getString(R.string.result_stats_note)
            )
            else -> getString(R.string.result_stats_note)
        }
        val extra = matrix?.let { TspCore.extraKm(it.km, recommended, current) } ?: 0.0
        btnRestore.visibility = if (extra > 0.05) View.VISIBLE else View.GONE
    }

    private fun restoreRecommended() {
        if (recommended.isEmpty()) return
        current = recommended.copyOf()
        reflowAndRender(notifyMove = null)
        updateSummary()
    }

    private fun setMode(mode: TravelMode) {
        if (mode == travelMode) return
        travelMode = mode
        updateModeRow()
        val m = matrix ?: return
        val mm = modeMatrix(m, mode)
        activeMatrix = mm
        planResult = RoutePlanner.reflow(mm, startName, points, current)
        render()
    }

    private fun modeMatrix(m: MatrixResult, mode: TravelMode): MatrixResult {
        if (mode == TravelMode.DRIVING || mode == TravelMode.TAXI) return m
        val speed = speedOf(mode)
        val t = DoubleArray(m.km.size) { i ->
            if (m.km[i] > 0) m.km[i] / speed * 60.0 else 0.0
        }
        return MatrixResult(m.km.copyOf(), t, m.road)
    }

    private fun speedOf(mode: TravelMode): Double = when (mode) {
        TravelMode.WALKING -> 5.0
        TravelMode.BICYCLE -> 15.0
        TravelMode.EBIKE -> 22.0
        TravelMode.MOTORBIKE -> 35.0
        TravelMode.TRANSIT -> 18.0
        else -> 30.0
    }

    private fun taxiFare(km: Double): Int = (13 + maxOf(0.0, km - 3) * 2.4).toInt()

    private fun updateModeRow() {
        findViewById<TextView>(R.id.mode_row_text).text =
            getString(R.string.mode_row, modeLabel(travelMode))
    }

    private fun travelModes() = listOf(
        TravelMode.DRIVING, TravelMode.TAXI, TravelMode.TRANSIT,
        TravelMode.BICYCLE, TravelMode.EBIKE, TravelMode.MOTORBIKE, TravelMode.WALKING
    )

    private fun showModeSheet() {
        val view = LayoutInflater.from(this).inflate(R.layout.sheet_mode, null)
        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        dialog.setContentView(view)
        val list = view.findViewById<android.widget.LinearLayout>(R.id.mode_list)
        val density = resources.displayMetrics.density

        travelModes().forEach { mode ->
            val row = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(
                    (16 * density).toInt(), (12 * density).toInt(),
                    (16 * density).toInt(), (12 * density).toInt()
                )
                isClickable = true
                setBackgroundResource(com.gotravel.app.R.drawable.bg_row_press)
            }
            val label = TextView(this).apply {
                text = modeLabel(mode)
                setTextColor(ContextCompat.getColor(this@ResultActivity, R.color.colorOnSurface))
                textSize = 17f
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
            }
            val sub = TextView(this).apply {
                text = modeEtaText(mode)
                setTextColor(ContextCompat.getColor(this@ResultActivity, R.color.colorOnSurfaceVariant))
                textSize = 13f
                setPadding(0, 0, (10 * density).toInt(), 0)
            }
            val check = TextView(this).apply {
                text = if (mode == travelMode) "✓" else ""
                setTextColor(ContextCompat.getColor(this@ResultActivity, R.color.colorPrimary))
                textSize = 17f
            }
            row.addView(label); row.addView(sub); row.addView(check)
            row.setOnClickListener {
                com.gotravel.app.ui.util.Haptics.tap(it)
                dialog.dismiss()
                setMode(mode)
            }
            list.addView(row)
        }
        dialog.show()
    }

    private fun modeEtaText(mode: TravelMode): String {
        val m = matrix ?: return ""
        if (current.size < 2) return ""
        val geo = points.size + 1
        val minutes = if (mode == TravelMode.DRIVING || mode == TravelMode.TAXI) {
            var sum = 0.0
            for (k in 1 until current.size) {
                sum += m.minutes[current[k - 1] * geo + current[k]]
            }
            sum
        } else {
            TspCore.totalDistance(current, m.km) / speedOf(mode) * 60.0
        }
        val km = TspCore.totalDistance(current, m.km)
        val cost = if (mode == TravelMode.TAXI) {
            " · " + getString(R.string.mode_taxi_cost, taxiFare(km))
        } else ""
        return RoutePlanner.formatDuration(minutes.toInt()) + cost
    }

    private fun attachDrag() {
        val cb = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
            override fun getMovementFlags(rv: RecyclerView, vh: RecyclerView.ViewHolder): Int {
                if (vh.adapterPosition == RecyclerView.NO_POSITION) return 0
                if (vh.adapterPosition == 0) return 0
                return super.getMovementFlags(rv, vh)
            }

            override fun canDropOver(
                rv: RecyclerView, current: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder
            ): Boolean = target.adapterPosition > 0

            override fun onMove(
                rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder
            ): Boolean {
                val from = vh.adapterPosition
                val to = target.adapterPosition
                if (from <= 0 || to <= 0 || from == to) return false
                moveIndex(from, to)
                adapter.notifyItemMoved(from, to)
                reflowAndRender(notifyMove = Pair(from, to))
                return true
            }

            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun clearView(rv: RecyclerView, vh: RecyclerView.ViewHolder) {
                super.clearView(rv, vh)
                drawRoute(current)
                updateSummary()
            }
        }
        ItemTouchHelper(cb).attachToRecyclerView(recycler)
    }

    private fun moveIndex(from: Int, to: Int) {
        if (from !in current.indices || to !in current.indices) return
        val moved = current[from]
        if (from < to) {
            for (k in from until to) current[k] = current[k + 1]
        } else {
            for (k in from downTo to + 1) current[k] = current[k - 1]
        }
        current[to] = moved
    }

    private fun reflowAndRender(notifyMove: Pair<Int, Int>?) {
        val m = activeMatrix ?: matrix ?: return
        planResult = RoutePlanner.reflow(m, startName, points, current)
        adapter.rows = planResult!!.rows
        if (notifyMove == null) {
            adapter.notifyDataSetChanged()
        } else {
            adapter.notifyItemRangeChanged(0, adapter.itemCount)
        }
        banner.visibility = if (planResult!!.road) View.GONE else View.VISIBLE
    }

    private fun drawRoute(order: IntArray) {
        val map = aMap ?: return
        if (order.isEmpty()) return
        map.clear()

        val coords = coordsOf(order)
        val latLngs = coords.map { LatLng(it.lat, it.lng) }

        if (latLngs.size >= 2) {
            val line = PolylineOptions()
                .addAll(latLngs)
                .width(14f)
                .color(ContextCompat.getColor(this, R.color.colorPrimary))
            map.addPolyline(line)
        }

        order.forEachIndexed { position, idx ->
            val p = coords[position]
            val row = planResult?.rows?.getOrNull(position)
            val label = when {
                position == 0 -> "起"
                row?.isHotel == true -> "住"
                else -> position.toString()
            }
            val icon = if (label == "住") MarkerBitmaps.lodging(this) else MarkerBitmaps.badge(this, label)
            map.addMarker(
                MarkerOptions()
                    .position(LatLng(p.lat, p.lng))
                    .icon(icon)
                    .anchor(0.5f, 0.5f)
                    .title(nameOf(position))
            )
        }

        if (latLngs.size == 1) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(latLngs[0], 16f))
            return
        }
        mapView.post {
            runCatching {
                val builder = LatLngBounds.Builder()
                latLngs.forEach { builder.include(it) }
                map.moveCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 110))
            }.onFailure {
                map.moveCamera(CameraUpdateFactory.newLatLngZoom(latLngs[0], 13f))
            }
        }
    }

    private fun coordsOf(order: IntArray): List<GeoPoint> =
        order.map { idx -> if (idx == 0) startGeo else GeoPoint(points[idx - 1].lat, points[idx - 1].lng) }

    private fun nameOf(position: Int): String =
        if (position == 0) startName else planResult?.rows?.getOrNull(position)?.point?.name.orEmpty()

    private fun navigate(row: PlanRow, next: PlanRow?) {
        com.gotravel.app.ui.util.Haptics.tap(window.decorView)
        val from = coordsOfPoint(row)
        val to = next?.let { coordsOfPoint(it) } ?: return
        AmapService.openNavigation(this, from, nameOfRow(row), to, nameOfRow(next), travelMode)
    }

    private fun coordsOfPoint(row: PlanRow): GeoPoint =
        row.point?.let { GeoPoint(it.lat, it.lng) } ?: startGeo

    private fun nameOfRow(row: PlanRow): String = row.point?.name ?: startName

    private fun showLoading() {
        loadingBox.visibility = View.VISIBLE
        loadingProgress.visibility = View.VISIBLE
        loadingText.text = getString(R.string.result_loading)
        btnRetry.visibility = View.GONE
    }

    private fun hideLoading() {
        loadingBox.visibility = View.GONE
    }

    private fun showError(msg: String) {
        loadingBox.visibility = View.VISIBLE
        loadingProgress.visibility = View.GONE
        loadingText.text = msg
        btnRetry.visibility = View.VISIBLE
    }

    private fun amapKeyReady(): Boolean = runCatching {
        val info = packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
        val key = info.metaData?.getString("com.amap.api.v2.apikey").orEmpty().trim()
        key.isNotBlank() && !key.startsWith("REPLACE")
    }.getOrDefault(false)

    private var mapReady = false

    override fun onResume() { super.onResume(); if (mapReady) mapView.onResume() }
    override fun onPause() { super.onPause(); if (mapReady) mapView.onPause() }
    override fun onDestroy() { super.onDestroy(); if (mapReady) mapView.onDestroy() }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState); if (mapReady) mapView.onSaveInstanceState(outState)
    }

    private inner class RouteAdapter(
        private val onNav: (PlanRow, PlanRow?) -> Unit,
        private val onToggleVisited: (PlanRow) -> Unit,
        private val onOpen: (PlanRow) -> Unit
    ) : RecyclerView.Adapter<RouteAdapter.VH>() {

        var rows: List<PlanRow> = emptyList()

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val card: com.google.android.material.card.MaterialCardView = view.findViewById(R.id.route_card)
            val dayHeader: TextView = view.findViewById(R.id.day_header)
            val dayHint: TextView = view.findViewById(R.id.day_hint)
            val dayLate: TextView = view.findViewById(R.id.day_late)
            val legRow: View = view.findViewById(R.id.leg_row)
            val legText: TextView = view.findViewById(R.id.leg_text)
            val legLine: TextView = view.findViewById(R.id.leg_line)
            val badge: TextView = view.findViewById(R.id.badge)
            val name: TextView = view.findViewById(R.id.name)
            val meta: TextView = view.findViewById(R.id.meta)
            val nav: MaterialButton = view.findViewById(R.id.nav_btn)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_route_point, parent, false))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val row = rows[position]

            // 不分天：整条线一路算下来，不再显示“第 N 天”
            holder.dayHeader.visibility = View.GONE
            holder.dayHint.visibility = View.GONE
            holder.dayLate.visibility = if (row.state == RowState.LATE) View.VISIBLE else View.GONE
            if (row.state == RowState.LATE) {
                holder.dayLate.text = getString(
                    R.string.result_late_rel,
                    row.closeLimit?.let { RoutePlanner.formatClock(it) }.orEmpty()
                )
            }

            holder.legRow.visibility = if (row.legKm > 0) View.VISIBLE else View.GONE
            if (row.legKm > 0) {
                val minutes = estimateMinutes(row.legKm, row.legMin)
                holder.legText.text = if (travelMode == TravelMode.TAXI) {
                    getString(
                        R.string.result_leg_with_cost,
                        modeLabel(travelMode),
                        minutes,
                        row.legKm,
                        getString(R.string.mode_taxi_cost, taxiFare(row.legKm))
                    )
                } else {
                    getString(R.string.result_leg, modeLabel(travelMode), minutes, row.legKm)
                }

                // 公共交通：在这段下面补一行真实换乘线路，如「地铁4号线 → 地铁2号线 · 换乘 1 次」
                val nextRow = rows.getOrNull(position + 1)
                val transit = if (travelMode == TravelMode.TRANSIT && nextRow != null) {
                    val a = geoOf(row)
                    val b = geoOf(nextRow)
                    if (a != null && b != null) transitCache[legKey(a, b)] else null
                } else null
                val lineText = when {
                    travelMode != TravelMode.TRANSIT -> null
                    transit != null -> {
                        val route = transit.lines.joinToString(" → ")
                        when {
                            transit.lines.isEmpty() ->
                                getString(R.string.result_transit_walk_all, transit.walkMeters.toInt())
                            transit.transfers > 0 ->
                                getString(R.string.result_transit_lines, route, transit.transfers)
                            else -> getString(R.string.result_transit_direct, route)
                        }
                    }
                    transitLoading -> getString(R.string.result_transit_querying)
                    else -> null
                }
                holder.legLine.text = lineText.orEmpty()
                holder.legLine.visibility = if (lineText != null) View.VISIBLE else View.GONE
            } else {
                holder.legLine.visibility = View.GONE
            }

            holder.badge.text = when {
                position == 0 -> "起"
                row.isHotel -> "住"
                else -> (rows.take(position + 1).count { !it.isHotel } - 1).toString()
            }
            holder.name.text = if (position == 0) startName else row.point?.name.orEmpty()
            // 不分天：只有当天 12 小时内到达的站才标钟点，再往后这条线本来就要分几次走，标时间没意义
            val showClock = row.arrive <= RoutePlanner.DAY_START_MIN + 12 * 60
            holder.meta.text = when {
                position == 0 -> getString(R.string.result_start_meta, RoutePlanner.formatClock(row.arrive))
                row.isHotel -> if (showClock) "住宿点 · " + getString(
                    R.string.result_arrive, RoutePlanner.formatClock(row.arrive)
                ) else getString(R.string.result_rel_hotel)
                else -> (if (showClock) getString(R.string.result_arrive, RoutePlanner.formatClock(row.arrive)) + " · "
                else "") + getString(
                    R.string.result_stay, RoutePlanner.formatDuration(row.stayMinutes)
                )
            }
            holder.meta.setTextColor(
                ContextCompat.getColor(
                    this@ResultActivity,
                    if (row.state == RowState.LATE) R.color.colorDanger else R.color.colorOnSurfaceVariant
                )
            )

            // 导航按钮：中间站“去下一站”；最后一站“从上一站过去”，否则最后一段没法导航
            val next = rows.getOrNull(position + 1)
            val prev = rows.getOrNull(position - 1)
            when {
                next != null -> {
                    holder.nav.visibility = View.VISIBLE
                    holder.nav.setOnClickListener { onNav(row, next) }
                }
                prev != null -> {
                    holder.nav.visibility = View.VISIBLE
                    holder.nav.setOnClickListener { onNav(prev, row) }
                }
                else -> holder.nav.visibility = View.GONE
            }

            // ---- 打卡状态：点左侧圆圈切换；第一个没打卡的点高亮成“下一站” ----
            val poiId = row.point?.id
            val visitedAt = poiId?.let { visited[it] }
            val nextIndex = rows.indexOfFirst { it.point != null && !visited.containsKey(it.point!!.id) }
            val isNextStop = position == nextIndex && visitedAt == null

            holder.card.alpha = if (visitedAt != null) 0.55f else 1f
            holder.card.strokeWidth = if (isNextStop) (1.5f * resources.displayMetrics.density).toInt() else 0
            holder.card.strokeColor = ContextCompat.getColor(this@ResultActivity, R.color.colorPrimary)

            holder.badge.backgroundTintList = when {
                visitedAt != null -> android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(this@ResultActivity, R.color.colorSurfaceContainerHigh)
                )
                isNextStop -> android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(this@ResultActivity, R.color.colorPrimary)
                )
                else -> null
            }
            holder.badge.setTextColor(
                when {
                    visitedAt != null -> ContextCompat.getColor(this@ResultActivity, R.color.colorOnSurfaceVariant)
                    isNextStop -> ContextCompat.getColor(this@ResultActivity, R.color.colorOnPrimary)
                    else -> ContextCompat.getColor(this@ResultActivity, R.color.colorPrimaryDeep)
                }
            )
            if (visitedAt != null && poiId != null) holder.badge.text = "✓"

            holder.badge.isClickable = poiId != null
            holder.badge.setOnClickListener { if (poiId != null) onToggleVisited(row) }
            holder.card.setOnClickListener { if (poiId != null) onOpen(row) }

            if (visitedAt != null) {
                holder.meta.text = getString(
                    R.string.result_visited_meta,
                    RoutePlanner.formatClock(clockOf(visitedAt)),
                    RoutePlanner.formatDuration(row.stayMinutes)
                )
                holder.meta.setTextColor(
                    ContextCompat.getColor(this@ResultActivity, R.color.colorOnSurfaceVariant)
                )
            }
        }

        private fun clockOf(timestamp: Long): Int {
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = timestamp
            return cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        }

        override fun getItemCount(): Int = rows.size
    }

    private fun modeLabel(mode: TravelMode = travelMode): String = when (mode) {
        TravelMode.DRIVING -> getString(R.string.mode_driving)
        TravelMode.TAXI -> getString(R.string.mode_taxi)
        TravelMode.BICYCLE -> getString(R.string.mode_bicycle)
        TravelMode.EBIKE -> getString(R.string.mode_ebike)
        TravelMode.MOTORBIKE -> getString(R.string.mode_motorbike)
        TravelMode.WALKING -> getString(R.string.mode_walking)
        TravelMode.TRANSIT -> getString(R.string.mode_transit)
    }

    private fun estimateMinutes(km: Double, legMin: Double): Int = legMin.toInt().coerceAtLeast(1)

    private fun PoiItem.toPlanPoint() = PlanPoint(
        id = poi.id,
        name = poi.name,
        lat = poi.lat,
        lng = poi.lng,
        category = poi.category,
        address = poi.address,
        visitMinutes = poi.visitMinutes ?: 60,
        openTime = poi.openTime,
        closeTime = poi.closeTime,
        closedDays = poi.closedDays
    )

    companion object {
        const val EXTRA_POI_IDS = "poi_ids"
        const val EXTRA_START_NAME = "start_name"
        const val EXTRA_START_LAT = "start_lat"
        const val EXTRA_START_LNG = "start_lng"
        const val EXTRA_CITY = "extra_city"
    }
}

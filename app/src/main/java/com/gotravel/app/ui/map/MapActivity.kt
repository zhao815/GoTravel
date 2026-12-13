package com.gotravel.app.ui.map

import android.Manifest
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.EditText
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import android.widget.LinearLayout
import com.google.android.material.chip.ChipGroup
import com.gotravel.app.AppContainer
import com.gotravel.app.R
import com.gotravel.app.data.CityCatalog
import com.gotravel.app.data.CityInfo
import com.gotravel.app.data.PoiItem
import com.gotravel.app.ui.detail.DetailActivity
import com.gotravel.app.ui.poi.AddPoiSheetDialog
import com.gotravel.app.ui.trip.TripEditActivity
import com.gotravel.app.ui.util.MarkerBitmaps
import com.gotravel.app.ui.util.Snackbars
import com.gotravel.app.ui.util.isNight
import com.gotravel.app.ui.util.tintedPrefix
import com.gotravel.app.ui.util.toMarkerDescriptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MapActivity : AppCompatActivity() {

    private var mapView: MapView? = null
    private var aMap: AMap? = null

    private lateinit var mapContainer: View
    private lateinit var mapOffCard: View
    private lateinit var cityButton: TextView
    private lateinit var btnAddPoi: TextView
    private lateinit var listTitle: TextView
    private lateinit var listCount: TextView
    private lateinit var emptyBox: View
    private lateinit var recycler: RecyclerView
    private lateinit var chipRow: LinearLayout
    private val chipViews = ArrayList<TextView>()
    private lateinit var chipEmptyHint: TextView
    private lateinit var fabTrip: View
    private lateinit var fabBadge: TextView
    private lateinit var emptyAction: com.google.android.material.button.MaterialButton

    private val prefs by lazy { getSharedPreferences("gotravel_prefs", MODE_PRIVATE) }
    private var cityName: String = "深圳"

    /** 城市是用户自己在城市面板里选的（这种情况下不要自动回退到别的城市） */
    private var cityPickedByUser = false
    private var cityFallbackTried = false

    private var allPois: List<PoiItem> = emptyList()
    private var cityCounts: Map<String, Int> = emptyMap()
    // 城市面板开着时，数据加载完要刷新一下计数，否则冷启动会全显示 · 0
    private var refreshCitySheet: (() -> Unit)? = null
    private var tripPois: Set<String> = emptySet()
    private var selectedCategories: Set<String> = emptySet()

    private var selectedTag: String? = null
    /** 本城地点搜索词（名字/地址/标签） */
    private var poiQuery: String = ""
    /** 当前城市地点是否还在加载 */
    private var cityLoading = true
    // 已移除首页「筛选」入口，只保留上方分类芯片

    private val markers = mutableMapOf<String, Marker>()
    private val clusterMarkers = mutableListOf<Marker>()

    private lateinit var adapter: PoiAdapter

    private val scope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main)

    private val requestLocation = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Snackbars.show(fabTrip, getString(R.string.trip_perm_denied_hint)) else guessCityIfNeeded()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppContainer.init(this)
        setContentView(R.layout.map_page)

        mapView = findViewById<MapView?>(R.id.map_view)
        mapContainer = findViewById(R.id.map_container)
        mapOffCard = findViewById(R.id.map_off_card)
        cityButton = findViewById(R.id.tv_city)
        btnAddPoi = findViewById(R.id.btn_add_poi)
        listTitle = findViewById(R.id.list_title)
        listCount = findViewById(R.id.list_count)
        emptyBox = findViewById(R.id.home_empty)
        recycler = findViewById(R.id.poi_list)
        chipRow = findViewById(R.id.chip_row)
        chipEmptyHint = findViewById(R.id.chip_empty_hint)
        fabTrip = findViewById(R.id.fab_trip)
        fabBadge = findViewById(R.id.fab_trip_badge)
        emptyAction = findViewById(R.id.home_empty_action)

        initMap(savedInstanceState)

        adapter = PoiAdapter()
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter

        cityName = prefs.getString(KEY_CITY, null) ?: "深圳"
        cityButton.setOnClickListener { showCitySheet() }
        btnAddPoi.setOnClickListener { showAddPoiSheet() }
        findViewById<View>(R.id.btn_map_key).setOnClickListener { v ->
            com.gotravel.app.ui.util.Haptics.tap(v)
            showKeySheet()
        }
        findViewById<View>(R.id.btn_settings).setOnClickListener { v ->
            com.gotravel.app.ui.util.Haptics.tap(v)
            showKeySheet()
        }
        fabTrip.setOnClickListener { v ->
            com.gotravel.app.ui.util.Haptics.tap(v)
            startActivity(
                android.content.Intent(this, TripEditActivity::class.java)
                    .putExtra(TripEditActivity.EXTRA_CITY, cityName)
            )
        }
        setupChips()
        setupPoiSearch()
        renderHeader()

        // 只在首次启动问一次定位权限，避免每次冷启动都被系统弹窗打断
        if (!prefs.getBoolean(KEY_LOC_ASKED, false)) {
            prefs.edit().putBoolean(KEY_LOC_ASKED, true).apply()
            requestLocationPermission()
        }
        guessCityIfNeeded()
        loadPois()
    }

    private fun initMap(savedInstanceState: Bundle?) {
        val view = mapView ?: return
        if (!amapKeyReady()) {
            mapContainer.visibility = View.GONE
            mapOffCard.visibility = View.VISIBLE
            return
        }
        val ok = runCatching {
            view.onCreate(savedInstanceState)
            aMap = view.map
        }.isSuccess
        val map = aMap
        if (!ok || map == null) {
            mapContainer.visibility = View.GONE
            mapOffCard.visibility = View.VISIBLE
            return
        }
        mapOffCard.visibility = View.GONE
        runCatching {
            map.setMapType(if (isNight(this)) AMap.MAP_TYPE_NIGHT else AMap.MAP_TYPE_NORMAL)
            map.uiSettings.isCompassEnabled = true
            map.uiSettings.isZoomControlsEnabled = false
            map.setOnMarkerClickListener { marker ->
                if (marker.snippet.isNullOrEmpty()) {
                    map.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(marker.position, map.cameraPosition.zoom + 2f)
                    )
                } else {
                    allPois.firstOrNull { it.poi.id == marker.snippet }?.let { showPoiSheet(it) }
                }
                true
            }
            map.setOnCameraChangeListener(object : AMap.OnCameraChangeListener {
                override fun onCameraChange(position: CameraPosition) = Unit
                override fun onCameraChangeFinish(position: CameraPosition) = drawMarkers()
            })
        }
    }

    private fun amapKeyReady(): Boolean = runCatching {
        com.gotravel.app.core.AmapKeyStore.hasKey(this)
    }.getOrDefault(false)

    /** App 内填高德 Key：装完就能填，不用改源码重新编译 */
    private fun showKeySheet() {
        val view = LayoutInflater.from(this).inflate(R.layout.sheet_amap_key, null)
        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        dialog.setContentView(view)

        val input = view.findViewById<EditText>(R.id.key_input)
        input.setText(com.gotravel.app.core.AmapKeyStore.saved(this))

        view.findViewById<MaterialButton>(R.id.key_save).setOnClickListener { v ->
            com.gotravel.app.ui.util.Haptics.confirm(v)
            val key = input.text?.toString().orEmpty().trim()
            if (key.isBlank()) {
                Snackbars.show(view, getString(R.string.key_sheet_need))
                return@setOnClickListener
            }
            com.gotravel.app.core.AmapKeyStore.save(this, key)
            com.gotravel.app.core.AmapKeyStore.apply(this)
            dialog.dismiss()
            Snackbars.show(findViewById(android.R.id.content), getString(R.string.key_sheet_saved))
            recreate()
        }
        view.findViewById<MaterialButton>(R.id.key_clear).setOnClickListener { v ->
            com.gotravel.app.ui.util.Haptics.tap(v)
            com.gotravel.app.core.AmapKeyStore.clear(this)
            dialog.dismiss()
            Snackbars.show(findViewById(android.R.id.content), getString(R.string.key_sheet_cleared))
            recreate()
        }
        dialog.show()
    }

    private fun moveCameraToCity(name: String) {
        val cat = CityCatalog.byName(name)
        val custom = com.gotravel.app.core.CityStore.find(this, name)
        val (lat, lng, zoom) = when {
            cat != null -> Triple(cat.lat, cat.lng, cat.zoom)
            custom != null -> Triple(custom.lat, custom.lng, 11f)
            else -> return
        }
        val map = aMap ?: return
        runCatching { map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lng), zoom)) }
    }

    private fun moveCameraTo(city: CityInfo) {
        val map = aMap ?: return
        runCatching { map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(city.lat, city.lng), city.zoom)) }
    }

    private fun drawMarkers() {
        val map = aMap ?: return
        runCatching {
            map.clear()
            markers.clear()
            clusterMarkers.clear()

            val visible = filtered()
            if (visible.isEmpty()) {
                chipEmptyHint.visibility =
                    if (selectedCategories.isNotEmpty()) View.VISIBLE else View.GONE
                return
            }
            chipEmptyHint.visibility = View.GONE

            val zoom = map.cameraPosition.zoom
            // 热门城市动辄上千个点，点数太多时一律聚合成团，避免卡顿和满屏图钉
            val clustering = zoom < 13f || visible.size > 500
            if (clustering) {
                val cell = if (zoom < 13f) 0.008f else 0.004f
                val buckets = mutableMapOf<String, MutableList<PoiItem>>()
                visible.forEach { poi ->
                    val key = "%.0f,%.0f".format(poi.poi.lat / cell, poi.poi.lng / cell)
                    buckets.getOrPut(key) { mutableListOf() }.add(poi)
                }
                buckets.values.forEach { group ->
                    clusterMarkers.add(
                        map.addMarker(
                            MarkerOptions()
                                .position(LatLng(group.map { it.poi.lat }.average(), group.map { it.poi.lng }.average()))
                                .icon(MarkerBitmaps.cluster(this, group.size))
                        )
                    )
                }
            } else {
                visible.forEach { poi ->
                    markers[poi.poi.id] = map.addMarker(
                        MarkerOptions()
                            .position(LatLng(poi.poi.lat, poi.poi.lng))
                            .icon(markerDescriptorFor(poi.poi.category))
                            .title(poi.poi.name)
                            .snippet(poi.poi.id)
                    )
                }
            }
        }
    }

    private fun markerDescriptorFor(category: String) = when (category) {
        "food" -> resources.getDrawable(R.drawable.marker_food, theme).toMarkerDescriptor()
        "hotel" -> resources.getDrawable(R.drawable.marker_hotel, theme).toMarkerDescriptor()
        "warn" -> resources.getDrawable(R.drawable.marker_warn, theme).toMarkerDescriptor()
        else -> resources.getDrawable(R.drawable.marker_sight, theme).toMarkerDescriptor()
    }

    private fun loadPois() {
        scope.launch {
            val counts = withContext(Dispatchers.IO) {
                AppContainer.ensureSeeded()
                AppContainer.poiRepository.countsByCity()
            }
            cityCounts = counts
            refreshCitySheet?.invoke()
            loadCityPois()
            tripPois = withContext(Dispatchers.IO) { AppContainer.tripRepository.load(cityName).poiIds.toSet() }
            renderHeader()
            refreshTripBadge()
            refreshCitySheet?.invoke()

            // 全国 15 万条景点放后台灌库，灌完自动刷新列表
            AppContainer.importOpenSpots { added ->
                if (added > 0) {
                    Snackbars.show(findViewById(android.R.id.content), getString(R.string.import_done, added))
                    loadPois()
                }
            }
        }
    }

    /** 只加载当前城市的地点（全国全量进内存会直接卡死） */
    private fun loadCityPois() {
        val city = cityName
        cityLoading = true
        scope.launch {
            val data = withContext(Dispatchers.IO) { AppContainer.poiRepository.poisForCity(city) }
            if (city != cityName) return@launch
            allPois = data
            cityLoading = false
            applyFilter()
            // 定位落到没有景点数据的县级市（南安这类）时，静默切到最近一个有数据的城市
            if (data.isEmpty() && !cityPickedByUser && !cityFallbackTried) {
                cityFallbackTried = true
                val counts = withContext(Dispatchers.IO) {
                    runCatching { AppContainer.poiRepository.countsByCity() }.getOrDefault(emptyMap())
                }
                val here = CityCatalog.byName(city)
                val pick = here?.let { nearestCityWithData(it.lat, it.lng, counts) }
                if (pick != null && pick.name != city) {
                    setCity(pick.name, save = true)
                    Snackbars.show(fabTrip, getString(R.string.city_fallback, city, pick.name))
                }
            }
        }
    }

    private fun filtered(): List<PoiItem> = allPois
        .filter { it.poi.city == cityName }
        .filter {
            poiQuery.isBlank() ||
                it.poi.name.contains(poiQuery, ignoreCase = true) ||
                it.poi.address.contains(poiQuery, ignoreCase = true) ||
                it.poi.tags.any { tag -> tag.contains(poiQuery, ignoreCase = true) }
        }
        .filter {
            selectedCategories.isEmpty() ||
                it.poi.category in selectedCategories ||
                // 公园已并入景点：勾选「景点」时一并显示
                (it.poi.category == "park" && "sight" in selectedCategories)
        }
        .filter { selectedTag == null || it.poi.tags.contains(selectedTag) }
        .sortedWith(compareByDescending<PoiItem> { it.rating ?: 0.0 }.thenByDescending { it.postCount })

    private fun applyFilter() {
        val list = filtered()
        adapter.items = list
        adapter.notifyDataSetChanged()
        // 城市数据还没读出来时不要弹「暂无地点」，避免误导
        val loading = cityLoading && allPois.isEmpty()
        emptyBox.visibility = if (list.isEmpty() && !loading) View.VISIBLE else View.GONE
        if (list.isEmpty() && !loading) {
            val filtering = selectedCategories.isNotEmpty() || selectedTag != null || poiQuery.isNotBlank()
            // 美食/住宿没有全国开放数据，只能靠高德分类接口补
            val fillable = selectedCategories.singleOrNull()
                ?.takeIf { it == "food" || it == "hotel" }
            emptyBox.findViewById<TextView>(R.id.home_empty_title).text =
                getString(if (filtering) R.string.home_empty_filter_title else R.string.home_empty_title)
            emptyBox.findViewById<TextView>(R.id.home_empty_sub).text =
                getString(
                    when {
                        fillable == "food" -> R.string.fill_food_sub
                        fillable == "hotel" -> R.string.fill_hotel_sub
                        filtering -> R.string.home_empty_filter_sub
                        else -> R.string.home_empty_sub
                    }
                )
            emptyAction.text = getString(
                when {
                    fillable == "food" -> R.string.fill_food_action
                    fillable == "hotel" -> R.string.fill_hotel_action
                    filtering -> R.string.home_empty_clear
                    else -> R.string.home_empty_add
                }
            )
            emptyAction.setOnClickListener {
                when {
                    fillable != null -> fillFromAmap(fillable)
                    filtering -> clearFilters()
                    else -> showAddPoiSheet()
                }
            }
        }
        recycler.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        listCount.text = getString(R.string.home_count, list.size)
        listCount.visibility = View.VISIBLE
        if (aMap != null) drawMarkers()
    }

    /** 用高德 POI 分类接口补全本城美食/住宿（需要 Key），结果只写本地库 */
    private fun fillFromAmap(category: String) {
        if (!com.gotravel.app.core.AmapService.hasKey(this)) {
            showKeySheet()
            return
        }
        val type = com.gotravel.app.core.PoiFiller.typeOf(category) ?: return
        val city = cityName
        Snackbars.show(fabTrip, getString(R.string.fill_running))
        scope.launch {
            val items = withContext(Dispatchers.IO) {
                runCatching {
                    com.gotravel.app.core.PoiFiller.fetch(this@MapActivity, city, type, pages = 4)
                }.getOrDefault(emptyList())
            }
            if (items.isEmpty()) {
                Snackbars.show(fabTrip, getString(R.string.fill_failed))
                return@launch
            }
            withContext(Dispatchers.IO) {
                runCatching {
                    val exist = AppContainer.db.poDao().byCity(city).map { it.name }.toHashSet()
                    val fresh = items.filter { it.name !in exist }
                    if (fresh.isNotEmpty()) AppContainer.db.poDao().insertAll(fresh)
                }
            }
            Snackbars.show(fabTrip, getString(R.string.fill_done, items.size))
            loadCityPois()
        }
    }

    private fun clearFilters() {
        selectedTag = null
        poiQuery = ""
        findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.poi_search).setText("")
        selectChip("all")
    }

    private fun renderHeader() {
        cityButton.text = getString(R.string.home_city_chip, cityName)
        val label = when {
            poiQuery.isNotBlank() -> "搜索"
            "sight" in selectedCategories -> getString(R.string.chip_sight)
            "food" in selectedCategories -> getString(R.string.chip_food)
            "hotel" in selectedCategories -> getString(R.string.chip_hotel)
            "warn" in selectedCategories -> getString(R.string.chip_warn)
            else -> getString(R.string.chip_all)
        }
        listTitle.text = getString(R.string.home_list_title, cityName, label)
    }

    private fun setCity(name: String, save: Boolean = true) {
        if (name == cityName && save) return
        cityName = name
        if (save) prefs.edit().putString(KEY_CITY, name).apply()
        moveCameraToCity(name)
        renderHeader()
        // 换城市清掉上一个城市的搜索词
        poiQuery = ""
        findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.poi_search).setText("")
        allPois = emptyList()
        cityLoading = true
        // 换城市必须回到列表顶部，否则会停在上一个城市滚到的位置
        scrollListToTop()
        tripPois = emptySet()
        applyFilter()
        // 行程按城市分开存，换城市要换成该城的行程
        scope.launch {
            val city = cityName
            val ids = withContext(Dispatchers.IO) {
                AppContainer.tripRepository.load(city).poiIds.toSet()
            }
            if (city != cityName) return@launch
            tripPois = ids
            applyFilter()
            refreshTripBadge()
        }
        loadCityPois()
    }

    private fun guessCityIfNeeded() {
        if (prefs.contains(KEY_CITY)) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return
        val lm = getSystemService(LocationManager::class.java) ?: return
        val loc = runCatching {
            lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        }.getOrNull() ?: return
        // 定位点可能落在没有景点数据的县级市（如南安），这时退到最近一个真有数据的城市（泉州）
        scope.launch {
            val counts = withContext(Dispatchers.IO) {
                runCatching {
                    AppContainer.ensureSeeded()
                    AppContainer.poiRepository.countsByCity()
                }.getOrDefault(emptyMap())
            }
            val guess = CityCatalog.nearest(loc.latitude, loc.longitude)
            val pick = if ((counts[guess.name] ?: 0) > 0) {
                guess
            } else {
                nearestCityWithData(loc.latitude, loc.longitude, counts) ?: guess
            }
            runCatching { setCity(pick.name, save = true) }
        }
    }

    /** 在真有数据的城市里找离定位点最近的，超过 150 公里就不勉强 */
    private fun nearestCityWithData(
        lat: Double,
        lng: Double,
        counts: Map<String, Int>
    ): CityInfo? = CityCatalog.domestic
        .filter { (counts[it.name] ?: 0) >= 20 }
        .map { c -> c to kmTo(lat, lng, c.lat, c.lng) }
        .filter { it.second <= 150.0 }
        .minByOrNull { it.second }
        ?.first

    private fun kmTo(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dy = (lat2 - lat1) * 111.0
        val dx = (lng2 - lng1) * 111.0 * Math.cos(Math.toRadians(lat1))
        return Math.sqrt(dx * dx + dy * dy)
    }

    private fun setupChips() {
        val labels = listOf(
            R.string.chip_all to "all",
            R.string.chip_sight to "sight",
            R.string.chip_food to "food",
            R.string.chip_hotel to "hotel",
            R.string.chip_warn to "warn"
        )
        val density = resources.displayMetrics.density
        chipRow.removeAllViews()
        chipViews.clear()
        labels.forEachIndexed { index, (labelRes, tag) ->
            val tv = TextView(this).apply {
                text = getString(labelRes)
                gravity = android.view.Gravity.CENTER
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                isClickable = true
                isFocusable = true
                this.tag = tag
                setOnClickListener { selectChip(tag) }
            }
            val lp = LinearLayout.LayoutParams(0, (38 * density).toInt(), 1f).apply {
                if (index < labels.size - 1) marginEnd = (6 * density).toInt()
            }
            chipRow.addView(tv, lp)
            chipViews.add(tv)
        }
        // 「全部」默认选中：进来就是全城所有地点，不用先点筛选
        selectChip("all")
    }

    private fun selectChip(tag: String) {
        selectedCategories = if (tag == "all") emptySet() else setOf(tag)
        chipViews.forEach { view ->
            val on = view.tag == tag
            view.setBackgroundResource(if (on) R.drawable.bg_pill_accent else R.drawable.bg_pill_white)
            view.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (on) R.color.colorPrimary else R.color.colorOnSurface
                )
            )
        }
        renderHeader()
        applyFilter()
        scrollListToTop()
    }

    /** 列表回到顶部：换城市、换分类、改搜索词都要回来 */
    private fun scrollListToTop() {
        if (!::recycler.isInitialized) return
        recycler.stopScroll()
        (recycler.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(0, 0)
    }

    /** 本城地点搜索框：名字里带这几个字就筛出来，7000 多个地点也能几秒定位 */
    private fun setupPoiSearch() {
        val box = findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.poi_search)
        box.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                poiQuery = s?.toString()?.trim().orEmpty()
                renderHeader()
                applyFilter()
                scrollListToTop()
            }
        })
    }

    private fun cityTags(): List<String> = allPois
        .filter { it.poi.city == cityName }
        .flatMap { it.poi.tags }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(12)
        .map { it.key }

    private fun showAddPoiSheet() {
        val cat = CityCatalog.byName(cityName)
        val custom = com.gotravel.app.core.CityStore.find(this, cityName)
        AddPoiSheetDialog(
            activity = this,
            city = cityName,
            fallbackLat = cat?.lat ?: custom?.lat ?: 22.5405,
            fallbackLng = cat?.lng ?: custom?.lng ?: 113.9440,
            onSaved = { name ->
                Snackbars.show(fabTrip, getString(R.string.add_poi_saved, name))
                loadPois()
            }
        ).show()
    }

    private fun showCitySheet() {
        val view = LayoutInflater.from(this).inflate(R.layout.sheet_city, null)
        val container = view.findViewById<android.widget.LinearLayout>(R.id.city_container)
        val searchInput = view.findViewById<EditText>(R.id.city_search)
        val listArea = view.findViewById<View>(R.id.city_list_area)
        val addArea = view.findViewById<View>(R.id.city_add_area)
        val addName = view.findViewById<EditText>(R.id.city_add_name)
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        sheet.setContentView(view)
        // 列表本身可以滚动时不要让面板跟着手指走，否则滑到底再往上滑会把面板拖掉
        runCatching {
            sheet.behavior.skipCollapsed = true
            sheet.behavior.isHideable = true
        }

        fun chipFor(name: String): Chip {
            val count = cityCounts[name] ?: 0
            val current = name == cityName
            return Chip(this).apply {
                text = getString(R.string.home_city_pill, name, count)
                isCheckable = true
                isChecked = current
                chipBackgroundColor = android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(
                        this@MapActivity,
                        if (current) R.color.colorPrimaryContainer else R.color.colorSurfaceContainer
                    )
                )
                setTextColor(
                    ContextCompat.getColor(
                        this@MapActivity,
                        if (current) R.color.colorPrimary else R.color.colorOnSurface
                    )
                )
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
                backgroundTintList = chipBackgroundColor
                chipMinHeight = dp(36).toFloat()
                chipStrokeWidth = 0f
                elevation = 0f
                setEnsureMinTouchTargetSize(false)
                isCheckedIconVisible = false
                setOnClickListener {
                    cityPickedByUser = true
                    cityFallbackTried = false
                    setCity(name)
                    dismissSheet()
                }
            }
        }

        fun addGroup(label: String, names: List<String>) {
            if (names.isEmpty() && label.startsWith("我的城市")) return
            container.addView(TextView(this).apply {
                text = label
                setTextColor(ContextCompat.getColor(this@MapActivity, R.color.colorOnSurfaceVariant))
                textSize = 12f
                setPadding(0, dp(10), 0, dp(4))
            })
            val group = ChipGroup(this).apply { isSingleLine = false }
            names.forEach { group.addView(chipFor(it)) }
            container.addView(group)
        }

        fun hint(text: String) {
            container.addView(TextView(this).apply {
                this.text = text
                setTextColor(ContextCompat.getColor(this@MapActivity, R.color.colorOnSurfaceVariant))
                textSize = 13f
                setPadding(0, dp(10), 0, 0)
            })
        }

        fun renderList(queryRaw: String) {
            container.removeAllViews()
            val custom = com.gotravel.app.core.CityStore.load(this)
            val query = queryRaw.trim()
            if (query.isBlank()) {
                addGroup("我的城市", custom.map { it.name })
                addGroup("热门城市", CityCatalog.hotNames)
                addGroup("广东 21 城", CityCatalog.guangdongNames)
                addGroup("港澳", CityCatalog.hkMacauNames)
                addGroup("台湾", CityCatalog.taiwanNames)
                addGroup("海外", CityCatalog.cities.filter { it.region == "海外" }.map { it.name })
                hint("输入城市名或省份，可搜索全国 ${CityCatalog.domestic.size} 个城市（含县级市）")
            } else {
                val customHit = custom.map { it.name }.filter { it.contains(query) }
                val hits = CityCatalog.search(query)
                val names = (customHit + hits.map { it.name }).distinct()
                addGroup(
                    if (names.isEmpty()) "没有找到「$query」" else "搜索结果",
                    names
                )
                if (hits.size >= 60) hint("结果较多，再输入一个字缩小范围")
            }
        }
        container.removeAllViews()
        renderList("")
        refreshCitySheet = { renderList(searchInput.text?.toString().orEmpty()) }
        sheet.setOnDismissListener {
            refreshCitySheet = null
            if (currentSheet === sheet) currentSheet = null
        }

        searchInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) = renderList(s?.toString().orEmpty())
        })

        view.findViewById<MaterialButton>(R.id.btn_city_add).setOnClickListener { v ->
            com.gotravel.app.ui.util.Haptics.tap(v)
            listArea.visibility = View.GONE
            addArea.visibility = View.VISIBLE
            addName.requestFocus()
        }
        view.findViewById<MaterialButton>(R.id.city_add_cancel).setOnClickListener {
            addArea.visibility = View.GONE
            listArea.visibility = View.VISIBLE
        }
        view.findViewById<MaterialButton>(R.id.city_add_save).setOnClickListener { btn ->
            com.gotravel.app.ui.util.Haptics.tap(btn)
            val name = addName.text?.toString()?.trim().orEmpty()
            if (name.isBlank()) {
                addName.error = getString(R.string.city_add_name_hint)
                return@setOnClickListener
            }
            if (CityCatalog.byName(name) != null ||
                com.gotravel.app.core.CityStore.find(this, name) != null
            ) {
                Snackbars.show(fabTrip, getString(R.string.city_add_exists))
                return@setOnClickListener
            }
            val lm = getSystemService(android.location.LocationManager::class.java)
            val last = listOf(
                android.location.LocationManager.GPS_PROVIDER,
                android.location.LocationManager.NETWORK_PROVIDER,
                android.location.LocationManager.PASSIVE_PROVIDER
            ).mapNotNull { p -> runCatching { lm?.getLastKnownLocation(p) }.getOrNull() }
                .maxByOrNull { it.time }
            val center = last?.let { com.gotravel.app.data.GeoPoint(it.latitude, it.longitude) }
                ?: CityCatalog.byName(cityName)?.let { com.gotravel.app.data.GeoPoint(it.lat, it.lng) }
                ?: com.gotravel.app.data.GeoPoint(22.5431, 114.0579)
            com.gotravel.app.core.CityStore.add(this, name, center.lat, center.lng)
            Snackbars.show(fabTrip, getString(R.string.city_add_done, name))
            sheet.dismiss()
            cityPickedByUser = true
            cityFallbackTried = false
            setCity(name)
        }

        // 固定高度让列表区的 weight 生效；换弹层前把旧的收掉，避免叠层
        view.layoutParams = view.layoutParams?.apply {
            height = (resources.displayMetrics.heightPixels * 0.74f).toInt()
        } ?: android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (resources.displayMetrics.heightPixels * 0.74f).toInt()
        )
        currentSheet?.dismiss()
        sheet.show()
        currentSheet = sheet
        runCatching {
            sheet.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        }
    }

    private var currentSheet: com.google.android.material.bottomsheet.BottomSheetDialog? = null

    private fun dismissSheet() {
        currentSheet?.dismiss()
        currentSheet = null
    }

    private fun showPoiSheet(poi: PoiItem) {
        val view = LayoutInflater.from(this).inflate(R.layout.poi_sheet, null)
        view.findViewById<TextView>(R.id.sheet_name).text = poi.poi.name
        view.findViewById<TextView>(R.id.sheet_rating).apply {
            text = if (poi.rating != null) getString(R.string.poi_card_rating, poi.rating) else ""
            visibility = if (poi.rating != null) View.VISIBLE else View.GONE
        }
        view.findViewById<TextView>(R.id.sheet_posts).text = getString(R.string.poi_card_posts, poi.postCount)
        view.findViewById<TextView>(R.id.sheet_ticket).text = poi.poi.price?.takeIf { it != "免费" }
            ?.let { getString(R.string.poi_card_ticket, it) }
            ?: getString(R.string.poi_card_free)
        com.gotravel.app.ui.util.ImageLoader.load(
            this, view.findViewById<ImageView>(R.id.sheet_thumb), poi.poi.coverImage
        )

        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        sheet.setContentView(view)
        sheet.show()
        currentSheet = sheet

        view.findViewById<MaterialButton>(R.id.sheet_view_detail).setOnClickListener {
            sheet.dismiss()
            openDetail(poi)
        }
        view.findViewById<MaterialButton>(R.id.sheet_add_trip).apply {
            text = if (poi.poi.id in tripPois) getString(R.string.poi_card_added) else getString(R.string.poi_card_add)
            setOnClickListener { toggleTrip(poi, sheet) }
        }
    }

    private fun openDetail(poi: PoiItem) {
        startActivity(android.content.Intent(this, DetailActivity::class.java).apply {
            putExtra(DetailActivity.EXTRA_POI_ID, poi.poi.id)
        })
    }

    private fun toggleTrip(poi: PoiItem, sheet: com.google.android.material.bottomsheet.BottomSheetDialog? = null) {
        val wasIn = poi.poi.id in tripPois
        if (wasIn) com.gotravel.app.ui.util.Haptics.warn(fabTrip)
        else com.gotravel.app.ui.util.Haptics.tap(fabTrip)
        scope.launch {
            withContext(Dispatchers.IO) { AppContainer.tripRepository.togglePoi(cityName, poi.poi.id) }
            tripPois = withContext(Dispatchers.IO) { AppContainer.tripRepository.load(cityName).poiIds.toSet() }
            refreshTripBadge()
            adapter.notifyDataSetChanged()
            sheet?.dismiss()
        }
    }

    private fun refreshTripBadge() {
        val count = tripPois.size
        fabBadge.text = count.toString()
        fabBadge.visibility = if (count > 0) View.VISIBLE else View.GONE
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun styleChip(chip: Chip) {
        val checked = intArrayOf(android.R.attr.state_checked)
        chip.chipBackgroundColor = android.content.res.ColorStateList(
            arrayOf(checked, IntArray(0)),
            intArrayOf(
                ContextCompat.getColor(this, R.color.colorPrimaryContainer),
                ContextCompat.getColor(this, R.color.colorSurfaceContainerLow)
            )
        )
        chip.setTextColor(
            android.content.res.ColorStateList(
                arrayOf(checked, IntArray(0)),
                intArrayOf(
                    ContextCompat.getColor(this, R.color.colorPrimaryDeep),
                    ContextCompat.getColor(this, R.color.colorOnSurface)
                )
            )
        )
        chip.chipStrokeWidth = dp(1).toFloat()
        chip.chipStrokeColor = android.content.res.ColorStateList(
            arrayOf(checked, IntArray(0)),
            intArrayOf(
                ContextCompat.getColor(this, R.color.colorPrimaryContainer),
                ContextCompat.getColor(this, R.color.colorOutline)
            )
        )
        chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
        chip.backgroundTintList = chip.chipBackgroundColor
        chip.chipMinHeight = dp(36).toFloat()
        chip.minWidth = 0
        chip.chipStartPadding = 0f
        chip.chipEndPadding = 0f
        chip.gravity = android.view.Gravity.CENTER
        chip.layoutParams = ViewGroup.MarginLayoutParams(dp(56), dp(36))
        chip.elevation = 0f
        chip.setEnsureMinTouchTargetSize(false)
        chip.isCheckedIconVisible = false
    }

    private fun categoryLabel(category: String): String = when (category) {
        "food" -> getString(R.string.chip_food)
        "hotel" -> getString(R.string.chip_hotel)
        "warn" -> getString(R.string.chip_warn)
        else -> getString(R.string.chip_sight)
    }

    private fun categoryColor(category: String): Int = ContextCompat.getColor(
        this,
        when (category) {
            "food" -> R.color.cat_food
            "hotel" -> R.color.cat_hotel
            "warn" -> R.color.cat_warn
            else -> R.color.cat_sight
        }
    )

    private inner class PoiAdapter : RecyclerView.Adapter<PoiAdapter.Holder>() {

        var items: List<PoiItem> = emptyList()

        inner class Holder(v: View) : RecyclerView.ViewHolder(v) {
            val dot: View = v.findViewById(R.id.dot)
            val thumb: android.widget.ImageView = v.findViewById(R.id.thumb)
            val name: TextView = v.findViewById(R.id.name)
            val meta: TextView = v.findViewById(R.id.meta)
            val meta2: TextView = v.findViewById(R.id.meta2)
            val add: MaterialButton = v.findViewById(R.id.btn_add)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_poi_card, parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.dot.backgroundTintList = android.content.res.ColorStateList.valueOf(
                categoryColor(item.poi.category)
            )
            if (item.poi.coverImage.isNullOrEmpty()) {
                holder.thumb.visibility = View.VISIBLE
                holder.thumb.scaleType = ImageView.ScaleType.CENTER
                holder.thumb.setImageResource(R.drawable.ic_pin_soft)
                holder.thumb.setBackgroundResource(R.drawable.bg_cover_placeholder)
                holder.thumb.backgroundTintList = android.content.res.ColorStateList.valueOf(
                    androidx.core.graphics.ColorUtils.setAlphaComponent(categoryColor(item.poi.category), 40)
                )
                holder.dot.visibility = View.GONE
            } else {
                holder.thumb.visibility = View.VISIBLE
                holder.thumb.scaleType = ImageView.ScaleType.CENTER_CROP
                holder.dot.visibility = View.GONE
                com.gotravel.app.ui.util.ImageLoader.load(this@MapActivity, holder.thumb, item.poi.coverImage)
            }
            holder.name.text = item.poi.name
            val facts = mutableListOf<String>()
            item.poi.visitMinutes?.takeIf { it > 0 }?.let {
                facts.add(getString(R.string.poi_card_stay, com.gotravel.app.core.RoutePlanner.formatDuration(it)))
            }
            holder.meta.text = if (facts.isEmpty()) categoryLabel(item.poi.category) else facts.joinToString(" · ")

            val social = mutableListOf<String>()
            val ratingLabel = item.rating?.let { getString(R.string.poi_card_rating, it) }
            ratingLabel?.let { social.add(it) }
            item.poi.price?.let {
                social.add(
                    when {
                        it == "免费" -> getString(R.string.poi_card_free)
                        item.poi.category == "hotel" -> getString(R.string.poi_card_lodging, it)
                        else -> getString(R.string.poi_card_ticket, it)
                    }
                )
            }
            item.postCount.takeIf { it > 0 }?.let { social.add(getString(R.string.poi_card_posts, it)) }
            val socialText = social.joinToString(" · ")
            holder.meta2.visibility = if (social.isEmpty()) View.GONE else View.VISIBLE
            holder.meta2.text = if (ratingLabel != null) {
                tintedPrefix(
                    socialText,
                    ratingLabel.length,
                    ContextCompat.getColor(this@MapActivity, R.color.colorStar)
                )
            } else socialText

            val inTrip = item.poi.id in tripPois
            holder.add.text = if (inTrip) getString(R.string.poi_card_in_trip_short) else getString(R.string.poi_card_add_short)
            holder.add.backgroundTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(
                    this@MapActivity,
                    if (inTrip) R.color.colorSurfaceContainer else R.color.colorPrimaryContainer
                )
            )
            holder.add.strokeColor = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(this@MapActivity, if (inTrip) R.color.colorOutline else R.color.colorPrimary)
            )
            holder.add.setTextColor(
                ContextCompat.getColor(this@MapActivity, if (inTrip) R.color.colorOnSurfaceVariant else R.color.colorPrimaryDeep)
            )
            holder.add.setOnClickListener { toggleTrip(item) }
            holder.itemView.setOnClickListener { openDetail(item) }
        }
    }

    override fun onResume() {
        super.onResume()
        runCatching { mapView?.onResume() }
        loadPois()
    }

    override fun onPause() {
        super.onPause()
        runCatching { mapView?.onPause() }
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { mapView?.onDestroy() }
        scope.cancel()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        runCatching { mapView?.onSaveInstanceState(outState) }
    }

    private fun requestLocationPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
            == PackageManager.PERMISSION_GRANTED
        ) return
        if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setMessage(getString(R.string.perm_location_rationale))
                .setPositiveButton(getString(R.string.perm_allow)) { _, _ ->
                    requestLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                .setNegativeButton(getString(R.string.perm_deny)) { _, _ ->
                    Snackbars.show(fabTrip, getString(R.string.trip_perm_denied_hint))
                }
                .show()
        } else {
            requestLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    companion object {
        private const val KEY_CITY = "selected_city"
        private const val KEY_LOC_ASKED = "loc_asked"
    }
}

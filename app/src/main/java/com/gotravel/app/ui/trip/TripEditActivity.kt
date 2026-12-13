package com.gotravel.app.ui.trip

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.gotravel.app.AppContainer
import com.gotravel.app.R
import com.gotravel.app.core.AmapService
import com.gotravel.app.core.RoutePlanner
import com.gotravel.app.core.Tip
import com.gotravel.app.data.GeoPoint
import com.gotravel.app.data.PoiItem
import com.gotravel.app.data.StartSource
import com.gotravel.app.ui.result.ResultActivity
import com.gotravel.app.ui.util.ImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class TripEditActivity : AppCompatActivity() {

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: TripAdapter
    private lateinit var startNameView: TextView
    private lateinit var btnSort: MaterialButton
    private lateinit var countView: TextView
    private lateinit var emptyView: View
    private lateinit var startCard: View
    private lateinit var dragHelper: androidx.recyclerview.widget.ItemTouchHelper
    private var startHint: TextView? = null
    private var startSheetRef: BottomSheetDialog? = null

    /** 当前浏览的城市，行程按城市分开存 */
    private val city: String by lazy {
        intent.getStringExtra(EXTRA_CITY)
            ?: getSharedPreferences("gotravel_prefs", MODE_PRIVATE).getString("selected_city", null)
            ?: "深圳"
    }

    private val pois = mutableListOf<PoiItem>()
    private var start: StartSel? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) scope.launch { useCurrentLocation(startSheetRef) }
            else {
                startHint?.let { h ->
                    h.text = getString(R.string.start_location_failed)
                    h.visibility = View.VISIBLE
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.trip_edit_page)

        recycler = findViewById(R.id.trip_recycler)
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_back)
            .setOnClickListener { finish() }
        startNameView = findViewById(R.id.start_name)
        btnSort = findViewById(R.id.btn_sort)
        countView = findViewById(R.id.trip_count)
        emptyView = findViewById(R.id.trip_empty)
        startCard = findViewById(R.id.start_card_include)

        adapter = TripAdapter(
            onDelete = { poi -> removePoi(poi) },
            onOpen = { poi ->
                startActivity(Intent(this, com.gotravel.app.ui.detail.DetailActivity::class.java).apply {
                    putExtra(com.gotravel.app.ui.detail.DetailActivity.EXTRA_POI_ID, poi.poi.id)
                })
            },
            onOrderChanged = { ids ->
                // 拖动只改 adapter.items，这里同步回 pois，否则「帮我排顺路」和撤销会用旧顺序
                pois.clear()
                pois.addAll(adapter.items)
                scope.launch { withContext(Dispatchers.IO) { AppContainer.tripRepository.saveOrder(city, ids) } }
            }
        )
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter
        attachDrag()

        findViewById<View>(R.id.trip_go_map).setOnClickListener { finish() }
        startCard.setOnClickListener { showStartSheet() }
        findViewById<MaterialButton>(R.id.btn_start_change).setOnClickListener { showStartSheet() }
        btnSort.setOnClickListener {
            if (start == null) showStartSheet() else go()
        }

        load()
    }

    private fun load() {
        scope.launch {
            val state = withContext(Dispatchers.IO) {
                AppContainer.ensureSeeded()
                AppContainer.tripRepository.load(city)
            }
            val items = withContext(Dispatchers.IO) { AppContainer.poiRepository.poisByIds(state.poiIds) }
            pois.clear(); pois.addAll(items)

            if (state.start.lat != null && state.start.lng != null) {
                start = StartSel(
                    state.start.name ?: getString(R.string.start_manual),
                    state.start.lat!!, state.start.lng!!
                )
            }
            render()
        }
    }

    private fun render() {
        adapter.items = pois.toList()
        adapter.notifyDataSetChanged()

        startNameView.text = start?.name ?: getString(R.string.start_manual)
        countView.text = getString(R.string.trip_count, pois.size)

        val hasData = pois.isNotEmpty()
        recycler.visibility = if (hasData) View.VISIBLE else View.GONE
        emptyView.visibility = if (hasData) View.GONE else View.VISIBLE
        startCard.visibility = if (hasData) View.VISIBLE else View.GONE

        btnSort.isEnabled = hasData
        btnSort.text = getString(
            if (hasData && start == null) R.string.trip_pick_start else R.string.trip_button_help
        )
        btnSort.alpha = if (btnSort.isEnabled) 1f else 0.5f
        btnSort.backgroundTintList = android.content.res.ColorStateList.valueOf(
            ContextCompat.getColor(
                this,
                if (btnSort.isEnabled) R.color.colorPrimary else R.color.colorSurfaceContainer
            )
        )
        btnSort.setTextColor(
            ContextCompat.getColor(
                this,
                if (btnSort.isEnabled) R.color.colorOnPrimary else R.color.colorOnSurfaceVariant
            )
        )
    }

    private fun showStartSheet() {
        val sheet = BottomSheetDialog(this)
        val content = LayoutInflater.from(this).inflate(R.layout.sheet_start, null)
        sheet.setContentView(content)

        val extra = content.findViewById<LinearLayout>(R.id.extra_container)
        val hint = content.findViewById<TextView>(R.id.sheet_hint)
        startHint = hint
        startSheetRef = sheet
        sheet.setOnDismissListener {
            startHint = null
            startSheetRef = null
        }

        extra.layoutTransition = android.animation.LayoutTransition()

        val optCurrent = content.findViewById<MaterialButton>(R.id.opt_current)
        val optTrip = content.findViewById<MaterialButton>(R.id.opt_trip)
        val optManual = content.findViewById<MaterialButton>(R.id.opt_manual)
        val optionButtons = listOf(optCurrent, optTrip, optManual)

        fun markActive(active: MaterialButton?) {
            optionButtons.forEach { b ->
                val on = b === active
                b.backgroundTintList = android.content.res.ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(
                        this,
                        if (on) R.color.colorPrimaryContainer else R.color.colorSurfaceContainerLow
                    )
                )
                b.strokeColor = android.content.res.ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(
                        this,
                        if (on) R.color.colorPrimaryContainer else R.color.colorOutline
                    )
                )
                b.setTextColor(
                    androidx.core.content.ContextCompat.getColor(
                        this,
                        if (on) R.color.colorPrimaryDeep else R.color.colorOnSurface
                    )
                )
            }
        }

        fun clearExtra() {
            extra.removeAllViews()
            hint.visibility = View.GONE
        }

        optCurrent.setOnClickListener { v ->
            markActive(optCurrent)
            clearExtra()
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            when {
                granted -> {
                    hint.text = getString(R.string.start_locating)
                    hint.visibility = View.VISIBLE
                    scope.launch { useCurrentLocation(sheet) }
                }
                else -> permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }

        optTrip.setOnClickListener {
            markActive(optTrip)
            clearExtra()
            if (pois.isEmpty()) {
                hint.text = "行程里还没有点位"; hint.visibility = View.VISIBLE; return@setOnClickListener
            }
            pois.forEach { poi ->
                val b = LayoutInflater.from(this)
                    .inflate(R.layout.item_option, extra, false) as MaterialButton
                b.text = poi.poi.name
                extra.addView(b)
                b.setOnClickListener {
                    setStart(StartSel(poi.poi.name, poi.poi.lat, poi.poi.lng))
                    sheet.dismiss()
                }
            }
        }

        optManual.setOnClickListener {
            markActive(optManual)
            clearExtra()
            val inputLayout = TextInputLayout(this)
            inputLayout.hint = getString(R.string.start_search_hint)
            val input = TextInputEditText(inputLayout.context)
            inputLayout.addView(input)
            extra.addView(inputLayout)

            val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            extra.addView(results)

            var searchJob: Job? = null
            input.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    val q = s?.toString().orEmpty().trim()
                    searchJob?.cancel()
                    results.removeAllViews()
                    if (q.length < 2) return
                    searchJob = scope.launch {
                        delay(350)
                        val tips = withContext(Dispatchers.IO) { AmapService.inputTips(q) }
                        if (tips.isEmpty()) {
                            hint.text = getString(R.string.start_search_empty)
                            hint.visibility = View.VISIBLE
                            return@launch
                        }
                        hint.visibility = View.GONE
                        tips.take(8).forEach { tip ->
                            val b = LayoutInflater.from(this@TripEditActivity)
                                .inflate(R.layout.item_option, results, false) as MaterialButton
                            b.text = "${tip.name}  ${tip.address}"
                            b.textSize = 13f
                            results.addView(b)
                            b.setOnClickListener {
                                val p = tip.point
                                if (p != null) {
                                    setStart(StartSel(tip.name.ifBlank { "手动选点" }, p.lat, p.lng))
                                    sheet.dismiss()
                                }
                            }
                        }
                    }
                }
            })
            input.requestFocus()
        }

        sheet.show()
    }

    private suspend fun useCurrentLocation(sheet: BottomSheetDialog? = null) {
        val loc = currentLocation()
        if (loc == null) {
            startHint?.let { h ->
                h.text = getString(R.string.start_location_failed)
                h.visibility = View.VISIBLE
            }
            return
        }
        setStart(StartSel(getString(R.string.start_current), loc.lat, loc.lng))
        sheet?.dismiss()
    }

    private suspend fun currentLocation(): GeoPoint? = withContext(Dispatchers.Main) {
        val lm = getSystemService(LocationManager::class.java) ?: return@withContext null
        val last = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.time }

        if (last != null) return@withContext GeoPoint(last.latitude, last.longitude)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            withTimeoutOrNull(8_000) {
                suspendCancellableCoroutine<GeoPoint?> { cont ->
                    val signal = CancellationSignal()
                    lm.getCurrentLocation(
                        LocationManager.NETWORK_PROVIDER, signal, mainExecutor
                    ) { location ->
                        if (cont.isActive) {
                            cont.resume(location?.let { GeoPoint(it.latitude, it.longitude) })
                        }
                    }
                    cont.invokeOnCancellation { signal.cancel() }
                }
            }
        } else null
    }

    private fun toastStartHint() {
        com.gotravel.app.ui.util.Snackbars.show(
            window.decorView,
            getString(R.string.start_location_failed)
        )
    }

    private fun setStart(sel: StartSel) {
        start = sel
        startNameView.text = sel.name
        btnSort.isEnabled = pois.isNotEmpty()
        render()
        scope.launch {
            withContext(Dispatchers.IO) {
                AppContainer.tripRepository.save(city, 
                    com.gotravel.app.core.TripRepository.TripState(
                        poiIds = adapter.items.map { it.poi.id },
                        start = com.gotravel.app.core.TripRepository.StartChoice(
                            source = StartSource.MANUAL, lat = sel.lat, lng = sel.lng, name = sel.name
                        )
                    )
                )
            }
        }
    }

    private fun removePoi(poi: PoiItem) {
        val index = pois.indexOfFirst { it.poi.id == poi.poi.id }
        if (index < 0) return
        com.gotravel.app.ui.util.Haptics.warn(btnSort)
        val orderBefore = pois.map { it.poi.id }
        scope.launch {
            withContext(Dispatchers.IO) { AppContainer.tripRepository.removePoi(city, poi.poi.id) }
            load()
            com.gotravel.app.ui.util.Snackbars.showWithAction(
                btnSort,
                getString(R.string.poi_card_removed_snack),
                getString(R.string.action_undo)
            ) {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        AppContainer.tripRepository.togglePoi(city, poi.poi.id)
                        val ids = orderBefore.toMutableList().apply { add(index, poi.poi.id) }
                        AppContainer.tripRepository.saveOrder(city, ids.distinct())
                    }
                    load()
                }
            }
        }
    }

    private fun attachDrag() {
        val cb = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
            override fun onMove(
                rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder
            ): Boolean {
                val from = vh.adapterPosition
                val to = target.adapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                adapter.move(from, to)
                return true
            }

            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                    viewHolder?.itemView?.let { com.gotravel.app.ui.util.Haptics.longPress(it) }
                }
            }
        }
        dragHelper = androidx.recyclerview.widget.ItemTouchHelper(cb)
        dragHelper.attachToRecyclerView(recycler)
    }

    private fun go() {
        val s = start
        if (pois.isEmpty() || s == null) return
        com.gotravel.app.ui.util.Haptics.confirm(btnSort)
        startActivity(
            Intent(this, ResultActivity::class.java).apply {
                putExtra(ResultActivity.EXTRA_POI_IDS, pois.joinToString(",") { it.poi.id })
                putExtra(ResultActivity.EXTRA_START_NAME, s.name)
                putExtra(ResultActivity.EXTRA_START_LAT, s.lat)
                putExtra(ResultActivity.EXTRA_START_LNG, s.lng)
                putExtra(ResultActivity.EXTRA_CITY, city)
            }
        )
    }

    data class StartSel(val name: String, val lat: Double, val lng: Double)

    companion object {
        const val EXTRA_CITY = "extra_city"
    }

    private inner class TripAdapter(
        private val onDelete: (PoiItem) -> Unit,
        private val onOpen: (PoiItem) -> Unit,
        private val onOrderChanged: (List<String>) -> Unit
    ) : RecyclerView.Adapter<TripAdapter.VH>() {

        var items: List<PoiItem> = emptyList()

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val drag: TextView = view.findViewById(R.id.drag_handle)
            val thumb: ImageView = view.findViewById(R.id.item_thumb)
            val name: TextView = view.findViewById(R.id.item_name)
            val stay: TextView = view.findViewById(R.id.item_stay)
            val delete: ImageView = view.findViewById(R.id.item_delete)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_trip, parent, false))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.name.text = item.poi.name
            val stay = item.poi.visitMinutes
            holder.stay.text = if (stay != null) {
                getString(R.string.detail_stay, RoutePlanner.formatDuration(stay))
            } else item.poi.address.orEmpty()
            if (item.poi.coverImage.isNullOrEmpty()) {
                holder.thumb.scaleType = ImageView.ScaleType.CENTER
                holder.thumb.setImageResource(R.drawable.ic_pin_soft)
                holder.thumb.setBackgroundResource(R.drawable.bg_cover_placeholder)
            } else {
                holder.thumb.scaleType = ImageView.ScaleType.CENTER_CROP
                ImageLoader.load(holder.itemView.context, holder.thumb, item.poi.coverImage)
            }
            holder.delete.setOnClickListener { onDelete(item) }
            holder.itemView.setOnClickListener { onOpen(item) }
            holder.drag.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    runCatching { dragHelper.startDrag(holder) }
                }
                false
            }
        }

        override fun getItemCount(): Int = items.size

        fun move(from: Int, to: Int) {
            if (from == to) return
            val list = items.toMutableList()
            val item = list.removeAt(from)
            list.add(to, item)
            items = list
            notifyItemMoved(from, to)
            onOrderChanged(items.map { it.poi.id })
        }
    }
}

package com.gotravel.app.ui.poi

import android.Manifest
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.gotravel.app.AppContainer
import com.gotravel.app.R
import com.gotravel.app.ui.util.Snackbars
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AddPoiSheetDialog(
    private val activity: android.app.Activity,
    private val city: String,
    private val fallbackLat: Double,
    private val fallbackLng: Double,
    private val onSaved: (String) -> Unit
) {

    private var category = "sight"
    private var stayMinutes = 120

    fun show() {
        val view = LayoutInflater.from(activity).inflate(R.layout.sheet_add_poi, null)
        val dialog = BottomSheetDialog(activity)
        dialog.setContentView(view)

        val categoryGroup = view.findViewById<ChipGroup>(R.id.add_category_group)
        categoryGroup.isSingleSelection = true
        val nameInput = view.findViewById<EditText>(R.id.add_name)
        val save = view.findViewById<MaterialButton>(R.id.add_save)

        val categories = listOf(
            "sight" to R.string.chip_sight,
            "food" to R.string.chip_food,
            "hotel" to R.string.chip_hotel,
            "warn" to R.string.chip_warn
        )
        categories.forEach { (key, labelRes) ->
            val label = activity.getString(labelRes)
            val chip = Chip(activity).apply {
                text = label
                isCheckable = true
                isChecked = key == category
                tag = key
                styleChip(this)
                setOnClickListener {
                    category = key
                    paintChips(categoryGroup, category)
                }
            }
            categoryGroup.addView(chip)
        }

        paintChips(categoryGroup, category)

        // 停留时长不再让用户填，后续由大家发的帖子综合得出；新地点先按 2 小时占位
        stayMinutes = 120
        val latLng = currentLatLng()
        save.text = activity.getString(R.string.add_poi_save, city)
        save.setOnClickListener {
            com.gotravel.app.ui.util.Haptics.tap(save)
            val name = nameInput.text?.toString().orEmpty().trim()
            if (name.isBlank()) {
                Snackbars.show(view, activity.getString(R.string.add_poi_need_name))
                return@setOnClickListener
            }
            com.gotravel.app.ui.util.Keyboard.hide(save)
            save.isEnabled = false
            CoroutineScope(Dispatchers.Main).launch {
                val poi = withContext(Dispatchers.IO) {
                    AppContainer.poiRepository.addUserPoi(
                        name = name,
                        city = city,
                        category = category,
                        lat = latLng.lat,
                        lng = latLng.lng,
                        address = "",
                        visitMinutes = stayMinutes
                    )
                }
                com.gotravel.app.ui.util.Haptics.confirm(save)
                dialog.dismiss()
                onSaved(poi.name)
            }
        }

        dialog.show()
    }

    private data class LatLng(val lat: Double, val lng: Double, val fromDevice: Boolean)

    private fun currentLatLng(): LatLng {
        val granted = activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        if (granted) {
            val lm = activity.getSystemService(LocationManager::class.java)
            val loc = runCatching {
                lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    ?: lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: lm?.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            }.getOrNull()
            if (loc != null) {
                val km = Math.hypot(
                    (loc.latitude - fallbackLat) * 111.0,
                    (loc.longitude - fallbackLng) * 111.0 * Math.cos(Math.toRadians(fallbackLat))
                )
                if (km <= 60) return LatLng(loc.latitude, loc.longitude, true)
            }
        }
        val jitterLat = fallbackLat + ((Math.random() - 0.5) * 0.008)
        val jitterLng = fallbackLng + ((Math.random() - 0.5) * 0.008)
        return LatLng(jitterLat, jitterLng, false)
    }

    private fun styleChip(chip: Chip) {
        chip.chipBackgroundColor =
            androidx.core.content.ContextCompat.getColorStateList(activity, R.color.colorSurfaceContainerLow)
        chip.setTextColor(
            androidx.core.content.ContextCompat.getColorStateList(activity, R.color.colorOnSurface)
        )
        chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
        chip.backgroundTintList = chip.chipBackgroundColor
        chip.chipMinHeight = 34f * activity.resources.displayMetrics.density
        chip.chipStrokeWidth = 1f * activity.resources.displayMetrics.density
        chip.chipStrokeColor =
            androidx.core.content.ContextCompat.getColorStateList(activity, R.color.colorOutline)
        chip.elevation = 0f
        chip.setEnsureMinTouchTargetSize(false)
        chip.isCheckedIconVisible = false
        chip.setPadding(
            (12 * activity.resources.displayMetrics.density).toInt(), 0,
            (12 * activity.resources.displayMetrics.density).toInt(), 0
        )
    }

    private fun paintChips(group: ChipGroup, selectedTag: Any?) {
        for (i in 0 until group.childCount) {
            val c = group.getChildAt(i) as Chip
            val on = c.tag == selectedTag
            c.chipBackgroundColor = android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(
                    activity, if (on) R.color.colorPrimaryContainer else R.color.colorSurfaceContainerLow
                )
            )
            c.backgroundTintList = c.chipBackgroundColor
            c.setTextColor(
                androidx.core.content.ContextCompat.getColor(
                    activity, if (on) R.color.colorPrimaryDeep else R.color.colorOnSurface
                )
            )
            c.chipStrokeColor = android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(
                    activity, if (on) R.color.colorPrimaryContainer else R.color.colorOutline
                )
            )
            c.invalidate()
        }
    }
}

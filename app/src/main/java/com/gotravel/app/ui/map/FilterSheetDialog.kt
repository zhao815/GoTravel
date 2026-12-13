package com.gotravel.app.ui.map

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.button.MaterialButton
import com.gotravel.app.R

class FilterSheetDialog(
    private val context: Context,
    private val availableTags: List<String>,
    private val currentCategory: String?,
    private val currentTag: String?,
    private val countFor: (String?, String?) -> Int,
    private val onApply: (String?, String?) -> Unit
) {

    private var category: String? = currentCategory
    private var tag: String? = currentTag

    private val dialog: BottomSheetDialog = BottomSheetDialog(context)
    private lateinit var typeGroup: ChipGroup
    private lateinit var tagGroup: ChipGroup
    private lateinit var result: TextView

    private val types = listOf(
        null to "不限",
        "sight" to "景点",
        "food" to "美食",
        "park" to "公园",
        "hotel" to "住宿",
        "warn" to "避雷"
    )

    fun show() {
        val view = android.view.LayoutInflater.from(context).inflate(R.layout.sheet_filter, null)
        dialog.setContentView(view)

        typeGroup = view.findViewById(R.id.filter_type)
        tagGroup = view.findViewById(R.id.filter_tag)
        result = view.findViewById(R.id.filter_result)

        types.forEach { (value, label) ->
            typeGroup.addView(makeChip(label, value, value == category) {
                category = value
                refresh()
            })
        }

        val tagList = listOf<String?>(null) + availableTags
        tagList.forEach { value ->
            tagGroup.addView(makeChip(value ?: "不限", value, value == tag) {
                tag = value
                refresh()
            })
        }

        (view.findViewById<MaterialButton>(R.id.filter_clear)).setOnClickListener {
            category = null
            tag = null
            syncChipStates()
            refresh()
        }
        (view.findViewById<MaterialButton>(R.id.filter_apply)).setOnClickListener {
            onApply(category, tag)
            dialog.dismiss()
        }

        dialog.setOnShowListener {
            val h = (context.resources.displayMetrics.heightPixels * 0.82f).toInt()
            dialog.window?.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, h)
            val sheet = dialog.findViewById<android.view.View>(com.google.android.material.R.id.design_bottom_sheet)
            if (sheet != null) {
                val behavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(sheet)
                behavior.peekHeight = h
                behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
                behavior.isDraggable = false
            }
        }
        refresh()
        dialog.show()
    }

    private fun makeChip(label: String, value: String?, checked: Boolean, onTap: () -> Unit): Chip =
        Chip(context).apply {
            text = label
            tag = value
            isCheckable = true
            isChecked = checked
            setOnClickListener { onTap() }
            paint(this)
        }

    private fun chipOf(group: ChipGroup, value: String?): Chip? {
        for (i in 0 until group.childCount) {
            val c = group.getChildAt(i) as Chip
            if (c.tag == value) return c
        }
        return null
    }

    private fun syncChipStates() {
        for (i in 0 until typeGroup.childCount) paint(typeGroup.getChildAt(i) as Chip)
        for (i in 0 until tagGroup.childCount) paint(tagGroup.getChildAt(i) as Chip)
    }

    private fun paint(chip: Chip) {
        val group = if (chip.parent is ChipGroup) chip.parent as ChipGroup else typeGroup
        val on = (chip.tag as String?) == (if (group == typeGroup) category else tag)
        chip.isChecked = on
        chip.chipBackgroundColor = android.content.res.ColorStateList.valueOf(
            ContextCompat.getColor(context, if (on) R.color.colorPrimaryContainer else R.color.colorSurfaceContainerLow)
        )
        chip.backgroundTintList = chip.chipBackgroundColor
        chip.setTextColor(
            ContextCompat.getColor(context, if (on) R.color.colorPrimaryDeep else R.color.colorOnSurface)
        )
        chip.chipStrokeWidth = 1f * context.resources.displayMetrics.density
        chip.chipStrokeColor = android.content.res.ColorStateList.valueOf(
            ContextCompat.getColor(context, if (on) R.color.colorPrimaryContainer else R.color.colorOutline)
        )
        chip.isCheckedIconVisible = false
        chip.elevation = 0f
        chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
        chip.chipMinHeight = 34f * context.resources.displayMetrics.density
        chip.setEnsureMinTouchTargetSize(false)
        chip.setPadding(
            (12 * context.resources.displayMetrics.density).toInt(), 0,
            (12 * context.resources.displayMetrics.density).toInt(), 0
        )
        chip.invalidate()
    }

    private fun refresh() {
        syncChipStates()
        val n = countFor(category, tag)
        result.text = if (category == null && tag == null) {
            "当前城市 · $n 个地点"
        } else {
            val parts = mutableListOf<String>()
            if (category != null) types.firstOrNull { it.first == category }?.second?.let { parts.add(it) }
            tag?.let { parts.add(it) }
            parts.joinToString(" · ") + " · $n 个地点"
        }
        (dialog.findViewById<MaterialButton>(R.id.filter_apply))?.text =
            context.getString(R.string.filter_apply, n)
    }
}

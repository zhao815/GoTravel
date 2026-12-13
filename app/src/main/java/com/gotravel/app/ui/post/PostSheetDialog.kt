package com.gotravel.app.ui.post

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.fragment.app.DialogFragment
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.gotravel.app.AppContainer
import com.gotravel.app.R
import com.gotravel.app.core.NewPost
import com.gotravel.app.ui.util.ImageLoader
import com.gotravel.app.ui.util.Snackbars
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PostSheetDialog : DialogFragment() {

    private var poiId = ""
    private var poiName = ""
    private var poiCategory = ""
    private var step = 2
    private val images = mutableListOf<String>()
    private var rating = 0
    private var stayMinutes: Int? = null
    private var costFree = false

    private var sheetView: android.view.View? = null

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            CoroutineScope(Dispatchers.Main).launch {
                val file = withContext(Dispatchers.IO) {
                    runCatching {
                        val temp = java.io.File(requireContext().cacheDir, "pick-${System.currentTimeMillis()}.jpg")
                        requireContext().contentResolver.openInputStream(uri)?.use { input ->
                            temp.outputStream().use { input.copyTo(it) }
                        }
                        ImageLoader.compress(requireContext(), temp)
                    }.getOrNull()
                }
                if (file != null && images.size < 9) {
                    images.add(file.absolutePath)
                    showImagesPreview()
                } else {
                    sheetView?.let { Snackbars.show(it, getString(R.string.post_image_too_big)) }
                }
            }
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val view = LayoutInflater.from(requireContext()).inflate(R.layout.post_sheet, null)
        sheetView = view
        val dialog = BottomSheetDialog(requireContext())
        dialog.setContentView(view)

        poiId = requireArguments().getString(ARG_POI_ID).orEmpty()
        poiName = requireArguments().getString(ARG_POI_NAME).orEmpty()
        poiCategory = requireArguments().getString(ARG_POI_CATEGORY).orEmpty()
        view.findViewById<TextView>(R.id.post_poi_name).text = getString(R.string.post_sheet_at, poiName)
        view.findViewById<View>(R.id.post_poi_thumb).setBackgroundResource(R.drawable.bg_cover_placeholder)
        val cover = requireArguments().getString(ARG_POI_COVER).orEmpty()
        if (cover.isNotBlank()) {
            com.bumptech.glide.Glide.with(view)
                .load(cover)
                .into(view.findViewById(R.id.post_poi_thumb))
        }

        view.findViewById<TextInputLayout>(R.id.post_content_input).editText?.addTextChangedListener(
            object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) {
                    view.findViewById<TextView>(R.id.post_char_count).text =
                        getString(R.string.post_char_count, s?.length ?: 0)
                }
                override fun beforeTextChanged(p: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(p: CharSequence?, a: Int, b: Int, c: Int) {}
            }
        )

        val ratingRow = view.findViewById<LinearLayout>(R.id.post_rating_row)
        for (i in 1..5) {
            val star = TextView(requireContext()).apply {
                text = "☆"
                textSize = 26f
                gravity = android.view.Gravity.CENTER
                setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.iosGray3))
                layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                    marginStart = dp(4)
                    marginEnd = dp(4)
                }
                setBackgroundResource(R.drawable.bg_star_slot)
                setOnClickListener {
                    rating = i
                    updateStars(ratingRow, i)
                }
            }
            ratingRow.addView(star)
        }

        val stayGroup = view.findViewById<com.google.android.material.chip.ChipGroup>(R.id.post_stay_group)
        val stayOptions = listOf(
            30 to "半小时",
            60 to "1 小时",
            90 to "1.5 小时",
            120 to "2 小时",
            180 to "3 小时",
            240 to "4 小时",
            360 to "6 小时"
        )
        val unknownChip = com.google.android.material.chip.Chip(requireContext()).apply {
            text = "说不好"
            tag = 0
            isCheckable = true
            styleChip(this)
            setOnClickListener {
                stayMinutes = null
                paintChips(stayGroup, stayMinutes)
            }
        }
        stayOptions.forEach { (minutes, label) ->
            val chip = com.google.android.material.chip.Chip(requireContext()).apply {
                text = label
                tag = minutes
                isCheckable = true
                styleChip(this)
                setOnClickListener {
                    stayMinutes = if (stayMinutes == minutes) null else minutes
                    paintChips(stayGroup, stayMinutes)
                }
            }
            stayGroup.addView(chip)
        }
        stayGroup.addView(unknownChip)
        paintChips(stayGroup, stayMinutes)

        val isLodging = poiCategory == "hotel"
        val costLabel = view.findViewById<TextView>(R.id.post_cost_label)
        val costInput = view.findViewById<TextInputEditText>(R.id.post_cost)
        val costLayout = view.findViewById<TextInputLayout>(R.id.post_cost_layout)
        val freeChip = view.findViewById<com.google.android.material.chip.Chip>(R.id.post_cost_free)
        costLabel.setText(if (isLodging) R.string.post_cost_label_lodging else R.string.post_cost_label_ticket)
        freeChip.text = if (isLodging) getString(R.string.post_cost_free_lodging) else getString(R.string.cm_cost_free)
        freeChip.setOnClickListener {
            costFree = !costFree
            freeChip.isChecked = costFree
            freeChip.chipBackgroundColor = android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(
                    requireContext(),
                    if (costFree) R.color.colorPrimaryContainer else R.color.colorSurfaceContainer
                )
            )
            freeChip.backgroundTintList = freeChip.chipBackgroundColor
            if (costFree) {
                costInput.setText("")
                costLayout.visibility = View.GONE
            } else {
                costLayout.visibility = View.VISIBLE
            }
        }

        view.findViewById<MaterialButton>(R.id.step_add_image).setOnClickListener {
            if (images.size >= 9) {
                Snackbars.show(view, getString(R.string.post_image_too_big))
            } else {
                pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }

        view.findViewById<MaterialButton>(R.id.step_next_2).setOnClickListener {
            if (rating == 0) {
                Snackbars.show(view, getString(R.string.post_need_rating))
                return@setOnClickListener
            }
            goto(3)
        }

        view.findViewById<MaterialButton>(R.id.post_submit).setOnClickListener { submit(view) }

        dialog.setOnShowListener { goto(2) }
        return dialog
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun formatStay(minutes: Int): String = when {
        minutes % 60 == 0 -> "${minutes / 60} 小时"
        else -> "${minutes / 60} 小时 ${minutes % 60} 分"
    }

    private fun styleChip(chip: com.google.android.material.chip.Chip) {
        chip.chipBackgroundColor = android.content.res.ColorStateList.valueOf(
            androidx.core.content.ContextCompat.getColor(requireContext(), R.color.colorSurfaceContainer)
        )
        chip.backgroundTintList = chip.chipBackgroundColor
        chip.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.colorOnSurface))
        chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
        chip.chipMinHeight = 32f * resources.displayMetrics.density
        chip.chipStrokeWidth = 0f
        chip.elevation = 0f
        chip.setEnsureMinTouchTargetSize(false)
        chip.isCheckedIconVisible = false
    }

    private fun paintChips(group: com.google.android.material.chip.ChipGroup, selected: Int?) {
        for (i in 0 until group.childCount) {
            val c = group.getChildAt(i) as com.google.android.material.chip.Chip
            val on = selected != null && c.tag == selected
            c.chipBackgroundColor = android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(
                    requireContext(),
                    if (on) R.color.colorPrimaryContainer else R.color.colorSurfaceContainer
                )
            )
            c.backgroundTintList = c.chipBackgroundColor
            c.setTextColor(
                androidx.core.content.ContextCompat.getColor(
                    requireContext(),
                    if (on) R.color.colorOnPrimaryContainer else R.color.colorOnSurface
                )
            )
            c.invalidate()
        }
    }

    private fun updateStars(row: LinearLayout, selected: Int) {
        for (index in 0 until row.childCount) {
            val star = row.getChildAt(index) as TextView
            val on = index + 1 <= selected
            star.text = if (on) "★" else "☆"
            star.setTextColor(
                androidx.core.content.ContextCompat.getColor(
                    row.context,
                    if (on) R.color.colorStar else R.color.iosGray3
                )
            )
        }
    }

    private fun goto(next: Int) {
        step = next
        val view = dialog?.findViewById<View>(android.R.id.content) ?: return
        view.findViewById<View>(R.id.step_2).visibility = if (step == 2) View.VISIBLE else View.GONE
        view.findViewById<View>(R.id.step_3).visibility = if (step == 3) View.VISIBLE else View.GONE
        view.findViewById<View>(R.id.step_dot_1).setBackgroundResource(R.drawable.bg_dot_page)
        view.findViewById<View>(R.id.step_dot_2).setBackgroundResource(if (step >= 3) R.drawable.bg_dot_page else R.drawable.bg_dot_page_off)

        if (step == 3) {
            val text = view.findViewById<TextInputLayout>(R.id.post_content_input).editText?.text?.toString().orEmpty().trim()
            val stars = "★".repeat(rating) + "☆".repeat(5 - rating)
            val imgLine = if (images.isEmpty()) "没有配图" else "配了 ${images.size} 张图"
            val extras = mutableListOf<String>()
            stayMinutes?.let { extras.add("逛 " + formatStay(it)) }
            val costText = when {
                costFree -> if (poiCategory == "hotel") "住宿免费" else "没门票"
                else -> view.findViewById<TextInputLayout>(R.id.post_cost_layout)
                    .editText?.text?.toString()?.trim()?.toIntOrNull()?.let {
                        if (poiCategory == "hotel") "住宿 ¥$it" else "门票 ¥$it"
                    }
            }
            costText?.let { extras.add(it) }
            view.findViewById<TextView>(R.id.post_review).text = buildString {
                append(stars).append("\n\n").append(text).append("\n\n").append(imgLine)
                if (extras.isNotEmpty()) append("\n").append(extras.joinToString(" · "))
                append(" · 发布在「").append(poiName).append("」")
            }
        }
    }

    private fun showImagesPreview() {
        val view = dialog?.findViewById<View>(android.R.id.content) ?: return
        val row = view.findViewById<LinearLayout>(R.id.post_images_row)
        row.removeAllViews()
        images.forEach { path ->
            val img = ShapeableImageView(requireContext()).apply {
                adjustViewBounds = true
                layoutParams = LinearLayout.LayoutParams(120, 120)
                setBackgroundResource(R.drawable.bg_cover_placeholder)
            }
            com.bumptech.glide.Glide.with(requireContext()).load(path).into(img)
            row.addView(img)
        }
    }

    private fun submit(view: View) {
        val content = view.findViewById<TextInputLayout>(R.id.post_content_input)
            .editText?.text?.toString().orEmpty().trim()
        if (content.isBlank() || rating == 0) {
            Snackbars.show(view, getString(R.string.post_rejected))
            return
        }
        val costValue = if (costFree) 0 else view.findViewById<TextInputLayout>(R.id.post_cost_layout)
            .editText?.text?.toString()?.trim()?.toIntOrNull()
        val hasCost = costFree || costValue != null
        CoroutineScope(Dispatchers.Main).launch {
            withContext(Dispatchers.IO) {
                AppContainer.postRepository.publish(
                    NewPost(
                        poiId = poiId,
                        content = content,
                        images = images.toList(),
                        rating = rating,
                        stayMinutes = stayMinutes,
                        cost = costValue,
                        costKind = if (hasCost) (if (poiCategory == "hotel") "lodging" else "ticket") else null
                    )
                )
            }
            Snackbars.show(view, getString(R.string.post_success))
            parentFragmentManager.setFragmentResult("post_published", Bundle())
            dismiss()
        }
    }

    companion object {
        private const val ARG_POI_ID = "poi_id"
        private const val ARG_POI_NAME = "poi_name"
        private const val ARG_POI_COVER = "poi_cover"
        private const val ARG_POI_CATEGORY = "poi_category"

        fun show(
            fm: androidx.fragment.app.FragmentManager,
            poiId: String,
            poiName: String,
            coverImage: String? = null,
            category: String? = null
        ) {
            PostSheetDialog().apply {
                arguments = Bundle().apply {
                    putString(ARG_POI_ID, poiId)
                    putString(ARG_POI_NAME, poiName)
                    putString(ARG_POI_COVER, coverImage)
                    putString(ARG_POI_CATEGORY, category)
                }
            }.show(fm, "post_sheet")
        }
    }
}

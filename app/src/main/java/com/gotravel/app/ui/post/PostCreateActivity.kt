package com.gotravel.app.ui.post

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.ShapeAppearanceModel
import com.gotravel.app.AppContainer
import com.gotravel.app.R
import com.gotravel.app.core.NewPost
import com.gotravel.app.ui.util.ImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class PostCreateActivity : AppCompatActivity() {

    private var poiId = ""
    private var poiName = ""
    private var poiCategory = ""

    private val images = mutableListOf<String>()
    private var rating = 0
    private var stayMinutes: Int? = null
    private var costFree = false

    private var publishing = false
    private var finished = false

    private val draftHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val draftTask = Runnable { saveDraft() }

    private lateinit var content: EditText
    private lateinit var count: TextView
    private lateinit var publishBtn: MaterialButton
    private lateinit var imagesBox: LinearLayout
    private lateinit var imagesTitle: TextView
    private lateinit var ratingRow: LinearLayout
    private lateinit var stayValue: com.google.android.material.textfield.MaterialAutoCompleteTextView
    private lateinit var costLabel: TextView
    private lateinit var costBox: LinearLayout
    private lateinit var costInput: EditText
    private lateinit var freeChip: Chip

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        CoroutineScope(Dispatchers.Main).launch {
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    val temp = java.io.File(cacheDir, "pick-${System.currentTimeMillis()}.jpg")
                    contentResolver.openInputStream(uri)?.use { input ->
                        temp.outputStream().use { input.copyTo(it) }
                    }
                    ImageLoader.compress(this@PostCreateActivity, temp)
                }.getOrNull()
            }
            if (file != null && images.size < 9) {
                images.add(file.absolutePath)
                renderImages()
                updatePublishState()
                saveDraft()
            } else if (file == null) {
                Toast.makeText(this@PostCreateActivity, getString(R.string.post_image_too_big), Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.post_create_page)

        poiId = intent.getStringExtra(EXTRA_POI_ID).orEmpty()
        poiName = intent.getStringExtra(EXTRA_POI_NAME).orEmpty()
        poiCategory = intent.getStringExtra(EXTRA_POI_CATEGORY).orEmpty()

        content = findViewById(R.id.pc_content)
        count = findViewById(R.id.pc_count)
        publishBtn = findViewById(R.id.pc_publish)
        imagesBox = findViewById(R.id.pc_images)
        imagesTitle = findViewById(R.id.pc_images_title)
        ratingRow = findViewById(R.id.pc_rating_row)
        stayValue = findViewById(R.id.pc_stay_value)
        costLabel = findViewById(R.id.pc_cost_label)
        costBox = findViewById(R.id.pc_cost_box)
        costInput = findViewById(R.id.pc_cost)
        freeChip = findViewById(R.id.pc_cost_free)

        findViewById<TextView>(R.id.pc_poi_name).text = poiName
        findViewById<TextView>(R.id.pc_poi_sub).text = getString(R.string.post_poi_sub, categoryLabel())
        findViewById<TextView>(R.id.pc_cancel).setOnClickListener { askDiscardOrFinish() }
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = askDiscardOrFinish()
        })

        val thumb = findViewById<ShapeableImageView>(R.id.pc_poi_thumb)
        thumb.setBackgroundResource(R.drawable.bg_cover_placeholder)
        intent.getStringExtra(EXTRA_POI_COVER)?.takeIf { it.isNotBlank() }?.let {
            com.bumptech.glide.Glide.with(this).load(it).into(thumb)
        }

        setupStars()
        setupStayMenu()
        setupCost()
        setupPublish()
        setupContentWatcher()
        restoreDraft()

        renderImages()
        updatePublishState()
        updateCounter()
    }

    override fun onPause() {
        super.onPause()
        if (!finished && !publishing) saveDraft()
    }

    private fun setupContentWatcher() {
        content.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateCounter()
                updatePublishState()
                scheduleDraft()
            }
        })
    }

    private fun updateCounter() {
        count.text = getString(R.string.post_char_count, content.text.length)
    }

    private fun setupPublish() {
        publishBtn.setOnClickListener {
            if (publishing) return@setOnClickListener
            com.gotravel.app.ui.util.Haptics.tap(publishBtn)
            val text = content.text.toString().trim()
            if (text.isEmpty() && images.isEmpty()) {
                Toast.makeText(this, getString(R.string.post_create_need), Toast.LENGTH_SHORT).show()
                content.requestFocus()
                return@setOnClickListener
            }
            publish(text)
        }
    }

    private fun updatePublishState() {
        val ok = content.text.toString().trim().isNotEmpty() || images.isNotEmpty()
        val enabled = ok && !publishing
        publishBtn.isEnabled = enabled
        publishBtn.alpha = 1f
        publishBtn.backgroundTintList = android.content.res.ColorStateList.valueOf(
            androidx.core.content.ContextCompat.getColor(
                this,
                if (enabled) R.color.colorPrimary else R.color.colorSurfaceContainer
            )
        )
        publishBtn.setTextColor(
            androidx.core.content.ContextCompat.getColor(
                this,
                if (enabled) R.color.colorOnPrimary else R.color.colorOnSurfaceVariant
            )
        )
    }

    private fun publish(text: String) {
        com.gotravel.app.ui.util.Keyboard.hide(publishBtn)
        publishing = true
        publishBtn.text = getString(R.string.post_publish_doing)
        updatePublishState()
        val costValue = if (costFree) 0 else costInput.text.toString().trim().toIntOrNull()
        val hasCost = costFree || costValue != null
        CoroutineScope(Dispatchers.Main).launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    AppContainer.postRepository.publish(
                        NewPost(
                            poiId = poiId,
                            content = text,
                            images = images.toList(),
                            rating = rating,
                            stayMinutes = stayMinutes,
                            cost = costValue,
                            costKind = if (hasCost) (if (poiCategory == "hotel") "lodging" else "ticket") else null
                        )
                    )
                }.isSuccess
            }
            publishing = false
            publishBtn.text = getString(R.string.post_publish)
            if (ok) {
                com.gotravel.app.ui.util.Haptics.confirm(publishBtn)
                draftHandler.removeCallbacks(draftTask)
                clearDraft()
                finished = true
                Toast.makeText(this@PostCreateActivity, getString(R.string.post_success), Toast.LENGTH_SHORT).show()
                setResult(RESULT_OK)
                finish()
            } else {
                Toast.makeText(this@PostCreateActivity, getString(R.string.post_publish_failed), Toast.LENGTH_SHORT).show()
                updatePublishState()
            }
        }
    }

    private fun renderImages() {
        imagesBox.removeAllViews()
        imagesTitle.text = getString(R.string.post_images_title, images.size)
        imagesTitle.visibility = View.VISIBLE

        val density = resources.displayMetrics.density
        val gap = (8 * density).toInt()
        val cardWidth = resources.displayMetrics.widthPixels - (32 * density).toInt() - (28 * density).toInt()
        val tile = ((cardWidth - gap * 2) / 3).coerceAtLeast((92 * density).toInt())

        val slots = images.size + if (images.size < 9) 1 else 0
        var index = 0
        while (index < slots) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = gap }
            }
            for (col in 0..2) {
                if (index >= slots) break
                val view = if (index < images.size) imageTile(images[index], index, tile) else addTile(tile)
                row.addView(view, LinearLayout.LayoutParams(tile, tile).apply {
                    marginEnd = if (col < 2) gap else 0
                })
                index++
            }
            imagesBox.addView(row)
        }
    }

    private fun imageTile(path: String, position: Int, size: Int): View {
        val density = resources.displayMetrics.density
        val box = FrameLayout(this)
        val img = ShapeableImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            scaleType = ImageView.ScaleType.CENTER_CROP
            shapeAppearanceModel = ShapeAppearanceModel.builder()
                .setAllCorners(CornerFamily.ROUNDED, 10f * density)
                .build()
            setBackgroundResource(R.drawable.bg_cover_placeholder)
        }
        ImageLoader.load(this, img, path)
        box.addView(img)

        val del = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams((22 * density).toInt(), (22 * density).toInt(), Gravity.END or Gravity.TOP)
                .apply { topMargin = (4 * density).toInt(); marginEnd = (4 * density).toInt() }
            setBackgroundResource(R.drawable.bg_tile_delete)
            setImageResource(R.drawable.ic_delete)
            setColorFilter(ContextCompat.getColor(this@PostCreateActivity, android.R.color.white))
            setPadding((5 * density).toInt(), (5 * density).toInt(), (5 * density).toInt(), (5 * density).toInt())
            setOnClickListener {
                if (position in images.indices) {
                    images.removeAt(position)
                    renderImages()
                    updatePublishState()
                    saveDraft()
                }
            }
        }
        box.addView(del)
        return box
    }

    private fun addTile(size: Int): View {
        val density = resources.displayMetrics.density
        val box = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.bg_add_tile)
            setOnClickListener {
                if (images.size >= 9) {
                    Toast.makeText(this@PostCreateActivity, getString(R.string.post_image_too_big), Toast.LENGTH_SHORT).show()
                } else {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
        }
        box.addView(ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams((30 * density).toInt(), (30 * density).toInt(), Gravity.CENTER)
            setImageResource(R.drawable.ic_plus)
            setColorFilter(ContextCompat.getColor(this@PostCreateActivity, R.color.colorPrimaryDeep))
        })
        return box
    }

    private fun setupStars() {
        val density = resources.displayMetrics.density
        ratingRow.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        for (i in 1..5) {
            val star = TextView(this).apply {
                text = "☆"
                textSize = 30f
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(this@PostCreateActivity, R.color.iosGray2))
                layoutParams = LinearLayout.LayoutParams((44 * density).toInt(), (44 * density).toInt()).apply {
                    marginEnd = (6 * density).toInt()
                }
                setOnClickListener {
                    rating = if (rating == i) 0 else i
                    paintStars()
                    saveDraft()
                }
            }
            ratingRow.addView(star)
        }
        paintStars()
    }

    private fun paintStars() {
        for (index in 0 until ratingRow.childCount) {
            val star = ratingRow.getChildAt(index) as TextView
            val on = index + 1 <= rating
            star.text = if (on) "★" else "☆"
            star.setTextColor(
                ContextCompat.getColor(this, if (on) R.color.colorStar else R.color.iosGray)
            )
        }
    }

    private val stayOptions = listOf(
        30 to "半小时", 60 to "1 小时", 90 to "1.5 小时", 120 to "2 小时",
        180 to "3 小时", 240 to "4 小时", 360 to "6 小时"
    )

    private fun stayLabelOf(minutes: Int?): String = when (minutes) {
        null -> getString(R.string.cm_stay_unknown)
        else -> stayOptions.firstOrNull { it.first == minutes }?.second ?: getString(R.string.cm_stay_unknown)
    }

    private fun setupStayMenu() {
        val items = stayOptions.map { it.second } + getString(R.string.cm_stay_unknown)
        stayValue.setSimpleItems(items.toTypedArray())
        stayValue.setOnItemClickListener { _, _, pos, _ ->
            stayMinutes = if (pos < stayOptions.size) stayOptions[pos].first else null
            saveDraft()
        }
        stayValue.setText(stayLabelOf(stayMinutes), false)
    }

    private fun syncStayMenu() {
        stayValue.setText(stayLabelOf(stayMinutes), false)
    }

    private fun setupCost() {
        val lodging = poiCategory == "hotel"
        costLabel.setText(if (lodging) R.string.post_cost_label_lodging else R.string.post_cost_label_ticket)
        freeChip.text = if (lodging) getString(R.string.post_cost_free_lodging) else getString(R.string.cm_cost_free)
        freeChip.setOnClickListener {
            costFree = !costFree
            applyCostState()
            saveDraft()
        }
        costInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = saveDraft()
        })
    }

    private fun applyCostState() {
        freeChip.chipBackgroundColor = android.content.res.ColorStateList.valueOf(
            ContextCompat.getColor(this, if (costFree) R.color.colorPrimaryContainer else R.color.colorSurfaceContainer)
        )
        freeChip.backgroundTintList = freeChip.chipBackgroundColor
        freeChip.setTextColor(ContextCompat.getColor(this, if (costFree) R.color.colorPrimary else R.color.colorOnSurface))
        if (costFree) {
            costInput.setText("")
            costBox.visibility = View.INVISIBLE
        } else {
            costBox.visibility = View.VISIBLE
        }
    }

    private fun draftKey() = "post_draft_$poiId"

    private fun scheduleDraft() {
        draftHandler.removeCallbacks(draftTask)
        draftHandler.postDelayed(draftTask, 600)
    }

    override fun onDestroy() {
        draftHandler.removeCallbacks(draftTask)
        super.onDestroy()
    }

    private fun isDirty(): Boolean =
        content.text.toString().isNotBlank() || images.isNotEmpty() || rating > 0 ||
            stayMinutes != null || costFree || costInput.text.toString().isNotBlank()

    private fun saveDraft() {
        if (finished || poiId.isBlank()) return
        if (!isDirty()) {
            clearDraft()
            return
        }
        val json = JSONObject().apply {
            put("content", content.text.toString())
            put("rating", rating)
            put("stay", stayMinutes ?: -1)
            put("costFree", costFree)
            put("cost", costInput.text.toString())
            put("images", JSONArray(images))
            put("ts", System.currentTimeMillis())
        }
        getSharedPreferences("post_drafts", Context.MODE_PRIVATE)
            .edit().putString(draftKey(), json.toString()).apply()
    }

    private fun restoreDraft() {
        val raw = getSharedPreferences("post_drafts", Context.MODE_PRIVATE).getString(draftKey(), null) ?: return
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
        content.setText(json.optString("content"))
        rating = json.optInt("rating", 0)
        val stay = json.optInt("stay", -1)
        stayMinutes = if (stay > 0) stay else null
        costFree = json.optBoolean("costFree", false)
        costInput.setText(json.optString("cost"))
        json.optJSONArray("images")?.let { arr ->
            images.clear()
            for (i in 0 until arr.length()) {
                val path = arr.optString(i)
                if (path.isNotBlank() && java.io.File(path).exists() && images.size < 9) images.add(path)
            }
        }
        paintStars()
        syncStayMenu()
        applyCostState()
        if (isDirty()) Toast.makeText(this, getString(R.string.post_draft_restored), Toast.LENGTH_SHORT).show()
    }

    private fun clearDraft() {
        getSharedPreferences("post_drafts", Context.MODE_PRIVATE).edit().remove(draftKey()).apply()
    }

    private fun askDiscardOrFinish() {
        if (publishing) return
        if (!isDirty()) {
            finished = true
            finish()
            return
        }
        saveDraft()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.post_exit_title)
            .setMessage(R.string.post_exit_msg)
            .setPositiveButton(R.string.post_exit_leave) { _, _ ->
                finished = true
                finish()
            }
            .setNegativeButton(R.string.post_discard_keep, null)
            .show()
    }

    private fun categoryLabel(): String = when (poiCategory) {
        "sight" -> "景点"
        "food" -> "美食"
        "park" -> "景点"
        "hotel" -> "住宿"
        "warn" -> "避雷"
        else -> "地点"
    }

    companion object {
        const val EXTRA_POI_ID = "poi_id"
        const val EXTRA_POI_NAME = "poi_name"
        const val EXTRA_POI_COVER = "poi_cover"
        const val EXTRA_POI_CATEGORY = "poi_category"

        fun intent(context: Context, poiId: String, poiName: String, cover: String?, category: String?): Intent =
            Intent(context, PostCreateActivity::class.java).apply {
                putExtra(EXTRA_POI_ID, poiId)
                putExtra(EXTRA_POI_NAME, poiName)
                putExtra(EXTRA_POI_COVER, cover)
                putExtra(EXTRA_POI_CATEGORY, category)
            }
    }
}

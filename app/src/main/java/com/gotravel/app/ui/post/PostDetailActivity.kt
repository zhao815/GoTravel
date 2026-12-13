package com.gotravel.app.ui.post

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.imageview.ShapeableImageView
import com.gotravel.app.AppContainer
import com.gotravel.app.R
import com.gotravel.app.data.CommentEntity
import com.gotravel.app.data.PoEntity
import com.gotravel.app.data.PostEntity
import com.gotravel.app.ui.util.ImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PostDetailActivity : AppCompatActivity() {

    private var post: PostEntity? = null
    private var poi: PoEntity? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.post_detail_page)

        val postId = intent.getStringExtra(EXTRA_POST_ID).orEmpty()
        val poiId = intent.getStringExtra(EXTRA_POI_ID).orEmpty()
        findViewById<MaterialButton>(R.id.pp_back).setOnClickListener { finish() }

        CoroutineScope(Dispatchers.Main).launch {
            val loaded = withContext(Dispatchers.IO) {
                AppContainer.ensureSeeded()
                val p = AppContainer.postRepository.postById(postId)
                val point = AppContainer.poiRepository.poiById(poiId)?.poi
                p to point
            }
            post = loaded.first
            poi = loaded.second
            if (loaded.first == null) {
                finish()
                return@launch
            }
            bind(loaded.first!!, loaded.second)
            loadComments()
        }

        findViewById<MaterialButton>(R.id.pp_write).setOnClickListener { v ->
            com.gotravel.app.ui.util.Haptics.tap(v)
            val p = post ?: return@setOnClickListener
            CommentSheetDialog.show(this, p, poi) { loadComments() }
        }
    }

    private fun bind(p: PostEntity, point: PoEntity?) {
        findViewById<TextView>(R.id.pp_poi).apply {
            text = getString(R.string.post_kicker)
        }
        findViewById<TextView>(R.id.pp_title).text = point?.name ?: getString(R.string.post_page_title)
        findViewById<TextView>(R.id.pp_stars).apply {
            if (p.rating > 0) {
                text = "★${p.rating}"
                setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.colorPrimaryDeep))
            } else {
                text = getString(R.string.post_no_rating)
                setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.colorOnSurfaceVariant))
            }
        }
        findViewById<TextView>(R.id.pp_meta).text = "游客 · ${formatTime(p.createdAt)}"
        findViewById<TextView>(R.id.pp_content).text =
            p.content.ifBlank { "仅图片" }

        val tags = mutableListOf<String>()
        p.stayMinutes?.let { tags.add("停留 " + formatStay(it)) }
        p.cost?.let { c ->
            val lodging = p.costKind == "lodging"
            tags.add(
                if (c == 0) (if (lodging) "住宿免费" else "免门票")
                else (if (lodging) "住宿 ¥$c" else "门票 ¥$c")
            )
        }
        findViewById<TextView>(R.id.pp_tags).apply {
            text = tags.joinToString("  ·  ")
            visibility = if (tags.isEmpty()) View.GONE else View.VISIBLE
        }

        val images = findViewById<LinearLayout>(R.id.pp_images)
        val density = resources.displayMetrics.density
        images.removeAllViews()
        p.images.forEach { path ->
            val img = ShapeableImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (220 * density).toInt()
                ).apply { bottomMargin = (8 * density).toInt() }
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                shapeAppearanceModel = com.google.android.material.shape.ShapeAppearanceModel.builder()
                    .setAllCorners(com.google.android.material.shape.CornerFamily.ROUNDED, 10f * density)
                    .build()
                setBackgroundResource(R.drawable.bg_cover_placeholder)
            }
            ImageLoader.load(this, img, path)
            images.addView(img)
        }
        images.visibility = if (p.images.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun loadComments() {
        val p = post ?: return
        CoroutineScope(Dispatchers.Main).launch {
            val comments = withContext(Dispatchers.IO) {
                AppContainer.postRepository.commentsByPost(p.id)
            }
            val box = findViewById<LinearLayout>(R.id.pp_comments)
            val empty = findViewById<TextView>(R.id.pp_comments_empty)
            findViewById<TextView>(R.id.pp_comments_title).text =
                getString(R.string.post_page_comments, comments.size)
            box.removeAllViews()
            box.visibility = if (comments.isEmpty()) View.GONE else View.VISIBLE
            empty.visibility = if (comments.isEmpty()) View.VISIBLE else View.GONE
            comments.forEachIndexed { index, c ->
                box.addView(commentRow(c))
                if (index != comments.lastIndex) box.addView(commentDivider())
            }
        }
    }

    private fun commentRow(c: CommentEntity): View {
        val density = resources.displayMetrics.density
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (12 * density).toInt(), 0, (12 * density).toInt())
        }
        row.addView(TextView(this).apply {
            text = "游客 · ${formatTime(c.createdAt)}"
            setTextColor(ContextCompat.getColor(this@PostDetailActivity, R.color.colorOnSurfaceVariant))
            textSize = 13f
        })
        val tags = commentTags(c)
        if (tags.isNotBlank()) {
            row.addView(TextView(this).apply {
                text = tags
                setTextColor(ContextCompat.getColor(this@PostDetailActivity, R.color.colorPrimary))
                textSize = 13f
                setPadding(0, (4 * density).toInt(), 0, 0)
            })
        }
        if (c.content.isNotBlank()) {
            row.addView(TextView(this).apply {
                text = c.content
                setTextColor(ContextCompat.getColor(this@PostDetailActivity, R.color.colorOnSurface))
                textSize = 15f
                gravity = Gravity.START
                setPadding(0, (4 * density).toInt(), 0, 0)
                setLineSpacing(3f * density, 1f)
            })
        }
        return row
    }

    private fun commentDivider(): View {
        val density = resources.displayMetrics.density
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (1 * density).toInt().coerceAtLeast(1)
            )
            setBackgroundColor(ContextCompat.getColor(this@PostDetailActivity, R.color.colorSurfaceContainer))
        }
    }

    private fun commentTags(c: CommentEntity): String {
        val parts = mutableListOf<String>()
        c.rating?.let { parts.add("★$it") }
        c.stayMinutes?.let { parts.add("停留 " + formatStay(it)) }
        c.cost?.let { cost ->
            val lodging = c.costKind == "lodging"
            parts.add(
                if (cost == 0) (if (lodging) "住宿免费" else "免门票")
                else (if (lodging) "住宿 ¥$cost" else "门票 ¥$cost")
            )
        }
        return parts.joinToString(" · ")
    }

    private fun formatStay(minutes: Int): String = when {
        minutes % 60 == 0 -> "${minutes / 60} 小时"
        minutes < 60 -> "$minutes 分钟"
        else -> "${minutes / 60} 小时 ${minutes % 60} 分"
    }

    private fun formatTime(ts: Long): String {
        val diff = System.currentTimeMillis() - ts
        return when {
            diff < 60_000 -> "刚刚"
            diff < 3_600_000 -> "${diff / 60_000} 分钟前"
            diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
            else -> "${diff / 86_400_000} 天前"
        }
    }

    companion object {
        const val EXTRA_POST_ID = "post_id"
        const val EXTRA_POI_ID = "poi_id"
    }
}

package com.gotravel.app.ui.post

import android.app.Activity
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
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

object PostDetailSheet {

    fun show(activity: Activity, post: PostEntity, poi: PoEntity? = null, onChanged: (() -> Unit)? = null) {
        val view = LayoutInflater.from(activity).inflate(R.layout.sheet_post_detail, null)
        val dialog = BottomSheetDialog(activity)
        dialog.setContentView(view)

        view.findViewById<TextView>(R.id.pd_rating).text = "★${post.rating}"
        view.findViewById<TextView>(R.id.pd_meta).text =
            "${activity.getString(R.string.post_author)} · ${formatTime(post.createdAt)}"
        view.findViewById<TextView>(R.id.pd_content).text = post.content.ifBlank { "（没有写文字，只有图）" }

        val images = view.findViewById<LinearLayout>(R.id.pd_images)
        val density = activity.resources.displayMetrics.density
        post.images.forEach { path ->
            val img = com.google.android.material.imageview.ShapeableImageView(activity).apply {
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
            ImageLoader.load(activity, img, path)
            images.addView(img)
        }
        images.visibility = if (post.images.isEmpty()) View.GONE else View.VISIBLE

        val commentsBox = view.findViewById<LinearLayout>(R.id.pd_comments)
        val commentsTitle = view.findViewById<TextView>(R.id.pd_comments_title)
        val empty = view.findViewById<TextView>(R.id.pd_comments_empty)
        val isLodging = poi?.category == "hotel"

        dialog.show()
        val height = (activity.resources.displayMetrics.heightPixels * 0.86f).toInt()
        dialog.window?.setLayout(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            height
        )

        fun reload() {
            CoroutineScope(Dispatchers.Main).launch {
                val comments = withContext(Dispatchers.IO) {
                    AppContainer.postRepository.commentsByPost(post.id)
                }
                commentsTitle.text = activity.getString(R.string.comments_title, comments.size)
                empty.visibility = if (comments.isEmpty()) View.VISIBLE else View.GONE
                commentsBox.removeAllViews()
                comments.forEach { c -> commentsBox.addView(commentRow(activity, c, isLodging)) }
            }
        }
        reload()

        view.findViewById<MaterialButton>(R.id.pd_write_comment).setOnClickListener {
            CommentSheetDialog.show(activity, post, poi) {
                reload()
                onChanged?.invoke()
            }
        }
    }

    private fun commentRow(activity: Activity, comment: CommentEntity, isLodging: Boolean): View {
        val density = activity.resources.displayMetrics.density
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (10 * density).toInt(), 0, (10 * density).toInt())
            addView(TextView(activity).apply {
                text = "${activity.getString(R.string.post_author)} · ${formatTime(comment.createdAt)}"
                setTextColor(ContextCompat.getColor(activity, R.color.colorOnSurfaceVariant))
                textSize = 13f
            })
            val tags = mutableListOf<String>()
            comment.rating?.let { tags.add(activity.getString(R.string.cm_tag_rating, it)) }
            comment.stayMinutes?.let { tags.add(activity.getString(R.string.cm_tag_stay, formatStay(activity, it))) }
            comment.cost?.let { cost ->
                val lodgingTag = comment.costKind == "lodging"
                if (cost == 0) {
                    tags.add(activity.getString(if (lodgingTag) R.string.cm_tag_free_lodging else R.string.cm_tag_free_ticket))
                } else {
                    tags.add(
                        activity.getString(
                            if (lodgingTag) R.string.cm_tag_cost_lodging else R.string.cm_tag_cost_ticket,
                            cost
                        )
                    )
                }
            }
            if (tags.isNotEmpty()) {
                addView(TextView(activity).apply {
                    text = tags.joinToString("  ·  ")
                    setTextColor(ContextCompat.getColor(activity, R.color.colorPrimary))
                    textSize = 13f
                    setPadding(0, (4 * density).toInt(), 0, 0)
                })
            }
            if (comment.content.isNotBlank()) {
                addView(TextView(activity).apply {
                    text = comment.content
                    setTextColor(ContextCompat.getColor(activity, R.color.colorOnSurface))
                    textSize = 15f
                    setPadding(0, (3 * density).toInt(), 0, 0)
                    setLineSpacing(3f * density, 1f)
                })
            }
            addView(View(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, (1 * density).toInt().coerceAtLeast(1)
                ).apply { topMargin = (10 * density).toInt() }
                setBackgroundColor(ContextCompat.getColor(activity, R.color.colorSurfaceContainer))
            })
        }
    }

    internal fun formatStay(activity: Activity, minutes: Int): String = when {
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
}

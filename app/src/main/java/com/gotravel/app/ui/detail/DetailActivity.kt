package com.gotravel.app.ui.detail

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.gotravel.app.AppContainer
import com.gotravel.app.R
import com.gotravel.app.core.AmapService
import com.gotravel.app.data.CommentStats
import com.gotravel.app.data.GeoPoint
import com.gotravel.app.data.NearbyItem
import com.gotravel.app.data.PoiItem
import com.gotravel.app.data.PostEntity
import com.gotravel.app.ui.post.CommentSheetDialog
import com.gotravel.app.ui.post.PostDetailSheet
import com.gotravel.app.ui.util.ImageLoader
import com.gotravel.app.ui.util.Snackbars
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DetailActivity : AppCompatActivity() {

    private var currentPoi: PoiItem? = null
    private var crowd: CommentStats = CommentStats()

    private val postCreateLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { loadPosts() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.detail_page)

        val poiId = intent.getStringExtra(EXTRA_POI_ID).orEmpty()
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_back).setOnClickListener { finish() }

        supportFragmentManager.setFragmentResultListener("post_published", this) { _, _ -> loadPosts() }

        findViewById<RecyclerView>(R.id.posts_recycler).layoutManager = LinearLayoutManager(this)

        CoroutineScope(Dispatchers.Main).launch {
            val poi = withContext(Dispatchers.IO) {
                AppContainer.ensureSeeded()
                AppContainer.poiRepository.poiById(poiId)
            }
            if (poi == null) { finish(); return@launch }
            bindInfo(poi)
            loadPosts()

            val nearby = withContext(Dispatchers.IO) {
                AppContainer.poiRepository.nearby(poi.poi.category, poi.poi.lat, poi.poi.lng, poi.poi.id)
            }
            val nearbyRecycler = findViewById<RecyclerView>(R.id.nearby_recycler)
            nearbyRecycler.layoutManager =
                LinearLayoutManager(this@DetailActivity, LinearLayoutManager.HORIZONTAL, false)
            nearbyRecycler.adapter = NearbyAdapter(nearby) { item ->
                startActivity(Intent(this@DetailActivity, DetailActivity::class.java).apply {
                    putExtra(EXTRA_POI_ID, item.poi.id)
                })
            }

            findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_write_post)
                .setOnClickListener {
                    com.gotravel.app.ui.util.Haptics.tap(it)
                    postCreateLauncher.launch(
                        com.gotravel.app.ui.post.PostCreateActivity.intent(
                            this@DetailActivity, poi.poi.id, poi.poi.name, poi.poi.coverImage, poi.poi.category
                        )
                    )
                }

            val btnAddTrip =
                findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_add_trip)
            var inTrip = withContext(Dispatchers.IO) {
                poiId in AppContainer.tripRepository.load(poi.poi.city).poiIds
            }
            fun renderAddTrip() {
                btnAddTrip.text =
                    getString(if (inTrip) R.string.poi_card_in_trip else R.string.poi_card_add)
            }
            renderAddTrip()
            btnAddTrip.setOnClickListener { btn ->
                com.gotravel.app.ui.util.Haptics.tap(btn)
                CoroutineScope(Dispatchers.Main).launch {
                    withContext(Dispatchers.IO) {
                        AppContainer.tripRepository.togglePoi(poi.poi.city, poiId)
                    }
                    inTrip = !inTrip
                    renderAddTrip()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val shown = currentPoi ?: return
        // 回到页面时按最新帖子重算评分与建议停留
        CoroutineScope(Dispatchers.Main).launch {
            val fresh = withContext(Dispatchers.IO) {
                AppContainer.poiRepository.poiById(shown.poi.id)
            }
            fresh?.let { bindInfo(it) }
            loadPosts()
        }
    }

    private fun loadPosts() {        val poiId = intent.getStringExtra(EXTRA_POI_ID).orEmpty()
        CoroutineScope(Dispatchers.Main).launch {
            val posts = withContext(Dispatchers.IO) { AppContainer.postRepository.postsByPoi(poiId) }
            val commentCounts = withContext(Dispatchers.IO) {
                posts.map { AppContainer.postRepository.commentsByPost(it.id).size }.toMutableList()
            }
            crowd = withContext(Dispatchers.IO) { AppContainer.postRepository.commentStats(poiId) }
            renderCrowd()
            renderRating()
            renderTicket()
            findViewById<TextView>(R.id.posts_header).text = getString(R.string.posts_title, posts.size)
            findViewById<RecyclerView>(R.id.posts_recycler).adapter =
                PostsAdapter(posts, commentCounts, currentPoi) { loadPosts() }
        }
    }

    private fun bindInfo(poi: PoiItem) {
        currentPoi = poi
        findViewById<TextView>(R.id.poi_name).text = poi.poi.name
        findViewById<TextView>(R.id.poi_address).text = poi.poi.address
        renderRating()
        findViewById<TextView>(R.id.poi_hours).apply {
            val parts = mutableListOf<String>()
            if (!poi.poi.openTime.isNullOrEmpty() && !poi.poi.closeTime.isNullOrEmpty()) {
                parts.add(getString(R.string.detail_open_hours, poi.poi.openTime, poi.poi.closeTime))
                poi.poi.closedDays?.let { parts.add(getString(R.string.detail_closed_days, it)) }
            }
            text = parts.joinToString(" ")
            visibility = if (parts.isEmpty()) View.GONE else View.VISIBLE
        }
        renderTicket()
        renderCrowd()
        val navListener = View.OnClickListener { v ->
            com.gotravel.app.ui.util.Haptics.tap(v)
            AmapService.openPointNavigation(this, GeoPoint(poi.poi.lat, poi.poi.lng), poi.poi.name)
        }
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_nav_main).setOnClickListener(navListener)
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_nav).visibility = View.GONE


        val cover: android.widget.ImageView = findViewById(R.id.cover)
        if (poi.poi.coverImage.isNullOrEmpty()) {
            cover.visibility = View.GONE
        } else {
            ImageLoader.load(this, cover, poi.poi.coverImage)
        }
    }

    private fun renderRating() {
        val poi = currentPoi ?: return
        findViewById<TextView>(R.id.poi_rating).apply {
            text = if (poi.rating != null) getString(R.string.poi_card_rating, poi.rating) else ""
            visibility = if (poi.rating != null) View.VISIBLE else View.GONE
        }
    }

    // 价格 + 建议停留（停留由大家反馈综合得出，附上样本数）
    private fun renderTicket() {
        val poi = currentPoi ?: return
        findViewById<TextView>(R.id.poi_ticket).apply {
            val parts = mutableListOf<String>()
            poi.poi.price?.let {
                if (poi.poi.category == "hotel" && it != "免费") {
                    parts.add(getString(R.string.detail_lodging_price, it))
                } else {
                    parts.add(getString(R.string.detail_ticket, if (it == "免费") "免费" else "¥$it"))
                }
            }
            poi.poi.visitMinutes?.let {
                parts.add(
                    if (crowd.stayCount > 0) getString(R.string.detail_stay_crowd, formatStay(it), crowd.stayCount)
                    else getString(R.string.detail_stay, formatStay(it))
                )
            }
            text = parts.joinToString(" · ")
            visibility = if (parts.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    private fun formatStay(minutes: Int): String = when {
        minutes % 60 == 0 -> "${minutes / 60} 小时"
        minutes < 60 -> "$minutes 分钟"
        else -> "${minutes / 60} 小时 ${minutes % 60} 分"
    }

    private fun renderCrowd() {
        val tv = findViewById<TextView>(R.id.poi_crowd) ?: return
        val poi = currentPoi ?: return
        // 停留时长已直接写进「建议停留」，这里只保留花费类反馈
        val parts = mutableListOf<String>()
        crowd.medianCost?.let { c ->
            if (crowd.costCount > 0) {
                val hotel = poi.poi.category == "hotel"
                parts.add(
                    when {
                        c == 0 && hotel -> getString(R.string.detail_crowd_lodging_free, crowd.costCount)
                        c == 0 -> getString(R.string.detail_crowd_ticket_free, crowd.costCount)
                        hotel -> getString(R.string.detail_crowd_cost_lodging, c, crowd.costCount)
                        else -> getString(R.string.detail_crowd_cost_ticket, c, crowd.costCount)
                    }
                )
            }
        }
        if (parts.isEmpty()) {
            tv.visibility = View.GONE
        } else {
            tv.text = parts.joinToString("  ·  ")
            tv.visibility = View.VISIBLE
        }
    }


    companion object {
        const val EXTRA_POI_ID = "poi_id"
    }
}

class PostsAdapter(
    private val posts: List<PostEntity>,
    private val commentCounts: MutableList<Int>,
    private val poi: PoiItem?,
    private val onCommentChanged: () -> Unit
) : RecyclerView.Adapter<PostsAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val content: TextView = view.findViewById(R.id.post_content)
        val meta: TextView = view.findViewById(R.id.post_meta)
        val commentsBtn: com.google.android.material.button.MaterialButton = view.findViewById(R.id.post_comments_btn)
        val commentsBlock: android.widget.LinearLayout = view.findViewById(R.id.comments_block)
        val replyRow: android.widget.LinearLayout = view.findViewById(R.id.reply_row)
        val replyLayout: com.google.android.material.textfield.TextInputLayout = view.findViewById(R.id.reply_input_layout)
        val replySubmit: com.google.android.material.button.MaterialButton = view.findViewById(R.id.reply_submit)
        val image: android.widget.ImageView = view.findViewById(R.id.post_image)
        val imagesRow: android.widget.LinearLayout = view.findViewById(R.id.post_images_row)
        val more: TextView = view.findViewById(R.id.post_more)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_post, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val post = posts[position]
        val ctx = holder.itemView.context
        holder.content.text = post.content
        val metaText = buildString {
            if (post.rating > 0) append("★").append(post.rating)
            else append(ctx.getString(R.string.post_no_rating))
            append(" · ").append(ctx.getString(R.string.post_author))
            append(" · ").append(formatTime(post.createdAt))
            post.stayMinutes?.let { m ->
                append(" · 停留 ")
                append(if (m % 60 == 0) "${m / 60} 小时" else "${m / 60} 小时 ${m % 60} 分")
            }
            post.cost?.let { c ->
                val lodging = post.costKind == "lodging"
                append(" · ")
                append(
                    if (c == 0) (if (lodging) "住宿免费" else "免门票")
                    else (if (lodging) "住宿 ¥$c" else "门票 ¥$c")
                )
            }
        }
        val ratingPrefix = if (post.rating > 0) "★${post.rating}".length else 0
        holder.meta.text = com.gotravel.app.ui.util.tintedPrefix(
            metaText,
            ratingPrefix,
            androidx.core.content.ContextCompat.getColor(ctx, R.color.colorStar)
        )
        if (post.images.isEmpty()) {
            holder.image.visibility = View.GONE
            holder.imagesRow.visibility = View.GONE
        } else {
            holder.image.visibility = View.VISIBLE
            ImageLoader.load(ctx, holder.image, post.images.first())
            val extras = post.images.drop(1).take(3)
            holder.imagesRow.removeAllViews()
            if (extras.isEmpty()) {
                holder.imagesRow.visibility = View.GONE
            } else {
                holder.imagesRow.visibility = View.VISIBLE
                val side = (72 * ctx.resources.displayMetrics.density).toInt()
                val gap = (8 * ctx.resources.displayMetrics.density).toInt()
                extras.forEach { path ->
                    val thumb = com.google.android.material.imageview.ShapeableImageView(ctx).apply {
                        layoutParams = android.widget.LinearLayout.LayoutParams(side, side).apply { marginEnd = gap }
                        scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                        shapeAppearanceModel = com.google.android.material.shape.ShapeAppearanceModel.builder()
                            .setAllCorners(com.google.android.material.shape.CornerFamily.ROUNDED, gap.toFloat())
                            .build()
                    }
                    com.bumptech.glide.Glide.with(ctx).load(path).into(thumb)
                    holder.imagesRow.addView(thumb)
                }
            }
        }

        holder.content.maxLines = 5
        holder.more.visibility = if (post.content.length > 80) View.VISIBLE else View.GONE
        var expanded = false
        val toggle = View.OnClickListener {
            expanded = !expanded
            holder.content.maxLines = if (expanded) Int.MAX_VALUE else 5
            holder.more.text = ctx.getString(if (expanded) R.string.post_less else R.string.post_more)
        }
        val openDetail = View.OnClickListener {
            (ctx as? android.app.Activity)?.let { act ->
            act.startActivity(Intent(act, com.gotravel.app.ui.post.PostDetailActivity::class.java).apply {
                putExtra(com.gotravel.app.ui.post.PostDetailActivity.EXTRA_POST_ID, post.id)
                putExtra(com.gotravel.app.ui.post.PostDetailActivity.EXTRA_POI_ID, poi?.poi?.id ?: post.poiId)
            })
        }
        }
        holder.content.setOnClickListener(openDetail)
        holder.more.setOnClickListener(openDetail)
        holder.commentsBlock.removeAllViews()
        holder.commentsBlock.visibility = View.GONE
        holder.replyRow.visibility = View.GONE

        holder.commentsBtn.text = ctx.getString(R.string.post_comments, commentCounts[position])
        holder.itemView.setOnClickListener {
            (ctx as? android.app.Activity)?.let { act ->
            act.startActivity(Intent(act, com.gotravel.app.ui.post.PostDetailActivity::class.java).apply {
                putExtra(com.gotravel.app.ui.post.PostDetailActivity.EXTRA_POST_ID, post.id)
                putExtra(com.gotravel.app.ui.post.PostDetailActivity.EXTRA_POI_ID, poi?.poi?.id ?: post.poiId)
            })
        }
        }
        holder.commentsBtn.setOnClickListener {
            if (holder.commentsBlock.visibility == View.VISIBLE) {
                holder.commentsBlock.visibility = View.GONE
            } else {
                CoroutineScope(Dispatchers.Main).launch {
                    val comments = withContext(Dispatchers.IO) {
                        com.gotravel.app.AppContainer.postRepository.commentsByPost(post.id)
                    }
                    holder.commentsBlock.removeAllViews()
                    comments.forEach { comment ->
                        holder.commentsBlock.addView(
                            LayoutInflater.from(ctx).inflate(R.layout.item_comment, holder.commentsBlock, false).apply {
                                findViewById<TextView>(R.id.comment_meta).text = buildString {
                                    append(ctx.getString(R.string.post_author)).append(" · ").append(formatTime(comment.createdAt))
                                    commentTags(ctx, comment)?.let { append(" · ").append(it) }
                                }
                                findViewById<TextView>(R.id.comment_content).text = comment.content
                                findViewById<View>(R.id.comment_indent).visibility =
                                    if (comment.parentId != null) View.VISIBLE else View.GONE
                                findViewById<com.google.android.material.button.MaterialButton>(R.id.comment_reply)
                                    .setOnClickListener {
                                        (ctx as? android.app.Activity)?.let { act ->
                                            CommentSheetDialog.show(act, post, poi?.poi) { onCommentChanged() }
                                        }
                                    }
                            }
                        )
                    }
                    holder.commentsBlock.visibility = View.VISIBLE
                }
            }
        }

        holder.replySubmit.setOnClickListener {
            val text = holder.replyLayout.editText?.text?.toString().orEmpty()
            if (text.isBlank()) return@setOnClickListener
            CoroutineScope(Dispatchers.Main).launch {
                withContext(Dispatchers.IO) {
                    com.gotravel.app.AppContainer.postRepository.addComment(post.id, text, null)
                }
                Snackbars.show(holder.itemView, ctx.getString(R.string.reply_posted))
                holder.replyRow.visibility = View.GONE
                commentCounts[position] = commentCounts[position] + 1
                holder.commentsBtn.text = ctx.getString(R.string.post_comments, commentCounts[position])
                onCommentChanged()
            }
        }
    }

    override fun getItemCount() = posts.size

    private fun commentTags(ctx: android.content.Context, c: com.gotravel.app.data.CommentEntity): String? {
        val parts = mutableListOf<String>()
        c.rating?.let { parts.add(ctx.getString(R.string.cm_tag_rating, it)) }
        c.stayMinutes?.let {
            parts.add(ctx.getString(R.string.cm_tag_stay, formatMinutes(it)))
        }
        c.cost?.let { cost ->
            val lodging = c.costKind == "lodging"
            parts.add(
                if (cost == 0) ctx.getString(if (lodging) R.string.cm_tag_free_lodging else R.string.cm_tag_free_ticket)
                else ctx.getString(if (lodging) R.string.cm_tag_cost_lodging else R.string.cm_tag_cost_ticket, cost)
            )
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    private fun formatMinutes(minutes: Int): String = when {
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

class NearbyAdapter(
    private val items: List<NearbyItem>,
    private val onClick: (NearbyItem) -> Unit
) : RecyclerView.Adapter<NearbyAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.nearby_name)
        val distance: TextView = view.findViewById(R.id.nearby_distance)
        val thumb: android.widget.ImageView = view.findViewById(R.id.nearby_thumb)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_nearby, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.name.text = item.poi.name
        holder.distance.text = String.format(holder.itemView.context.getString(R.string.nearby_km), item.distanceKm)
        if (item.poi.coverImage.isNullOrEmpty()) {
            holder.thumb.visibility = View.VISIBLE
            holder.thumb.scaleType = android.widget.ImageView.ScaleType.CENTER
            holder.thumb.setImageResource(R.drawable.ic_pin_soft)
            holder.thumb.setBackgroundResource(R.drawable.bg_cover_placeholder)
        } else {
            holder.thumb.visibility = View.VISIBLE
            holder.thumb.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            ImageLoader.load(holder.itemView.context, holder.thumb, item.poi.coverImage)
        }
        holder.itemView.setOnClickListener { onClick(item) }
    }

    override fun getItemCount() = items.size
}

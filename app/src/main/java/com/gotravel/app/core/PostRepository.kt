package com.gotravel.app.core

import com.gotravel.app.data.CommentEntity
import com.gotravel.app.data.CommentItem
import com.gotravel.app.data.CommentStats
import com.gotravel.app.data.GoTravelDatabase
import com.gotravel.app.data.PostEntity
import com.gotravel.app.data.PostStatus

data class NewPost(
    val poiId: String,
    val content: String,
    val images: List<String>,
    val rating: Int,

    val stayMinutes: Int? = null,

    val cost: Int? = null,

    val costKind: String? = null
)

data class CommentDraft(

    val rating: Int? = null,

    val stayMinutes: Int? = null,

    val cost: Int? = null,

    val costKind: String? = null
)

interface PostRepository {
    suspend fun postsByPoi(poiId: String): List<PostEntity>
    suspend fun postById(postId: String): PostEntity?
    suspend fun commentsByPost(postId: String): List<CommentEntity>

    suspend fun publish(post: NewPost): Long

    suspend fun addComment(postId: String, content: String, parentId: String?): Long

    suspend fun addComment(postId: String, poiId: String?, content: String, draft: CommentDraft): Long

    suspend fun commentStats(poiId: String): CommentStats

    suspend fun moderate(postId: String, status: PostStatus)
}

class LocalPostRepository(private val db: GoTravelDatabase) : PostRepository {
    override suspend fun postsByPoi(poiId: String): List<PostEntity> =
        db.postDao().publishedByPoi(poiId)

    override suspend fun postById(postId: String): PostEntity? = db.postDao().byId(postId)

    override suspend fun commentsByPost(postId: String): List<CommentEntity> =
        db.commentDao().byPost(postId)

    override suspend fun publish(post: NewPost): Long =
        db.postDao().insert(
            PostEntity(
                id = "post-${System.currentTimeMillis()}",
                poiId = post.poiId,
                authorId = "guest",
                content = post.content,
                images = post.images,
                rating = post.rating,
                createdAt = System.currentTimeMillis(),
                likeCount = 0,
                status = PostStatus.PUBLISHED,
                stayMinutes = post.stayMinutes,
                cost = post.cost,
                costKind = post.costKind
            )
        )

    override suspend fun addComment(postId: String, content: String, parentId: String?): Long =
        addComment(postId, null, content, CommentDraft(), parentId)

    override suspend fun addComment(
        postId: String,
        poiId: String?,
        content: String,
        draft: CommentDraft
    ): Long =
        addComment(postId, poiId, content, draft, null)

    private suspend fun addComment(
        postId: String,
        poiId: String?,
        content: String,
        draft: CommentDraft,
        parentId: String?
    ): Long = db.commentDao().insert(
        CommentEntity(
            id = "cmt-${System.currentTimeMillis()}",
            postId = postId,
            authorId = "guest",
            content = content,
            createdAt = System.currentTimeMillis(),
            parentId = parentId,
            poiId = poiId,
            rating = draft.rating?.takeIf { it in 1..5 },
            stayMinutes = draft.stayMinutes?.takeIf { it in 1..1440 },
            cost = draft.cost?.takeIf { it >= 0 },
            costKind = draft.costKind
        )
    )

    override suspend fun commentStats(poiId: String): CommentStats {
        val all = db.commentDao().byPoi(poiId)
        val posts = db.postDao().publishedByPoi(poiId)
        val stays = (all.mapNotNull { it.stayMinutes } + posts.mapNotNull { it.stayMinutes }).sorted()
        // 评分统计包含帖子本身的星级和评论里的星级
        val ratings = all.mapNotNull { it.rating } +
            posts.mapNotNull { it.rating.takeIf { r -> r in 1..5 } }
        val costs = (all.map { it.cost to it.costKind } + posts.map { it.cost to it.costKind })
            .filter { it.first != null && it.second == "ticket" }
            .mapNotNull { it.first }
            .ifEmpty {
                (all.map { it.cost to it.costKind } + posts.map { it.cost to it.costKind })
                    .filter { it.first != null && it.second == "lodging" }
                    .mapNotNull { it.first }
            }
        return CommentStats(
            count = all.size,
            stayCount = stays.size,
            medianStayMinutes = stays.medianOrNull(),
            ratingCount = ratings.size,
            avgRating = ratings.takeIf { it.isNotEmpty() }?.average(),
            costCount = costs.size,
            medianCost = costs.sorted().medianOrNull(),
            costKind = (all.mapNotNull { it.costKind } + posts.mapNotNull { it.costKind }).firstOrNull()
        )
    }

    private fun List<Int>.medianOrNull(): Int? =
        if (isEmpty()) null
        else if (size % 2 == 1) this[size / 2]
        else ((this[size / 2 - 1] + this[size / 2]) / 2)

    override suspend fun moderate(postId: String, status: PostStatus) =
        db.postDao().updateStatus(postId, status)
}

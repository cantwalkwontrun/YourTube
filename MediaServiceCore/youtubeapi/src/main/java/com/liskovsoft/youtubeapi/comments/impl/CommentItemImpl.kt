package com.liskovsoft.youtubeapi.comments.impl

import com.liskovsoft.mediaserviceinterfaces.data.CommentItem
import com.liskovsoft.sharedutils.helpers.Helpers
import com.liskovsoft.youtubeapi.comments.gen.CommentItemWrapper
import com.liskovsoft.youtubeapi.comments.gen.getDislikeParams
import com.liskovsoft.youtubeapi.comments.gen.getUnDislikeParams
import com.liskovsoft.youtubeapi.comments.gen.getLikeParams
import com.liskovsoft.youtubeapi.comments.gen.getUnLikeParams
import com.liskovsoft.youtubeapi.comments.gen.getContinuationKey
import com.liskovsoft.youtubeapi.comments.gen.getContinuationLabel
import com.liskovsoft.youtubeapi.common.models.gen.getOptimalResThumbnailUrl
import com.liskovsoft.youtubeapi.common.models.gen.getText

internal data class CommentItemImpl(val commentItemWrapper: CommentItemWrapper): CommentItem {
    private val commentRenderer by lazy {
        commentItemWrapper.commentThreadRenderer?.comment?.commentRenderer
    }

    private val idItem by lazy { commentRenderer?.commentId }

    private val messageIem by lazy { commentRenderer?.contentText?.getText() }

    private val authorNameItem by lazy { commentRenderer?.authorText?.getText() }

    private val authorPhotoItem by lazy { commentRenderer?.authorThumbnail?.getOptimalResThumbnailUrl() }

    private val publishedDateItem by lazy { commentRenderer?.publishedTimeText?.getText() }

    private val nestedCommentKeyItem by lazy { commentRenderer?.getContinuationKey() }

    private val replyCountItem by lazy {
        val label = commentRenderer?.getContinuationLabel()?.takeIf { it.isNotBlank() }
            ?: commentRenderer?.repliesCount?.getText()?.takeIf { it.isNotBlank() }
        label?.replace(" ", Helpers.NON_BREAKING_SPACE)
    }

    private val isLikedItem by lazy { commentRenderer?.isLiked ?: false }

    private val likeCountItem by lazy { commentRenderer?.voteCount?.getText() }

    override fun getId(): String? = idItem

    override fun getMessage(): String? = messageIem

    override fun isChannelOwner(): Boolean = commentRenderer?.authorIsChannelOwner == true

    override fun getAuthorName(): String? = authorNameItem

    override fun getAuthorPhoto(): String? = authorPhotoItem

    override fun getAuthorChannelId(): String? = commentRenderer?.run {
        authorEndpoint?.browseEndpoint?.browseId?.takeIf { it.startsWith("UC") }
            ?: authorText?.runs?.firstNotNullOfOrNull { run ->
                run?.navigationEndpoint?.browseEndpoint?.browseId?.takeIf { it.startsWith("UC") }
            }
    }

    override fun getPublishedDate(): String? = publishedDateItem

    override fun getNestedCommentsKey(): String? = nestedCommentKeyItem

    override fun isLiked(): Boolean = isLikedItem

    override fun isDisliked(): Boolean = commentRenderer?.actionButtons?.commentActionButtonsRenderer
        ?.dislikeButton?.toggleButtonRenderer?.isToggled == true

    override fun canVote(): Boolean = !nestedCommentKeyItem.isNullOrEmpty() ||
        (!voteParams(true, isDisliked()).isNullOrEmpty() && !voteParams(false, isLiked()).isNullOrEmpty())

    override fun voteParams(dislike: Boolean, remove: Boolean): String? = commentRenderer?.run {
        if (dislike) {
            if (remove) getUnDislikeParams() else getDislikeParams()
        } else if (remove) getUnLikeParams() else getLikeParams()
    }

    override fun getLikeCount(): String? = likeCountItem

    override fun getReplyCount(): String? = replyCountItem

    // A detail endpoint alone can be used for voting. A reply count may lack a readable label.
    override fun isEmpty(): Boolean = nestedCommentKeyItem.isNullOrBlank() || commentRenderer?.repliesCount == null ||
        replyCountItem?.trim() == "0"
}

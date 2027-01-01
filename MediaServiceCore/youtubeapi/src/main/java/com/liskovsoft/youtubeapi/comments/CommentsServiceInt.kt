package com.liskovsoft.youtubeapi.comments

import com.liskovsoft.mediaserviceinterfaces.data.CommentGroup
import com.liskovsoft.youtubeapi.comments.gen.getDislikeParams
import com.liskovsoft.youtubeapi.comments.gen.getUnDislikeParams
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem
import com.liskovsoft.youtubeapi.comments.gen.getLikeParams
import com.liskovsoft.youtubeapi.comments.gen.getActiveCommentItem
import com.liskovsoft.youtubeapi.comments.gen.getUnLikeParams
import com.liskovsoft.youtubeapi.comments.impl.CommentGroupImpl
import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper

/** Retrieves discussion pages and applies comment votes. */
internal object CommentsServiceInt {
    private val mApi = RetrofitHelper.create(CommentsApi::class.java)

    fun getComments(key: String): CommentGroup? {
        val commentsResult = getCommentsResult(key)
        return commentsResult?.let { CommentGroupImpl(it) }
    }

    fun toggleLike(key: String, desired: Boolean? = null) {
        val commentsResult = getCommentsResult(key)
        val activeCommentItem = commentsResult?.getActiveCommentItem()
        if (desired != null && activeCommentItem != null && (activeCommentItem.isLiked == true) == desired) return
        val likeParam = activeCommentItem?.let { if (it.isLiked == true) it.getUnLikeParams() else it.getLikeParams() }
        check(!likeParam.isNullOrBlank()) { "Comment action unavailable" }
        RetrofitHelper.requireMutation(mApi.commentAction(CommentsApiParams.getActionQuery(likeParam)))
    }

    fun toggleDislike(key: String) {
        val active = getCommentsResult(key)?.getActiveCommentItem() ?: error("Comment unavailable")
        val selected = active.actionButtons?.commentActionButtonsRenderer?.dislikeButton?.toggleButtonRenderer?.isToggled == true
        sendVote(if (selected) active.getUnDislikeParams() else active.getDislikeParams())
    }

    fun setVote(item: CommentItem, dislike: Boolean, selected: Boolean) {
        val direct = item.voteParams(dislike, !selected)
        if (!direct.isNullOrBlank()) return sendVote(direct)
        val key = requireNotNull(item.nestedCommentsKey)
        val active = getCommentsResult(key)?.getActiveCommentItem() ?: error("Comment unavailable")
        check(!item.id.isNullOrEmpty() && active.commentId == item.id)
        val current = if (dislike) active.actionButtons?.commentActionButtonsRenderer?.dislikeButton?.toggleButtonRenderer?.isToggled
                      else active.isLiked
        if (current == selected) return
        sendVote(if (dislike) {
            if (selected) active.getDislikeParams() else active.getUnDislikeParams()
        } else if (selected) active.getLikeParams() else active.getUnLikeParams())
    }

    private fun sendVote(params: String?) {
        check(!params.isNullOrBlank()) { "Comment action unavailable" }
        RetrofitHelper.requireMutation(mApi.commentAction(CommentsApiParams.getActionQuery(params)))
    }

    private fun getCommentsResult(commentsKey: String) = RetrofitHelper.get(mApi.getComments(CommentsApiParams.getCommentsQuery(commentsKey)))


}
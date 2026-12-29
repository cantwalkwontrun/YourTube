package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;
import android.util.Pair;

import com.liskovsoft.mediaserviceinterfaces.data.CommentGroup;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.BasePlayerController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.CommentsReceiver;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.CommentsReceiver.Backup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.AbstractCommentsReceiver;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import io.reactivex.disposables.Disposable;

public class CommentsController extends BasePlayerController {
    private static final String TAG = CommentsController.class.getSimpleName();
    private Disposable mCommentsAction;
    private CommentsReceiver loadingReceiver;
    private String mLiveChatKey;
    private String mCommentsKey;
    private String mTitle;
    private Pair<String, Backup> mBackup;
    private long voteRevision;
    private long accountRevision = -1;
    private long conversation;
    private CommentsReceiver activeReceiver;
    private final java.util.Map<String, CommentItem> confirmedVotes = new java.util.HashMap<>();

    private void resetConversation() {
        accountRevision = com.liskovsoft.youtubeapi.service.YouTubeSignInService.instance().selectionRevision();
        conversation++;
        activeReceiver = null;
        confirmedVotes.clear();
        pendingVotes.clear();
        mBackup = null;
        firstPage = null;
    }

    private long currentConversation() {
        if (accountRevision != com.liskovsoft.youtubeapi.service.YouTubeSignInService.instance().selectionRevision())
            resetConversation();
        return conversation;
    }

    public CommentsController() {
    }

    public CommentsController(Context context, MediaItemMetadata metadata) {
        setAltContext(context);
        onInit();
        onMetadata(metadata);
    }

    @Override
    public void onNewVideo(com.liskovsoft.smartyoutubetv2.common.app.models.data.Video video) {
        disposeActions();
        resetConversation();
        previewVideoId=video==null?null:video.videoId;
        previewMetadata=null;
        mCommentsKey = mLiveChatKey = mTitle = null;
    }

    private CommentGroup firstPage;
    public void rememberFirstPage(String key,CommentGroup group){
        currentConversation();
        if(key!=null && key.equals(mCommentsKey))firstPage=group;
    }

    private String previewVideoId;
    private MediaItemMetadata previewMetadata;
    public MediaItemMetadata previewFor(String videoId) {
        return videoId!=null && previewMetadata!=null && videoId.equals(previewMetadata.getVideoId()==null?previewVideoId:previewMetadata.getVideoId()) ? previewMetadata : null;
    }

    @Override
    public void onMetadata(MediaItemMetadata metadata) {
        if(metadata==null || !Helpers.equals(mCommentsKey,metadata.getCommentsKey()))firstPage=null;
        previewMetadata=metadata;
        mLiveChatKey = metadata != null && metadata.getLiveChatKey() != null ? metadata.getLiveChatKey() : null;
        mCommentsKey = metadata != null && metadata.getCommentsKey() != null ? metadata.getCommentsKey() : null;
        mTitle = metadata != null ? metadata.getTitle() : null;
        if (mBackup != null && !Helpers.equals(mBackup.first, mCommentsKey)) {
            mBackup = null;
        }
    }

    private void openCommentsDialog() {
        // The phone sheet already starts below the video. TV scales into a side panel.
        if (getContext() == null || !"app.yourtube.mobile".equals(getContext().getPackageName())) {
            fitVideoIntoDialog();
        }

        disposeActions();

        if (mCommentsKey == null) {
            return;
        }

        if (getPlayer() != null) {
            getPlayer().showControls(false);
        }

        String title = getPlayer() != null && getPlayer().getVideo() != null ? getPlayer().getVideo().getTitleFull() : mTitle;

        showDialog(inlineComments(), title);
    }

    private abstract class PageReceiver extends AbstractCommentsReceiver {
        private final long pageSession = currentConversation();

        PageReceiver(Context context) {
            super(context);
        }

        @Override
        public CommentItem confirmed(CommentItem item) {
            CommentItem result = pageSession == currentConversation() ? confirmedVotes.get(voteKey(item)) : null;
            return result != null ? result : item;
        }

        @Override
        public void setCallback(Callback callback) {
            super.setCallback(callback);
            // The next dialog may already be loading replies when this view goes away.
            if (callback == null && loadingReceiver == this) disposeActions();
        }
    }

    /** Reuse the same paging and voting behavior inside the mobile TV remote. */
    public CommentsReceiver inlineComments() {
        final long session = currentConversation();
        final String backupKey = mCommentsKey;
        final long openedRevision = voteRevision;

        CommentsReceiver commentsReceiver = new PageReceiver(getContext()) {

            @Override
            public void onLoadMore(CommentGroup commentGroup) {
                if (commentGroup == null) {
                    return;
                }

                loadComments(this, commentGroup.getNextCommentsKey());
            }

            @Override
            public void onStart() {
                if (mBackup != null && Helpers.equals(mBackup.first, mCommentsKey)) {
                    loadBackup(mBackup.second);
                    return;
                }

                if(firstPage!=null){
                    addCommentGroup(firstPage);
                    return;
                }
                loadComments(this, mCommentsKey);
            }

            @Override
            public void onCommentClicked(CommentItem commentItem) {
                openReplies(commentItem, 1);
            }

            @Override
            public void onCommentDislike(CommentItem commentItem) {
                vote(this, commentItem, true);
            }

            @Override
            public void onCommentLongClicked(CommentItem commentItem) {
                vote(this, commentItem, false);
            }

            @Override
            public void onFinish(Backup backup) {
                super.onFinish(backup);
                if (activeReceiver == this) activeReceiver = null;
                if (backup != null && session == currentConversation() && openedRevision == voteRevision && pendingVotes.isEmpty() && Helpers.equals(backupKey, mCommentsKey)) {
                    mBackup = new Pair<>(mCommentsKey, backup);
                }
            }
        };

        activeReceiver = commentsReceiver;
        return commentsReceiver;
    }

    private void openReplies(CommentItem parent, int depth) {
        String key = parent.getNestedCommentsKey();
        if (parent.isEmpty() || android.text.TextUtils.isEmpty(key) || depth > 2) return;
        CommentsReceiver replies = new PageReceiver(getContext()) {
            @Override public void onStart() { loadComments(this, key); }
            @Override public void onLoadMore(CommentGroup group) {
                if (group != null) loadComments(this, group.getNextCommentsKey());
            }
            @Override public void onCommentClicked(CommentItem reply) {
                openReplies(reply, depth + 1);
            }
            @Override public void onCommentDislike(CommentItem item) { vote(this, item, true); }
            @Override public void onCommentLongClicked(CommentItem item) { vote(this, item, false); }
        };
        showDialog(replies, parent.getAuthorName() == null ? "Replies" : "Replies to " + parent.getAuthorName());
    }

    @Override
    public void onButtonClicked(int buttonId, int buttonState) {
        if (buttonId == R.id.action_chat) {
            if (mCommentsKey != null && mLiveChatKey == null) {
                openCommentsDialog();
            }

            if (mCommentsKey == null && mLiveChatKey == null) {
                MessageHelpers.showMessage(getContext(), R.string.comments_disabled);
            }
        }
    }

    @Override
    public void onEngineReleased() {
        disposeActions();
        mBackup = null;
    }

    @Override
    public void onFinish() {
        disposeActions();
        resetConversation();
    }

    private void disposeActions() {
        RxHelper.disposeActions(mCommentsAction);
        mCommentsAction = null;
        loadingReceiver = null;
    }

    private void loadComments(CommentsReceiver receiver, String commentsKey) {
        if (android.text.TextUtils.isEmpty(commentsKey)) return;
        disposeActions();

        String requested = mCommentsKey;
        loadingReceiver = receiver;
        mCommentsAction = getCommentsService().getCommentsObserve(commentsKey)
                .subscribe(
                        group -> { if (Helpers.equals(requested, mCommentsKey)) receiver.addCommentGroup(group); },
                        error -> {
                            Log.e(TAG, error.getMessage());
                            receiver.addCommentGroup(null); // remove loading message
                        }
                );
    }

    private void showDialog(CommentsReceiver receiver, String title) {
        AppDialogPresenter appDialogPresenter = getAppDialogPresenter();

        appDialogPresenter.appendCommentsCategory(title, UiOptionItem.from(title, receiver));
        //appDialogPresenter.enableTransparent(true);
        appDialogPresenter.showDialog();
    }

    private final java.util.Set<String> pendingVotes = new java.util.HashSet<>();

    // A reply cursor can identify a thread when the service omits its comment ID.
    public static String voteKey(CommentItem item) {
        String id = item.getId();
        return id == null || id.isEmpty() ? item.getNestedCommentsKey() : id;
    }

    private void vote(CommentsReceiver receiver, CommentItem commentItem, boolean dislike) {
        long session = currentConversation();
        if (!commentItem.canVote()) return;
        String key=voteKey(commentItem);
        if (key==null || key.isEmpty()) return;
        if (!pendingVotes.add(key)) {
            if (getContext()!=null) MessageHelpers.showMessage(getContext(),"Updating comment rating…");
            return;
        }
        String original=mCommentsKey;
        boolean desired=!(dislike?commentItem.isDisliked():commentItem.isLiked());
        RxHelper.execute(getCommentsService().setVoteObserve(commentItem,dislike,desired)
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .doFinally(()->{ if(session==currentConversation())pendingVotes.remove(key); }), error->{
                if (session==currentConversation() && Helpers.equals(original,mCommentsKey) && getContext()!=null)
                    MessageHelpers.showMessage(getContext(),"Could not update comment rating");
            },()->{
                if (session!=currentConversation() || !Helpers.equals(original,mCommentsKey)) return;
                MyCommentItem updated=MyCommentItem.from(commentItem);
                updated.setLiked(!dislike && desired);
                updated.mDisliked=dislike && desired;
                firstPage=null;
                // A panel closed during the request can have saved the pre-vote rows.
                mBackup=null;
                voteRevision++;
                confirmedVotes.put(key, updated);
                receiver.sync(updated);
                if (activeReceiver != null && activeReceiver != receiver) activeReceiver.sync(updated);
            });
    }

    private static final class MyCommentItem implements CommentItem {
        private final String mId;
        private final String mMessage;
        private final String mAuthorName;
        private final String mAuthorPhoto;
        private final String mPublishedDate;
        private final String mNestedCommentsKey;
        private boolean mIsLiked;
        private boolean mDisliked;
        private CommentItem source;
        @Override public boolean isDisliked(){return mDisliked;}
        @Override public boolean canVote(){return source.canVote();}
        @Override public boolean isChannelOwner(){return source.isChannelOwner();}
        @Override public String getAuthorChannelId(){return source.getAuthorChannelId();}
        @Override public String voteParams(boolean dislike,boolean remove){return source.voteParams(dislike,remove);}
        private String mLikeCount;
        private final String mReplyCount;
        private final boolean mIsEmpty;

        private MyCommentItem(
                String id, String message, String authorName, String authorPhoto, String publishedDate,
                String nestedCommentsKey, boolean isLiked, String likeCount, String replyCount, boolean isEmpty) {
            mId = id;
            mMessage = message;
            mAuthorName = authorName;
            mAuthorPhoto = authorPhoto;
            mPublishedDate = publishedDate;
            mNestedCommentsKey = nestedCommentsKey;
            mIsLiked = isLiked;
            mLikeCount = likeCount;
            mReplyCount = replyCount;
            mIsEmpty = isEmpty;
        }

        @Override
        public String getId() {
            return mId;
        }

        @Override
        public String getMessage() {
            return mMessage;
        }

        @Override
        public String getAuthorName() {
            return mAuthorName;
        }

        @Override
        public String getAuthorPhoto() {
            return mAuthorPhoto;
        }

        @Override
        public String getPublishedDate() {
            return mPublishedDate;
        }

        @Override
        public String getNestedCommentsKey() {
            return mNestedCommentsKey;
        }

        @Override
        public boolean isLiked() {
            return mIsLiked;
        }

        public void setLiked(boolean isLiked) {
            if (mIsLiked == isLiked) {
                return;
            }

            mIsLiked = isLiked;

            if (mLikeCount == null) {
                mLikeCount = String.valueOf(0);
            }

            if (Helpers.isInteger(getLikeCount())) {
                int likeCount = Helpers.parseInt(getLikeCount());
                int count = isLiked ? ++likeCount : --likeCount;
                mLikeCount = count > 0 ? String.valueOf(count) : null;
            }
        }

        @Override
        public String getLikeCount() {
            return mLikeCount;
        }

        @Override
        public String getReplyCount() {
            return mReplyCount;
        }

        @Override
        public boolean isEmpty() {
            return mIsEmpty;
        }

        public static MyCommentItem from(CommentItem commentItem) {
            MyCommentItem result=new MyCommentItem(commentItem.getId(), commentItem.getMessage(), commentItem.getAuthorName(),
                    commentItem.getAuthorPhoto(), commentItem.getPublishedDate(), commentItem.getNestedCommentsKey(),
                    commentItem.isLiked(), commentItem.getLikeCount(), commentItem.getReplyCount(), commentItem.isEmpty());
            result.source=commentItem instanceof MyCommentItem?((MyCommentItem)commentItem).source:commentItem;
            return result;
        }
    }
}

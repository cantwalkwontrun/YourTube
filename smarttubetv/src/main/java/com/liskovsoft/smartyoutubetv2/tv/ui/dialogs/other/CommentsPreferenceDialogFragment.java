package com.liskovsoft.smartyoutubetv2.tv.ui.dialogs.other;

import android.os.Bundle;
import android.content.Context;
import android.content.Intent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Set;
import com.liskovsoft.smartyoutubetv2.common.prefs.HiddenComments;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.preference.DialogPreference;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.CommentGroup;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.CommentsReceiver;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.CommentsReceiver.Backup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.CommentsReceiver.Callback;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.preference.LeanbackPreferenceDialogFragment;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.chat.ChatItemMessage;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;
import com.stfalcon.chatkit.commons.models.IMessage;
import com.stfalcon.chatkit.messages.MessagesList;
import com.stfalcon.chatkit.messages.MessagesListAdapter;

import java.util.List;

/** Releases the receiver on close and keeps pagination and selection for restoration. */
public class CommentsPreferenceDialogFragment extends LeanbackPreferenceDialogFragment {
    private static final String SENDER_ID = CommentsPreferenceDialogFragment.class.getSimpleName();
    private boolean mIsTransparent;
    private CommentsReceiver mCommentsReceiver;
    private CharSequence mDialogTitle;
    private CommentGroup mCurrentGroup;
    private List<ChatItemMessage> mBackupMessages;
    private ChatItemMessage mFocusedMessage;

    private static class CommentsBackup implements Backup {
        public CommentsBackup(List<ChatItemMessage> backupMessages, ChatItemMessage focusedMessage, CommentGroup currentGroup) {
            this.backupMessages = backupMessages;
            this.focusedMessage = focusedMessage;
            this.currentGroup = currentGroup;
        }

        public final List<ChatItemMessage> backupMessages;
        public final ChatItemMessage focusedMessage;
        public final CommentGroup currentGroup;
    }

    public static CommentsPreferenceDialogFragment newInstance(CommentsReceiver commentsReceiver, String key) {
        final Bundle args = new Bundle(1);
        args.putString(ARG_KEY, key);

        final CommentsPreferenceDialogFragment
                fragment = new CommentsPreferenceDialogFragment();
        fragment.setArguments(args);
        fragment.mCommentsReceiver = commentsReceiver;

        return fragment;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState == null) {
            final DialogPreference preference = getPreference();
            mDialogTitle = preference.getDialogTitle();
        }
    }

    @Nullable
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        final View view = inflater.inflate(R.layout.chat_preference_fragment, container,
                false);

        final CharSequence title = mDialogTitle;
        if (!TextUtils.isEmpty(title)) {
            final TextView titleView = (TextView) view.findViewById(R.id.decor_title);
            titleView.setText(title);
        }

        if (mCommentsReceiver == null) {
            return view;
        }

        MessagesList messagesList = (MessagesList) view.findViewById(R.id.messagesList);
        MessagesListAdapter<ChatItemMessage> adapter = new MessagesListAdapter<>(SENDER_ID, (imageView, url, payload) ->
                Glide.with(view.getContext())
                    .load(url)
                    .apply(ViewUtil.glideOptions())
                    .circleCrop() // resize image
                    .into(imageView));
        adapter.setLoadMoreListener((page, totalItemsCount) -> mCommentsReceiver.onLoadMore(mCurrentGroup));
        adapter.setOnMessageViewClickListener((v, message) -> mCommentsReceiver.onCommentClicked(message.getCommentItem()));
        adapter.setOnMessageViewLongClickListener((v, message) -> showCommentMenu(message.getCommentItem(), adapter));
        adapter.setOnMessageViewFocusListener((view1, message) -> mFocusedMessage = message);
        messagesList.setAdapter(adapter);
        messagesList.requestFocus(); // hold focus even when there's no messages
        adapter.enableStackFromEnd(true);
        adapter.setLoadingMessage(mCommentsReceiver.getLoadingMessage());

        mCommentsReceiver.setCallback(new Callback() {
            @Override
            public void onCommentGroup(CommentGroup commentGroup) {
                if (commentGroup == null || commentGroup.getComments() == null) {
                    adapter.setLoadingMessage(mCommentsReceiver.getErrorMessage());
                    return;
                }

                Set<String> hidden = HiddenComments.ids(view.getContext());
                for (CommentItem commentItem : commentGroup.getComments()) {
                    if (commentItem == null || hidden.contains(commentItem.getId()) ||
                            TextUtils.isEmpty(commentItem.getMessage())) continue;
                    for (ChatItemMessage row : ChatItemMessage.fromSplit(view.getContext(), mCommentsReceiver.confirmed(commentItem))) {
                        appendMessage(adapter, row);
                    }
                }
                if (adapter.getMessagesCount() == 0) { // No comments under the video
                    adapter.setLoadingMessage(mCommentsReceiver.getErrorMessage());
                }
                if (mCurrentGroup == null || mCurrentGroup.getNextCommentsKey() == null) {
                    adapter.scrollToTop();
                }
                mCurrentGroup = commentGroup;

                // Fix small replies list that can be continued (Show more replies link).
                // On the such list 'onLoadMore' isn't called.
                if (adapter.getItemCount() <= 10 && mCurrentGroup.getNextCommentsKey() != null) {
                    mCommentsReceiver.onLoadMore(mCurrentGroup);
                }
            }

            @Override
            public void onBackup(Backup backup) {
                mBackupMessages = ((CommentsBackup) backup).backupMessages;
                mFocusedMessage = ((CommentsBackup) backup).focusedMessage;
                mCurrentGroup = ((CommentsBackup) backup).currentGroup;
                restoreComments(adapter);
            }

            @Override
            public void onSync(CommentItem commentItem) {
                for (ChatItemMessage row : ChatItemMessage.fromSplit(view.getContext(), commentItem)) {
                    syncMessage(adapter, row);
                }
            }
        });

        if (mBackupMessages == null) {
            mCommentsReceiver.onStart();
        } else {
            restoreComments(adapter);
        }

        if (mIsTransparent) {
            // Enable transparent shadow outline on parent (R.id.settings_preference_fragment_container)
            ViewUtil.enableTransparentDialog(getActivity(), getParentFragment().getView());
            // Enable transparency on child fragment itself (isn't attached to parent yet)
            ViewUtil.enableTransparentDialog(getActivity(), view);
        }

        if (PlayerTweaksData.instance(getActivity()).isCommentsPlacedLeft()) {
            ViewUtil.enableLeftDialog(getActivity(), container);
        }

        return view;
    }

    private void restoreComments(MessagesListAdapter<ChatItemMessage> adapter) {
        adapter.addToEnd(mBackupMessages, false);
        // A vote can finish while a replies dialog owns the screen. Sync each
        // comment once, since onSync replaces all of its split rows together.
        CommentItem previous = null;
        for (ChatItemMessage row : mBackupMessages) {
            CommentItem item = row.getCommentItem();
            if (item == previous) continue;
            previous = item;
            CommentItem confirmed = mCommentsReceiver.confirmed(item);
            if (confirmed != item) mCommentsReceiver.sync(confirmed);
        }
        adapter.setFocusedMessage(mFocusedMessage);
        if (adapter.getMessagesCount() == 0) {
            adapter.setLoadingMessage(mCommentsReceiver.getErrorMessage());
        } else if (mFocusedMessage != null) {
            int index = adapter.getMessagePosition(mFocusedMessage);
            if (index >= 0) adapter.scrollToPosition(index);
        }
    }

    private void appendMessage(MessagesListAdapter<ChatItemMessage> adapter, ChatItemMessage message) {
        adapter.addToStart(message, false);

        if (mFocusedMessage == null && IMessage.checkMessage(message)) {
            mFocusedMessage = message;
            adapter.setFocusedMessage(message);
        }
    }

    private void syncMessage(MessagesListAdapter<ChatItemMessage> adapter, ChatItemMessage message) {
        if (!adapter.update(message)) return;

        if ((mFocusedMessage == null || Helpers.equals(mFocusedMessage.getId(), message.getId())) && IMessage.checkMessage(message)) {
            mFocusedMessage = message;
            adapter.setFocusedMessage(message);
        }
    }

    public void enableTransparent(boolean enable) {
        mIsTransparent = enable;
    }

    private YourTubeDialog voteMenu;

    private void showCommentMenu(CommentItem item, MessagesListAdapter<ChatItemMessage> adapter) {
        if (item == null || !isAdded() || getActivity() == null || mCommentsReceiver == null ||
                (voteMenu != null && voteMenu.isShowing())) return;
        Context context = getActivity();
        CommentsReceiver receiver = mCommentsReceiver;
        List<String> choices = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (item.canVote()) {
            choices.add(item.isLiked() ? "Remove like" : "Like");
            actions.add(() -> receiver.onCommentLongClicked(item));
            choices.add(item.isDisliked() ? "Remove dislike" : "Dislike");
            actions.add(() -> receiver.onCommentDislike(item));
        }
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            choices.add("Copy comment");
            actions.add(() -> {
                clipboard.setPrimaryClip(ClipData.newPlainText("Comment", item.getMessage()));
                Toast.makeText(context, "Comment copied", Toast.LENGTH_SHORT).show();
            });
        }
        Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, item.getMessage());
        if (share.resolveActivity(context.getPackageManager()) != null) {
            choices.add("Share");
            actions.add(() -> {
                try {
                    context.startActivity(Intent.createChooser(share, "Share comment").addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION));
                } catch (android.content.ActivityNotFoundException e) {
                    Toast.makeText(context, "Sharing unavailable", Toast.LENGTH_SHORT).show();
                }
            });
        }
        if (!TextUtils.isEmpty(item.getId())) {
            choices.add("Hide comment");
            actions.add(() -> hideComment(context, item, adapter));
        }
        if (choices.isEmpty()) return;
        voteMenu = new YourTubeDialog.Builder(context)
                .setTitle(TextUtils.isEmpty(item.getAuthorName()) ? "Comment" : item.getAuthorName())
                .setItems(choices.toArray(new String[0]), (dialog, index) -> {
                    if (isAdded() && receiver == mCommentsReceiver) actions.get(index).run();
                }).show();
    }

    private void hideComment(Context context, CommentItem item, MessagesListAdapter<ChatItemMessage> adapter) {
        if (!HiddenComments.hide(context, item.getId())) {
            Toast.makeText(context, "Could not hide comment", Toast.LENGTH_SHORT).show();
            return;
        }
        List<ChatItemMessage> removed = new ArrayList<>();
        List<ChatItemMessage> rows = adapter.getMessages();
        int index = 0;
        for (ChatItemMessage row : rows) {
            if (item.getId().equals(row.getCommentItem().getId())) removed.add(row);
            else if (removed.isEmpty()) index++;
        }
        adapter.delete(removed);
        rows = adapter.getMessages();
        mFocusedMessage = rows.isEmpty() ? null : rows.get(Math.min(index, rows.size()-1));
        adapter.setFocusedMessage(mFocusedMessage);
        if (rows.isEmpty()) {
            adapter.setLoadingMessage(mCommentsReceiver.getErrorMessage());
            if (mCurrentGroup != null && !TextUtils.isEmpty(mCurrentGroup.getNextCommentsKey())) {
                mCommentsReceiver.onLoadMore(mCurrentGroup);
            }
        }
        Toast.makeText(context, "Comment hidden on this profile", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDestroyView() {
        if (voteMenu != null) {
            voteMenu.dismiss();
            voteMenu = null;
        }
        if (mCommentsReceiver != null) mCommentsReceiver.setCallback(null);
        backupMessages();
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (mCommentsReceiver != null) {
            mCommentsReceiver.onFinish(mBackupMessages != null && mCurrentGroup != null
                    ? new CommentsBackup(mBackupMessages, mFocusedMessage, mCurrentGroup) : null);
        }
    }

    private void backupMessages() {
        MessagesList messagesList = getView().findViewById(R.id.messagesList);

        MessagesListAdapter<ChatItemMessage> adapter = (MessagesListAdapter<ChatItemMessage>) messagesList.getAdapter();

        mBackupMessages = adapter != null && mCurrentGroup != null ? adapter.getMessages() : null;
    }
}

package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.chat;

import android.content.Context;
import android.text.TextUtils;

import com.liskovsoft.mediaserviceinterfaces.data.ChatItem;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.googlecommon.common.helpers.ServiceHelper;
import com.stfalcon.chatkit.commons.models.IMessage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

public class ChatItemMessage implements IMessage {
    private static final int MAX_LENGTH = 700;
    private static final int LINE_LENGTH = 30;
    private String mId;
    private CharSequence mText;
    private ChatItemAuthor mAuthor;
    private Date mCreatedAt;
    private CommentItem mCommentItem;

    public static ChatItemMessage from(ChatItem chatItem) {
        ChatItemMessage message = new ChatItemMessage();
        message.mId = chatItem.getId();
        if (chatItem.getMessage() != null && !chatItem.getMessage().trim().isEmpty()) {
            message.mText = TextUtils.concat(Utils.bold(chatItem.getAuthorName()), ": ", chatItem.getMessage());
        }
        message.mAuthor = ChatItemAuthor.from(chatItem);
        message.mCreatedAt = new Date();

        return message;
    }

    public static ChatItemMessage from(Context context, CommentItem commentItem) {
        return render(context, commentItem, commentItem.getMessage(), commentItem.getId());
    }

    private static ChatItemMessage render(Context context, CommentItem commentItem, String body, String rowId) {
        ChatItemMessage message = new ChatItemMessage();
        message.mId = rowId;
        if (body != null && !body.trim().isEmpty()) {
            CharSequence header = ServiceHelper.combineItems(
                    " " + Video.TERTIARY_TEXT_DELIM + " ",
                    commentItem.isChannelOwner() ? "CREATOR  ·  " + commentItem.getAuthorName() : commentItem.getAuthorName(),
                    commentItem.getLikeCount() != null ? String.format("%s %s", commentItem.getLikeCount(), Helpers.THUMB_UP) : null,
                    commentItem.getPublishedDate(),
                    commentItem.getReplyCount(),
                    commentItem.isLiked() ? String.format("(%s)", context.getString(R.string.you_liked)) :
                            commentItem.isDisliked() ? "(You disliked)" : null);
            android.text.SpannableString byline = new android.text.SpannableString(Utils.bold(header));
            if (commentItem.isChannelOwner()) byline.setSpan(new android.text.style.ForegroundColorSpan(0xffffbb54),
                    0, byline.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            message.mText = TextUtils.concat(byline, "\n", body.trim());
        }
        message.mAuthor = ChatItemAuthor.from(commentItem);
        message.mCreatedAt = new Date();
        message.mCommentItem = commentItem;

        return message;
    }

    public static List<ChatItemMessage> fromSplit(Context context, CommentItem commentItem) {
        String text = commentItem.getMessage();
        if (text == null || splitEnd(text, 0) == text.length()) {
            return Collections.singletonList(from(context, commentItem));
        }
        // ChatKit needs distinct row keys. Actions must keep the complete original
        // comment, including the server ID, voting parameters and replies.
        List<ChatItemMessage> rows = new ArrayList<>();
        for (int start = 0; start < text.length();) {
            int end = splitEnd(text, start);
            String body = (start == 0 ? "" : "...") + text.substring(start, end)
                    + (end == text.length() ? "" : "...");
            rows.add(render(context, commentItem, body, commentItem.getId() + ":" + rows.size()));
            start = end;
        }
        return rows;
    }

    private static int splitEnd(String text, int start) {
        int cost = 0, end = start, line = 0, boundary = start;
        while (end < text.length() && cost < MAX_LENGTH) {
            int cp = text.codePointAt(end);
            end += Character.charCount(cp);
            if (Character.isWhitespace(cp)) boundary = end;
            if (cp == '\n') {
                cost += LINE_LENGTH - line;
                line = 0;
            } else {
                cost++;
                line = (line + 1) % LINE_LENGTH;
            }
        }
        return end < text.length() && boundary > start + (end - start) / 2 ? boundary : end;
    }

    @Override
    public String getId() {
        return mId;
    }

    @Override
    public CharSequence getText() {
        return mText;
    }

    @Override
    public ChatItemAuthor getUser() {
        return mAuthor;
    }

    @Override
    public Date getCreatedAt() {
        return mCreatedAt;
    }

    public CommentItem getCommentItem() {
        return mCommentItem;
    }
}

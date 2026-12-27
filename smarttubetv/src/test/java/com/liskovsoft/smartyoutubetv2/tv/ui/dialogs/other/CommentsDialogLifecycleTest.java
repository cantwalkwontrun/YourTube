package com.liskovsoft.smartyoutubetv2.tv.ui.dialogs.other;

import android.app.Activity;
import android.app.Application;
import android.app.FragmentManager;

import com.liskovsoft.mediaserviceinterfaces.CommentsService;
import com.liskovsoft.mediaserviceinterfaces.data.CommentGroup;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CommentsController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.CommentsReceiver;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.chat.ChatItemMessage;
import com.stfalcon.chatkit.messages.MessagesList;
import com.stfalcon.chatkit.messages.MessagesListAdapter;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import io.reactivex.Observable;
import io.reactivex.android.plugins.RxAndroidPlugins;
import io.reactivex.schedulers.Schedulers;
import io.reactivex.subjects.PublishSubject;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class CommentsDialogLifecycleTest {
    private final PublishSubject<CommentGroup> page = PublishSubject.create();
    private final PublishSubject<Void> vote = PublishSubject.create();

    private CommentsController controller(Activity host) {
        host.setTheme(R.style.App_Theme_Leanback_Preferences);
        CommentsController controller = new CommentsController(host, null) {
            @Override protected CommentsService getCommentsService() {
                return new CommentsService() {
                    public Observable<CommentGroup> getCommentsObserve(String key) { return page; }
                    public Observable<Void> setVoteObserve(CommentItem item, boolean dislike, boolean selected) { return vote; }
                    public Observable<Void> toggleLikeObserve(String key) { throw new AssertionError(); }
                    public Observable<Void> toggleDislikeObserve(String key) { throw new AssertionError(); }
                };
            }
        };
        ReflectionHelpers.setField(controller, "mCommentsKey", "first");
        return controller;
    }

    private CommentItem comment() {
        return new CommentItem() {
            public String getId() { return "parent"; }
            public String getMessage() { return new String(new char[800]).replace('\0', 'x'); }
            public String getAuthorName() { return "Author"; }
            public String getAuthorPhoto() { return null; }
            public String getPublishedDate() { return null; }
            public String getNestedCommentsKey() { return "replies"; }
            public boolean isLiked() { return false; }
            public String getLikeCount() { return "2"; }
            public String getReplyCount() { return "1"; }
            public boolean isEmpty() { return false; }
        };
    }

    @Test public void voteDoesNotNotifyAfterLeavingTheVideo() {
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        CommentsController controller=controller(host);
        CommentsReceiver receiver=controller.inlineComments();
        RxAndroidPlugins.setMainThreadSchedulerHandler(s -> Schedulers.trampoline());
        try {
            receiver.onCommentLongClicked(comment());
            assertTrue(vote.hasObservers());
            controller.onFinish();
            int count=org.robolectric.shadows.ShadowToast.shownToastCount();
            vote.onError(new IllegalStateException());
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(count,org.robolectric.shadows.ShadowToast.shownToastCount());
        } finally { RxAndroidPlugins.reset(); }
    }

    @Test public void voteCompletedBehindRepliesRestoresEverySplitRow() {
        Activity host = Robolectric.buildActivity(Activity.class).setup().get();
        CommentsReceiver receiver = controller(host).inlineComments();
        CommentsPreferenceDialogFragment dialog = CommentsPreferenceDialogFragment.newInstance(receiver, "comments");
        dialog.setPreference(new CommentsPreference(host));
        FragmentManager fragments = host.getFragmentManager();
        fragments.beginTransaction().add(android.R.id.content, dialog).commitNow();
        CommentItem item = comment();
        page.onNext(new CommentGroup() {
            public java.util.List<CommentItem> getComments() { return java.util.Collections.singletonList(item); }
            public String getNextCommentsKey() { return null; }
        });
        RxAndroidPlugins.setMainThreadSchedulerHandler(s -> Schedulers.trampoline());
        try {
            receiver.onCommentLongClicked(item);
            fragments.beginTransaction().detach(dialog).commitNow();
            assertNull(ReflectionHelpers.getField(receiver, "mCallback"));
            vote.onComplete();
            assertTrue(receiver.confirmed(item).isLiked());
            fragments.beginTransaction().attach(dialog).commitNow();
            MessagesList list = dialog.getView().findViewById(R.id.messagesList);
            MessagesListAdapter<ChatItemMessage> adapter = (MessagesListAdapter<ChatItemMessage>) list.getAdapter();
            assertEquals(2, adapter.getMessages().size());
            for (ChatItemMessage row : adapter.getMessages()) {
                assertSame(receiver.confirmed(item), row.getCommentItem());
                assertEquals("3", row.getCommentItem().getLikeCount());
                assertTrue(row.getText().toString().contains(host.getString(R.string.you_liked)));
            }
        } finally {
            RxAndroidPlugins.reset();
        }
    }

    @Test public void backBeforeFirstPageReleasesViewAndAllowsRetry() {
        Activity host = Robolectric.buildActivity(Activity.class).setup().get();
        CommentsController controller = controller(host);
        CommentsReceiver receiver = controller.inlineComments();
        CommentsPreferenceDialogFragment dialog = CommentsPreferenceDialogFragment.newInstance(receiver, "comments");
        dialog.setPreference(new CommentsPreference(host));
        FragmentManager fragments = host.getFragmentManager();
        fragments.beginTransaction().add(android.R.id.content, dialog).addToBackStack(null).commit();
        fragments.executePendingTransactions();
        assertTrue(page.hasObservers());
        assertTrue(fragments.popBackStackImmediate());
        assertFalse(page.hasObservers());
        assertNull(ReflectionHelpers.getField(receiver, "mCallback"));
        assertNull(ReflectionHelpers.getField(controller, "activeReceiver"));

        CommentsReceiver reopened = controller.inlineComments();
        reopened.onStart();
        assertTrue(page.hasObservers());
        receiver.setCallback(null);
        assertTrue(page.hasObservers());
        reopened.onFinish(null);
        assertFalse(page.hasObservers());
    }
}

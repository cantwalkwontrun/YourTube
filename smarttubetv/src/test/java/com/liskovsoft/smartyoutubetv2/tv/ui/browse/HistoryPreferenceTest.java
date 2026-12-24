package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.SignInService;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.googlecommon.service.oauth.YouTubeAccount;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.BaseMenuPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.SectionMenuPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.GeneralSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.reactivex.plugins.RxJavaPlugins;
import io.reactivex.android.plugins.RxAndroidPlugins;
import io.reactivex.schedulers.Schedulers;
import io.reactivex.schedulers.TestScheduler;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class HistoryPreferenceTest {
    @Test public void onlyExplicitEnableRequestsResume() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        GeneralSettingsPresenter settings = GeneralSettingsPresenter.instance(context);
        AppDialogPresenter dialog = AppDialogPresenter.instance(context);
        MediaServiceManager manager = MediaServiceManager.instance();
        GeneralData data = GeneralData.instance(context);
        Field service = MediaServiceManager.class.getDeclaredField("mContentService");
        service.setAccessible(true);
        Object original = service.get(manager);
        Field signIn = MediaServiceManager.class.getDeclaredField("mSignInService");
        signIn.setAccessible(true);
        Object previousSignIn = signIn.get(manager);
        Account owner = YouTubeAccount.fromToken("fixture");
        Account[] selected = {owner};
        SignInService accounts = (SignInService) Proxy.newProxyInstance(SignInService.class.getClassLoader(),
                new Class[]{SignInService.class}, (proxy, method, args) -> {
                    if ("getSelectedAccount".equals(method.getName())) return selected[0];
                    if ("isSigned".equals(method.getName())) return selected[0] != null;
                    return null;
                });
        List<String> calls = new ArrayList<>();
        ContentService fake = (ContentService) Proxy.newProxyInstance(ContentService.class.getClassLoader(),
                new Class[]{ContentService.class}, (proxy, method, args) -> {
                    if ("resumeHistoryFor".equals(method.getName())) org.junit.Assert.assertSame(owner, args[0]);
                    calls.add(method.getName());
                    return null;
                });
        Method menu = settings.getClass().getDeclaredMethod("appendHistoryCategory", AppDialogPresenter.class);
        menu.setAccessible(true);
        Field list = dialog.getClass().getDeclaredField("mCategories");
        list.setAccessible(true);
        service.set(manager, fake);
        signIn.set(manager, accounts);
        RxJavaPlugins.setIoSchedulerHandler(s -> Schedulers.trampoline());
        try {
            int[] modes = {GeneralData.HISTORY_AUTO, GeneralData.HISTORY_ENABLED, GeneralData.HISTORY_DISABLED};
            for (int from : modes) {
                for (int to : modes) {
                    calls.clear();
                    data.setHistoryState(from);
                    menu.invoke(settings, dialog);
                    List<?> groups = (List<?>) list.get(dialog);
                    OptionCategory group = (OptionCategory) groups.get(groups.size() - 1);
                    group.options.get(from).onSelect(false);
                    group.options.get(to).onSelect(true);
                    assertEquals(to, data.getHistoryState());
                    assertEquals(to == GeneralData.HISTORY_ENABLED ?
                            Collections.singletonList("resumeHistoryFor") : Collections.emptyList(), calls);
                }
            }
            SectionMenuPresenter section = SectionMenuPresenter.instance(context);
            Field toggle = BaseMenuPresenter.class.getDeclaredField("mIsToggleHistoryEnabled");
            toggle.setAccessible(true);
            toggle.setBoolean(section, true);
            Method append = BaseMenuPresenter.class.getDeclaredMethod("appendToggleHistoryButton");
            append.setAccessible(true);
            for (int from : modes) {
                calls.clear();
                data.setHistoryState(from);
                append.invoke(section);
                List<?> groups = (List<?>) list.get(dialog);
                OptionCategory group = (OptionCategory) groups.get(groups.size() - 1);
                group.options.get(0).onSelect(true);
                boolean resume = from == GeneralData.HISTORY_DISABLED;
                assertEquals(resume ? GeneralData.HISTORY_ENABLED : GeneralData.HISTORY_DISABLED, data.getHistoryState());
                assertEquals(resume ? Collections.singletonList("resumeHistoryFor") : Collections.emptyList(), calls);
            }
            com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(context);
            data.setHistoryState(GeneralData.HISTORY_ENABLED);
            manager.applyHistoryState(owner, GeneralData.HISTORY_ENABLED);
            calls.clear();
            manager.onAccountChanged(owner);
            assertEquals(Collections.emptyList(), calls);
            selected[0] = YouTubeAccount.fromToken("fixture");
            manager.onAccountChanged(selected[0]);
            assertEquals(Collections.emptyList(), calls);
            selected[0] = null;
            manager.applyHistoryState(GeneralData.HISTORY_ENABLED);
            manager.applyHistoryState(owner, GeneralData.HISTORY_ENABLED);
            assertEquals(Collections.emptyList(), calls);
        } finally {
            signIn.set(manager, previousSignIn);
            service.set(manager, original);
            RxJavaPlugins.reset();
        }
    }

    @Test public void clearOnlyTargetsTheAccountThatOpenedTheMenu() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(context);
        MediaServiceManager manager = MediaServiceManager.instance();
        Field service = MediaServiceManager.class.getDeclaredField("mContentService");
        Field signIn = MediaServiceManager.class.getDeclaredField("mSignInService");
        service.setAccessible(true);
        signIn.setAccessible(true);
        Object original = service.get(manager), previousSignIn = signIn.get(manager);
        Account owner = YouTubeAccount.fromToken("one"), other = YouTubeAccount.fromToken("two");
        Account[] selected = {owner};
        long[] selection = {0L};
        List<Account> clears = new ArrayList<>();
        List<Account> finishes = new ArrayList<>();
        Runnable finish = () -> finishes.add(selected[0]);
        TestScheduler worker = new TestScheduler(), ui = new TestScheduler();
        try {
            signIn.set(manager, Proxy.newProxyInstance(SignInService.class.getClassLoader(),
                    new Class[]{SignInService.class}, (proxy, method, args) -> {
                        if ("getSelectedAccount".equals(method.getName())) return selected[0];
                        if ("selectionRevision".equals(method.getName())) return selection[0];
                        if ("isSigned".equals(method.getName())) return selected[0] != null;
                        return null;
                    }));
            service.set(manager, Proxy.newProxyInstance(ContentService.class.getClassLoader(),
                    new Class[]{ContentService.class}, (proxy, method, args) -> {
                        clears.add("clearHistoryFor".equals(method.getName()) ? (Account) args[0] : null);
                        return null;
                    }));
            RxJavaPlugins.setIoSchedulerHandler(s -> worker);
            RxAndroidPlugins.setMainThreadSchedulerHandler(s -> ui);
            VideoStateService states = VideoStateService.instance(context);
            // The confirmation is still open when the account changes.
            selected[0] = other;
            states.save(new VideoStateService.State(Video.from("abcdefghij1"), 100));
            manager.clearHistory(context, owner, manager.historyRevision(), finish);
            org.junit.Assert.assertNotNull(states.getByVideoId("abcdefghij1"));
            selected[0] = owner;
            worker.triggerActions();
            ui.triggerActions();
            assertEquals(Collections.emptyList(), clears);
            assertEquals(Collections.emptyList(), finishes);

            // The account changes before the worker can dispatch the request.
            manager.clearHistory(context, owner, manager.historyRevision(), finish);
            selected[0] = other;
            worker.triggerActions();
            ui.triggerActions();
            assertEquals(Collections.emptyList(), clears);
            assertEquals(Collections.emptyList(), finishes);

            // The request completed, but a different account now owns the UI.
            selected[0] = owner;
            manager.clearHistory(context, owner, manager.historyRevision(), finish);
            worker.triggerActions();
            assertEquals(1, clears.size());
            org.junit.Assert.assertSame(owner, clears.get(0));
            selected[0] = other;
            ui.triggerActions();
            assertEquals(Collections.emptyList(), finishes);

            selected[0] = owner;
            clears.clear();
            manager.clearHistory(context, owner, manager.historyRevision(), finish);
            worker.triggerActions();
            ui.triggerActions();
            assertEquals(Collections.singletonList(owner), clears);
            assertEquals(Collections.singletonList(owner), finishes);

            // A metadata refresh replaces the object while retaining the selected profile.
            Field name = YouTubeAccount.class.getDeclaredField("mName");
            name.setAccessible(true);
            name.set(owner, "fixture");
            Account refreshed = YouTubeAccount.fromToken("one");
            name.set(refreshed, "fixture");
            clears.clear();
            finishes.clear();
            long revision = manager.historyRevision();
            manager.clearHistory(context, owner, revision, finish);
            selected[0] = refreshed;
            worker.triggerActions();
            ui.triggerActions();
            org.junit.Assert.assertSame(refreshed, clears.get(0));
            org.junit.Assert.assertSame(refreshed, finishes.get(0));
            // A confirmation from before an intervening profile change must expire.
            selected[0] = other;
            selection[0]++;
            selected[0] = owner;
            selection[0]++;
            manager.clearHistory(context, owner, revision, finish);
            worker.triggerActions();
            ui.triggerActions();
            assertEquals(1, clears.size());
            assertEquals(1, finishes.size());

            selected[0] = null;
            clears.clear();
            finishes.clear();
            states.save(new VideoStateService.State(Video.from("abcdefghij2"), 100));
            manager.clearHistory(context, null, manager.historyRevision(), finish);
            worker.triggerActions();
            ui.triggerActions();
            org.junit.Assert.assertNull(states.getByVideoId("abcdefghij2"));
            assertEquals(Collections.emptyList(), clears);
            assertEquals(Collections.singletonList(null), finishes);
        } finally {
            RxAndroidPlugins.reset();
            RxJavaPlugins.reset();
            signIn.set(manager, previousSignIn);
            service.set(manager, original);
        }
    }

    @Test public void searchClearHonorsSelectionAcrossConfirmationDispatchAndRefresh() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(context);
        MediaServiceManager manager = MediaServiceManager.instance();
        Field content = MediaServiceManager.class.getDeclaredField("mContentService");
        Field signIn = MediaServiceManager.class.getDeclaredField("mSignInService");
        content.setAccessible(true);
        signIn.setAccessible(true);
        Object original = content.get(manager), previous = signIn.get(manager);
        Method confirm = MediaServiceManager.class.getDeclaredMethod("clearSearchHistory",
                Context.class, Account.class, long.class, Runnable.class);
        confirm.setAccessible(true);
        Account first = YouTubeAccount.fromToken("one");
        Account refreshed = YouTubeAccount.fromToken("one");
        Field name = YouTubeAccount.class.getDeclaredField("mName");
        name.setAccessible(true);
        name.set(first, "fixture");
        name.set(refreshed, "fixture");
        Account[] selected = {first};
        long[] revision = {9L};
        List<Account> clears = new ArrayList<>(), finishes = new ArrayList<>();
        Runnable finish = () -> finishes.add(selected[0]);
        TestScheduler worker = new TestScheduler(), ui = new TestScheduler();
        try {
            signIn.set(manager, Proxy.newProxyInstance(SignInService.class.getClassLoader(),
                    new Class[]{SignInService.class}, (proxy, method, args) -> {
                        if ("getSelectedAccount".equals(method.getName())) return selected[0];
                        if ("selectionRevision".equals(method.getName())) return revision[0];
                        return null;
                    }));
            content.set(manager, Proxy.newProxyInstance(ContentService.class.getClassLoader(),
                    new Class[]{ContentService.class}, (proxy, method, args) -> {
                        assertEquals("clearSearchHistoryFor", method.getName());
                        assertEquals(revision[0], ((Long) args[1]).longValue());
                        clears.add((Account) args[0]);
                        return null;
                    }));
            RxJavaPlugins.setIoSchedulerHandler(s -> worker);
            RxAndroidPlugins.setMainThreadSchedulerHandler(s -> ui);
            // A stale confirmation and an intervening switch away and back both expire.
            confirm.invoke(manager, context, first, 7L, finish);
            confirm.invoke(manager, context, first, 9L, finish);
            revision[0] += 2;
            worker.triggerActions();
            ui.triggerActions();
            assertEquals(Collections.emptyList(), clears);
            assertEquals(Collections.emptyList(), finishes);
            // Metadata refreshes may replace the selected object without switching profiles.
            confirm.invoke(manager, context, first, revision[0], finish);
            selected[0] = refreshed;
            worker.triggerActions();
            org.junit.Assert.assertSame(refreshed, clears.get(0));
            selected[0] = first;
            ui.triggerActions();
            org.junit.Assert.assertSame(first, finishes.get(0));
            // A completion after sign-out must leave the new UI alone.
            confirm.invoke(manager, context, first, revision[0], finish);
            worker.triggerActions();
            selected[0] = null;
            revision[0]++;
            ui.triggerActions();
            assertEquals(1, finishes.size());
            // Guest search history is local and still needs to be cleared.
            confirm.invoke(manager, context, null, revision[0], finish);
            worker.triggerActions();
            ui.triggerActions();
            assertEquals(3, clears.size());
            org.junit.Assert.assertNull(clears.get(2));
            assertEquals(2, finishes.size());
            org.junit.Assert.assertNull(finishes.get(1));
        } finally {
            RxAndroidPlugins.reset();
            RxJavaPlugins.reset();
            content.set(manager, original);
            signIn.set(manager, previous);
        }
    }
}

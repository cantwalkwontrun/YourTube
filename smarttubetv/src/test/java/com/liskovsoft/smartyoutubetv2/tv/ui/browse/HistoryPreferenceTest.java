package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.SignInService;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.googlecommon.service.oauth.YouTubeAccount;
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
import io.reactivex.schedulers.Schedulers;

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
}

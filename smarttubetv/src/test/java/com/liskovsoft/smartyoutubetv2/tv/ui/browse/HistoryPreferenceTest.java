package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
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
        List<String> calls = new ArrayList<>();
        ContentService fake = (ContentService) Proxy.newProxyInstance(ContentService.class.getClassLoader(),
                new Class[]{ContentService.class}, (proxy, method, args) -> {
                    calls.add(method.getName() + java.util.Arrays.toString(args));
                    return null;
                });
        Method menu = settings.getClass().getDeclaredMethod("appendHistoryCategory", AppDialogPresenter.class);
        menu.setAccessible(true);
        Field list = dialog.getClass().getDeclaredField("mCategories");
        list.setAccessible(true);
        service.set(manager, fake);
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
                            Collections.singletonList("enableHistory[true]") : Collections.emptyList(), calls);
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
                assertEquals(resume ? Collections.singletonList("enableHistory[true]") : Collections.emptyList(), calls);
            }
        } finally {
            service.set(manager, original);
            RxJavaPlugins.reset();
        }
    }
}

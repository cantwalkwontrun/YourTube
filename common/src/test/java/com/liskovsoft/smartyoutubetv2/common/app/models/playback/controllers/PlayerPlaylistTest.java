package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.AppDialogView;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs;
import io.reactivex.subjects.PublishSubject;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class PlayerPlaylistTest {
    private final Context context = RuntimeEnvironment.getApplication();
    private final List<PublishSubject<List<PlaylistInfo>>> reads = new ArrayList<>();
    private final List<OptionCategory> shown = new ArrayList<>();
    private final List<Integer> buttons = new ArrayList<>();
    private Video video = Video.from("fixture");
    private PlayerUIController ui;
    private AppDialogPresenter dialog;
    private AppDialogView view;

    @Before @SuppressWarnings("unchecked") public void setup() {
        GlobalPreferences.instance(context);
        MediaItemService api = (MediaItemService) Proxy.newProxyInstance(MediaItemService.class.getClassLoader(),
                new Class<?>[]{MediaItemService.class}, (proxy, method, args) -> {
                    assertEquals("getPlaylistsInfoObserve", method.getName());
                    assertEquals(video.videoId, args[0]);
                    PublishSubject<List<PlaylistInfo>> response = PublishSubject.create();
                    reads.add(response);
                    return response;
                });
        PlaybackView player = (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                    assertEquals("setButtonState", method.getName());
                    assertEquals(R.id.action_playlist_add, args[0]);
                    buttons.add((Integer) args[1]);
                    return null;
                });
        view = (AppDialogView) Proxy.newProxyInstance(AppDialogView.class.getClassLoader(),
                new Class<?>[]{AppDialogView.class}, (proxy, method, args) -> {
                    if ("isShown".equals(method.getName())) return true;
                    assertEquals("show", method.getName());
                    shown.addAll((List<OptionCategory>) args[0]);
                    return null;
                });
        dialog = AppDialogPresenter.forSettings(context, view);
        ui = new PlayerUIController() {
            @Override public Context getContext() { return context; }
            @Override public PlaybackView getPlayer() { return player; }
            @Override public Video getVideo() { return video; }
            @Override protected MediaItemService getMediaItemService() { return api; }
            @Override protected void fitVideoIntoDialog() {}
        };
    }

    private static PlaylistInfo row(String id, boolean selected) {
        return new PlaylistInfo() {
            public String getTitle() { return id; }
            public String getPlaylistId() { return id; }
            public boolean isSelected() { return selected; }
            public int getSize() { return -1; }
            public int getCurrentIndex() { return -1; }
        };
    }

    private void click() { ui.onButtonClicked(R.id.action_playlist_add, PlayerUI.BUTTON_OFF); }

    private void reply(int index, boolean watchLater, boolean other) {
        dialog.runSettingsAction(() -> reads.get(index).onNext(Arrays.asList(row("WL", watchLater), row("PL", other))));
    }

    @Test public void opensOnceWithFreshMembershipAfterAnExternalSaveAndRemoval() {
        video.playlistId = "PL";
        ui.loadPlaylists(false);
        reply(0, false, false);
        assertTrue(shown.isEmpty());
        click();
        click();
        ui.loadPlaylists(false);
        assertEquals(2, reads.size());
        reply(1, true, false);
        assertEquals(1, shown.size());
        assertTrue(shown.get(0).options.get(0).isSelected());
        assertFalse(shown.get(0).options.get(1).isSelected());
        assertEquals(Arrays.asList(PlayerUI.BUTTON_OFF, PlayerUI.BUTTON_ON), buttons);
    }

    @Test public void supersededReadsCannotUpdateButtonsOrOpenThePicker() {
        ui.loadPlaylists(false);
        click();
        assertFalse(reads.get(0).hasObservers());
        video = Video.from(video.videoId);
        reply(1, true, true);
        click();
        MediaServicePrefs.INSTANCE.onAccountChanged(null);
        reply(2, true, true);
        click();
        ui.onEngineReleased();
        assertFalse(reads.get(3).hasObservers());
        assertTrue(shown.isEmpty());
        assertTrue(buttons.isEmpty());
    }
}

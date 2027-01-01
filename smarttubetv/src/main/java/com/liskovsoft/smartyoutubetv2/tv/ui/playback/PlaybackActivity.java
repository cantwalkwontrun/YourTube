package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.annotation.TargetApi;
import android.app.PictureInPictureParams;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity;
import android.os.Build;
import android.os.Bundle;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import androidx.fragment.app.Fragment;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerEngine;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;

/**
 * Loads PlaybackFragment and delegates input from a game controller.
 * <br>
 * For more information on game controller capabilities with leanback, review the
 * <a href="https://developer.android.com/training/game-controllers/controller-input.html">docs</href>.
 */
public class PlaybackActivity extends LeanbackActivity {
    private static final String TAG = PlaybackActivity.class.getSimpleName();
    private static final float GAMEPAD_TRIGGER_INTENSITY_ON = 0.5f;
    // Off-condition slightly smaller for button debouncing.
    private static final float GAMEPAD_TRIGGER_INTENSITY_OFF = 0.45f;
    private boolean gamepadTriggerPressed = false;
    private PlaybackFragment mPlaybackFragment;
    private CinemaControls cinema;
    private final BroadcastReceiver dreamReceiver=new BroadcastReceiver() {
        @Override public void onReceive(Context context,Intent intent) {
            if (Intent.ACTION_DREAMING_STARTED.equals(intent.getAction()) &&
                    YourTubeAppearance.get(context).homePlayback==YourTubeAppearance.PAUSE_ON_SAVER &&
                    mPlaybackFragment!=null && mPlaybackFragment.isEngineInitialized())
                mPlaybackFragment.setPlaybackFromUser(false);
        }
    };

    public void minimizeFromPhone(){super.onBackPressed();}

    /** Cast handoff is neither a user Back press nor a request for picture in picture. */
    public boolean returnToBrowserForCast(){
        if(isFinishing() || isDestroyed() || isInPipMode() || getIntent()==null ||
                !getViewManager().returnsTo(this,BrowseActivity.class))return false;
        if(mPlaybackFragment!=null && mPlaybackFragment.isEngineInitialized()){
            mPlaybackFragment.setPlaybackFromUser(false);
            mPlaybackFragment.blockEngine(true);
        }
        getViewManager().startParentView(this);
        return true;
    }

    @Override public void onBackPressed() {
        if (!com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneScreen.back(this)) super.onBackPressed();
    }

    @Override protected void onDestroy() {
        unregisterReceiver(dreamReceiver);
        super.onDestroy();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        IntentFilter filter=new IntentFilter(Intent.ACTION_DREAMING_STARTED);
        if (Build.VERSION.SDK_INT>=33) registerReceiver(dreamReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(dreamReceiver,filter);
        setContentView(R.layout.fragment_playback);
        Fragment fragment =
                getSupportFragmentManager().findFragmentByTag(getString(R.string.playback_tag));
        if (fragment instanceof PlaybackFragment) {
            mPlaybackFragment = (PlaybackFragment) fragment;
            if (com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneScreen.open(this)) return;
            cinema=new CinemaControls(this,mPlaybackFragment);
            addContentView(cinema,new android.view.ViewGroup.LayoutParams(-1,-1));
        }
    }

    public long phoneMarksRevision() {
        return mPlaybackFragment==null ? -1 : mPlaybackFragment.timelineRevision();
    }

    public java.util.List<com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment> phoneMarks() {
        return mPlaybackFragment==null?java.util.Collections.emptyList():mPlaybackFragment.timelineMarks();
    }
    public void phoneAction(int action) {
        if (mPlaybackFragment==null) return;
        switch(action) {
            case 0: mPlaybackFragment.skipToPrevious(); break;
            case 1: mPlaybackFragment.togglePlaybackFromUser(); break;
            case 2: mPlaybackFragment.skipToNext(); break;
            case 3: mPlaybackFragment.captions(false); break;
            case 4: if (!GeneralData.instance(this).isChildModeEnabled()) SponsorPanel.open(this,mPlaybackFragment); break;
            case 5: mPlaybackFragment.showControls(true); break;
        }
    }

    @Override
    protected void initTheme() {
        int playerThemeResId = MainUIData.instance(this).getColorScheme().playerThemeResId;
        if (playerThemeResId > 0) {
            setTheme(playerThemeResId);
        }
    }

    @Override
    protected boolean dispatchTranslatedKeyEvent(KeyEvent event) {
        if (cinema!=null && cinema.handle(event)) {
            if (event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)
                mPlaybackFragment.handleMappedButton(-1);
            return true;
        }
        if (mPlaybackFragment != null) {
            mPlaybackFragment.onDispatchKeyEvent(event);
        }

        return super.dispatchTranslatedKeyEvent(event);
    }

    boolean cinemaVisible() {
        return cinema!=null && cinema.getVisibility()==android.view.View.VISIBLE;
    }

    boolean showAccessibleControls() {
        return cinema!=null && cinema.openForAccessibility();
    }

    void dismissCinema() {
        if (cinemaVisible()) cinema.close();
    }

    @Override
    protected void onResume() {
        pendingSplitAudio = false;
        super.onResume();
        com.liskovsoft.smartyoutubetv2.tv.ui.browse.NearbyLink.start(this);
        if (cinema!=null && cinema.needsRefresh()) {
            cinema.close();
            ((android.view.ViewGroup)cinema.getParent()).removeView(cinema);
            cinema=new CinemaControls(this,mPlaybackFragment);
            addContentView(cinema,new android.view.ViewGroup.LayoutParams(-1,-1));
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (cinema!=null && !cinemaVisible() && mPlaybackFragment != null) {
            mPlaybackFragment.onDispatchTouchEvent(event);
        }

        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (mPlaybackFragment != null) {
            mPlaybackFragment.onDispatchGenericMotionEvent(event);
        }

        return super.dispatchGenericMotionEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_R1) {
            mPlaybackFragment.skipToNext();
            return true;
        } else if (keyCode == KeyEvent.KEYCODE_BUTTON_L1) {
            mPlaybackFragment.skipToPrevious();
            return true;
        } else if (keyCode == KeyEvent.KEYCODE_BUTTON_L2) {
            mPlaybackFragment.rewind();
            return true;
        } else if (keyCode == KeyEvent.KEYCODE_BUTTON_R2) {
            mPlaybackFragment.fastForward();
            return true;
        }

        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        // This method will handle gamepad events.
        if (event.getAxisValue(MotionEvent.AXIS_LTRIGGER) > GAMEPAD_TRIGGER_INTENSITY_ON
                && !gamepadTriggerPressed) {
            mPlaybackFragment.rewind();
            gamepadTriggerPressed = true;
        } else if (event.getAxisValue(MotionEvent.AXIS_RTRIGGER) > GAMEPAD_TRIGGER_INTENSITY_ON
                && !gamepadTriggerPressed) {
            mPlaybackFragment.fastForward();
            gamepadTriggerPressed = true;
        } else if (event.getAxisValue(MotionEvent.AXIS_LTRIGGER) < GAMEPAD_TRIGGER_INTENSITY_OFF
                && event.getAxisValue(MotionEvent.AXIS_RTRIGGER) < GAMEPAD_TRIGGER_INTENSITY_OFF) {
            gamepadTriggerPressed = false;
        } else if ((event.getSource() & InputDevice.SOURCE_CLASS_POINTER) != 0 && event.getAction() == MotionEvent.ACTION_SCROLL) {
            // mouse wheel handling
            Utils.volumeUp(this, getPlaybackView(), event.getAxisValue(MotionEvent.AXIS_VSCROLL) < 0.0f);
            return true;
        }
        return super.onGenericMotionEvent(event);
    }

    // For N devices that support it, not "officially"
    // More: https://medium.com/s23nyc-tech/drop-in-android-video-exoplayer2-with-picture-in-picture-e2d4f8c1eb30
    @TargetApi(24)
    @SuppressWarnings("deprecation")
    private void enterPipMode() {
        // NOTE: When exiting PIP mode onPause is called immediately after onResume

        // Also, avoid enter pip on stop!
        // More info: https://developer.android.com/guide/topics/ui/picture-in-picture#continuing_playback

        if (Helpers.isPictureInPictureSupported(this)) {
            if (wannaEnterToPip()) {
                Log.d(TAG, "Entering PIP mode...");

                try {
                    if (Build.VERSION.SDK_INT >= 26) {
                        PictureInPictureParams.Builder params = new PictureInPictureParams.Builder();
                        enterPictureInPictureMode(params.build());
                    } else {
                        enterPictureInPictureMode();
                    }
                } catch (Exception e) {
                    // Device doesn't support picture-in-picture mode
                    Log.e(TAG, e.getMessage());
                }
            }
        }
    }

    /**
     * BACK pressed, PIP player's button pressed
     */
    @Override
    public void finish() {
        Log.d(TAG, "Finishing activity...");

        // Retain only a real return to the Home grid. Stop, PiP, player-only
        // intents and other parent screens keep their own lifecycle.
        boolean pipOnBack = getPlayerData().effectiveBackgroundMode()==PlayerData.BACKGROUND_MODE_PIP &&
                getPlayerData().effectiveShortcut(getGeneralData())!=GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_HOME &&
                Helpers.isPictureInPictureSupported(this);
        if (isBackPressed() && !pipOnBack && !isEngineBlocked() && !isInPipMode() &&
                getViewManager().returnsTo(this,BrowseActivity.class) &&
                !BrowsePresenter.instance(this).isSettingsSection() &&
                mPlaybackFragment!=null && mPlaybackFragment.isEngineInitialized() &&
                mPlaybackFragment.getVideo()!=null && !mPlaybackFragment.getVideo().isUnplayable &&
                !mPlaybackFragment.getVideo().isUpcoming && !mPlaybackFragment.isEmbedMuted()) {
            if (cinema!=null) cinema.close();
            if (YourTubeAppearance.get(this).homePlayback==YourTubeAppearance.PAUSE_ON_HOME)
                mPlaybackFragment.setPlaybackFromUser(false);
            mPlaybackFragment.blockEngine(true);
            getViewManager().startParentView(this);
            return;
        }

        // NOTE: When exiting PIP mode onPause is called immediately after onResume

        // Also, avoid enter pip on stop!
        // More info: https://developer.android.com/guide/topics/ui/picture-in-picture#continuing_playback

        // NOTE: block back button for PIP.
        // User pressed PIP button in the player.
        if (!skipPip()) {
            enterPipMode(); // NOTE: without this call app will hangs when pressing on PIP button
        }

        if (doNotDestroy() && !skipPip()) {
            mPlaybackFragment.blockEngine(true);
            // Ensure to opening this activity when the user is returning to the app
            getViewManager().blockTop(this);
            getViewManager().startParentView(this);
        } else {
            if (getPlayerTweaksData().isKeepFinishedActivityEnabled()) {
                //moveTaskToBack(true); // Don't do this or you'll have problems when player overlaps other apps (e.g. casting)
                getViewManager().startParentView(this);

                // Player with TextureView keeps running in background because onStop() fired with huge delay (~5sec).
                mPlaybackFragment.maybeReleasePlayer();
            } else {
                super.finish();
            }
        }
    }

    @Override
    public void finishReally() {
        super.finishReally();

        mPlaybackFragment.onFinish();
    }

    SegmentStudio studio;

    @Override
    protected void onPause() {
        if (studio!=null) studio.interrupted();
        if (cinema!=null) cinema.close();
        boolean hasDialogBug = AppDialogPresenter.instance(this).isDialogShown() && Build.VERSION.SDK_INT <= 23;
        boolean isScreenOff = getPlayerData().getBackgroundMode() != PlayerData.BACKGROUND_MODE_DEFAULT && Utils.isHardScreenOff(this);

        if (hasDialogBug || isScreenOff) {
            mPlaybackFragment.blockEngine(true);
        }

        // Run the code before the contained fragment
        super.onPause();
    }

    @SuppressWarnings("deprecation")
    private void enterBackgroundPlayMode() {
        if (Build.VERSION.SDK_INT < 26) {
            if (Build.VERSION.SDK_INT == 21) {
                // Playback pause fix?
                mPlaybackFragment.showOverlay(true);
            }

            if (mPlaybackFragment.isPlaying()) {
                // Argument equals true to notify the system that the activity
                // wishes to be visible behind other translucent activities
                if (!requestVisibleBehind(true)) {
                    // App-specific method to stop playback and release resources
                    // because call to requestVisibleBehind(true) failed
                    mPlaybackFragment.stopBackgroundPlayback();
                }
            } else {
                // Argument equals false because the activity is not playing
                requestVisibleBehind(false);
            }
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onVisibleBehindCanceled() {
        // App-specific method to stop playback and release resources
        mPlaybackFragment.stopBackgroundPlayback();
        super.onVisibleBehindCanceled();
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode);

        if(mPlaybackFragment!=null)mPlaybackFragment.onPIPChanged(isInPictureInPictureMode);
        com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneScreen.pip(this,isInPictureInPictureMode);
    }

    private boolean pendingSplitAudio;

    @Override
    protected void onStop() {
        // Changing split-screen focus can pause a visible activity. Switch to audio
        // only when Android actually hides it, before the fragment releases the engine.
        if (pendingSplitAudio && !isBackPressed() && !isFinishing() && !isChangingConfigurations() &&
                getPlayerData().getBackgroundMode() == PlayerData.BACKGROUND_MODE_SOUND &&
                !leavingForAnotherView()) {
            keepBackgroundAudio();
        }
        pendingSplitAudio = false;
        super.onStop();
    }

    private void keepBackgroundAudio() {
        if (mPlaybackFragment != null && doNotDestroy()) {
            if (cinema == null) mPlaybackFragment.soundOnly(true);
            mPlaybackFragment.blockEngine(true);
            getViewManager().blockTop(this);
        }
    }

    private boolean leavingForAnotherView() {
        return getViewManager().isNewViewPending() &&
                (cinema != null || !getViewManager().isViewPending(PlaybackView.class));
    }

    @Override
    public void onUserLeaveHint() {
        // Check that user not open dialog/search activity instead of really leaving the activity
        // Activity may be overlapped by the dialog, back is pressed or new view started
        // The pending marker lasts one second, even after the player itself has opened.
        // Only a different destination should suppress mobile PiP on a quick app switch.
        if (isBackPressed() || isFinishing() || leavingForAnotherView() || getPlayerData().effectiveShortcut(getGeneralData()) == GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_BACK) {
            return;
        }

        if(cinema==null && getPlayerData().effectiveBackgroundMode()==PlayerData.BACKGROUND_MODE_PIP){
            if(studio==null)com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneScreen.leave(this);
            return;
        }
        switch (getPlayerData().getBackgroundMode()) {
            case PlayerData.BACKGROUND_MODE_PLAY_BEHIND:
                enterBackgroundPlayMode();
                // Do we need to do something additional when running Play Behind?
                break;
            case PlayerData.BACKGROUND_MODE_PIP:
                enterPipMode();
                if (doNotDestroy()) {
                    mPlaybackFragment.blockEngine(true);
                    // Ensure to opening this activity when the user will return to the app
                    getViewManager().blockTop(this);
                    // Enable collapse app to Home launcher
                    //getViewManager().enableMoveToBack(true);
                }
                break;
            case PlayerData.BACKGROUND_MODE_SOUND:
                pendingSplitAudio = cinema == null && Build.VERSION.SDK_INT >= 24 && isInMultiWindowMode() && !isInPipMode();
                if (!pendingSplitAudio) keepBackgroundAudio();
                break;
        }
    }

    public boolean isInPipMode() {
        if (Build.VERSION.SDK_INT < 24) {
            return false;
        }

        return isInPictureInPictureMode();
    }

    public PlaybackView getPlaybackView() {
        return mPlaybackFragment;
    }

    private boolean skipPip() {
        return isBackPressed() && getGeneralData().getBackgroundPlaybackShortcut() == GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_HOME;
    }

    private boolean isEngineBlocked() {
        return mPlaybackFragment != null && mPlaybackFragment.isEngineBlocked();
    }

    @TargetApi(24)
    private boolean wannaEnterToPip() {
        //return mPlaybackFragment != null && mPlaybackFragment.getBackgroundMode() == PlayerEngine.BACKGROUND_MODE_PIP && !isInPictureInPictureMode();
        //return mPlaybackFragment != null && mPlaybackFragment.isEngineBlocked() && !isInPictureInPictureMode();
        boolean isPip = getPlayerData().getBackgroundMode() == PlayerData.BACKGROUND_MODE_PIP || isEngineBlocked();
        return isPip && !isInPictureInPictureMode();
    }

    private boolean doNotDestroy() {
        sIsInPipMode = isInPipMode();
        //return sIsInPipMode || mPlaybackFragment.getBackgroundMode() == PlayerEngine.BACKGROUND_MODE_SOUND;
        //return sIsInPipMode || mPlaybackFragment.isEngineBlocked();
        boolean isBackground = getPlayerData().getBackgroundMode() == PlayerEngine.BACKGROUND_MODE_SOUND || isEngineBlocked();
        return sIsInPipMode || isBackground;
    }

    //private boolean isBackgroundBackEnabled() {
    //    return getGeneralData().getBackgroundPlaybackShortcut() == GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_BACK ||
    //            getGeneralData().getBackgroundPlaybackShortcut() == GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_HOME_BACK;
    //}
}

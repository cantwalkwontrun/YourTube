package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.utils.SponsorCategoryIcons;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController.SegmentAction;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class SponsorBlockSettingsPresenter extends BasePresenter<Void> {
    private final SponsorBlockData mSponsorBlockData;

    public SponsorBlockSettingsPresenter(Context context) {
        super(context);
        mSponsorBlockData = SponsorBlockData.instance(context);
    }

    public static SponsorBlockSettingsPresenter instance(Context context) {
        return new SponsorBlockSettingsPresenter(context);
    }

    public void show(Runnable onFinish) {
        AppDialogPresenter settingsPresenter = AppDialogPresenter.instance(getContext());

        appendSponsorBlockSwitch(settingsPresenter);
        appendExcludeChannelButton(settingsPresenter);
        appendActionsCategory(settingsPresenter);
        appendColorMarkersCategory(settingsPresenter);
        appendIgnoreShortSegmentsCategory(settingsPresenter);
        appendPlaybackAndServerSwitches(settingsPresenter);
        appendLinks(settingsPresenter);

        settingsPresenter.showDialog(getContext().getString(R.string.content_block_provider), () -> {
            if (onFinish!=null) onFinish.run();
            else {
                com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController controller =
                        PlaybackPresenter.instance(getContext()).getController(com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController.class);
                if (controller!=null) controller.refresh();
            }
        });
    }

    public void show() {
        show(null);
    }

    private void appendSponsorBlockSwitch(AppDialogPresenter settingsPresenter) {
        // Channel exclusions have their own control and survive master switch changes.
        OptionItem sponsorBlockOption = UiOptionItem.from(getContext().getString(R.string.enable) + " SponsorBlock",
                option -> mSponsorBlockData.setSponsorBlockEnabled(option.isSelected()),
                mSponsorBlockData.isSponsorBlockEnabled()
        );

        settingsPresenter.appendSingleSwitch(sponsorBlockOption);
    }

    private void appendActionsCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        Set<SegmentAction> actions = mSponsorBlockData.getActions();

        for (SegmentAction action : actions) {
            if (com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment.CATEGORY_POI_HIGHLIGHT.equals(action.segmentCategory)) continue;
            options.add(UiOptionItem.from(
                    categoryLabel(action.segmentCategory),
                    optionItem -> {
                        AppDialogPresenter dialogPresenter = AppDialogPresenter.instance(getContext());

                        List<OptionItem> nestedOptions = new ArrayList<>();
                        nestedOptions.add(UiOptionItem.from(getContext().getString(R.string.content_block_action_none),
                                optionItem1 -> mSponsorBlockData.setAction(action.segmentCategory, SponsorBlockData.ACTION_DO_NOTHING),
                                action.actionType == SponsorBlockData.ACTION_DO_NOTHING));
                        nestedOptions.add(UiOptionItem.from(getContext().getString(R.string.content_block_action_only_skip),
                                optionItem1 -> mSponsorBlockData.setAction(action.segmentCategory, SponsorBlockData.ACTION_SKIP_ONLY),
                                action.actionType == SponsorBlockData.ACTION_SKIP_ONLY));
                        nestedOptions.add(UiOptionItem.from(getContext().getString(R.string.content_block_action_toast),
                                optionItem1 -> mSponsorBlockData.setAction(action.segmentCategory, SponsorBlockData.ACTION_SKIP_WITH_TOAST),
                                action.actionType == SponsorBlockData.ACTION_SKIP_WITH_TOAST));
                        nestedOptions.add(UiOptionItem.from(getContext().getString(R.string.content_block_action_dialog),
                                optionItem1 -> mSponsorBlockData.setAction(action.segmentCategory, SponsorBlockData.ACTION_SHOW_DIALOG),
                                action.actionType == SponsorBlockData.ACTION_SHOW_DIALOG));

                        nestedOptions.add(UiOptionItem.from(getContext().getString(R.string.yourtube_mute),
                                item -> mSponsorBlockData.setAction(action.segmentCategory, com.liskovsoft.smartyoutubetv2.common.prefs.SponsorProfiles.MUTE),
                                action.actionType == com.liskovsoft.smartyoutubetv2.common.prefs.SponsorProfiles.MUTE));
                        String title = getContext().getString(mSponsorBlockData.getLocalizedRes(action.segmentCategory));

                        dialogPresenter.appendRadioCategory(title, nestedOptions);
                        dialogPresenter.showDialog(title);
                    }));
        }

        settingsPresenter.appendStringsCategory(getContext().getString(R.string.content_block_action_type), options);
    }

    private void appendColorMarkersCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (String segmentCategory : mSponsorBlockData.getAllCategories()) {
            options.add(UiOptionItem.from(categoryLabel(segmentCategory),
                    optionItem -> {
                        if (optionItem.isSelected()) {
                            mSponsorBlockData.enableColorMarker(segmentCategory);
                        } else {
                            mSponsorBlockData.disableColorMarker(segmentCategory);
                        }
                    },
                    mSponsorBlockData.isColorMarkerEnabled(segmentCategory)));
        }

        settingsPresenter.appendCheckedCategory(getContext().getString(R.string.sponsor_color_markers), options);
    }

    private void appendIgnoreShortSegmentsCategory(AppDialogPresenter settingsPresenter) {
        OptionCategory category = AppDialogUtil.createIgnoreShortSegmentsCategory(getContext());
        settingsPresenter.appendCategory(category);
    }

    private void appendLinks(AppDialogPresenter settingsPresenter) {
        OptionItem statsCheckOption = UiOptionItem.from(getContext().getString(R.string.content_block_status),
                option -> Utils.openLink(getContext(), getContext().getString(R.string.content_block_status_url)));

        OptionItem webSiteOption = UiOptionItem.from(getContext().getString(R.string.about_sponsorblock),
                option -> Utils.openLink(getContext(), getContext().getString(R.string.content_block_provider_url)));

        settingsPresenter.appendSingleButton(statsCheckOption);
        settingsPresenter.appendSingleButton(webSiteOption);
    }

    private void appendPlaybackAndServerSwitches(AppDialogPresenter settingsPresenter) {
        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.paid_content_notification),
                optionItem -> mSponsorBlockData.setPaidContentNotificationEnabled(optionItem.isSelected()),
                mSponsorBlockData.isPaidContentNotificationEnabled()));

        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.skip_each_segment_once),
                optionItem -> mSponsorBlockData.setDontSkipSegmentAgainEnabled(optionItem.isSelected()),
                mSponsorBlockData.isDontSkipSegmentAgainEnabled()));

    }

    private void appendExcludeChannelButton(AppDialogPresenter settingsPresenter) {
        Video video = PlaybackPresenter.instance(getContext()).getVideo();

        if (video == null || getViewManager().getTopView() != PlaybackView.class) {
            return;
        }

        settingsPresenter.appendSingleButton(AppDialogUtil.createExcludeFromContentBlockButton(getContext(), video, MediaServiceManager.instance(), settingsPresenter::closeDialog));
    }

    private CharSequence categoryLabel(String key) {
        return SponsorCategoryIcons.label(getContext(),key,getContext().getString(mSponsorBlockData.getLocalizedRes(key)));
    }
}

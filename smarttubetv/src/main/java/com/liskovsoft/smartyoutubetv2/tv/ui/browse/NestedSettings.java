package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.R.drawable;
import com.liskovsoft.smartyoutubetv2.common.R.string;

/** Match translated option labels without opening a nested dialog or changing player state. */
final class NestedSettings {
    static String terms(Context context,int section) {
        if (section==drawable.settings_account) return labels(context,"account password multi profiles sign in log out",
                string.settings_accounts, string.dialog_account_none, string.dialog_account_list,
                string.dialog_remove_account, string.dialog_add_account, string.select_account_on_boot,
                string.protect_account_with_password, string.multi_profiles, string.enter_account_password);
        if (section==drawable.settings_cast) return labels(context,"link pair pairing phone tablet device TV code youtube cast queue disconnect",
                string.settings_remote_control, string.remote_control_permission, string.remote_control_dial,
                string.dialog_add_device, string.dialog_remove_all_devices, string.finish_on_disconnect,
                string.disable_remote_history);
        if (section==drawable.settings_language) return labels(context,"language region country",
                string.settings_language_country, string.dialog_select_language, string.dialog_select_country,
                string.default_lang);
        if (section==drawable.settings_app) return labels(context,"parental control children pin password device proxy history start up boot shutdown sleep timer playlist watch later watched shorts blocked channels",
                string.settings_general, string.side_panel_sections, string.yourtube_hide_mixes_home,
                string.hide_watched_from_home, string.hide_shorts_from_home, string.hide_upcoming_home,
                string.hide_unwanted_content, string.context_menu, string.context_menu_sorting,
                string.item_postion, string.boot_to_section, string.app_exit_none,
                string.app_double_back_exit, string.app_single_back_exit, string.app_exit_shortcut,
                string.player_quick_skip_chapters, string.player_toggle_speed, string.player_quick_shorts_skip_alt,
                string.player_quick_shorts_skip, string.player_quick_skip_videos_alt, string.player_quick_skip_videos,
                string.key_remapping, string.screen_dimming, string.screen_dimming_amount,
                string.option_never, string.ui_hide_timeout_sec, string.screen_dimming_timeout_min,
                string.screen_dimming_timeout, string.auto_history, string.enable_history,
                string.disable_history, string.header_history, string.disable_screensaver,
                string.multi_profiles, string.protect_settings_with_password, string.enable_master_password,
                string.child_mode, string.disable_ok_long_press, string.player_exit_shortcut,
                string.search_exit_shortcut, string.return_to_launcher, string.remember_position_subscriptions,
                string.remember_position_pinned, string.select_channel_section, string.network_settings,
                string.enable_web_proxy, string.enable_conscrypt, string.disable_network_error_fixing,
                string.default_option, string.preferred_dns, string.return_to_background_video,
                string.content_block_exclude_channel, string.mark_as_watched, string.open_channel,
                string.check_for_updates, string.clear_history, string.pause_history,
                string.playlist_order, string.play_next, string.add_remove_from_playback_queue,
                string.action_playback_queue, string.set_stream_reminder, string.subscribe_unsubscribe_from_channel,
                string.save_remove_playlist, string.create_playlist, string.rename_playlist,
                string.add_video_to_watch_later, string.add_video_to_new_playlist, string.dialog_add_to_playlist,
                string.add_remove_from_recent_playlist, string.play_video, string.play_video_incognito,
                string.play_from_start, string.not_interested, string.not_recommend_channel,
                string.remove_from_history, string.remove_from_subscriptions, string.pin_unpin_from_sidebar,
                string.share_link, string.share_embed_link, string.share_qr_link,
                string.dialog_account_list, string.move_section_up, string.move_section_down,
                string.rename_section, string.action_video_info, string.open_comments,
                string.open_playlist, string.dialog_block_channel);
        if (section==drawable.settings_main_ui) return labels(context,"cards theme scale color colour grid size rows previews interface sorting sidebar",
                string.dialog_main_ui, string.settings_search, string.settings_language_country,
                string.settings_accounts, string.various_buttons, string.color_scheme,
                string.option_disabled, string.card_preview_full, string.card_preview_muted,
                string.card_preview, string.card_multiline_title, string.card_multiline_subtitle,
                string.card_auto_scrolled_title, string.card_unlocalized_titles, string.rounded_card_corners,
                string.cards_style, string.card_title_lines_num, string.thumb_quality_default,
                string.thumb_quality_start, string.thumb_quality_middle, string.thumb_quality_end,
                string.card_content, string.sorting_last_viewed, string.sorting_alphabetically,
                string.sorting_by_new_content, string.channels_section_sorting, string.playlists_style_grid,
                string.playlists_style_rows, string.playlists_style, string.scale_ui,
                string.card_text_scroll_factor, string.video_grid_scale, string.time_format_24,
                string.time_format_12, string.time_format, string.app_corner_clock,
                string.player_corner_clock, string.player_corner_ending_time, string.channels_old_look,
                string.fullscreen_mode, string.pinned_channel_rows, string.playlists_rows,
                string.channels_filter, string.channel_search_bar, string.channels_auto_load,
                string.settings_ui_scale);
        if (section==drawable.settings_player) return labels(context,"resolution 4K 2160p HDR codec HDR10 VP9 AV1 audio track delay sync volume buffer autoplay speed skip seek D-pad buttons clock captions picture in picture PiP video format quality playback screensaver",
                string.settings_player, string.player_only_ui, string.player_ui_and_pause,
                string.player_only_pause, string.player_toggle_speed, string.player_ok_button_behavior,
                string.option_never, string.ui_hide_timeout_sec, string.player_ui_hide_behavior,
                string.player_seek_preview_none, string.player_seek_preview_single, string.player_seek_preview_carousel_slow,
                string.player_seek_preview_carousel_fast, string.player_seek_preview, string.video_speed,
                string.auto_frame_rate, string.action_sound_off, string.video_rotate,
                string.video_flip, string.open_chat, string.content_block_provider,
                string.seek_interval, string.share_link, string.action_video_info,
                string.action_debug_info, string.action_playback_queue, string.screen_dimming,
                string.action_video_zoom, string.action_channel, string.action_search,
                string.run_in_background, string.action_video_speed, string.action_subtitles,
                string.action_subscribe, string.action_like, string.action_dislike,
                string.action_playlist_add, string.action_play_pause, string.action_repeat_mode,
                string.action_next, string.action_previous, string.playback_settings,
                string.player_buttons, string.player_seek_regular, string.player_seek_confirmation_pause,
                string.player_seek_confirmation_play, string.player_seek_type, string.option_disabled,
                string.player_show_remaining_time, string.player_show_ending_time, string.player_pixel_ratio,
                string.app_double_back_exit, string.app_single_back_exit, string.player_exit_shortcut,
                string.live_edge, string.suggestions_horizontally_scrolled, string.dont_resize_video_to_fit_dialog,
                string.player_audio_focus, string.player_auto_volume, string.player_time_stretching,
                string.player_section_playlist, string.player_chapter_notification2, string.search_background_playback,
                string.player_loop_shorts, string.place_chat_left, string.place_comments_left,
                string.player_disable_suggestions, string.player_number_key_seek, string.remember_position_of_live_videos,
                string.remember_position_of_short_videos, string.player_speed_button_old_behavior, string.player_show_clock,
                string.player_show_quality_info, string.player_show_quality_info_bitrate, string.player_global_focus,
                string.player_ui_on_next, string.player_ui_animations, string.player_likes_count,
                string.player_show_tooltips, string.player_button_long_click, string.real_channel_icon,
                string.queue_respects_playback_mode, string.playback_notifications_fix, string.oculus_quest_fix,
                string.audio_sync_fix, string.ambilight_ratio_fix, string.unlock_high_bitrate_formats,
                string.unlock_high_bitrate_audio_formats, string.force_legacy_codecs, string.live_stream_fix,
                string.live_stream_fix_4k, string.disable_stream_buffer, string.unlock_all_formats,
                string.alt_presets_behavior, string.prefer_avc_over_vp9, string.amlogic_fix,
                string.tunneled_video_playback, string.disable_vsync, string.skip_codec_profile_check,
                string.force_sw_codec, string.sony_frame_drop_fix, string.amazon_frame_drop_fix,
                string.keep_finished_activities, string.disable_channels_service, string.hide_settings_section,
                string.fix_empty_subs_and_channels, string.player_tweaks);
        if (section==drawable.settings_afr) return labels(context,"AFR fps refresh rate resolution pause delay match modes",
                string.auto_frame_rate, string.auto_frame_rate_applying, string.frame_rate_correction,
                string.resolution_switch, string.double_refresh_rate, string.skip_24_rate,
                string.skip_shorts, string.auto_frame_rate_pause, string.option_never,
                string.auto_frame_rate_sec, string.auto_frame_rate_modes);
        if (section==drawable.settings_subtitles) return labels(context,"subtitle captions CC position colour color size style text background channel",
                string.subtitle_category_title, string.subtitle_style, string.subtitle_remember,
                string.subtitle_scale, string.subtitle_position);
        if (section==drawable.settings_search) return labels(context,"speech voice microphone recognizer keyboard typing suggestions history",
                string.dialog_search, string.speech_recognizer_system, string.speech_recognizer_external_1,
                string.speech_recognizer_external_2, string.speech_engine, string.typing_corrections,
                string.search_exit_shortcut, string.app_double_back_exit, string.disable_search_history, string.disable_popular_searches, string.clear_search_history,
                string.search_background_playback, string.instant_voice_search, string.focus_on_search_results,
                string.keyboard_auto_show, string.keyboard_fix);
        if (section==drawable.settings_block) return labels(context,"intro outro sponsorblock self promotion interaction credits music filler highlight skip mute segment markers server chapter",
                string.content_block_provider, string.enable, string.content_block_action_none,
                string.content_block_action_only_skip, string.content_block_action_toast, string.content_block_action_dialog,
                string.yourtube_mute, string.content_block_action_type, string.sponsor_color_markers,
                string.content_block_status, string.about_sponsorblock, string.paid_content_notification,
                string.skip_each_segment_once, string.content_block_alt_server);
        if (section==drawable.settings_dearrow) return labels(context,"clickbait images title translation thumbnail fallback",
                string.dearrow_provider, string.thumb_quality_default, string.thumb_quality_start,
                string.thumb_quality_middle, string.thumb_quality_end, string.dearrow_not_submitted_thumbs,
                string.card_unlocalized_titles, string.crowdsoursed_titles, string.crowdsourced_thumbnails,
                string.dearrow_status, string.about_dearrow, string.yourtube_title_source, string.yourtube_default_title);
        if (section==drawable.settings_backup) return labels(context,"restore local storage drive automatic cloud",
                string.app_backup_restore, string.app_restore, string.app_backup,
                string.auto_backup_category, string.dialog_account_none, string.once_a_day,
                string.once_a_week, string.once_a_month, string.device_specific_backup,
                string.dialog_add_account, string.local_backup, string.nothing_found);
        if (section==drawable.settings_about) return labels(context,"version app information credits manual updates",
                string.yourtube_origin, string.yourtube_manual_updates);
        return "";
    }
    private static String labels(Context context,String aliases,int... ids) {
        StringBuilder terms=new StringBuilder(aliases);
        for (int id:ids) terms.append(' ').append(context.getString(id));
        return terms.toString();
    }
}

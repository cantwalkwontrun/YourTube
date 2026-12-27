package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.Locale;
import com.liskovsoft.smartyoutubetv2.common.R.string;

/** Icons decorate labels only. Menu ordering, selection and stored keys stay independent. */
public final class MenuIcons {
    private MenuIcons(){}

    private static final int[][] ACTIONS={
        {R.drawable.yt_pref_list, string.action_playback_queue, string.open_playlist},
        {R.drawable.yt_pref_info, string.action_video_info},
        {R.drawable.yt_action_append, string.add_to_playback_queue, string.dialog_add_to_playlist},
        {R.drawable.yt_action_add, string.add_to_subscriptions_group, string.add_video_to_new_playlist, string.create_playlist, string.new_subscriptions_group},
        {R.drawable.yt_action_later, string.add_video_to_watch_later},
        {R.drawable.yt_action_refresh, string.check_for_updates, string.refresh_section, string.play_from_start},
        {R.drawable.yt_action_remove, string.clear_history, string.remove_from_history, string.remove_from_playback_queue, string.remove_from_subscriptions, string.remove_playlist},
        {R.drawable.yt_pref_user, string.dialog_account_list, string.settings_accounts, string.select_account_on_boot, string.multi_profiles},
        {R.drawable.yt_person_plus, string.dialog_add_account},
        {R.drawable.yt_person_minus, string.dialog_remove_account},
        {R.drawable.yt_pref_lock, string.protect_account_with_password},
        {R.drawable.yt_action_block, string.dialog_block_channel, string.not_interested, string.not_recommend_channel},
        {R.drawable.yt_action_check, string.dialog_unblock_channel},
        {R.drawable.yt_action_watch, string.mark_all_channels_watched, string.mark_as_watched, string.mark_channel_as_watched},
        {R.drawable.yt_action_down, string.move_section_down},
        {R.drawable.yt_action_up, string.move_section_up},
        {R.drawable.yt_pref_channels, string.open_channel, string.open_channel_uploads},
        {R.drawable.yt_pref_chat, string.open_comments},
        {R.drawable.yt_pref_history, string.pause_history, string.resume_history},
        {R.drawable.yt_action_pin, string.pin_channel, string.pin_playlist, string.unpin_from_sidebar, string.unpin_group_from_sidebar},
        {R.drawable.yt_action_next, string.play_next},
        {R.drawable.yt_pref_play, string.play_video, string.return_to_background_video},
        {R.drawable.yt_action_hide, string.play_video_incognito},
        {R.drawable.yt_action_move, string.playlist_order},
        {R.drawable.yt_action_edit, string.rename_group, string.rename_playlist, string.rename_section},
        {R.drawable.yt_action_save, string.save_playlist},
        {R.drawable.yt_action_bell, string.set_stream_reminder, string.unset_stream_reminder},
        {R.drawable.yt_person_plus, string.subscribe_to_channel, string.subscribe_unsubscribe_from_channel},
        {R.drawable.yt_person_minus, string.unsubscribe_from_channel},
        {R.drawable.yt_action_share, string.share_link, string.share_qr_link, string.share_embed_link},
    };

    public static void attach(TextView row,CharSequence label,int size,int gap){
        if(label instanceof android.text.Spanned && ((android.text.Spanned)label)
                .getSpans(0,label.length(),android.text.style.ImageSpan.class).length!=0)return;
        int id=resolve(row.getContext(),label);
        if(id==0)return;
        Drawable icon=androidx.core.content.ContextCompat.getDrawable(row.getContext(),id).mutate();
        icon.setBounds(0,0,size,size);
        icon.setTint(0xfff1f1f1);
        row.setCompoundDrawablesRelative(icon,null,null,null);
        row.setCompoundDrawablePadding(gap);
    }

    public static int resolve(Context context,CharSequence label){
        if(label==null)return 0;
        String raw=label.toString().trim();
        if(raw.equals("Mark as watched"))return R.drawable.yt_mark_watched;
        if(raw.isEmpty())return 0;
        int end=raw.indexOf('\n');
        String key=(end<0?raw:raw.substring(0,end)).split(" +\u00b7 +",2)[0].trim();
        if(key.endsWith("\u203a"))key=key.substring(0,key.length()-1).trim();
        String name=key.toLowerCase(Locale.ROOT);
        switch(name){
            case "sign in":case "sign in to youtube":return R.drawable.yt_person_plus;
            case "sign out":return R.drawable.yt_person_minus;
            case "account settings":case "switch account":case "profile":return R.drawable.yt_pref_user;
            case "downloads":case "download quality":return R.drawable.yt_pref_download;
            case "subscriptions":return R.drawable.yt_pref_channels;
            case "history":case "watch history":return R.drawable.yt_pref_history;
            case "previous videos":return R.drawable.yt_action_up;
            case "more videos":return R.drawable.yt_action_down;
            case "home filters":return R.drawable.yt_pref_filter;
            case "live chat":case "comments":return R.drawable.yt_pref_chat;
            case "live chat - close":return R.drawable.yt_action_close;
            case "live chat disconnected - retry":return R.drawable.yt_action_refresh;
            case "back to video details":return R.drawable.yt_action_back;
            case "captions":case "closed captions":return R.drawable.yt_cc;
            case "voice search":return R.drawable.yt_pref_mic;
            case "search":return R.drawable.yt_pref_search;
            case "remote":return R.drawable.yt_pref_cast;
            case "unlock account":return R.drawable.yt_pref_lock;
            case "choose a channel":case "channel profiles and statistics":return R.drawable.yt_pref_channels;
            case "contributor account":case "this channel":return R.drawable.yt_pref_user;
            case "view contribution statistics":return R.drawable.yt_pref_info;
            case "link private id":case "replace private id":return R.drawable.yt_action_link;
            case "previous step":return R.drawable.yt_action_back;
            case "like":case "remove like":return R.drawable.yt_watch_like;
            case "dislike":case "remove dislike":return R.drawable.yt_watch_dislike;
            case "loop queue":case "turn off loop":return R.drawable.yt_loop;
            case "shuffle upcoming videos":return R.drawable.yt_shuffle;
            case "hide comment":return R.drawable.yt_action_hide;
            case "upvote":return R.drawable.yt_action_up;
            case "downvote / withdraw my own":return R.drawable.yt_action_down;
            case "undo vote":case "undo movement":return R.drawable.yt_action_undo;
            case "redo movement":case "use default":return R.drawable.yt_action_refresh;
            case "start of video":case "end of video":case "enter exact time":return R.drawable.yt_pref_progress;
            case "suggest a different category":case "marker only":return R.drawable.yt_action_edit;
            case "sponsorblock settings":case "behaviour":return R.drawable.yt_settings;
            case "load more videos":return R.drawable.yt_action_more;
            case "change filters":case "ignore shorter than":return R.drawable.yt_pref_filter;
            case "repeat skips":return R.drawable.yt_action_refresh;
            case "play next":case "jump to end":return R.drawable.yt_action_next;
            case "add to end":case "add to playlist":case "add to queue":case "add to playback queue":
            case "add/remove from playlist":return R.drawable.yt_action_append;
            case "select downloads":return R.drawable.yt_action_check;
            case "refresh offline sponsorblock segments":return R.drawable.yt_sponsor;
            case "save to watch later":case "watch later":case "add to watch later":return R.drawable.yt_action_later;
            case "filter by upload age":case "filter channel uploads":case "channel rule":return R.drawable.yt_pref_filter;
            case "go to channel":case "open channel":case "open channel uploads":return R.drawable.yt_pref_channels;
            case "sponsorblock for this channel":case "sponsorblock channel profile":
            case "skip actions and repeats":case "segments and chapters":return R.drawable.yt_sponsor;
            case "reveal original":case "compare dearrow":return R.drawable.yt_action_compare;
            case "playlists":case "manage queue":case "playback queue":case "open playlist":return R.drawable.yt_pref_list;
            case "more video options":case "video options":case "more options":return R.drawable.yt_action_more;
            case "video description":case "video info":return R.drawable.yt_pref_info;
            case "move up":case "move section up":return R.drawable.yt_action_up;
            case "move down":case "move section down":return R.drawable.yt_action_down;
            case "move to bottom":return R.drawable.yt_action_down;
            case "move to top":return R.drawable.yt_action_top;
            case "move":case "playlist order":return R.drawable.yt_action_move;
            case "choose submenu":return R.drawable.yt_action_folder;
            case "back":case "back to sponsorblock":return R.drawable.yt_action_back;
            case "copy comment":case "copy link":return R.drawable.yt_action_copy;
            case "hide":case "hide all uploads":case "play incognito":return R.drawable.yt_action_hide;
            case "show":case "show original":return R.drawable.yt_pref_eye;
            case "not interested":case "don't recommend channel":case "block channel":
            case "disable rule":case "ignore":return R.drawable.yt_action_block;
            case "disconnect device":case "forget link":case "turn off":return R.drawable.yt_action_disconnect;
            case "youtube app only":case "manage remote":return R.drawable.yt_pref_cast;
            case "show qr and tv code":case "scan tv qr code":case "youtube tv code":case "link with tv code":return R.drawable.yt_action_castcode;
            case "bluetooth":case "bluetooth settings":case "enable link":return R.drawable.yt_pref_bluetooth;
            case "wi-fi":case "nearby link":case "link over wi-fi":case "update wi-fi link":return R.drawable.yt_pref_cast;
            case "sync home filters":case "stop syncing filters":case "allow sync":case "merge channel rules":case "replace channel rules":return R.drawable.yt_pref_exchange;
            case "report":return R.drawable.yt_action_report;
            case "new playlist":case "create":return R.drawable.yt_action_add;
            case "new private playlist":return R.drawable.yt_pref_lock;
            case "save to playlist":case "save video":case "save":return R.drawable.yt_action_save;
            case "cancel":case "close":return R.drawable.yt_action_close;
            case "confirm":case "apply":case "enable rule":case "done":case "ok":return R.drawable.yt_action_check;
            case "no upload limit":return R.drawable.yt_pref_calendar;
            case "mute":case "audio track":case "volume":return R.drawable.yt_pref_volume;
            case "video quality":return R.drawable.yt_pref_display;
            case "playback settings":case "settings":return R.drawable.yt_settings;
            case "play":case "resume":return R.drawable.yt_pref_play;
            case "play from start":return R.drawable.yt_action_refresh;
            case "vote":case "vote or correct category":return R.drawable.yt_action_check;
            case "undo":case "undo last skip":return R.drawable.yt_action_undo;
            case "download":case "downloaded":return R.drawable.yt_pref_download;
            case "pairing options":case "yourtube remote":case "link a tv":case "manage tv":case "watch on tv":
            case "cast only":case "cast options":return R.drawable.yt_pref_cast;
        }
        if(context!=null){
            for(int[] group:ACTIONS){
                for(int i=1;i<group.length;i++){
                    if(key.contentEquals(context.getText(group[i])))return group[0];
                }
            }
        }
        if(name.startsWith("cast to "))return R.drawable.yt_pref_cast;
        if(name.startsWith("share"))return R.drawable.yt_action_share;
        if(name.startsWith("remove") || name.startsWith("delete ") || name.startsWith("clear ") || name.equals("forget"))return R.drawable.yt_action_remove;
        if(name.startsWith("refresh") || name.startsWith("retry") || name.startsWith("reset "))return R.drawable.yt_action_refresh;
        if(name.startsWith("play offline") || name.startsWith("play from "))return R.drawable.yt_pref_play;
        if(name.startsWith("mark ") && name.contains("watched"))return R.drawable.yt_action_watch;
        if(name.startsWith("rename ") || name.startsWith("edit ") || name.startsWith("submit "))return R.drawable.yt_action_edit;
        if(name.startsWith("subscribe"))return R.drawable.yt_person_plus;
        if(name.startsWith("unsubscribe"))return R.drawable.yt_person_minus;
        if(name.startsWith("save "))return R.drawable.yt_action_save;
        if(name.startsWith("add ") && name.endsWith("sidebar"))return R.drawable.yt_action_pin;
        if(name.startsWith("add ") || name.startsWith("create "))return R.drawable.yt_action_add;
        if(name.startsWith("last ") || name.contains("reminder"))return R.drawable.yt_pref_calendar;
        if(raw.endsWith("\u203a"))return R.drawable.yt_action_folder;
        return 0;
    }
}

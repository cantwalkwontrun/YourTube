package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.util.*;

final class PhoneSettingIndex {
    private final Map<String,String> entries=new LinkedHashMap<>();
    void add(String section,String hint){
        String labels="";
        switch(section){
            case "Touch controls and miniplayer": labels="Picture-in-picture on Home|PiP|Previous button|Pause on return to Home|Show miniplayer|Full screen gestures|Swipe|Brightness|Hold to seek|Volume|Double tap to seek|Seek interval|Mirror video|Compact controls|Timeline marker";break;
            case "Appearance and accessibility": labels="Compact feed|Larger text|High contrast|Reduce motion|Show watch progress";break;
            case "Search and voice":labels="Voice search|Show keyboard automatically|Typing suggestions|Save search history";break;
            case "Playlist and autoplay":labels="Playback and repeat mode|Respect playback mode for playlist|Skip Shorts during playback|Clear upcoming videos|Save upcoming videos|Restore saved playlist|Remove saved playlist";break;
            case "Home filters":labels="Hide watched|Count as watched|Only unwatched|Hide Shorts|Hide live|Hide upcoming|Minimum views|Members only|Paid content|Featured|Mixes|Films";break;
            case "Channel rules":labels="Upload age|Hide a channel";break;
            case "Comments and live chat":labels="Compact comments|Open live chat automatically|Discussion button";break;
            case "Bottom navigation":labels="Shorts|Trending|Profile|Tabs";break;
            case "SponsorBlock":labels="Thumbnail labels|Sponsor badges|Self-promotion|Highlight marker|Intro|Endcards|Credits|Interaction reminder|Non-music|Hook|Filler|Preview|Recap|Enable SponsorBlock|Skip only once|Timeline markers|Minimum length|Channel profiles|Contributor account|Alternative server|Paid content notification|Service status|Mute|Ask first|Highlight|Chapters|Exclusive Access|Advanced skip rules|Presets|Drafts|Category colours|Backup|Reset|Downvotes|Report skip counts|Compatibility|Auto jump";break;
            case "Player, quality and audio":labels="Video presets|Audio language|Sleep timer|Volume|Zoom|Buffer";break;
            case "Accounts and sign-in":labels="Account password|Switch account";break;
            case "Reset settings":labels="Reset all settings|Reset this page|Restore defaults";break;
            case "Nearby link":labels="Watch on TV|TV remote|Link a TV|Pair a device|Manage TV|Wi-Fi|WiFi|Scan TV QR code|Scan QR code|Link with TV code|Local network|Bluetooth|Casting|Sync|Volume buttons|Repeat while held";break;
        }
        entries.put(section,section+"|"+labels+"|"+hint);
    }
    private static String normal(String s){
        return s.toLowerCase(Locale.ROOT).replace('-',' ').trim();
    }
    boolean matches(String section,String query){
        String entry=entries.get(section);
        if(entry==null)return false;
        String words=normal(entry);
        for(String term:normal(query).split("\\s+"))if(!words.contains(term))return false;
        return true;
    }
    List<String> complete(String query){
        String prefix=normal(query);
        Set<String> found=new LinkedHashSet<>();
        if(!prefix.isEmpty())for(String entry:entries.values()){
            String[] parts=entry.split("\\|");
            for(int i=0;i<parts.length-1;i++){
                String candidate=normal(parts[i]);
                if(candidate.startsWith(prefix) && !candidate.equals(prefix))found.add(parts[i]);
                if(found.size()==3)return new ArrayList<>(found);
            }
        }
        return new ArrayList<>(found);
    }
}

package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions;
import java.util.*;

/** Maps mobile settings search terms to the sections that own their controls. */
final class PhoneSettingIndex {
    private final Map<String,String> entries=new LinkedHashMap<>();
    private final Set<String> titles=new LinkedHashSet<>(),options=new LinkedHashSet<>();
    void add(String section,String hint){
        String labels="";
        switch(section){
            case "Touch controls and miniplayer":
                labels="Picture-in-picture on Home|PiP|Previous button|Pause on return to Home|Show miniplayer|Full screen gestures|Swipe|Brightness|Hold to seek|Volume|Double tap to seek|Seek interval|Mirror video|Compact controls|Timeline marker"
                        +"|Timeline markers|Double-tap interval|Swap swipe controls|Keep tapping to seek further|Reset full screen gestures";
                break;
            case "Appearance and accessibility": labels="Compact feed|Larger text|High contrast|Reduce motion|Show watch progress";break;
            case "Search and voice":labels="Voice search|Show keyboard automatically|Typing suggestions|Save search history";break;
            case "Playlist and autoplay":labels="Playback and repeat mode|Respect playback mode for playlist|Skip Shorts during playback|Clear upcoming videos on phone|Save upcoming videos to this profile|Restore saved playlist|Remove saved playlist";break;
            case "Home filters":
                labels="Hide watched|Count as watched|Only unwatched|Hide Shorts|Hide live|Hide upcoming|Minimum views|Members only|Paid content|Featured|Mixes|Films";
                for(HomeFilters.Rule rule:HomeFilters.Rule.values())labels+="|"+rule.title;
                break;
            case "Channel rules":labels="Upload age|Hide a channel";break;
            case "Comments and live chat":labels="Compact comments|Open live chat automatically|Discussion button";break;
            case "Bottom navigation":labels="Shorts|Trending|Profile|Tabs";break;
            case "Video menu":labels="Play next|Add to queue|Save to playlist|Channel rule|Filter by upload age|Download|SponsorBlock channel profile|Share|Go to channel|Compare DeArrow|Choose submenu";break;
            case "SponsorBlock":
                labels="Thumbnail labels|Sponsor badges|Self-promotion|Highlight marker|Intro|Endcards|Credits|Interaction reminder|Non-music|Hook|Filler|Preview|Recap|Enable SponsorBlock|Skip only once|Timeline markers|Minimum length|Channel profiles|Contributor account|Alternative server|Paid content notification|Service status|Mute|Ask first|Highlight|Chapters|Exclusive Access|Advanced skip rules|Presets|Drafts|Category colours|Backup|Reset|Downvotes|Report skip counts|Compatibility|Auto jump";
                for(String label:SponsorOptions.LABELS)labels+="|"+label;
                break;
            case "DeArrow":labels="Video title source|Use original video titles|YouTube default|Crowdsourced titles|Crowdsourced thumbnails|Thumbnail source";break;
            case "Captions":labels="Subtitles|Subtitle style|Subtitle scale|Subtitle bottom shift|Enable subtitles only on the current channel";break;
            case "Player, quality and audio":labels="Video presets|Audio language|Sleep timer|Volume|Zoom|Buffer|Video speed|Seek interval|Pixel aspect ratio|Live stream fix";break;
            case "History, network and background play":
                labels="Network settings|DNS|Google DNS|IPv4|Preferred DNS|Use Web Proxy|Enable Conscrypt|Network engine|Cronet|OkHttp"
                        +"|Disable automatic network error fixing|Enable history|Disable history|Background playback|Only audio|Picture in picture";
                break;
            case "Accounts and sign-in":labels="Account password|Switch account";break;
            case "Reset settings":labels="Reset all settings|Reset this page|Restore defaults";break;
            case "Nearby link":
                labels="Watch on TV|TV remote|Link a TV|Pair a device|Connect devices|Pairing options|Manage TV|Wi-Fi|WiFi|Scan TV QR code|Scan QR code|Link with TV code|Local network|Bluetooth|Casting|Sync|Volume buttons|Repeat while held"
                        +"|Control TV volume with phone buttons|Sync Home filters|Stop syncing filters|Forget link|Retry";
                break;
            case "Downloads":labels="Download quality|Mobile data and metered Wi-Fi|WiFi|Manage downloads";break;
            case "Backup and sync":
                labels="Pair a device|Paired devices|Show QR code|Scan QR code|Choose what to sync|Automatic sync|Send settings|Receive settings|Sync changes|Forget device"
                        +"|Back up now|Restore settings|Backup location|Scheduled backups|Daily|Weekly|Choose a folder|Create a backup file|Use an existing backup file|SMB or NAS|WebDAV|Nextcloud";
                for(String label:SyncPlan.LABELS)labels+="|"+label;
                break;
            case "Import and export":labels="Export Master Suite channel rules|Merge channel rules|Replace channel rules|Export Home preferences|Restore Home preferences";break;
            case "App updates":labels="Check for updates|Download update|Verify online and install|Daily checks on unmetered networks";break;
        }
        // Keep legacy keys searchable, but only suggest titles actually shown in Settings.
        String title=MobileSettingsPages.title(section);
        titles.add(title);
        if(!labels.isEmpty())Collections.addAll(options,labels.split("\\|"));
        entries.put(section,normal(title+"|"+section+"|"+labels+"|"+hint));
    }
    private static String normal(String s){
        return s.toLowerCase(Locale.ROOT).replace('-',' ').trim();
    }
    boolean matches(String section,String query){
        String words=entries.get(section);
        if(words==null)return false;
        for(String term:normal(query).split("\\s+"))if(!words.contains(term))return false;
        return true;
    }
    List<String> complete(String query){
        String prefix=normal(query);
        Set<String> found=new LinkedHashSet<>();
        if(!prefix.isEmpty())for(Set<String> group:Arrays.asList(titles,options)){
            for(String label:group){
                String candidate=normal(label);
                if(candidate.startsWith(prefix) && !candidate.equals(prefix))found.add(label);
                if(found.size()==3)return new ArrayList<>(found);
            }
        }
        return new ArrayList<>(found);
    }
}

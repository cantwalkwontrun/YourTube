package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneSettingIndexTest {
    @Test public void narrowsWithTyping(){
        PhoneSettingIndex index=new PhoneSettingIndex();
        String section="Touch controls and miniplayer";
        index.add(section,"Double tap");
        index.add("Home filters","Watched percentage");
        for(String q:new String[]{"p","pi","pic","picture in","picture-in-picture","PiP","previous","pause return"})
            assertTrue(q,index.matches(section,q));
        assertFalse(index.matches("Home filters","pic"));
        assertTrue(index.complete("pic").contains("Picture-in-picture on Home"));
        assertTrue(index.complete("").isEmpty());
        assertTrue(index.matches(section,index.complete("pic").get(0)));
    }

    @Test public void suggestionsFollowVisiblePageTitlesAndStillMatchOldKeys(){
        PhoneSettingIndex index=new PhoneSettingIndex();
        for(String[] group:MobileSettingsPages.GROUPS){
            for(int i=1;i<group.length;i++)index.add(group[i],"");
        }
        for(String[] row:new String[][]{
                {"Touch controls and miniplayer","Gestures and miniplayer"},
                {"Playlist and autoplay","Queue and autoplay"},
                {"Player, quality and audio","Video quality and audio"},
                {"Nearby link","Watch on TV"}}){
            assertTrue(index.matches(row[0],row[0]));
            assertTrue(index.matches(row[0],row[1]));
            assertTrue(index.complete(row[1].substring(0,5)).contains(row[1]));
            assertFalse(index.complete(row[0].substring(0,5)).contains(row[0]));
        }
        assertTrue(index.complete("video").contains("Video quality and audio"));
    }

    @Test public void remoteSetupIsDiscoverableByTask(){
        PhoneSettingIndex index=new PhoneSettingIndex();
        index.add("Nearby link","Control volume");
        for(String query:new String[]{"tv remote","pair tv","link device","pairing code","connect devices","watch on tv","Bluetooth","casting","Wi-Fi","wifi","local network","tv code","scan QR code"})
            assertTrue(query,index.matches("Nearby link",query));
    }

    @Test public void allHomeFilterSwitchesAreSearchableByTheirDisplayedNames(){
        PhoneSettingIndex index=new PhoneSettingIndex();
        index.add("Home filters","Watched percentage, Shorts, live, films, views, mixes and members only");
        for(HomeFilters.Rule rule:HomeFilters.Rule.values())
            assertTrue(rule.title,index.matches("Home filters",rule.title));
        assertTrue(index.matches("Home filters","auto dubbed"));
        assertTrue(index.complete("hide pod").contains("Hide podcasts"));
    }

    @Test public void nestedSettingsAreDiscoverableWithoutGuessingTheSection(){
        PhoneSettingIndex index=new PhoneSettingIndex();
        String[][] queries={
            {"Nearby link","Forget link","Sync Home filters","Control TV volume with phone buttons"},
            {"Backup and sync","Scan QR code","Automatic sync","Restore settings","Back up now","WebDAV","Scheduled backups","sync watch progress","sync upcoming queue"},
            {"Import and export","Merge channel rules","Restore Home preferences"},
            {"Downloads","Manage downloads","metered wifi"},
            {"App updates","Daily checks on unmetered networks"},
            {"History, network and background play","Use Web Proxy","Conscrypt","Background playback","Disable history"},
            {"Video menu","Choose submenu","Add to queue"},
            {"Playlist and autoplay","Save upcoming videos to this profile","Clear upcoming videos on phone"},
            {"Touch controls and miniplayer","Swap swipe controls","Keep tapping to seek further","Timeline markers"},
            {"Captions","Subtitles","Subtitle bottom shift"},
            {"Player, quality and audio","Pixel aspect ratio","Live stream fix"},
            {"SponsorBlock","Creator chapters","Current segment beside time"},
            {"DeArrow","Video title source","Use original video titles"}
        };
        for(String[] row:queries){
            index.add(row[0],"");
            for(int i=1;i<row.length;i++)assertTrue(row[i],index.matches(row[0],row[i]));
        }
        assertFalse(index.matches("Nearby link","Scheduled backups"));
        assertFalse(index.matches("Backup and sync","Link with TV code"));
        assertTrue(index.complete("nextcl").contains("Nextcloud"));
        assertTrue(index.complete("manage down").contains("Manage downloads"));
    }

    @Test public void findsNetworkSettingsByOptionName(){
        PhoneSettingIndex index=new PhoneSettingIndex();
        String section="History, network and background play";
        index.add(section,"");
        for(String query:new String[]{"DNS","Google DNS","IPv4"})assertTrue(query,index.matches(section,query));
    }
}

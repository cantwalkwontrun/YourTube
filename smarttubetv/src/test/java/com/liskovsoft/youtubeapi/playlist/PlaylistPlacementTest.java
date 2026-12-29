package com.liskovsoft.youtubeapi.playlist;

import android.app.Application;
import org.json.JSONException;
import org.json.JSONObject;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.youtubeapi.common.helpers.PostDataHelper;
import com.liskovsoft.youtubeapi.playlist.impl.YouTubePlaylistInfo;
import com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class, shadows=PlaylistPlacementTest.Queries.class)
public class PlaylistPlacementTest {
    @Implements(PostDataHelper.class)
    public static class Queries {
        @Implementation public static String createQueryTV(String fields) { return "{"+fields+"}"; }
        @Implementation public static String createQueryWeb(String fields) { return "{"+fields+"}"; }
    }

    private final List<String> actions=new ArrayList<>();
    private boolean present, changed, switchOnRead, missing, unknownMembership;
    private PlaylistServiceWrapper service;

    @Before public void setUp(){
        GlobalPreferences.instance(RuntimeEnvironment.getApplication());
        service=new PlaylistServiceWrapper(){
            @Override boolean containsForAccount(Map<String,String> headers,String id,String video){
                if (unknownMembership) throw new IllegalStateException("No membership data");
                return present;
            }

            @Override String findEntryId(Map<String,String> headers,String id,String video,Runnable check){
                check.run();
                if(switchOnRead)changed=true;
                if(missing)throw new IllegalStateException("No entry");
                return "row";
            }

            @Override void editForAccount(Map<String,String> headers,String query){
                try {
                    actions.add(new JSONObject(query).getJSONArray("actions").getJSONObject(0).getString("action"));
                }catch(JSONException error){
                    throw new AssertionError(error);
                }
            }
        };
    }

    private void edit(String playlist,boolean add){
        service.write(Collections.emptyMap(),playlist,"abcdefghijk",add,MediaServicePrefs.INSTANCE.getGeneration(),()->{
            if(changed)throw new IllegalStateException("Account changed");
        });
    }

    @Test public void secondSaveMovesDespiteDelayedMembershipAndDoesNotAffectOtherLists(){
        edit("WL",true);
        edit("WL",true);
        edit("PLsecond",true);
        edit("WL",false);
        present=true;
        edit("WL",true);
        assertEquals(java.util.Arrays.asList("ACTION_ADD_VIDEO","ACTION_MOVE_VIDEO_BEFORE","ACTION_ADD_VIDEO",
                "ACTION_REMOVE_VIDEO_BY_VIDEO_ID","ACTION_ADD_VIDEO"),actions);
    }

    @Test public void membershipFromAnotherDeviceMovesTheExistingEntry(){
        present=true;
        edit("PLexisting",true);
        assertEquals(Collections.singletonList("ACTION_MOVE_VIDEO_BEFORE"),actions);
    }

    @Test public void unknownCachedMembershipRequiresAccountLookupBeforeAdding() throws Exception {
        YouTubePlaylistInfo unknown = new YouTubePlaylistInfo() {
            @Override public String getPlaylistId() { return "WL"; }
        };
        java.lang.reflect.Method merge = PlaylistServiceWrapper.class.getDeclaredMethod(
                "getCachedPlaylistInfo", List.class, String.class);
        merge.setAccessible(true);
        merge.invoke(service, Collections.singletonList(unknown), "abcdefghijk");
        present = true;
        edit("WL", true);
        assertEquals(Collections.singletonList("ACTION_MOVE_VIDEO_BEFORE"), actions);
    }

    @Test public void accountChangeDuringLookupSendsNoWrite(){
        present=true;
        switchOnRead=true;
        try{edit("WL",true);fail("Expected account change");}
        catch(PlaylistService.MoveFailed expected){assertTrue(actions.isEmpty());}
    }

    @Test public void unresolvedMembershipCannotBeRecoveredAsALostEditReply() {
        unknownMembership = true;
        try { edit("WL", true); fail("Expected membership lookup failure"); }
        catch (PlaylistService.PlacementFailed expected) { assertTrue(actions.isEmpty()); }
    }

    @Test public void unresolvedEntryDoesNotFallBackToDeletingOrAdding(){
        present=true;
        missing=true;
        try{edit("WL",true);fail("Expected lookup failure");}
        catch(PlaylistService.MoveFailed expected){assertTrue(actions.isEmpty());}
    }
}

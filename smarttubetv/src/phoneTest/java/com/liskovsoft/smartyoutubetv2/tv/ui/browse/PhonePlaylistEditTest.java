package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class PhonePlaylistEditTest {
    private static final String ID="PL0123456789abcdef0123456789abcdef";

    @Test public void likedVideosRemovesOnlyAConfirmedLikeForThisAccountAndVideo(){
        ClassLoader loader=getClass().getClassLoader();
        String id="abcdefghijk";
        MediaItem item=(MediaItem)Proxy.newProxyInstance(loader,new Class[]{MediaItem.class},(p,m,args)->id);
        String[] current={id};
        int[] state={MediaItemMetadata.LIKE_STATUS_LIKE}, writes={0};
        MediaItemMetadata metadata=(MediaItemMetadata)Proxy.newProxyInstance(loader,new Class[]{MediaItemMetadata.class},
                (p,m,args)->m.getName().equals("getVideoId")?current[0]:state[0]);
        MediaItemService api=(MediaItemService)Proxy.newProxyInstance(loader,new Class[]{MediaItemService.class},(p,m,args)->{
            if(m.getName().equals("getMetadataObserve")){
                assertEquals(id,args[0]);
                return io.reactivex.Observable.just(metadata);
            }
            assertEquals("removeLikeObserve",m.getName());
            assertSame(item,args[0]);
            writes[0]++;
            return io.reactivex.Observable.empty();
        });
        PhonePlaylistEdit.removeLike(api,item,()->false).test().assertError(IllegalStateException.class);
        current[0]="other";
        PhonePlaylistEdit.removeLike(api,item,()->true).test().assertError(IllegalStateException.class);
        current[0]=id;
        state[0]=MediaItemMetadata.LIKE_STATUS_DISLIKE;
        PhonePlaylistEdit.removeLike(api,item,()->true).test().assertError(IllegalStateException.class);
        assertEquals(0,writes[0]);
        state[0]=MediaItemMetadata.LIKE_STATUS_LIKE;
        PhonePlaylistEdit.removeLike(api,item,()->true).test().assertComplete().assertNoErrors();
        assertEquals(1,writes[0]);
    }

    private PlaylistInfo row(String id,boolean selected){
        return new PlaylistInfo(){
            public String getPlaylistId(){return id;}
            public String getTitle(){return "Same title";}
            public boolean isSelected(){return selected;}
            public int getSize(){return 1;}
            public int getCurrentIndex(){return 0;}
        };
    }

    @Test public void rejectsBuiltInsMixesAndLocalIdsEvenIfSelected(){
        for(String id:new String[]{null,"","WL","LL","LM","RD"+ID,"UU"+ID,"PL0123456789","VL"+ID}){
            assertFalse(PlaylistSave.ordinaryPlaylist(id));
            assertNull(PlaylistSave.writable(id,Collections.singletonList(row(id,true))));
        }
    }

    @Test public void exactRemoteMembershipRequired(){
        PlaylistInfo other=row(ID.replace('0','1'),true);
        PlaylistInfo target=row(ID,true);
        assertNull(PlaylistSave.writable(ID,null));
        assertNull(PlaylistSave.writable(ID,Arrays.asList(other,null,row(ID,false))));
        assertSame(target,PlaylistSave.writable(ID,Arrays.asList(other,target)));
    }

    private Account account(String key){
        return (Account)Proxy.newProxyInstance(Account.class.getClassLoader(),
                new Class[]{Account.class},(p,m,args)->{
                    if(m.getName().equals("getProfileKey"))return key;
                    if(m.getName().equals("isEmpty"))return key==null;
                    throw new AssertionError(m);
                });
    }

    @Test public void accountMetadataRefreshKeepsCurrentEditorUsable(){
        assertTrue(PhonePlaylistEdit.sameSession(account("owner"),account("owner"),5,5,false,true));
        assertFalse(PhonePlaylistEdit.sameSession(account("owner"),account("owner"),5,7,false,true));
        Account guest=account(null);
        assertFalse(PhonePlaylistEdit.sameSession(guest,guest,5,5,false,true));
    }

    @Test public void switchBackGuestAndChildModeInvalidateOpenEditor(){
        Account owner=account("owner");
        assertFalse(PhonePlaylistEdit.sameSession(owner,owner,5,5,false,false));
        assertTrue(PhonePlaylistEdit.sameSession(owner,owner,5,5,false,true));
        assertFalse(PhonePlaylistEdit.sameSession(owner,account("other"),5,5,false,true));
        assertFalse(PhonePlaylistEdit.sameSession(owner,owner,5,7,false,true));
        assertFalse(PhonePlaylistEdit.sameSession(null,null,5,5,false,true));
        assertFalse(PhonePlaylistEdit.sameSession(owner,owner,5,5,true,true));
    }
}

package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class PhonePlaylistEditTest {
    private static final String ID="PL0123456789abcdef0123456789abcdef";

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
            assertFalse(PhonePlaylistEdit.candidate(id));
            assertNull(PhonePlaylistEdit.writable(id,Collections.singletonList(row(id,true))));
        }
    }

    @Test public void exactRemoteMembershipRequired(){
        PlaylistInfo other=row(ID.replace('0','1'),true);
        PlaylistInfo target=row(ID,true);
        assertNull(PhonePlaylistEdit.writable(ID,null));
        assertNull(PhonePlaylistEdit.writable(ID,Arrays.asList(other,null,row(ID,false))));
        assertSame(target,PhonePlaylistEdit.writable(ID,Arrays.asList(other,target)));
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

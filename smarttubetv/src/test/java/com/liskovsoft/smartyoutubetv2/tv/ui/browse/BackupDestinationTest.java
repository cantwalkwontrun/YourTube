package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.content.ContentResolver;
import android.provider.DocumentsContract;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Implementation;
import androidx.work.NetworkType;
import org.robolectric.shadows.ShadowContentResolver;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class BackupDestinationTest {
    private static byte[] document(String profile,long time)throws Exception{
        JSONObject data=SyncPlan.decode(null,profile);
        data.getJSONObject("settings").put("playback",new JSONObject().put("loopShorts",true));
        return data.put("updated",time).toString().getBytes(StandardCharsets.UTF_8);
    }

    @Test public void localReadBackAcrossInstancesAndStaleWriter()throws Exception{
        Context context=RuntimeEnvironment.getApplication();
        BackupDestination a=new BackupDestination(context,"guest");
        BackupDestination b=new BackupDestination(context,null);
        assertFalse(a.configured());
        assertNull(a.read());
        assertNull(b.read());
        byte[] settings=document("guest",1L);
        a.write(settings);
        assertArrayEquals(settings,new BackupDestination(context,"guest").read());
        try{b.write(document("guest",2L));fail("Stale write");}catch(IOException expected){}
        assertNull(new BackupDestination(context,"other").read());
        assertArrayEquals(settings,b.read());
        b.write(document("guest",3L));
        assertArrayEquals(document("guest",3L),a.read());
    }

    @Test public void rejectDifferentProfileEvenAtEmptyDestination()throws Exception{
        BackupDestination a=new BackupDestination(RuntimeEnvironment.getApplication(),"accountA");
        assertNull(a.read());
        try{a.write(document("accountB",1L));fail("Wrong profile");}catch(org.json.JSONException expected){}
        assertNull(a.read());
    }

    @Test public void refusePartialOversizedAndUntrustedInputs()throws Exception{
        try{BackupDestination.bounded(new ByteArrayInputStream(new byte[4194305]));fail();}catch(IOException expected){}
        try{BackupDestination.bounded(null);fail();}catch(IOException expected){}
        try{new BackupDestination(RuntimeEnvironment.getApplication(),"../another");fail();}catch(IllegalArgumentException expected){}
    }

    @Test public void webDavOnlyUsesCleanHttpsFolders()throws Exception{
        assertEquals("https://example.test/dav/home/",BackupDestinationDav.folder("https://example.test/dav/home"));
        for(String invalid:new String[]{"http://example.test/","https://user:pass@example.test","file:///tmp",
                "https://example.test/?token=123","https://example.test/#hash","https://example.test:66000"}){
            try{BackupDestinationDav.folder(invalid);fail(invalid);}catch(IOException expected){}
        }
    }

    @Test public void scheduledBackupsWaitForNetworkOnlyForWebDav(){
        Context ctx=RuntimeEnvironment.getApplication();
        for(String kind:new String[]{"local","webdav","tree","document"}){
            ctx.getSharedPreferences("backup_location_guest",Context.MODE_PRIVATE).edit()
                .putString("revision","r1").putString("kind",kind).apply();
            BackupDestination dst=new BackupDestination(ctx,"guest");
            assertEquals(kind,"webdav".equals(kind)?NetworkType.CONNECTED:NetworkType.NOT_REQUIRED,
                    SettingsBackupWorker.constraints(dst).getRequiredNetworkType());
        }
    }

    // Robolectric 4.6.1 only routes the single-argument overload to its stream suppliers.
    @Implements(ContentResolver.class)
    public static class StreamResolver extends ShadowContentResolver {
        @Implementation protected OutputStream openOutputStream(Uri uri,String mode){
            assertEquals("wt",mode);
            return super.openOutputStream(uri);
        }
    }

    private static final class SwappingFolder extends ContentProvider {
        final ByteArrayOutputStream first=new ByteArrayOutputStream();
        final ByteArrayOutputStream replacement=new ByteArrayOutputStream();
        final int swapAt;
        int lists;
        boolean wroteReplacement;
        SwappingFolder(Context ctx,Uri root,int swapAt)throws Exception{
            this.swapAt=swapAt;
            first.write(document("guest",1L));
            // On the second listing use identical bytes under a different document ID.
            replacement.write(swapAt==2?document("guest",1L):document("other",2L));
            ShadowContentResolver streams=org.robolectric.Shadows.shadowOf(ctx.getContentResolver());
            register(streams,DocumentsContract.buildDocumentUriUsingTree(root,"a"),first);
            register(streams,DocumentsContract.buildDocumentUriUsingTree(root,"b"),replacement);
        }
        private void register(ShadowContentResolver streams,Uri uri,ByteArrayOutputStream file){
            streams.registerInputStreamSupplier(uri,()->new ByteArrayInputStream(file.toByteArray()));
            streams.registerOutputStreamSupplier(uri,()->{
                if(file==replacement)wroteReplacement=true;
                file.reset();
                return file;
            });
        }
        @Override public boolean onCreate(){return true;}
        @Override public String getType(Uri uri){return "application/json";}
        @Override public Uri insert(Uri uri,ContentValues v){throw new AssertionError();}
        @Override public int update(Uri uri,ContentValues v,String where,String[] args){throw new AssertionError();}
        @Override public int delete(Uri uri,String where,String[] args){throw new AssertionError();}
        @Override public Cursor query(Uri uri,String[] columns,String where,String[] args,String order){
            MatrixCursor cursor=new MatrixCursor(columns);
            ++lists;
            cursor.addRow(new Object[]{swapAt>0 && lists>=swapAt?"b":"a","YourTube-guest.json"});
            return cursor;
        }
    }

    @Test @Config(shadows=StreamResolver.class)
    public void onlyWriteTheSafDocumentThatWasChecked()throws Exception{
        Context ctx=RuntimeEnvironment.getApplication();
        for(int swapAt:new int[]{0,2,3}){
            String authority="test.backup.folder"+swapAt;
            Uri root=DocumentsContract.buildTreeDocumentUri(authority,"root");
            SwappingFolder provider=new SwappingFolder(ctx,root,swapAt);
            provider.attachInfo(ctx,null);
            ShadowContentResolver.registerProviderInternal(authority,provider);
            ctx.getSharedPreferences("backup_location_guest",Context.MODE_PRIVATE).edit()
                .putString("revision","r1").putString("kind","tree")
                .putString("address",root.toString()).apply();
            BackupDestination dst=new BackupDestination(ctx,"guest");
            assertArrayEquals(document("guest",1L),dst.read());
            byte[] before=provider.replacement.toByteArray();
            byte[] next=document("guest",3L);
            try{
                dst.write(next);
                assertEquals("Expected the document change to be detected",0,swapAt);
            }catch(IOException changed){
                if(swapAt==0)throw changed;
                assertEquals(swapAt==2?"Backup changed":"Backup verification failed",changed.getMessage());
            }
            assertFalse(provider.wroteReplacement);
            assertArrayEquals(before,provider.replacement.toByteArray());
            assertArrayEquals(swapAt==2?document("guest",1L):next,provider.first.toByteArray());
        }
    }
}

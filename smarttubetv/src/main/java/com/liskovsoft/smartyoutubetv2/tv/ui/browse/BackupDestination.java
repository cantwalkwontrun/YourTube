package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.AtomicFile;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.io.*;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** One user-selected target per profile. Network and provider calls run on the backup worker. */
final class BackupDestination {
    private static final int PICK=19426, CREATE=19427, OPEN=19428;
    private static final int ACCESS=Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final Object LOCK=new Object();
    private static final int MAX=4*1024*1024;
    private final Context context;
    private final String owner;
    private final String filename;
    private final SharedPreferences prefs;
    private String revision,kind,address;
    private boolean loaded;
    private byte[] observed;
    private Uri loadedDocument;
    private BackupDestinationDav dav;

    BackupDestination(Context c,String profile){
        context=c.getApplicationContext();
        owner=profile==null?"guest":profile;
        if(!owner.matches("[a-zA-Z0-9_-]{1,150}"))throw new IllegalArgumentException("Invalid profile");
        filename="YourTube-"+owner+".json";
        prefs=context.getSharedPreferences("backup_location_"+owner,Context.MODE_PRIVATE);
        reload();
    }

    private void reload(){
        revision=prefs.getString("revision","");
        kind=prefs.getString("kind","local");
        address=prefs.getString("address","");
        dav=null;
        loadedDocument=null;
        loaded=false;
    }
    boolean configured(){return !revision.isEmpty();}
    boolean needsNetwork(){return "webdav".equals(kind);}
    String label(){
        switch(kind){
            case "tree": return "Android folder · "+Uri.parse(address).getAuthority();
            case "document": return "Backup file · "+Uri.parse(address).getAuthority();
            case "webdav": return "WebDAV · "+Uri.parse(address).getHost();
            default: return "This device";
        }
    }

    static YourTubeDialog.Builder dialog(Activity activity,String title){
        return new YourTubeDialog.Builder(activity).setTitle(title).setItemIcon(SettingsIcons::attach);
    }
    static void message(Activity a,String detail){
        dialog(a,"Backup location").setMessage(detail).setPositiveButton("OK",null).show();
    }
    void choose(Activity a,Runnable done){
        String[] choices={"This device","Choose a folder","Create a backup file","Use an existing backup file","SMB or NAS","WebDAV · Nextcloud"};
        dialog(a,"Backup location").setMessage("On-device backups are erased on uninstall. For cloud storage such as Google Drive, choose a provider in Android’s file picker. Only use private locations. Anyone with file access can read the settings.")
            .setItems(choices,(d,i)->{
                switch(i){
                    case 0: save("local","","",done); break;
                    case 1: pick(a,PICK,done); break;
                    case 2: pick(a,CREATE,done); break;
                    case 3: pick(a,OPEN,done); break;
                    case 4:
                        dialog(a,"SMB or NAS").setMessage("Connect your share in an Android file manager that provides network folders to the system picker. Select the share in the picker’s sidebar. Keep the file manager installed for scheduled backups.")
                            .setPositiveButton("Choose folder",(v,k)->pick(a,PICK,done))
                            .setNeutralButton("Create file",(v,k)->pick(a,CREATE,done))
                            .setNegativeButton("Cancel",null).show();
                        break;
                    case 5: BackupDestinationDav.choose(a,(url,auth)->save("webdav",url,auth,done));break;
                }
            }).setNegativeButton("Cancel",null).show();
    }
    private void save(String type,String path,String auth,Runnable done){
        prefs.edit().clear().putString("revision",UUID.randomUUID().toString()).putString("kind",type)
            .putString("address",path).putString("auth",auth).apply();
        reload();
        done.run();
    }

    // Keep the picker callback scoped to this Activity. Never bind a result to a different profile after recreation.
    private static final class Pending {
        final BackupDestination target;
        final Runnable done;
        Pending(BackupDestination target,Runnable done){this.target=target;this.done=done;}
    }
    private void pick(Activity a,int request,Runnable done){
        Intent intent=new Intent(request==PICK?Intent.ACTION_OPEN_DOCUMENT_TREE:
                request==CREATE?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        intent.addFlags(ACCESS | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if(request==PICK)intent.addFlags(Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        else {
            intent.addCategory(Intent.CATEGORY_OPENABLE).setType(request==CREATE?"application/json":"*/*");
            if(request==CREATE)intent.putExtra(Intent.EXTRA_TITLE,filename);
        }
        View root=a.getWindow().getDecorView();
        root.setTag(R.drawable.yt_pref_download,new Pending(this,done));
        try{a.startActivityForResult(intent,request);}
        catch(RuntimeException unavailable){
            root.setTag(R.drawable.yt_pref_download,null);
            message(a,"The Android file picker is unavailable. Try This device or WebDAV.");
        }
    }

    static boolean onActivityResult(Activity a,int code,int result,Intent data){
        if(code!=PICK && code!=CREATE && code!=OPEN)return false;
        View root=a.getWindow().getDecorView();
        Pending p=(Pending)root.getTag(R.drawable.yt_pref_download);
        root.setTag(R.drawable.yt_pref_download,null);
        if(result!=Activity.RESULT_OK)return true;
        Uri uri=data==null?null:data.getData();
        if(p==null || uri==null || !"content".equals(uri.getScheme()) || uri.getAuthority()==null){
            message(a,"Choose the backup location again.");
            return true;
        }
        DeviceSync current=new DeviceSync(a);
        if(!current.valid() || !current.owner.equals(p.target.owner)){
            message(a,"The active profile changed. Choose a location again.");
            return true;
        }
        try{
            if((data.getFlags()&ACCESS)!=ACCESS)throw new SecurityException();
            a.getContentResolver().takePersistableUriPermission(uri,ACCESS);
        }catch(RuntimeException denied){
            message(a,"This provider didn’t grant ongoing read and write access. Choose a different file or folder.");
            return true;
        }
        p.target.save(code==PICK?"tree":"document",uri.toString(),"",p.done);
        return true;
    }

    private void guard() throws IOException{
        if(!revision.equals(prefs.getString("revision","")))throw new IOException("Backup location changed");
    }
    byte[] read() throws Exception{
        synchronized(LOCK){
            guard();
            loaded=false;
            observed=load();
            guard();
            loaded=true;
            return observed==null?null:observed.clone();
        }
    }

    void write(byte[] bytes)throws Exception{
        if(bytes==null || bytes.length==0 || bytes.length>MAX)throw new IOException("Invalid backup size");
        synchronized(LOCK){
            guard();
            if(!loaded)throw new IOException("Check the backup first");
            loaded=false;
            SyncPlan.decode(bytes,owner);
            if(observed!=null)SyncPlan.decode(observed,owner);
            Uri checked=loadedDocument;
            if(!Arrays.equals(observed,load()) || !Objects.equals(checked,loadedDocument))
                throw new IOException("Backup changed");
            guard();
            switch(kind){
                case "local":
                    AtomicFile file=local();
                    FileOutputStream output=file.startWrite();
                    try{output.write(bytes);file.finishWrite(output);}
                    catch(IOException failure){file.failWrite(output);throw failure;}
                    break;
                case "webdav": dav.write(bytes);break;
                case "document":
                case "tree":
                    // A fresh name lookup could select a replacement we never read.
                    Uri uri=checked!=null?checked:createDocument();
                    guard();
                    try{writeDocument(uri,bytes);}
                    catch(IOException failed){
                        if(observed!=null){
                            try{writeDocument(uri,observed);}catch(IOException ignored){}
                        }
                        throw failed;
                    }
                    break;
                default: throw new IOException("Unknown backup destination");
            }
            if(!Arrays.equals(bytes,load()))throw new IOException("Backup verification failed");
        }
    }

    private AtomicFile local(){
        return new AtomicFile(new File(context.getNoBackupFilesDir(),filename));
    }

    private byte[] load()throws Exception{
        switch(kind){
            case "local":
                AtomicFile file=local();
                try{return bounded(file.openRead());}
                catch(FileNotFoundException absent){
                    if(file.getBaseFile().exists())throw absent;
                    return null;
                }
            case "webdav":
                if(dav==null)dav=new BackupDestinationDav(address,filename,prefs.getString("auth",""));
                return dav.read();
            case "tree":
            case "document":
                loadedDocument=document();
                if(loadedDocument==null)return null;
                byte[] content=bounded(context.getContentResolver().openInputStream(loadedDocument));
                return content.length==0?null:content;
            default:throw new IOException("Unknown destination");
        }
    }

    private void writeDocument(Uri uri,byte[] bytes)throws IOException{
        try(OutputStream out=context.getContentResolver().openOutputStream(uri,"wt")){
            if(out==null)throw new IOException("Provider unavailable");
            out.write(bytes);
        }
    }

    private Uri document()throws IOException{
        Uri root=Uri.parse(address);
        if("document".equals(kind))return root;
        String id=DocumentsContract.getTreeDocumentId(root);
        ContentResolver resolver=context.getContentResolver();
        Uri list=DocumentsContract.buildChildDocumentsUriUsingTree(root,id);
        String[] columns={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME};
        Uri found=null;
        try(Cursor cursor=resolver.query(list,columns,null,null,null)){
            if(cursor==null || (cursor.getExtras()!=null &&
                    (cursor.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING)
                    || cursor.getExtras().containsKey(DocumentsContract.EXTRA_ERROR))))throw new IOException("Folder unavailable");
            while(cursor.moveToNext()){
                if(!filename.equals(cursor.getString(1)))continue;
                if(found!=null)throw new IOException("Duplicate backups");
                found=DocumentsContract.buildDocumentUriUsingTree(root,cursor.getString(0));
            }
        }
        return found;
    }

    private Uri createDocument()throws IOException{
        Uri root=Uri.parse(address);
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(root,DocumentsContract.getTreeDocumentId(root));
        Uri created=DocumentsContract.createDocument(context.getContentResolver(),parent,"application/json",filename);
        if(created==null)throw new IOException("Could not create backup");
        return created;
    }

    static byte[] bounded(InputStream stream)throws IOException{
        if(stream==null)throw new IOException("Storage unavailable");
        try(InputStream in=stream){
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            byte[] block=new byte[16384];
            int n;
            while((n=in.read(block))!=-1){
                if(bytes.size()+n>MAX)throw new IOException("Backup is too large");
                bytes.write(block,0,n);
            }
            return bytes.toByteArray();
        }
    }
}

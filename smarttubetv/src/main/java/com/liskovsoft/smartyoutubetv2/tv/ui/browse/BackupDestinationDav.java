package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.InputType;
import android.util.Base64;
import android.widget.EditText;
import android.widget.LinearLayout;
import androidx.annotation.RequiresApi;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;

/** Read/write one JSON resource in an existing HTTPS WebDAV collection. */
final class BackupDestinationDav {
    private static final String KEY="yourtube.webdav.v1";
    private final URL url;
    private final String auth;
    private String tag;
    private boolean exists;

    interface Save {void save(String url,String encrypted);}

    static void choose(Activity a,Save save){
        if(Build.VERSION.SDK_INT<23){
            BackupDestination.message(a,"WebDAV requires Android 6 or later to protect the app password.");
            return;
        }
        LinearLayout form=new LinearLayout(a);
        form.setOrientation(LinearLayout.VERTICAL);
        EditText endpoint=field(a,form,"https://server/remote.php/dav/files/user/Backups/");
        endpoint.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        EditText user=field(a,form,"Username");
        EditText password=field(a,form,"App password");
        password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setSaveEnabled(false);
        if(Build.VERSION.SDK_INT>=26)password.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        BackupDestination.dialog(a,"WebDAV").setMessage("Use a private HTTPS folder that already exists. Create an app password on your server for YourTube.")
                .setView(form)
                .setPositiveButton("Save",(d,i)->{
                    String who=user.getText().toString().trim();
                    String pass=password.getText().toString();
                    password.setText("");
                    if(who.isEmpty()||who.contains(":")||pass.isEmpty()){
                        BackupDestination.message(a,"Enter a username and app password.");
                        return;
                    }
                    String folder;
                    try{folder=folder(endpoint.getText().toString());}
                    catch(Exception invalid){
                        BackupDestination.message(a,"Use an HTTPS folder URL without a username, password, query or fragment.");
                        return;
                    }
                    try{save.save(folder,seal(folder,who+":"+pass));}
                    catch(Exception failed){BackupDestination.message(a,"Couldn’t protect the app password in Android Keystore.");}
                }).setNegativeButton("Cancel",null).show();
    }

    private static EditText field(Activity a,LinearLayout form,String hint){
        EditText text=new EditText(a);
        text.setHint(hint);
        text.setSingleLine(true);
        form.addView(text);
        return text;
    }

    static String folder(String raw)throws Exception{
        URI uri=new URI(raw.trim());
        if(!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null ||
                uri.getUserInfo()!=null || uri.getQuery()!=null || uri.getFragment()!=null ||
                uri.getPort()==0 || uri.getPort()>65535)throw new IOException("Invalid WebDAV URL");
        String value=uri.normalize().toASCIIString();
        return value.endsWith("/")?value:value+"/";
    }

    @RequiresApi(23)
    private static synchronized SecretKey key()throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(store.containsAlias(KEY))return (SecretKey)store.getKey(KEY,null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    @RequiresApi(23)
    private static String seal(String folder,String login)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key());
        c.updateAAD(folder.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+"."+
                Base64.encodeToString(c.doFinal(login.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
    }

    BackupDestinationDav(String folder,String filename,String encrypted)throws Exception{
        if(Build.VERSION.SDK_INT<23)throw new IOException("Keystore unavailable");
        String path=folder(folder);
        url=new URL(path+filename);
        String[] parts=encrypted.split("[.]",2);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        c.updateAAD(path.getBytes(StandardCharsets.UTF_8));
        byte[] login=c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP));
        auth="Basic "+Base64.encodeToString(login,Base64.NO_WRAP);
        Arrays.fill(login,(byte)0);
    }

    private HttpsURLConnection connect()throws IOException{
        HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Authorization",auth);
        c.setRequestProperty("Cache-Control","no-cache");
        return c;
    }

    byte[] read()throws IOException{
        HttpsURLConnection c=connect();
        try{
            int status=c.getResponseCode();
            if(status==404){exists=false;tag=null;return null;}
            if(status!=200)throw new IOException("WebDAV read failed");
            exists=true;
            tag=c.getHeaderField("ETag");
            return BackupDestination.bounded(c.getInputStream());
        }finally{c.disconnect();}
    }

    void write(byte[] bytes)throws IOException{
        HttpsURLConnection c=connect();
        try{
            c.setRequestMethod("PUT");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type","application/json");
            if(!exists)c.setRequestProperty("If-None-Match","*");
            else if(tag!=null && tag.startsWith("\""))c.setRequestProperty("If-Match",tag);
            else throw new IOException("A strong WebDAV ETag is required for replacement");
            c.setFixedLengthStreamingMode(bytes.length);
            try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            int status=c.getResponseCode();
            if(status!=200 && status!=201 && status!=204)throw new IOException("WebDAV write failed");
        }finally{c.disconnect();}
    }
}

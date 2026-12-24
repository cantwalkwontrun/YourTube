package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.pm.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=android.app.Application.class)
public class RepoUpdatesTest {
    @Test public void phoneAndTabletUseMobileReleasesOnly() {
        assertEquals("YourTube-Mobile-arm64.apk",RepoUpdates.mobileName(new String[]{"arm64-v8a"}));
        assertEquals("YourTube-Mobile-armv7.apk",RepoUpdates.mobileName(new String[]{"armeabi-v7a"}));
        assertNull(RepoUpdates.mobileName(new String[]{"x86"}));
        assertTrue(RepoUpdates.newerTag("1.1.9","v1.1.10"));
        assertTrue(RepoUpdates.newerTag("1.9.9","v1.10"));
        assertFalse(RepoUpdates.newerTag("1.1","v1.1.0"));
        assertFalse(RepoUpdates.newerTag("1.2.0","v1.1.10"));
        assertFalse(RepoUpdates.newerTag("1.1.1","v2.0-beta"));
        PackageInfo app=new PackageInfo(), next=new PackageInfo();
        app.packageName=next.packageName="app.yourtube.mobile";
        next.versionCode=2;
        app.signatures=next.signatures=new Signature[]{new Signature("aaaa")};
        assertTrue(RepoUpdates.newer(app,next));
        next.packageName="app.yourtube.tv";
        assertFalse(RepoUpdates.newer(app,next));
    }
    @Test public void onlyStableOfficialAssetsForThisChip() throws Exception {
        String arm=RepoUpdates.name(new String[]{"armeabi-v7a"});
        assertEquals("YourTube-armv7.apk",arm);
        assertEquals("YourTube-arm64.apk",RepoUpdates.name(new String[]{"arm64-v8a","armeabi-v7a"}));
        assertNull(RepoUpdates.name(new String[]{"x86"}));
        JSONObject a=new JSONObject().put("name",arm).put("state","uploaded")
                .put("browser_download_url","https://github.com/cantwalkwontrun/YourTube/releases/download/v1.0/"+arm)
                .put("digest","sha256:"+new String(new char[64]).replace((char)0,'a'));
        JSONObject release=new JSONObject().put("tag_name","v1.0").put("draft",false).put("prerelease",false)
                .put("assets",new JSONArray().put(a));
        assertSame(a,RepoUpdates.asset(release,arm));
        assertNull(RepoUpdates.asset(release.put("draft",true),arm));
        assertNull(RepoUpdates.asset(release.put("draft",false).put("prerelease",true),arm));
        release.put("prerelease",false);
        a.put("browser_download_url","https://example.com/"+arm);
        assertNull(RepoUpdates.asset(release,arm));
    }
    @Test public void wrongPackageOrCertificateIsRejected() {
        PackageInfo app=new PackageInfo(),next=new PackageInfo();
        app.packageName=next.packageName="app.yourtube.tv";
        app.signatures=next.signatures=new Signature[]{new Signature("1234")};
        assertTrue(RepoUpdates.signedByInstalled(app,next));
        app.versionName=next.versionName="1.0";
        app.versionCode=2510;
        next.versionCode=2505;
        assertFalse(RepoUpdates.newer(app,next));
        next.versionCode=2510;
        assertFalse(RepoUpdates.newer(app,next));
        next.versionCode=2511;
        assertTrue(RepoUpdates.newer(app,next));
        next.packageName="other";
        assertFalse(RepoUpdates.signedByInstalled(app,next));
        next.packageName=app.packageName;
        next.signatures=new Signature[]{new Signature("4567")};
        assertFalse(RepoUpdates.signedByInstalled(app,next));
    }
    @Test public void retryDelayIsBoundedAndToleratesClockChanges() {
        assertTrue(RepoUpdates.backedOff(1200,1000,1));
        assertFalse(RepoUpdates.backedOff(61000,1000,1));
        assertFalse(RepoUpdates.backedOff(0,1000,8));
        assertFalse(RepoUpdates.backedOff(21601000,1000,10));
    }
}

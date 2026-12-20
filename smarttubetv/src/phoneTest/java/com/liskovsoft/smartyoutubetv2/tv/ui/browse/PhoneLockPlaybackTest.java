package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhoneLockPlaybackTest {
    @Test public void lockIsDistinctFromHomeAndExplicitExit(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        PowerManager power=(PowerManager)host.getSystemService(Context.POWER_SERVICE);
        shadowOf(power).setIsInteractive(true);
        assertFalse(PhoneScreen.keepOnLock(host));
        shadowOf(power).setIsInteractive(false);
        assertTrue(PhoneScreen.keepOnLock(host));
        host.finish();
        assertFalse(PhoneScreen.keepOnLock(host));
        assertFalse(PhoneScreen.keepOnLock(null));
    }
    @Test public void serviceRetainsCpuUntilCurrentSessionPauses(){
        Application app=RuntimeEnvironment.getApplication();
        Object first=new Object(),second=new Object();
        Notification n=new Notification.Builder(app,"test").setSmallIcon(android.R.drawable.ic_media_play).build();
        PhonePlaybackService.playing(app,first,n);
        PhonePlaybackService service=Robolectric.buildService(PhonePlaybackService.class).create().get();
        try {
            assertEquals(Service.START_NOT_STICKY,service.onStartCommand(new Intent(),0,1));
            assertTrue(service.holdsCpu());
            PhonePlaybackService.playing(app,second,n);
            PhonePlaybackService.end(first,null);
            assertTrue(service.holdsCpu());
            PhonePlaybackService.end(second,n);
            assertFalse(service.holdsCpu());
        }finally{service.onDestroy();}
    }
    @Test public void immediateStopBeforeServiceStartsDoesNotHoldCpu(){
        Object token=new Object();
        Application app=RuntimeEnvironment.getApplication();
        PhonePlaybackService.playing(app,token,new Notification.Builder(app,"test").setSmallIcon(android.R.drawable.ic_media_play).build());
        PhonePlaybackService.end(token,null);
        PhonePlaybackService service=Robolectric.buildService(PhonePlaybackService.class).create().get();
        try{
            service.onStartCommand(new Intent(),0,1);
            assertFalse(service.holdsCpu());
        }finally{service.onDestroy();}
    }
}

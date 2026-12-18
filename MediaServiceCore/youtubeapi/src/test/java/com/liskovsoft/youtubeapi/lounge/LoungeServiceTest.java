package com.liskovsoft.youtubeapi.lounge;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLog;

import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 28, manifest = org.robolectric.annotation.Config.NONE)
public class LoungeServiceTest {
    private static void set(LoungeService service, String key, Object value) throws Exception {
        java.lang.reflect.Field field = LoungeService.class.getDeclaredField(key);
        field.setAccessible(true);
        field.set(service, value);
    }

    private static LoungeService fixture(java.util.List<String> sent) throws Exception {
        java.lang.reflect.Constructor<LoungeService> ctor = LoungeService.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        LoungeService service = ctor.newInstance();
        for (String field : new String[]{"mSessionId","mGSessionId","mLoungeToken","mScreenIdSecret"})
            set(service, field, "test-" + field);
        Object commands = java.lang.reflect.Proxy.newProxyInstance(CommandManager.class.getClassLoader(),
                new Class<?>[]{CommandManager.class}, (proxy, method, args) -> {
                    if (method.getName().equals("postCommand")) {
                        Map<?,?> fields = (Map<?,?>) args[6];
                        Assert.assertEquals("onStateChange", fields.get("req0__sc"));
                        Assert.assertEquals("2", fields.get("req0_state"));
                        Assert.assertEquals("12.5", fields.get("req0_currentTime"));
                    }
                    sent.add(method.getName());
                    return java.lang.reflect.Proxy.newProxyInstance(retrofit2.Call.class.getClassLoader(),
                            new Class<?>[]{retrofit2.Call.class}, (call, action, ignored) -> {
                                Assert.assertEquals("execute", action.getName());
                                return retrofit2.Response.success(null);
                            });
                });
        set(service, "mCommandManager", commands);
        return service;
    }

    @Test public void finalPauseUsesTheAttachedSessionEvenForUnknownDuration() throws Exception {
        java.util.List<String> sent = new java.util.ArrayList<>();
        Runnable[] steps = fixture(sent).prepareDisconnect(12500, -1);
        steps[0].run();
        Assert.assertEquals(java.util.Collections.singletonList("postCommand"), sent);
        steps[1].run();
        Assert.assertEquals(java.util.Arrays.asList("postCommand", "terminate"), sent);
    }

    @Test public void delayedDisconnectCannotCloseAReplacementSession() throws Exception {
        java.util.List<String> sent = new java.util.ArrayList<>();
        LoungeService service = fixture(sent);
        Runnable[] steps = service.prepareDisconnect(12500, 60000);
        steps[0].run();
        set(service, "mSessionId", "replacement");
        try {
            steps[1].run();
            Assert.fail("New session must stay open");
        } catch (IllegalStateException expected) {
            Assert.assertEquals(java.util.Collections.singletonList("postCommand"), sent);
        }
    }

    @Before
    public void setUp() {
        // fix issue: No password supplied for PKCS#12 KeyStore
        // https://github.com/robolectric/robolectric/issues/5115
        System.setProperty("javax.net.ssl.trustStoreType", "JKS");

        ShadowLog.stream = System.out; // catch Log class output
    }

    @Test
    public void testCommandPackaging() {
        Map<String, String> onVolumeChanged = CommandParams.getOnVolumeChanged(50);
        Map<String, String> nowPlaying =
                CommandParams.getNowPlaying("videoId", 0, 90_000, 1, "ctt", "playlistId", "playlistIndex");

        Map<String, String> packagedCommands = CommandParams.packageCommands(onVolumeChanged, nowPlaying, null, null);

        Assert.assertEquals("Has proper command length", packagedCommands.get("count"), String.valueOf(2));
        String ofs = packagedCommands.get("ofs");
        Assert.assertTrue("Has proper command offset", ofs != null && Integer.parseInt(ofs) >= 0);

        Map<String, String> packagedCommands2 = CommandParams.packageCommands(null, null);
        Assert.assertNull("Packed result is null", packagedCommands2);
    }
}

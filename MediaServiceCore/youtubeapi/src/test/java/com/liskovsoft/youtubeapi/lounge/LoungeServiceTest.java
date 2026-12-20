package com.liskovsoft.youtubeapi.lounge;

import com.liskovsoft.googlecommon.common.converters.regexp.typeadapter.RegExpTypeAdapter;
import com.liskovsoft.youtubeapi.lounge.models.bind.ScreenIdV2;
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
    @Test public void incompletePairingResponsesDoNotTriggerRawDebugDumps() throws Exception {
        for (String name : new String[]{"mScreenId","mScreenIdSecret"}) {
            Assert.assertTrue(com.liskovsoft.googlecommon.common.helpers.ReflectionHelper.isNullable(
                    ScreenIdV2.class.getDeclaredField(name)));
        }
    }

    @Test public void responseRequiresMatchingFieldsRatherThanRawBodyFallback() {
        RegExpTypeAdapter<ScreenIdV2> parser = new RegExpTypeAdapter<>(ScreenIdV2.class);
        String secretOnly = "{\"screenIdSecret\":\"abc+/=\"}";
        ScreenIdV2 incomplete = parser.read(new java.io.ByteArrayInputStream(
                secretOnly.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        Assert.assertTrue(incomplete == null || !incomplete.isComplete());
        String complete = "{\"screenIdSecret\":\"abc+/=\",\"screenId\":\"tv\"}";
        ScreenIdV2 screen = parser.read(new java.io.ByteArrayInputStream(
                complete.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        Assert.assertEquals("tv,abc+/=",screen.serialize());
    }

    @Test public void persistedIdentityRequiresBothValuesAndRedactsLogs() {
        for (String invalid : new String[]{null,"legacy","id,","id, ","id,null",",secret","null,secret","id,secret,"})
            Assert.assertNull(ScreenIdV2.fromString(invalid));
        String saved="test-id,abc+/=";
        ScreenIdV2 screen =
            ScreenIdV2.fromString(saved);
        Assert.assertEquals(saved,screen.serialize());
        Assert.assertFalse(screen.toString().contains("abc"));
    }

    @Test public void receiverNameIsLocalAndCanBeReset(){
        android.content.Context app=org.robolectric.RuntimeEnvironment.getApplication();
        String fallback="Device (YourTube)";
        Assert.assertTrue(CastName.save(app,"   Den & TV   "));
        Assert.assertEquals("Den & TV",CastName.get(app,fallback));
        Assert.assertFalse(CastName.save(app,"    "));
        Assert.assertFalse(CastName.save(app,"Den\nTV"));
        Assert.assertFalse(CastName.save(app,new String(new char[41]).replace('\0','x')));
        Assert.assertEquals("Den & TV",CastName.get(app,null));
        Assert.assertTrue(CastName.save(app,"YourTube"));
        Assert.assertEquals(fallback,CastName.get(app,fallback));
        Assert.assertNull(CastName.get(app,null));
    }

    private static void set(LoungeService service, String key, Object value) throws Exception {
        java.lang.reflect.Field field = LoungeService.class.getDeclaredField(key);
        field.setAccessible(true);
        field.set(service, value);
    }

    private static LoungeService fixture(java.util.List<String> sent) throws Exception {
        java.lang.reflect.Constructor<LoungeService> ctor = LoungeService.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        LoungeService service = ctor.newInstance();
        for (String field : new String[]{"mSessionId","mGSessionId","mLoungeToken"})
            set(service, field, "test-" + field);
        set(service, "mScreen", ScreenIdV2.fromString("id,secret"));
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

    @Test public void onlyColdRecoveryPostsAnEarlyPauseToItsOwnSession() throws Exception {
        java.util.List<String> sent = new java.util.ArrayList<>();
        LoungeService service = fixture(sent);
        LoungeService.Stream cold = new LoungeService.Stream(12500, 60000);
        LoungeService.Stream renewal = new LoungeService.Stream();
        set(service, "activeStream", renewal);
        service.postStartupPause(renewal);
        service.postStartupPause(cold);
        Assert.assertTrue(sent.isEmpty());
        Assert.assertFalse(new LoungeService.Stream(60000,60000).needsStartupPause());
        Assert.assertFalse(new LoungeService.Stream(-1,60000).needsStartupPause());
        set(service, "activeStream", cold);
        service.postStartupPause(cold);
        cold.cancel();
        service.postStartupPause(cold);
        Assert.assertEquals(java.util.Collections.singletonList("postCommand"), sent);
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

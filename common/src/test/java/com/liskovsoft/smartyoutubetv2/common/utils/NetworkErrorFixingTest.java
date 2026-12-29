package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import java.net.UnknownHostException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

@RunWith(RobolectricTestRunner.class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = 28, manifest = Config.NONE)
public class NetworkErrorFixingTest {
    @Test public void hostnameFailureRespectsOptOutAndKeepsSelectedDns() {
        Context context = RuntimeEnvironment.getApplication();
        PlayerTweaksData tweaks = PlayerTweaksData.instance(context);
        tweaks.setNetworkErrorFixingDisabled(true);
        UnknownHostException failure = new UnknownHostException("No address associated with hostname");
        for (int dns : new int[]{PlayerTweaksData.DNS_TYPE_SYSTEM, PlayerTweaksData.DNS_TYPE_GOOGLE}) {
            tweaks.setPreferredDnsType(dns);
            assertFalse(Utils.fixRetrofitErrors(context, failure));
            assertEquals(dns, tweaks.getPreferredDnsType());
        }
    }
}

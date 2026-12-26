package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.bluetooth.BluetoothClass.Device;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class NearbyTargetsTest {
    @Test public void pairedAudioAndPeripheralsAreNotReceivers(){
        for(int type:new int[]{Device.AUDIO_VIDEO_HEADPHONES,Device.AUDIO_VIDEO_LOUDSPEAKER,
                Device.AUDIO_VIDEO_HIFI_AUDIO,Device.AUDIO_VIDEO_WEARABLE_HEADSET,Device.AUDIO_VIDEO_CAR_AUDIO,
                Device.COMPUTER_DESKTOP,Device.COMPUTER_LAPTOP,Device.PHONE_SMART,Device.Major.PERIPHERAL}){
            assertFalse(NearbyTargets.television(type,"Bedroom TV",false,false));
        }
        assertFalse(NearbyTargets.television(0,"TV remote",false,false));
        assertFalse(NearbyTargets.television(0,"TV Speaker",false,false));
        assertFalse(NearbyTargets.television(0,"Desk",false,false));
        assertFalse(NearbyTargets.television(0,null,false,false));
    }
    @Test public void displaysAndGenericAndroidBoxesAreVisible(){
        assertTrue(NearbyTargets.television(Device.AUDIO_VIDEO_SET_TOP_BOX,"Den",false,false));
        assertTrue(NearbyTargets.television(Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER,null,false,false));
        for(String name:Arrays.asList("UK 2K Android TV","Living room TV","ROCKTEK G2","Google TV Streamer","SHIELD Android TV"))
            assertTrue(name,NearbyTargets.television(Device.Major.UNCATEGORIZED,name,false,false));
        assertTrue(NearbyTargets.television(0,"Den",false,true));
        assertFalse(NearbyTargets.television(0,"Android TV",true,true));
    }
    @Test public void labelsAreReadableWithoutDeviceAddresses(){
        assertEquals("TV",NearbyTargets.label("01:23:45:67:89:AB","TV"));
        assertEquals("Den",NearbyTargets.label(" Den 01-23-45-67-89-AB","TV"));
        assertEquals("TV",NearbyTargets.label(null,"TV"));
        assertArrayEquals(new String[]{"(1) Den","(2) Den","Kitchen"},
            NearbyTargets.distinctLabels(Arrays.asList("Den","Den","Kitchen")));
    }

    @Test public void duplicateNamesRemainDistinctWhenOnlyTheBeginningIsVisible(){
        String name="Living room Android TV with a very long Bluetooth name";
        String[] labels=NearbyTargets.distinctLabels(Arrays.asList(name,name,"(1) "+name));
        assertArrayEquals(new String[]{"(2) "+name,"(3) "+name,"(1) "+name},labels);
        assertNotEquals(labels[0].substring(0,4),labels[1].substring(0,4));
    }

    @Test public void tvShowsPhonesAndTabletsWithoutItsOwnAccessories(){
        assertTrue(NearbyTargets.handheld(Device.PHONE_SMART));
        assertTrue(NearbyTargets.handheld(Device.COMPUTER_HANDHELD_PC_PDA));
        assertTrue(NearbyTargets.handheld(0));
        assertFalse(NearbyTargets.handheld(Device.Major.PERIPHERAL));
        assertFalse(NearbyTargets.handheld(Device.AUDIO_VIDEO_HEADPHONES));
        assertFalse(NearbyTargets.handheld(Device.AUDIO_VIDEO_SET_TOP_BOX));
    }
}

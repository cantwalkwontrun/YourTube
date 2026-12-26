package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.bluetooth.BluetoothClass.Device;
import java.util.*;
import java.util.regex.Pattern;

/** A paired Bluetooth device is not necessarily a casting receiver. */
final class NearbyTargets {
    private static final Pattern TV_NAME=Pattern.compile(
        "(?:^|[^a-z0-9])(?:tv|television|(?:android|google|smart|fire|mi|onn|shield)[ _-]*tv|"+
        "rock[ _-]*tek|chromecast|bravia|nvidia[ _-]*shield|android[ _-]*box|set[ _-]*top[ _-]*box)(?:$|[^a-z0-9])",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern ACCESSORY=Pattern.compile(
        "(?:^|[^a-z0-9])(?:headphones?|headsets?|speakers?|earbuds?|soundbar|remote|controller|keyboard|mouse)(?:$|[^a-z0-9])",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern ADDRESS=Pattern.compile("(?i)(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}");

    static boolean generic(int kind){
        return kind==0 || kind==Device.Major.UNCATEGORIZED || kind==Device.AUDIO_VIDEO_UNCATEGORIZED ||
            kind==Device.COMPUTER_UNCATEGORIZED;
    }

    // A TV may report gamepads, its own remote or headsets as paired too.
    static boolean handheld(int kind){
        int major=kind & 0x1f00;
        return major==Device.Major.PHONE || major==Device.Major.COMPUTER || generic(kind);
    }

    static boolean television(int kind,String name,boolean lowEnergyOnly,boolean hasService){
        if(lowEnergyOnly)return false; // RFCOMM requires classic Bluetooth.
        if(hasService)return true;
        switch(kind){
            case Device.AUDIO_VIDEO_SET_TOP_BOX:
            case Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER:
            case Device.AUDIO_VIDEO_VIDEO_MONITOR:
                return true;
            default:
                return generic(kind) && name!=null && TV_NAME.matcher(name).find() && !ACCESSORY.matcher(name).find();
        }
    }

    static String label(String value,String fallback){
        if(value==null)return fallback;
        String name=ADDRESS.matcher(value).replaceAll("").trim();
        return name.isEmpty()?fallback:name;
    }

    static String[] distinctLabels(List<String> names){
        Map<String,Integer> totals=new HashMap<>(),index=new HashMap<>();
        for(String n:names)totals.put(n,totals.containsKey(n)?totals.get(n)+1:1);
        String[] result=new String[names.size()];
        for(int i=0;i<names.size();i++){
            String n=names.get(i);
            if(totals.get(n)==1){
                result[i]=n;
                continue;
            }
            // The dialog clips long names at the end. Keep the number visible and
            // skip labels already used by a device with its own numbered name.
            int number=index.containsKey(n)?index.get(n):0;
            do{
                result[i]="("+(++number)+") "+n;
            }while(totals.containsKey(result[i]));
            index.put(n,number);
        }
        return result;
    }
}

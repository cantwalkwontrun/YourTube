package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadata;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

/** Public channel details shared by the touch and TV headers. */
public final class ChannelInfo {
    private ChannelInfo() {}

    public static String stats(ItemMetadata profile) {
        return stats(profile, "  ·  ");
    }

    static String stats(ItemMetadata profile,String separator) {
        List<String> parts=new ArrayList<>();
        append(parts,profile.getSubscriberCount(),"subscriber");
        append(parts,profile.getVideoCount(),"video");
        String counts=android.text.TextUtils.join("  ·  ",parts);
        String handle=profile.getChannelHandle();
        if(handle==null || handle.trim().isEmpty())return counts;
        return counts.isEmpty()?handle.trim():handle.trim()+separator+counts;
    }

    private static void append(List<String> parts,Long count,String label) {
        if(count==null || count<0)return;
        String value=NumberFormat.getIntegerInstance().format(count);
        if("subscriber".equals(label) && count>=1000){
            int scale=count>=1000000000?9:count>=1000000?6:3;
            value=java.math.BigDecimal.valueOf(count,scale)
                .round(new java.math.MathContext(3,java.math.RoundingMode.DOWN))
                .stripTrailingZeros().toPlainString()+(scale==9?"B":scale==6?"M":"K");
        }
        parts.add(value+" "+label+(count==1?"":"s"));
    }
}

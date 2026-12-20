package com.liskovsoft.smartyoutubetv2.tv.ui.widgets;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** The parent supplies its native remote or touch retry control. */
public final class OfflineView extends LinearLayout {
    public OfflineView(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        int unit=Math.round(8*getResources().getDisplayMetrics().density);
        setPadding(unit,unit,unit,unit);
        ImageView icon=new ImageView(context);
        icon.setImageResource(R.drawable.yt_offline_hippo);
        addView(icon,unit*12,unit*12);
        TextView title=new TextView(context);
        title.setGravity(Gravity.CENTER);
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setPadding(0,unit,0,unit);
        title.setText(R.string.yt_offline_tummy);
        addView(title);
        TextView help=new TextView(context);
        help.setText(R.string.yt_offline_help);
        help.setTextColor(0xffcccccc);
        help.setTextSize(15);
        help.setGravity(Gravity.CENTER);
        addView(help);
    }
}

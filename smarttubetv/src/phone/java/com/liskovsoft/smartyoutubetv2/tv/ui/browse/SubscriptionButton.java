package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.liskovsoft.smartyoutubetv2.tv.R;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.dp;

/** The owning screen controls account checks, confirmation and the request lifecycle. */
final class SubscriptionButton {
    private SubscriptionButton(){}

    static void bind(TextView button,boolean subscribed,boolean pending){
        Context context=button.getContext();
        button.setSelected(subscribed);
        button.setText(pending
                ? (subscribed?R.string.yt_channel_unsubscribing:R.string.yt_channel_subscribing)
                : (subscribed?R.string.yt_channel_subscribed:R.string.yt_channel_subscribe));
        button.setTextColor(subscribed?Color.WHITE:Color.BLACK);
        int inset=dp(context,6);
        PhoneMotion.background(button,new InsetDrawable(
                PhoneUi.shape(context,subscribed?PhoneUi.CHIP:Color.WHITE,22),0,inset,0,inset));
        Drawable mark=subscribed && !pending?ContextCompat.getDrawable(context,R.drawable.phone_subscribed):null;
        int size=dp(context,18);
        if(mark!=null)mark.setBounds(0,0,size,size);
        button.setCompoundDrawablesRelative(null,null,mark,null);
        button.setCompoundDrawablePadding(mark==null?0:inset);
        int pad=dp(context,PhoneUi.GUTTER);
        button.setPaddingRelative(pad,0,pad,0);
        button.setMinHeight(dp(context,PhoneUi.TARGET));
        button.setContentDescription(button.getText());
        if(Build.VERSION.SDK_INT>=26)button.setTooltipText(button.getText());
    }
}

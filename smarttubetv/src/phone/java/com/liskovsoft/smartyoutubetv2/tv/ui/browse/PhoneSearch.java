package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** Callers supply the input behaviour and the destination of a search. */
final class PhoneSearch {
    private PhoneSearch(){}

    private static void magnifier(TextView field){
        Context host=field.getContext();
        android.graphics.drawable.Drawable icon=androidx.core.content.ContextCompat.getDrawable(host,R.drawable.phone_search);
        icon.setBounds(0,0,PhoneUi.dp(host,21),PhoneUi.dp(host,21));
        field.setCompoundDrawablesRelative(icon,null,null,null);
        field.setCompoundDrawablePadding(PhoneUi.dp(host,10));
    }
    static TextView button(LinearLayout list,boolean large,boolean contrast,String title,Runnable click){
        Context host=list.getContext();
        TextView button=PhoneUi.label(host,title,16,-1,large,contrast);
        button.setSingleLine();
        button.setMinHeight(PhoneUi.dp(host,54));
        button.setPadding(PhoneUi.dp(host,14),PhoneUi.dp(host,8),PhoneUi.dp(host,14),PhoneUi.dp(host,8));
        magnifier(button);
        PhoneMotion.responsive(button);
        button.setOnClickListener(v->click.run());
        list.addView(button,-1,-2);
        return button;
    }

    static EditText field(Context host,String hint){
        EditText field=new EditText(host);
        field.setSingleLine();
        field.setHint(hint);
        magnifier(field);
        field.setTextColor(-1);
        field.setTextSize(16);
        field.setHintTextColor(0xffb7bcc8);
        field.setPadding(PhoneUi.dp(host,16),0,PhoneUi.dp(host,16),0);
        field.setBackground(PhoneUi.shape(host,0xff272727,24));
        return field;
    }
}

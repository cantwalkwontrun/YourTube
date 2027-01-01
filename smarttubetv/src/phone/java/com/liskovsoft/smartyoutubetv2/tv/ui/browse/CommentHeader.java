package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.dp;

/** Keeps the comments close and drag targets separate from the scrolling thread. */
@android.annotation.SuppressLint("ViewConstructor")
final class CommentHeader extends FrameLayout {
    private YourTubeDialog about;

    private CommentHeader(Context host){super(host);}

    private void showAbout(){
        if(!isAttachedToWindow() || !isShown() || about!=null && about.isShowing())return;
        about=new YourTubeDialog.Builder(getContext()).setTitle("Comments")
                .setMessage("Comments appear in YouTube’s order. Tap a reply count to open the thread.")
                .setNegativeButton("Close",null).create();
        about.setOnDismissListener(dialog->{if(about==dialog)about=null;});
        about.show();
    }

    @Override protected void onVisibilityChanged(View changedView,int visibility){
        super.onVisibilityChanged(changedView,visibility);
        if(visibility!=VISIBLE && about!=null)about.dismiss();
    }

    @Override protected void onDetachedFromWindow(){
        if(about!=null)about.dismiss();
        super.onDetachedFromWindow();
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    static void attach(LinearLayout commentsPanel,boolean large,Runnable dismiss){
        Context host=commentsPanel.getContext();
        commentsPanel.setBackground(PhoneUi.panel(host,0xff0f0f0f,14));
        LinearLayout header=PhoneUi.row(host,Color.TRANSPARENT);
        TextView heading=PhoneUi.label(host,"Comments",17,Color.WHITE,large,false);
        heading.setPaddingRelative(dp(host,16),0,0,0);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(heading,new LinearLayout.LayoutParams(0,-1,1));
        CommentHeader handle=new CommentHeader(host);
        ImageView info=PhoneUi.icon(host,R.drawable.phone_comment_info,"About comments",handle::showAbout);
        header.addView(info,dp(host,48),dp(host,48));
        ImageView close=PhoneUi.icon(host,R.drawable.phone_mini_close,"Close comments",dismiss);
        header.addView(close,dp(host,48),dp(host,48));
        // The header alone owns dismissal. The list always keeps its vertical scroll.
        handle.setOnTouchListener(PhoneMotion.dragSheet(commentsPanel,dp(host,60),140,dismiss));
        handle.addView(header,new FrameLayout.LayoutParams(-1,dp(host,48),Gravity.BOTTOM));
        View grip=new View(host);
        grip.setBackground(PhoneUi.shape(host,0xff555555,2));
        FrameLayout.LayoutParams gripParams=new FrameLayout.LayoutParams(dp(host,40),dp(host,4),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        gripParams.topMargin=dp(host,7);
        handle.addView(grip,gripParams);
        commentsPanel.addView(handle,0,new LinearLayout.LayoutParams(-1,dp(host,60)));
        View divider=new View(host);
        divider.setBackgroundColor(0xff343434);
        commentsPanel.addView(divider,1,new LinearLayout.LayoutParams(-1,dp(host,1)));
    }
}

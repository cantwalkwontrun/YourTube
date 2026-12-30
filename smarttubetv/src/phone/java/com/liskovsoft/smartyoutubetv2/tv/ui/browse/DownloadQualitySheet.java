package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import android.widget.LinearLayout.LayoutParams;
import static android.widget.LinearLayout.VERTICAL;
import java.util.ArrayList;
import java.util.List;
import android.app.Dialog;
import android.view.View;
import java.util.Collections;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.utils.MenuScrollView;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;

/** The screen retains account validity, preferences and transfer ownership. */
final class DownloadQualitySheet extends PhoneUi.Panel {
    interface Selection {
        boolean active();
        void download(int height,boolean remember);
    }

    DownloadQualitySheet(Activity host,boolean large,boolean contrast){
        super(host,large,contrast);
    }


    static String qualityName(int height){
        return height<0?"Ask every time":height==0?"Best available":height+"p";
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    void show(Video video,Selection selection){
        Dialog dialog=new Dialog(host,android.R.style.Theme_Material_Dialog_NoActionBar);
        NearbyLink.routeVolumeKeys(dialog);
        ScrollView scroll=new MenuScrollView(host);
        LinearLayout box=new LinearLayout(host);
        box.setOrientation(VERTICAL);
        scroll.setPadding(0,0,0,dp(8));
        box.setPadding(0,dp(8),0,dp(14));
        box.setBackground(PhoneUi.shape(host,PhoneUi.SURFACE,18));
        View grip=new View(host);
        grip.setBackground(PhoneUi.shape(host,0xff595959,2));
        LayoutParams handle=new LayoutParams(dp(42),dp(4));handle.gravity=Gravity.CENTER_HORIZONTAL;
        box.addView(grip,handle);
        TextView title=label("Download quality",20,-1);
        title.setPadding(dp(18),0,dp(18),0);
        box.addView(title,-1,dp(60));
        View.OnTouchListener drag=PhoneMotion.dragSheet(box,dp(48),160,dialog::dismiss);
        title.setOnTouchListener(drag);grip.setOnTouchListener(drag);
        View loadingIcon=new LoadingLogo(host);
        box.addView(loadingIcon,dp(48),dp(48));
        scroll.addView(box);dialog.setContentView(scroll);
        dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().setWindowAnimations(0);
        dialog.getWindow().setGravity(Gravity.BOTTOM);
        dialog.show();dialog.getWindow().setLayout(Math.min(dp(520),host.getResources().getDisplayMetrics().widthPixels-dp(16)),-2);
        YourTubeMotion.enter(box,dp(22));
        PhoneDownloads.qualities(host,video,choices->{
            if(!dialog.isShowing())return;
            if(choices==null || !selection.active()){dialog.dismiss();return;}
            int limit=DownloadNetwork.limit(host);
            if(limit!=0){
                for(int h:new ArrayList<>(choices.keySet()))if(!DownloadNetwork.allowed(limit,h))choices.remove(h);
                if(choices.isEmpty()){dialog.dismiss();PhoneNotice.show(host,"No quality allowed by your mobile data limit");return;}
            }
            if(choices.isEmpty()){dialog.dismiss();PhoneNotice.show(host,"No download qualities available. Try again later.");return;}
            box.removeView(loadingIcon);
            android.content.res.ColorStateList tint=new android.content.res.ColorStateList(
                    new int[][]{{android.R.attr.state_checked},{}},new int[]{Color.WHITE,0xff969696});
            List<RadioButton> buttons=new ArrayList<>();
            List<Integer> heights=new ArrayList<>(choices.keySet());
            Collections.sort(heights,Collections.reverseOrder());
            int[] selected={heights.get(0)};
            for(int h:heights){
                String name;
                switch(h){
                    case 2160:name="4K";break;
                    case 1440:name="Quad HD";break;
                    case 1080:name="Full HD";break;
                    case 720:name="High";break;
                    case 480:name="Standard";break;
                    case 360:name="Medium";break;
                    case 240:name="Basic";break;
                    case 144:name="Low";break;
                    default:name=null;
                }
                String caption=name==null?DownloadQualitySheet.qualityName(h):name+" ("+DownloadQualitySheet.qualityName(h)+")";
                LinearLayout line=PhoneUi.row(host,Color.TRANSPARENT);
                line.setPadding(dp(16),0,dp(16),0);
                RadioButton item=new RadioButton(host);
                item.setBackground(null);
                item.setText(caption);item.setTextColor(Color.WHITE);item.setTextSize(16);
                item.setButtonTintList(tint);item.setPaddingRelative(dp(10),0,0,0);
                item.setChecked(h==selected[0]);buttons.add(item);
                PhoneMotion.responsive(item);
                item.setOnClickListener(v->{
                    selected[0]=h;
                    for(RadioButton button:buttons)button.setChecked(button==item);
                });
                item.setMinHeight(dp(54));
                line.addView(item,new LayoutParams(0,-2,1));
                long bytes=choices.get(h);
                if(bytes>0){
                    String size=android.text.format.Formatter.formatFileSize(host,bytes);
                    TextView amount=label(size,15,0xffaaaaaa);
                    amount.setPadding(0,0,0,0);
                    amount.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    item.setContentDescription(host.getString(R.string.download_size_choice,caption,size));
                    line.addView(amount,-2,-1);
                }
                line.setOnClickListener(v->item.performClick());
                line.setFocusable(false);
                line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                box.addView(line,-1,-2);
            }
            View above=new View(host);above.setBackgroundColor(0xff484848);box.addView(above,-1,dp(1));
            CheckBox remember=new CheckBox(host);
            remember.setBackground(null);
            PhoneMotion.responsive(remember);
            remember.setText(R.string.download_remember_choice);remember.setTextColor(Color.WHITE);remember.setTextSize(16);
            remember.setButtonTintList(tint);remember.setPaddingRelative(dp(10),0,0,0);
            remember.setMinHeight(dp(62));
            LayoutParams checkLayout=new LayoutParams(-1,-2);checkLayout.setMargins(dp(16),0,dp(16),0);
            box.addView(remember,checkLayout);
            View below=new View(host);below.setBackgroundColor(0xff484848);box.addView(below,-1,dp(1));
            LinearLayout actions=PhoneUi.row(host,Color.TRANSPARENT);actions.setPadding(dp(12),dp(14),dp(12),0);box.addView(actions,-1,-2);
            TextView cancel=label("Cancel",16,-1),save=label("Download",16,-1);
            for(TextView item:new TextView[]{cancel,save}){
                item.setGravity(Gravity.CENTER);
                android.graphics.drawable.GradientDrawable pill=new android.graphics.drawable.GradientDrawable();
                if(item==save){
                    pill.setColor(new android.content.res.ColorStateList(
                            new int[][]{{android.R.attr.state_pressed},{}},new int[]{0xffbdbdbd,Color.WHITE}));
                    item.setTextColor(0xff171717);
                }
                else pill.setStroke(dp(1),0xff777777);
                pill.setCornerRadius(dp(24));item.setBackground(pill);
                PhoneMotion.responsive(item);
                item.setMinHeight(dp(48));
                LayoutParams lp=new LayoutParams(0,-2,1);lp.setMargins(dp(3),0,dp(3),0);actions.addView(item,lp);
            }
            cancel.setOnClickListener(v->dialog.dismiss());
            save.setOnClickListener(v->{
                dialog.dismiss();
                if(selection.active())selection.download(selected[0],remember.isChecked());
            });
        });
    }
}

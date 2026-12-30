package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import android.widget.LinearLayout.LayoutParams;
import static android.widget.LinearLayout.VERTICAL;
import java.util.ArrayList;
import java.util.List;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneTabs.TAB_NAMES;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneTabs.TAB_ICONS;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.RED;

/** Changes stay in the draft until Save or Reset. */
final class PhoneTabEditor extends PhoneUi.Panel {
    interface Save {void accept(PhoneTabs tabs);}

    PhoneTabEditor(Activity host,boolean large,boolean contrast){
        super(host,large,contrast);
    }


    void show(PhoneTabs navigation,MobileSettingsPages pages,Save save){
        PhoneTabs draft=new PhoneTabs(navigation.save());
        LinearLayout panel=PhoneUi.row(host,Color.TRANSPARENT);
        panel.setOrientation(VERTICAL);
        Runnable render=new Runnable(){
            public void run(){
                panel.removeAllViews();
                TextView hint=label("Swipe follows this order. The first tab opens at launch.",14,INK);
                hint.setMaxLines(4);
                panel.addView(hint);
                List<Integer> order=new ArrayList<>();
                for(int i=0;i<draft.size();i++)order.add(draft.page(i));
                for(int id:PhoneTabs.ALL)if(draft.index(id)<0)order.add(id);
                for(int id:order){
                    int at=draft.index(id);
                    LinearLayout line=PhoneUi.row(host,Color.TRANSPARENT);
                    String name=TAB_NAMES[id];
                    TextView caption=label(at<0?name:(at+1)+"  "+name,14,at<0?0xff9699a4:-1);
                    SettingsIcons.attachResource(caption,TAB_ICONS[id],dp(20),dp(8));
                    caption.setMaxLines(Integer.MAX_VALUE);
                    line.addView(caption,new LayoutParams(0,-2,1));
                    if(at>=0){
                        for(int direction:new int[]{-1,1}){
                            boolean enabled=at+direction>=0 && at+direction<draft.size();
                            TextView move=label(direction<0?"↑":"↓",22,enabled?-1:0xff50525b);
                            move.setGravity(Gravity.CENTER);
                            move.setContentDescription("Move "+name+(direction<0?" earlier":" later"));
                            if(enabled){
                                PhoneMotion.responsive(move);
                                move.setOnClickListener(v->{draft.move(id,direction);run();});
                            }else move.setEnabled(false);
                            line.addView(move,dp(48),dp(48));
                        }
                    }
                    boolean enabled=at<0 || draft.size()>1;
                    TextView toggle=label(at<0?"Show":"Hide",14,enabled?RED:0xff757782);
                    toggle.setContentDescription((at<0?"Show ":"Hide ")+name);
                    toggle.setGravity(Gravity.CENTER);
                    toggle.setPadding(0,0,0,0);
                    if(enabled){
                        PhoneMotion.responsive(toggle);
                        toggle.setOnClickListener(v->{draft.toggle(id);run();});
                    }else toggle.setEnabled(false);
                    line.addView(toggle,dp(56),dp(48));
                    panel.addView(line,-1,-2);
                }
            }
        };
        render.run();
        if(pages!=null){
            LinearLayout buttons=PhoneUi.row(host,PhoneUi.BG);
            for(String name:new String[]{"Cancel","Save"}){
                TextView action=label(name,16,"Save".equals(name)?RED:-1);action.setGravity(Gravity.CENTER);
                action.setOnClickListener(v->{
                    if("Save".equals(name))save.accept(draft);
                    pages.onBackPressed();
                });
                PhoneMotion.responsive(action);buttons.addView(action,new LayoutParams(0,dp(54),1));
            }
            LinearLayout content=PhoneUi.row(host,PhoneUi.BG);content.setOrientation(VERTICAL);content.addView(panel);content.addView(buttons);
            pages.page("Bottom navigation",content);return;
        }
        new YourTubeDialog.Builder(host).setTitle("Bottom navigation").setView(panel)
            .setNegativeButton("Cancel",null)
            .setNeutralButton("Reset",(d,i)->save.accept(new PhoneTabs("")))
            .setPositiveButton("Save",(d,i)->save.accept(draft)).show();
    }
}

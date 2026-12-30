package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.graphics.Color;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.List;
import java.util.Locale;

/** A subscribed-channel rail owns its search listener and visible portrait requests. */
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneChannelStrip extends HorizontalScrollView {
    interface Action { void run(MediaItem channel); }
    private final Activity host;
    private final LinearLayout names;
    private final TextWatcher filter;
    final TextView noChannel;
    private int lastLoad=-1;

    PhoneChannelStrip(Activity host,List<MediaItem> subscriptions,boolean large,boolean contrast,Action open,Action block){
        super(host);
        this.host=host;
        names=PhoneUi.row(host,PhoneUi.BG);
        setHorizontalScrollBarEnabled(false);
        names.setPadding(dp(10),0,dp(10),0);
        for(MediaItem channel:subscriptions){
            LinearLayout chip=PhoneUi.row(host,Color.TRANSPARENT);
            chip.setOrientation(LinearLayout.VERTICAL);
            chip.setGravity(Gravity.CENTER);
            chip.setContentDescription(channel.getTitle());
            ImageView portrait=new ImageView(host);
            portrait.setImageResource(R.drawable.phone_profile);
            portrait.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            chip.addView(portrait,dp(48),dp(48));
            TextView caption=PhoneUi.label(host,channel.getTitle(),12,-1,large,contrast);
            caption.setSingleLine(true);
            caption.setGravity(Gravity.CENTER);
            caption.setPadding(dp(2),dp(4),dp(2),0);
            caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            VerifiedUploader.bind(caption,channel.isAuthorVerified());
            chip.addView(caption,-1,-2);
            PhoneMotion.responsive(chip);
            if(!TextUtils.isEmpty(channel.getChannelId()) && !GeneralData.instance(host).isChildModeEnabled()){
                chip.setOnLongClickListener(view->{
                    block.run(channel);
                    return true;
                });
            }
            chip.setOnClickListener(v->open.run(channel));
            String photo=channel.getCardImageUrl();
            if(!TextUtils.isEmpty(photo))portrait.setTag(photo);
            names.addView(chip,dp(84),-2);
        }
        addView(names,-2,-2);
        noChannel=PhoneUi.label(host,"No matching channels",14,PhoneUi.INK,large,contrast);
        noChannel.setVisibility(GONE);
        filter=new android.text.TextWatcher(){
            private String appliedTerm="";
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){
                String term=s.toString().trim().toLowerCase(Locale.ROOT);
                // Opening or closing an empty search should leave the strip where it was.
                if(term.equals(appliedTerm))return;
                appliedTerm=term;
                int count=0;
                for(int i=0;i<names.getChildCount();i++){
                    View chip=names.getChildAt(i);
                    boolean match=chip.getContentDescription().toString().toLowerCase(Locale.ROOT).contains(term);
                    chip.setVisibility(match?VISIBLE:GONE);
                    if(match)count++;
                }
                noChannel.setVisibility(count==0?VISIBLE:GONE);
                setVisibility(count==0?GONE:VISIBLE);
                scrollTo(0,0);
            }
        };
        names.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->loadPictures());
    }

    private int dp(int value){return PhoneUi.dp(host,value);}

    void attachSearch(EditText input){
        input.setTag(this);
        input.addTextChangedListener(filter);
        filter.afterTextChanged(input.getText());
    }

    void detachSearch(EditText input){
        input.removeTextChangedListener(filter);
        input.setTag(null);
    }

    void restore(int offset,boolean searching){
        if(getParent()==null)return;
        if(!searching)scrollTo(offset,0);
        loadPictures();
    }

    @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
        super.onScrollChanged(x,y,oldX,oldY);
        if(lastLoad<0 || Math.abs(x-lastLoad)>=dp(48)){
            lastLoad=x;
            loadPictures();
        }
    }

    // Only fetch visible portraits and one extra on each side.
    private void loadPictures(){
        if(getParent()==null || getWidth()==0 || host.isDestroyed())return;
        int left=getScrollX()-dp(84),right=left+getWidth()+dp(168);
        for(int i=0;i<names.getChildCount();i++){
            ViewGroup chip=(ViewGroup)names.getChildAt(i);
            if(chip.getVisibility()!=VISIBLE || chip.getRight()<left || chip.getLeft()>right)continue;
            ImageView portrait=(ImageView)chip.getChildAt(0);
            if(!(portrait.getTag() instanceof String))continue;
            String url=(String)portrait.getTag();
            portrait.setTag(null);
            Glide.with(host).load(url.startsWith("//")?"https:"+url:url).circleCrop()
                    .placeholder(R.drawable.phone_profile).error(R.drawable.phone_profile).into(portrait);
        }
    }
}

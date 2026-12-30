package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import com.liskovsoft.smartyoutubetv2.common.utils.MenuScrollView;

import android.app.*;
import com.liskovsoft.smartyoutubetv2.common.utils.SponsorCategoryIcons;
import android.graphics.*;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.*;

/** One settings window. Retain parent views, including their filter and scroll offset. */
final class MobileSettingsPages extends Dialog {
    static final String[][] GROUPS={
        {"Account & preferences","Accounts and sign-in","Language and region","Search and voice"},
        {"Home & navigation","Home filters","Channel rules","Bottom navigation","Video menu","Appearance and accessibility"},
        {"Playback","Player, quality and audio","Playback speed","Touch controls and miniplayer","Captions","Playlist and autoplay","Comments and live chat"},
        {"Video enhancements","SponsorBlock","DeArrow"},
        {"Devices & data","Nearby link","Open YouTube links","Downloads","History, network and background play","Backup and sync","Import and export"},
        {"About YourTube","App updates","Version, licences and credits","Reset settings"}
    };
    static String title(String key){
        switch(key){
            case "Nearby link":return "Watch on TV";
            case "Player, quality and audio":return "Video quality and audio";
            case "Touch controls and miniplayer":case "Player controls":return "Gestures and miniplayer";
            case "Playlist and autoplay":return "Queue and autoplay";
            case "Appearance":return "Appearance and accessibility";
            case "Search":return "Search and voice";
            default:return key;
        }
    }
    interface Reset {void show(String key);}
    Reset resetPage;
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        return NearbyLink.volumeKey(event) || super.dispatchKeyEvent(event);
    }
    private final Map<String,String> descriptions=new HashMap<>();
    private final FrameLayout container;
    private final Deque<View> stack=new ArrayDeque<>();
    private final Map<View,View> parentFocus=new IdentityHashMap<>();
    private boolean large,contrast,rootLarge,rootContrast;
    private View root;
    private ScrollView current;
    EditText searchField;

    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused || current==null)return;
        TextView pairing=current.findViewWithTag("pairing-options");
        if(pairing!=null)pairing.setText(NearbyLink.hasPeer(getContext())?"Manage TV":"Pairing options");
    }
    MobileSettingsPages(Activity host){
        super(host,android.R.style.Theme_Material_NoActionBar);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        container=new FrameLayout(host);
        container.setBackgroundColor(0xff0d0e11);
        setContentView(container);
        getWindow().setWindowAnimations(0);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    void root(View view){
        root=view;
        readAppearance();
        rootLarge=large;
        rootContrast=contrast;
        styleSearch();
        focusControls(view);
        stack.push(view);container.addView(view);show();YourTubeMotion.page(view,dp(32));
    }
    private void readAppearance(){
        large="1".equals(AppPrefs.instance(getContext()).getProfileData("mobile.v1.large"));
        contrast=YourTubeAppearance.get(getContext()).highContrast;
    }
    private void styleSearch(){
        if(searchField==null)return;
        searchField.setTextSize(large?18:16);
        searchField.setHintTextColor(contrast?Color.WHITE:0xffb7bcc8);
    }
    TextView searchSuggestion(String completion){
        return PhoneUi.label(getContext(),completion,14,Color.WHITE,large,contrast);
    }
    // Keep the filtered list, scroll position and focus targets when returning from Appearance.
    private void refreshRoot(View view){
        if(view==searchField)styleSearch();
        else if(view instanceof TextView){
            TextView label=(TextView)view;
            if(large!=rootLarge){
                DisplayMetrics metrics=label.getResources().getDisplayMetrics();
                float sp=android.os.Build.VERSION.SDK_INT>=34
                        ?TypedValue.deriveDimension(TypedValue.COMPLEX_UNIT_SP,label.getTextSize(),metrics)
                        :label.getTextSize()/metrics.scaledDensity;
                label.setTextSize(Math.round(sp)+(large?2:-2));
            }
            if("No matching settings".contentEquals(label.getText()))
                label.setTextColor(contrast?Color.WHITE:PhoneUi.INK);
        }else if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)refreshRoot(group.getChildAt(i));
        }
    }
    // Include clickable controls supplied by individual settings pages.
    private void focusControls(View view){
        if(view.isClickable() && view.hasOnClickListeners() && !(view instanceof EditText)){
            PhoneMotion.responsive(view);
            return;
        }
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)focusControls(group.getChildAt(i));
        }
    }
    void describe(String key,String text){descriptions.put(title(key),text);}
    private int dp(int value){return PhoneUi.dp(getContext(),value);}
    @Override public void onBackPressed(){
        if(stack.size()<2){dismiss();return;}
        stack.pop();
        if(stack.peek()==root){
            readAppearance();
            if(rootLarge!=large || rootContrast!=contrast)refreshRoot(root);
            rootLarge=large;
            rootContrast=contrast;
        }
        container.removeAllViews();container.addView(stack.peek());
        current=stack.peek().findViewWithTag("settings-scroll");
        View target=parentFocus.remove(stack.peek());
        if(target!=null && !target.isInTouchMode())target.requestFocus();
        YourTubeMotion.page(stack.peek(),-dp(28));
    }
    private TextView text(String value,int size,int colour){
        TextView v=new TextView(getContext());v.setText(value);v.setTextSize(size+(large?2:0));
        v.setTextColor(contrast && colour!=0xffff7770?Color.WHITE:colour);
        v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    void page(String key,View content){
        String name=title(key);
        boolean replace=!stack.isEmpty() && name.equals(stack.peek().getTag());
        View focused=container.findFocus();
        if(!replace && !stack.isEmpty() && focused!=null && !focused.isInTouchMode())parentFocus.put(stack.peek(),focused);
        Object focusKey=replace && focused!=null && !focused.isInTouchMode()?focused.getTag():null;
        int y=replace && current!=null?current.getScrollY():0;
        if(replace)stack.pop();
        LinearLayout page=new LinearLayout(getContext());page.setTag(name);page.setOrientation(LinearLayout.VERTICAL);
        page.setFitsSystemWindows(true);
        LinearLayout bar=new LinearLayout(getContext());bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back=new ImageView(getContext());back.setImageResource(R.drawable.phone_settings_back);
        back.setContentDescription("Back");back.setPadding(dp(13),dp(13),dp(13),dp(13));
        back.setOnClickListener(v->onBackPressed());PhoneMotion.responsive(back);bar.addView(back,dp(52),dp(52));
        TextView heading=text(name,21,Color.WHITE);heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPadding(dp(6),dp(10),dp(16),dp(10));bar.addView(heading,-1,-2);page.addView(bar);
        ScrollView scroll=current=new MenuScrollView(getContext());scroll.setTag("settings-scroll");
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout wrap=new LinearLayout(getContext());wrap.setOrientation(LinearLayout.VERTICAL);
        if(descriptions.containsKey(name)){
            TextView hint=text(descriptions.get(name),14,0xffbebec6);
            hint.setPadding(dp(20),dp(12),dp(20),dp(16));wrap.addView(hint,-1,-2);
        }
        wrap.addView(content,-1,-2);
        if(resetPage!=null && MobileResets.supports(key)){
            TextView reset=text("Reset this page",16,0xffff7770);
            reset.setPadding(dp(18),dp(14),dp(18),dp(14));reset.setMinHeight(dp(56));
            reset.setContentDescription("Reset "+name);reset.setTag("reset-page");
            SettingsIcons.attach(reset,"Reset settings",dp(21),dp(16));
            PhoneMotion.responsive(reset);reset.setOnClickListener(v->resetPage.show(key));
            wrap.addView(reset,-1,-2);
        }
        scroll.addView(wrap,-1,-2);page.addView(scroll,-1,-1);
        focusControls(page);
        stack.push(page);container.removeAllViews();container.addView(page);
        if(!replace)YourTubeMotion.page(page,dp(32));
        else {
            View replacement=focusKey==null?null:page.findViewWithTag(focusKey);
            if(replacement!=null)replacement.requestFocus();
            scroll.post(()->scroll.scrollTo(0,y));
        }
    }
    static androidx.appcompat.widget.SwitchCompat newSwitch(android.content.Context context){
        return new androidx.appcompat.widget.SwitchCompat(new androidx.appcompat.view.ContextThemeWrapper(
                context,androidx.appcompat.R.style.Theme_AppCompat));
    }
    interface Click { void accept(int index); }
    boolean render(String key,String[] choices,Click click){
        return render(key,choices,click,Collections.emptyMap(),Collections.emptyMap());
    }
    boolean render(String key,String[] choices,Click click,Map<Integer,String> categories,Map<Integer,String> sections){
        if(key==null || !isShowing())return false;
        if(!Arrays.asList("Home filters","Appearance","Search","Player controls","Playlist and autoplay",
            "Comments and live chat","SponsorBlock","Video menu","Downloads","Import and export","App updates","Nearby link","Reset settings").contains(key))return false;
        readAppearance();
        LinearLayout list=new LinearLayout(getContext());list.setOrientation(LinearLayout.VERTICAL);
        for(int j=0;j<choices.length;j++){
            if(sections.containsKey(j)){
                TextView heading=text(sections.get(j),17,Color.WHITE);
                heading.setTypeface(Typeface.DEFAULT_BOLD);
                heading.setPadding(dp(18),dp(22),dp(16),dp(12));list.addView(heading,-1,-2);
            }
            int index=j;
            String value=choices[j];
            boolean toggle=value.endsWith("  ·  On") || value.endsWith("  ·  Off");
            String[] parts=value.split(toggle?"  ·  ":" · ",2);
            if("Video menu".equals(key))toggle=false;
            LinearLayout line=new LinearLayout(getContext());line.setGravity(Gravity.CENTER_VERTICAL);
            line.setTag("setting:"+parts[0]);
            line.setPadding(dp(18),dp(8),dp(16),dp(8));line.setMinimumHeight(dp(56));
            TextView label=text(parts[0],16,Color.WHITE);
            if("Nearby link".equals(key) && ("Pairing options".equals(value) || "Manage TV".equals(value)))
                label.setTag("pairing-options");
            if(categories.containsKey(j)){
                String category=categories.get(j);
                int color=SponsorCategoryIcons.color(getContext(),category);
                label.setCompoundDrawablesRelative(SponsorCategoryIcons.icon(getContext(),category,dp(26)),null,null,null);
                label.setCompoundDrawablePadding(dp(14));
                line.setBackgroundColor(androidx.core.graphics.ColorUtils.setAlphaComponent(color,20));
            }else SettingsIcons.attach(label,parts[0],dp(21),dp(16));
            line.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            if(toggle){
                androidx.appcompat.widget.SwitchCompat control=newSwitch(getContext());control.setChecked(value.endsWith("On"));
                control.setClickable(false);control.setFocusable(false);control.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                control.setThumbTintList(android.content.res.ColorStateList.valueOf(control.isChecked()?0xffff564b:0xffc2c2c5));
                control.setTrackTintList(android.content.res.ColorStateList.valueOf(control.isChecked()?0xff8c332e:0xff48484c));
                line.addView(control);
                line.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                    @Override public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo n){
                        super.onInitializeAccessibilityNodeInfo(v,n);n.setClassName(Switch.class.getName());
                        n.setCheckable(true);n.setChecked(control.isChecked());
                    }
                });
            }else if(parts.length==2){
                TextView state=text(parts[1],14,0xffc4c4cc);state.setMaxWidth(dp(135));state.setGravity(Gravity.END);
                state.setPadding(dp(8),0,0,0);line.addView(state);
            }
            PhoneMotion.responsive(line);line.setOnClickListener(v->click.accept(index));list.addView(line,-1,-2);
            if("Thumbnail labels".equals(parts[0])){
                for(String category:new String[]{"sponsor","selfpromo","exclusive_access"}){
                    TextView caption=text("sponsor".equals(category)?"Sponsor":"selfpromo".equals(category)?"Unpaid/self-promotion":"Exclusive Access",15,0xffeeeeee);
                    SponsorBadge badge=SponsorBadge.sample(getContext(),category);
                    badge.setBounds(0,0,dp(24),dp(24));
                    caption.setCompoundDrawablesRelative(badge,null,null,null);
                    caption.setCompoundDrawablePadding(dp(14));
                    caption.setPaddingRelative(dp(18),dp(4),dp(16),dp(6));
                    list.addView(caption,-1,-2);
                }
                TextView guide=text("Only videos labelled in full by SponsorBlock get a badge.",14,0xffbebec6);
                guide.setPadding(dp(20),0,dp(20),dp(16));list.addView(guide);
            }
        }
        page(key,list);return true;
    }
}

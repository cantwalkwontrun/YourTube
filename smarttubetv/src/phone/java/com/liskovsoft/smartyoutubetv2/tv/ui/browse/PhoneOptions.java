package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import com.liskovsoft.smartyoutubetv2.common.utils.MenuScrollView;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import android.graphics.drawable.GradientDrawable;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.*;
import com.liskovsoft.smartyoutubetv2.common.app.views.AppDialogView;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.*;
import com.liskovsoft.mediaserviceinterfaces.data.CommentGroup;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import static com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory.*;

/** Touch renderer for the same presenter callbacks used by the television. */
// Created only in code with required runtime dependencies. No XML inflation.
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneOptions extends FrameLayout implements AppDialogView {
    private final Activity host;
    private final ArrayDeque<View> pages=new ArrayDeque<>();
    private final Map<OptionCategory,OptionItem> choices=new IdentityHashMap<>();
    private final FrameLayout root;
    private LinearLayout commentSheet;
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        if(commentSheet!=null && commentSheet.getParent()==this){
            int width=MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight();
            int height=MeasureSpec.getSize(heightSpec)-getPaddingTop()-getPaddingBottom();
            int available=height-width*9/16;
            commentSheet.getLayoutParams().height=available>=dp(240)?available:LayoutParams.MATCH_PARENT;
        }
        super.onMeasure(widthSpec,heightSpec);
    }
    private int id;
    private boolean overlay,transparent;
    private long revision;
    PhoneOptions(Activity activity) {
        super(activity);host=activity;
        root=this;
        root.setBackgroundColor(0x77000000);
        root.setOnClickListener(v->goBack());
        root.setFitsSystemWindows(true);
        host.setContentView(root);
    }
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private TextView text(CharSequence name,int size,int color) {
        TextView t=new TextView(host);
        t.setText(name);t.setTextColor(color);t.setTextSize(size);
        t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(dp(18),dp(9),dp(18),dp(9));
        return t;
    }
    private TextView action(LinearLayout list,CharSequence name,Runnable run) {
        TextView t=text(name,16,Color.WHITE);
        MenuIcons.attach(t,name,dp(21),dp(12));
        t.setMinHeight(dp(54));PhoneMotion.responsive(t);t.setOnClickListener(v->run.run());list.addView(t,-1,-2);return t;
    }
    private void decorate(TextView row,int icon,int end,boolean checked) {
        if(row.getCompoundDrawablesRelative()[0]==null)
            SettingsIcons.attachResource(row,icon,dp(22),dp(14));
        android.graphics.drawable.Drawable mark=null;
        if(end!=0){
            mark=androidx.core.content.ContextCompat.getDrawable(host,end).mutate();
            mark.setTint(checked?0xffff756a:0xffa6a6af);
            mark.setBounds(0,0,dp(20),dp(20));
        }
        row.setCompoundDrawablesRelative(row.getCompoundDrawablesRelative()[0],null,mark,null);
        row.setSelected(checked);
    }
    private CharSequence withDetail(CharSequence title,CharSequence detail) {
        if(TextUtils.isEmpty(detail))return title;
        SpannableStringBuilder text=new SpannableStringBuilder(title).append("\n");
        int start=text.length();
        text.append(detail);
        text.setSpan(new android.text.style.RelativeSizeSpan(.85f),start,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new android.text.style.ForegroundColorSpan(0xffbebec6),start,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }
    private boolean fullPage;
    private LinearLayout page(CharSequence title) {
        revision++;
        LinearLayout sheet=new LinearLayout(host);sheet.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xff17181f);bg.setCornerRadius(dp(22));sheet.setBackground(bg);
        sheet.setClickable(true);sheet.setPadding(0,dp(6),0,dp(16));
        LinearLayout top=new LinearLayout(host);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=text("YourTube",15,0xffff564b);brand.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        action(top,pages.isEmpty()?"Close":"Back",this::goBack).setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        sheet.addView(top,-1,-2);
        if(fullPage){
            sheet.setBackgroundColor(0xff0d0e11);
            top.removeAllViews();
            headerButton(top,R.drawable.phone_settings_back,"Back").setOnClickListener(v->goBack());
            TextView header=text(TextUtils.isEmpty(title)?"Settings":title,21,-1);
            header.setTypeface(Typeface.DEFAULT_BOLD);header.setPadding(dp(8),dp(12),dp(12),dp(12));
            top.addView(header,new LinearLayout.LayoutParams(0,-2,1));
        }else if(!TextUtils.isEmpty(title)) {TextView t=text(title,21,-1);t.setTypeface(Typeface.DEFAULT_BOLD);sheet.addView(t);}
        ScrollView scroll=new MenuScrollView(host);
        LinearLayout list=new LinearLayout(host);list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list,-1,-2);sheet.addView(scroll,-1,-2);
        sheet.setLayoutParams(new FrameLayout.LayoutParams(-1,fullPage?-1:-2,Gravity.BOTTOM));
        pages.push(sheet);display(false);
        return list;
    }
    private void display(boolean returning){
        root.removeAllViews();
        View page=pages.peek();
        root.addView(page);
        if(fullPage || returning || pages.size()>1){
            page.setTranslationY(0);
            YourTubeMotion.page(page,returning?-dp(28):dp(32));
        }
        else YourTubeMotion.enter(page,dp(12));
    }
    // Swipe dismissal is also available via the explicit Close button.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    @Override public void show(List<OptionCategory> groups,CharSequence title,boolean expand,boolean transparent,boolean overlay,int id){
        this.id=id;this.overlay=overlay;this.transparent=transparent;
        if(groups==null || groups.isEmpty()){finish();return;}
        boolean comments=groups.size()==1 && groups.get(0)!=null && groups.get(0).type==TYPE_COMMENTS;
        fullPage=!comments && !overlay && !transparent && groups.get(0)!=null && groups.get(0).type!=TYPE_CHAT;
        LinearLayout list=page(comments?null:title);
        if(comments){
            root.setBackgroundColor(Color.TRANSPARENT);
            commentSheet=(LinearLayout)pages.peek();
            commentSheet.setPadding(0,dp(7),0,0);
            GradientDrawable panel=new GradientDrawable();
            float r=dp(14);
            panel.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
            panel.setColor(0xff0f0f0f);
            commentSheet.setBackground(panel);
            LinearLayout top=(LinearLayout)commentSheet.getChildAt(0);
            top.removeAllViews();
            top.setPadding(dp(16),0,dp(2),0);
            TextView header=text("Comments",17,Color.WHITE);
            header.setPadding(0,0,0,0);
            header.setTypeface(Typeface.DEFAULT_BOLD);
            top.addView(header,new LinearLayout.LayoutParams(0,-2,1));
            ImageView info=headerButton(top,R.drawable.phone_comment_info,"About comments");
            info.setOnClickListener(v->new YourTubeDialog.Builder(host).setTitle("Comments")
                .setMessage("Comments appear in YouTube’s order. Tap a reply count to open the thread.")
                .setNegativeButton("Close",null).show());
            headerButton(top,R.drawable.phone_mini_close,"Close comments").setOnClickListener(v->goBack());
            View handle=new View(host);
            GradientDrawable bar=new GradientDrawable();
            bar.setColor(0xff474747);
            bar.setCornerRadius(dp(2));
            handle.setBackground(bar);
            LinearLayout.LayoutParams grip=new LinearLayout.LayoutParams(dp(40),dp(4));
            grip.gravity=Gravity.CENTER_HORIZONTAL;
            commentSheet.addView(handle,0,grip);
            OnTouchListener drag=PhoneMotion.dragSheet(commentSheet,dp(60),140,this::goBack);
            top.setOnTouchListener(drag);
            handle.setOnTouchListener(drag);
            commentSheet.setLayoutParams(new FrameLayout.LayoutParams(-1,-1,Gravity.BOTTOM));
            commentSheet.getChildAt(2).setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));
        }
        Runnable render=new Runnable(){
            public void run(){
                list.removeAllViews();
                for(OptionCategory g:groups) {
                    if(g==null || g.options==null || g.options.isEmpty()) continue;
                    if(g.type==TYPE_COMMENTS || g.type==TYPE_CHAT) {discussion(list,g.options.get(0));continue;}
                    if(!TextUtils.isEmpty(g.title) && !(groups.size()==1 && expand)
                            && (g.type==TYPE_RADIO_LIST || g.type==TYPE_CHECKBOX_LIST || g.type==TYPE_STRING_LIST)) {
                        OptionItem current=selected(g);
                        TextView row=action(list,g.title,()->items(page(g.title),g,this));
                        int icon=fullPage?SettingsIcons.generalIcon(host,g.title):0;
                        if(icon!=0){
                            decorate(row,icon,R.drawable.yt_pref_forward,false);
                            if(current!=null)row.setText(withDetail(g.title,current.getTitle()));
                        }else if(g.type==TYPE_RADIO_LIST && current!=null){
                            int position=list.indexOfChild(row);list.removeView(row);
                            LinearLayout pair=new LinearLayout(host);pair.setGravity(Gravity.CENTER_VERTICAL);
                            pair.addView(row,new LinearLayout.LayoutParams(0,-2,1));
                            TextView state=text(current.getTitle(),14,0xffbebec6);state.setMaxWidth(dp(150));
                            state.setOnClickListener(v->row.performClick());pair.addView(state);list.addView(pair,position);
                            pair.setTag((Runnable)()->{
                                OptionItem choice=selected(g);
                                state.setText(choice==null?"":choice.getTitle());
                            });
                        }
                    } else items(list,g,null);
                }
            }
        };
        render.run();
    }
    private ImageView headerButton(LinearLayout row,int icon,String description){
        ImageView image=new ImageView(host);
        image.setImageResource(icon);
        image.setPadding(dp(11),dp(11),dp(11),dp(11));
        image.setContentDescription(description);
        PhoneMotion.responsive(image);
        row.addView(image,dp(46),dp(46));
        return image;
    }
    private OptionItem selected(OptionCategory g) {
        if(choices.containsKey(g) && g.options.contains(choices.get(g)))return choices.get(g);
        for(OptionItem o:g.options)if(o!=null && o.isSelected())return o;
        return null;
    }
    private void items(LinearLayout list,OptionCategory g,Runnable parent) {
        for(OptionItem o:g.options) if(o!=null) {
            boolean radio=g.type==TYPE_RADIO_LIST, toggle=g.type==TYPE_CHECKBOX_LIST || g.type==TYPE_SINGLE_SWITCH;
            CharSequence name=TextUtils.isEmpty(o.getTitle())?g.title:o.getTitle();
            if(g.type==TYPE_LONG_TEXT){list.addView(text(name,16,-1));continue;}
            TextView t=action(list,name,()->{});
            int icon=fullPage && (radio || g.type==TYPE_SINGLE_BUTTON)
                    ? SettingsIcons.choiceIcon(host,g.title,name) : 0;
            androidx.appcompat.widget.SwitchCompat control=toggle?MobileSettingsPages.newSwitch(host):null;
            if(toggle){
                list.removeView(t);
                LinearLayout pair=new LinearLayout(host);pair.setGravity(Gravity.CENTER_VERTICAL);
                pair.addView(t,new LinearLayout.LayoutParams(0,-2,1));
                control.setFocusable(false);control.setClickable(false);
                control.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                pair.setPaddingRelative(0,0,dp(16),0);
                t.setClickable(false);t.setFocusable(false);
                pair.addView(control);pair.setOnClickListener(v->t.performClick());
                pair.setAccessibilityDelegate(new AccessibilityDelegate(){
                    @Override public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo node){
                        super.onInitializeAccessibilityNodeInfo(v,node);node.setClassName(Switch.class.getName());
                        node.setCheckable(true);node.setChecked(control.isChecked());
                    }
                });
                PhoneMotion.responsive(pair);list.addView(pair,-1,-2);
            }
            Runnable update=()->{
                boolean checked=radio?selected(g)==o:o.isSelected();
                if(toggle){
                    control.setChecked(checked);
                    control.setThumbTintList(android.content.res.ColorStateList.valueOf(checked?0xffff564b:0xffc2c2c5));
                    control.setTrackTintList(android.content.res.ColorStateList.valueOf(checked?0xff8c332e:0xff48484c));
                }
                if(icon!=0){
                    int mark=radio?(checked?R.drawable.yt_action_check:0):R.drawable.yt_pref_forward;
                    decorate(t,icon,mark,radio && checked);
                    String label=name.toString();
                    int split=label.lastIndexOf(" (");
                    if((icon==R.drawable.yt_pref_mini || icon==R.drawable.yt_pref_volume)
                            && split>0 && label.endsWith(")"))
                        t.setText(withDetail(label.substring(0,split),label.substring(split+2,label.length()-1)));
                }else t.setText(TextUtils.concat(name==null?"":name,radio && checked?"  ✓":""));
                if(radio)t.setSelected(checked);
                t.setTextColor(radio&&checked?0xffff756a:-1);
            };
            ((View)(toggle?t.getParent():t)).setTag(update);update.run();
            if(!TextUtils.isEmpty(o.getDescription())) list.addView(text(o.getDescription(),13,0xffb6bac5));
            t.setOnClickListener(v->{
                if(!isShown())return;
                long before=revision;
                if(toggle && !o.isSelected()){
                    if(o.getRequired()!=null)for(OptionItem needed:o.getRequired())if(!needed.isSelected()){
                        PhoneNotice.show(host,"Enable "+needed.getTitle()+" first");return;
                    }
                    if(o.getRadio()!=null)for(OptionItem peer:o.getRadio())if(peer!=o && peer.isSelected())peer.onSelect(false);
                }
                if(radio)choices.put(g,o);
                o.onSelect(!toggle || !o.isSelected());
                if(before!=revision || !isShown())return;
                if(radio){goBack();if(parent!=null)parent.run();return;}
                for(int i=0;i<list.getChildCount();i++) {
                    Object callback=list.getChildAt(i).getTag();
                    if(callback instanceof Runnable)((Runnable)callback).run();
                }
            });
        }
    }
    private void discussion(LinearLayout list,OptionItem option){
        ChatReceiver chat=option.getChatReceiver();
        if(chat!=null) {
            chat.setCallback(item->list.post(()->{
                if(!isShown() || item==null)return;
                if(list.getChildCount()>=150)list.removeViewAt(0);
                list.addView(text(item.getAuthorName()+"  ·  "+item.getMessage(),15,-1));
                list.post(()->((ScrollView)list.getParent()).fullScroll(View.FOCUS_DOWN));
            }));
        }
        CommentsReceiver comments=option.getCommentsReceiver();
        if(comments!=null)new PhoneThreads(list,comments);
    }
    public void finish(){if(!host.isFinishing())host.finish();}
    public void goBack(){if(!canGoBack()){finish();return;}revision++;pages.pop();display(true);}
    public void clearBackstack(){while(canGoBack())pages.removeLast();}
    public boolean canGoBack(){return pages.size()>1;}
    public boolean isShown(){return !host.isFinishing() && !host.isDestroyed();}
    public boolean isPaused(){return !isShown();}
    public boolean isTransparent(){return transparent;}
    public boolean isOverlay(){return overlay;}
    public int getViewId(){return id;}
    public long pageRevision(){return revision;}
}

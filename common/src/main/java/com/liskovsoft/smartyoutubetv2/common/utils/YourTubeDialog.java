package com.liskovsoft.smartyoutubetv2.common.utils;

import static com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance.FOCUS_FILL;
import static com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance.PRESS_FILL;
import android.app.Dialog;
import android.os.Build;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.*;
import java.util.LinkedHashMap;
import static android.view.ViewGroup.LayoutParams.*;

/** One D-pad surface for actions, choices, confirmations and editable fields. */
public final class YourTubeDialog extends Dialog {
    private static final int WHITE=0xfffafafa, MUTED=0xffbdc2cf, RED=0xffff394e;
    public interface VolumeHandler { boolean handle(android.view.KeyEvent event); }
    private static VolumeHandler volumeHandler;
    public static void setVolumeHandler(VolumeHandler handler){volumeHandler=handler;}
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event){
        return (volumeHandler!=null && volumeHandler.handle(event)) || super.dispatchKeyEvent(event);
    }
    public interface ActionIcon {
        void attach(TextView row,CharSequence label,int size,int gap);
    }
    private static ActionIcon actionIcon;
    public static void setActionIcon(ActionIcon icon){actionIcon=icon;}

    private final float scale, font;
    private final boolean highContrast;
    private final LinkedHashMap<Integer,Button> buttons=new LinkedHashMap<>();
    private final LinearLayout sheet;
    private final Context ctx;
    private int px(int value) {return Math.round(value*scale);}
    private GradientDrawable shape(int colour,int radius,int stroke) {
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(colour);
        shape.setCornerRadius(px(radius));
        if(stroke!=0) shape.setStroke(px(2),stroke);
        return shape;
    }
    private TextView text(CharSequence value,int size,int colour,boolean bold) {
        TextView t=new TextView(ctx);
        t.setText(value);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size)*font);
        t.setTextColor(colour);
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        return t;
    }
    private Button action(CharSequence label,int id,DialogInterface.OnClickListener listener,boolean choice) {
        Button b=new androidx.appcompat.widget.AppCompatButton(ctx) {
            // IME Done and D-pad clicks can arrive together, even with custom validation listeners.
            @Override public boolean performClick() {
                return YourTubeDialog.this.isShowing() && super.performClick();
            }
        };
        b.setAllCaps(false);
        b.setText(label);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(px(55));
        b.setMinimumWidth(0);
        if (Build.VERSION.SDK_INT>=21) b.setStateListAnimator(null);
        YourTubeMotion.responsive(b,false);
        b.setFocusable(true);
        b.setGravity(Gravity.CENTER_VERTICAL | (choice?Gravity.START:Gravity.CENTER_HORIZONTAL));
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(18)*font);
        b.setTypeface(choice&&!highContrast?Typeface.DEFAULT:Typeface.DEFAULT_BOLD);
        int horizontal=px(choice?6:14);
        b.setPadding(horizontal,px(7),horizontal,px(7));
        b.setSingleLine(false);
        b.setMaxLines(2);
        b.setEllipsize(TextUtils.TruncateAt.END);
        if (Build.VERSION.SDK_INT>=21) b.setBackgroundTintList(null);
        b.setTextColor(WHITE);
        StateListDrawable fill=new StateListDrawable();
        fill.addState(new int[]{android.R.attr.state_pressed},shape(PRESS_FILL,10,0));
        fill.addState(new int[]{android.R.attr.state_focused},shape(FOCUS_FILL,10,highContrast?WHITE:0));
        fill.addState(new int[]{android.R.attr.state_hovered},shape(PRESS_FILL,10,0));
        fill.addState(new int[0],new ColorDrawable(Color.TRANSPARENT));
        b.setBackground(fill);
        b.setOnClickListener(v->{
            dismiss();
            if(listener!=null) listener.onClick(this,id);
        });
        return b;
    }
    static boolean pairedChoices(int width,int minimum,int count){
        return count==2 && width>=minimum*2;
    }

    private LinearLayout choicePair(){
        return new LinearLayout(ctx){
            @Override protected void onMeasure(int w,int h){
                int available=MeasureSpec.getSize(w)-px(8);
                boolean pair=pairedChoices(available,Math.round(px(148)*Math.max(1f,font)),getChildCount());
                setOrientation(pair?HORIZONTAL:VERTICAL);
                for(int i=0;i<getChildCount();i++){
                    LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)getChildAt(i).getLayoutParams();
                    lp.width=pair?0:MATCH_PARENT;
                    lp.weight=pair?1:0;
                    lp.height=pair?MATCH_PARENT:WRAP_CONTENT;
                    int gap=pair && i>0?px(8):0;
                    lp.leftMargin=getLayoutDirection()==LAYOUT_DIRECTION_RTL?0:gap;
                    lp.rightMargin=getLayoutDirection()==LAYOUT_DIRECTION_RTL?gap:0;
                    lp.topMargin=!pair && i>0?px(6):0;
                }
                super.onMeasure(w,h);
            }
        };
    }

    private void styleFields(View v) {
        if(v instanceof EditText) {
            EditText edit=(EditText)v;
            edit.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(20)*font);
            edit.setTextColor(WHITE);
            edit.setHintTextColor(WHITE);
            if (Build.VERSION.SDK_INT>=21) edit.setBackgroundTintList(null);
            StateListDrawable border=new StateListDrawable();
            border.addState(new int[]{android.R.attr.state_focused},shape(FOCUS_FILL,10,0));
            border.addState(new int[0],shape(0xff0d0f14,10,highContrast?0xff717988:0xff41434d));
            edit.setBackground(border);
            edit.setPadding(px(15),px(11),px(15),px(11));
        } else if(v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++) styleFields(g.getChildAt(i));
        }
    }
    private YourTubeDialog(Builder config) {
        super(config.context,Build.VERSION.SDK_INT>=21 ? android.R.style.Theme_Material_Dialog_NoActionBar
                : android.R.style.Theme_Holo_Dialog_NoActionBar);
        ctx=config.context;
        YourTubeAppearance appearance=YourTubeAppearance.get(ctx);
        boolean mobile="app.yourtube.mobile".equals(ctx.getPackageName());
        if(mobile)setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        scale=mobile ? ctx.getResources().getDisplayMetrics().density*.88f : YourTubeAppearance.factor(ctx,appearance.layout);
        font=mobile ? ctx.getResources().getConfiguration().fontScale *
            ("1".equals(com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(ctx).getProfileData("mobile.v1.large"))?1.15f:1f)
            : YourTubeAppearance.font(appearance.text);
        highContrast=appearance.highContrast;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setDimAmount(highContrast?.88f:.70f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        sheet=new LinearLayout(ctx);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(shape(highContrast?Color.BLACK:0xff181a21,20,highContrast?WHITE:0));
        sheet.setPadding(px(26),px(21),px(26),px(23));
        TextView logo=text("YourTube",18,WHITE,true);
        logo.setCompoundDrawablesWithIntrinsicBounds(null,null,null,null);
        GradientDrawable mark=shape(RED,4,0);
        mark.setBounds(0,0,px(7),px(19));
        logo.setCompoundDrawables(mark,null,null,null);
        logo.setCompoundDrawablePadding(px(9));
        sheet.addView(logo);
        TextView heading=text(config.title==null?"Confirm action":config.title,26,WHITE,true);
        if(actionIcon!=null && ("Save to playlist".contentEquals(heading.getText())
                || "New private playlist".contentEquals(heading.getText())))
            actionIcon.attach(heading,heading.getText(),px(27),px(12));
        heading.setPadding(0,px(9),0,px(17));
        heading.setMaxLines(2);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        if (android.os.Build.VERSION.SDK_INT>=28) {
            heading.setAccessibilityHeading(true);
            sheet.setAccessibilityPaneTitle(heading.getText());
        }
        sheet.addView(heading);
        ScrollView scroll=new ScrollView(ctx);
        LinearLayout inner=new LinearLayout(ctx);
        inner.setOrientation(LinearLayout.VERTICAL);
        scroll.setClipToPadding(false);
        scroll.setPadding(px(5),px(2),px(5),px(2));
        scroll.addView(inner,new ScrollView.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
        sheet.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT,1));
        if(config.message!=null) {
            TextView message=text(config.message,19,highContrast?WHITE:MUTED,false);
            message.setLineSpacing(px(4),1);
            message.setPadding(0,0,0,px(12));
            inner.addView(message);
        }
        if(config.content!=null) {
            styleFields(config.content);
            inner.addView(config.content,MATCH_PARENT,WRAP_CONTENT);
        }
        boolean grid=mobile && config.compactChoices;
        LinearLayout pair=null;
        java.util.List<Button> choices=new java.util.ArrayList<>();
        if(config.items!=null) for(int i=0;i<config.items.length;i++) {
            boolean selected=i==config.selected;
            Button choice=action(selected?TextUtils.concat("✓   ",config.items[i]):config.items[i],i,config.choice,true);
            ActionIcon icon=config.itemIcon!=null?config.itemIcon:actionIcon;
            if(icon!=null)icon.attach(choice,config.items[i],px(23),px(12));
            choice.setSelected(selected);
            if (selected) choice.setContentDescription(config.items[i]);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
            if(grid)lp.bottomMargin=px(6);
            choices.add(choice);
            if(grid){
                if(i%2==0){
                    pair=choicePair();
                    inner.addView(pair,lp);
                }
                choice.setMaxLines(Integer.MAX_VALUE);
                choice.setEllipsize(null);
                choice.setPadding(px(10),px(9),px(10),px(9));
                choice.setMinimumHeight(px(56));
                choice.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(17)*font);
                pair.addView(choice,MATCH_PARENT,WRAP_CONTENT);
            }else inner.addView(choice,lp);
        }
        LinearLayout footer=new LinearLayout(ctx){
            @Override protected void onMeasure(int w,int h){
                int available=MeasureSpec.getSize(w)-getPaddingLeft()-getPaddingRight();
                int required=0;
                for(int i=0;i<getChildCount();i++){
                    View button=getChildAt(i);
                    button.measure(MeasureSpec.UNSPECIFIED,MeasureSpec.UNSPECIFIED);
                    required+=button.getMeasuredWidth()+px(9);
                }
                boolean stack=getChildCount()>1 && MeasureSpec.getMode(w)!=MeasureSpec.UNSPECIFIED && required>available;
                setOrientation(stack?VERTICAL:HORIZONTAL);
                for(int i=0;i<getChildCount();i++){
                    LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)getChildAt(i).getLayoutParams();
                    lp.width=stack?MATCH_PARENT:WRAP_CONTENT;
                    lp.leftMargin=stack?0:px(9);
                    lp.topMargin=px(stack && i>0?2:10);
                }
                super.onMeasure(w,h);
            }
        };
        footer.setGravity(Gravity.END);
        for(int key:new int[]{BUTTON_NEUTRAL,BUTTON_NEGATIVE,BUTTON_POSITIVE}) {
            if(!config.labels.containsKey(key)) continue;
            Button button=action(config.labels.get(key),key,config.actions.get(key),false);
            button.setId(key==BUTTON_POSITIVE?android.R.id.button1:key==BUTTON_NEGATIVE?android.R.id.button2:android.R.id.button3);
            if(actionIcon!=null && key!=BUTTON_NEGATIVE && !TextUtils.isEmpty(config.labels.get(key)) && config.labels.get(key).length()<=22)
                actionIcon.attach(button,config.labels.get(key),px(19),px(7));
            buttons.put(key,button);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT);
            button.setMaxWidth(px(584));
            if(mobile){
                int target=Math.round(48*ctx.getResources().getDisplayMetrics().density);
                button.setMinimumHeight(target);
                button.setMinimumWidth(target);
            }
            lp.leftMargin=px(9);
            lp.topMargin=px(10);
            footer.addView(button,lp);
        }
        if(!buttons.isEmpty()) sheet.addView(footer,MATCH_PARENT,WRAP_CONTENT);
        FrameLayout bounds=new FrameLayout(ctx) {
            @Override protected void onMeasure(int width,int height) {
                int limit=Math.min(MeasureSpec.getSize(height),px(mobile?820:656));
                super.onMeasure(width,MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST));
            }
        };
        if(mobile && (font>1.3f || ctx.getResources().getConfiguration().screenHeightDp<400)){
            // In short windows the header plus stacked actions may exceed the viewport.
            // Use a single scroll target including every action in that case.
            int index=sheet.indexOfChild(scroll);
            scroll.removeView(inner);
            sheet.removeView(scroll);
            sheet.addView(inner,index,new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
            ScrollView entire=new ScrollView(ctx);
            entire.addView(sheet,MATCH_PARENT,WRAP_CONTENT);
            bounds.addView(entire,MATCH_PARENT,WRAP_CONTENT);
        }else bounds.addView(sheet,MATCH_PARENT,WRAP_CONTENT);
        setContentView(bounds);
        // Installing the decor applies the theme's default window animation.
        if(!YourTubeMotion.enabled(bounds)) w.setWindowAnimations(0);
        if(mobile) w.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        int mobileWidth=ctx.getResources().getConfiguration().screenWidthDp>640
                ?Math.round(640*ctx.getResources().getDisplayMetrics().density):MATCH_PARENT;
        w.setLayout(mobile?mobileWidth:px(664),WRAP_CONTENT);
        if(config.items!=null && config.items.length>0) {
            int requested=config.focused>=0?config.focused:config.selected;
            int selected=requested>=0 && requested<config.items.length?requested:0;
            setOnShowListener(d->choices.get(selected).requestFocus());
        } else if(config.content==null && buttons.containsKey(BUTTON_NEGATIVE)) {
            setOnShowListener(d->buttons.get(BUTTON_NEGATIVE).requestFocus());
        }
    }
    // The cast receiver runs on the main thread. Deliver Back to the foreground
    // dialog directly, even on devices that prohibit instrumentation events.
    private static java.lang.ref.WeakReference<Dialog> focusedDialog=new java.lang.ref.WeakReference<>(null);

    /** Register custom layouts for the same remote navigation as standard sheets. */
    public static Dialog trackedDialog(Context host,int theme) {
        return new Dialog(host,theme){
            @Override public void onWindowFocusChanged(boolean focused){
                super.onWindowFocusChanged(focused);
                dialogFocus(this,focused);
            }
            @Override protected void onStop(){
                dialogFocus(this,false);
                super.onStop();
            }
        };
    }

    public static void dialogFocus(Dialog dialog,boolean focused) {
        if (focused) focusedDialog=new java.lang.ref.WeakReference<>(dialog);
        else if (focusedDialog.get()==dialog) focusedDialog.clear();
    }

    public static Dialog focusedWindow() {
        Dialog target=focusedDialog.get();
        return target!=null && target.isShowing() && target.getWindow()!=null &&
                target.getWindow().getDecorView().hasWindowFocus()?target:null;
    }

    public static boolean remoteBack() {
        Dialog target=focusedDialog.get();
        if (target==null || !target.isShowing()) return false;
        target.onBackPressed();
        return true;
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        dialogFocus(this,focused);
    }

    @Override protected void onStop() {
        dialogFocus(this,false);
        super.onStop();
    }

    @Override protected void onStart() {
        super.onStart();
        YourTubeMotion.enter(sheet,px(12));
    }
    public Button getButton(int id){return buttons.get(id);}

    public static final class Builder {
        final Context context;
        final LinkedHashMap<Integer,CharSequence> labels=new LinkedHashMap<>();
        final LinkedHashMap<Integer,DialogInterface.OnClickListener> actions=new LinkedHashMap<>();
        CharSequence title,message;
        View content;
        CharSequence[] items;
        private ActionIcon itemIcon;
        public Builder setItemIcon(ActionIcon icon){itemIcon=icon;return this;}
        int selected=-1,focused=-1;
        Runnable back;
        boolean compactChoices;
        public Builder setCompactChoices(boolean compact){compactChoices=compact;return this;}
        public Builder setInitialFocus(int index){focused=index;return this;}
        public Builder setBackAction(Runnable action){back=action;return this;}
        public Builder setSelectedIndex(int index){selected=index;return this;}
        DialogInterface.OnClickListener choice;
        public Builder(Context context){this.context=context;}
        public Builder setTitle(CharSequence s){title=s;return this;}
        public Builder setTitle(int id){return setTitle(context.getText(id));}
        public Builder setMessage(CharSequence s){message=s;return this;}
        public Builder setView(View v){content=v;return this;}
        public Builder setItems(CharSequence[] list,DialogInterface.OnClickListener action){items=list;choice=action;return this;}
        private Builder button(int id,CharSequence label,DialogInterface.OnClickListener action){
            labels.put(id,label);actions.put(id,action);return this;
        }
        public Builder setPositiveButton(CharSequence s,DialogInterface.OnClickListener a){return button(BUTTON_POSITIVE,s,a);}
        public Builder setNegativeButton(CharSequence s,DialogInterface.OnClickListener a){return button(BUTTON_NEGATIVE,s,a);}
        public Builder setNeutralButton(CharSequence s,DialogInterface.OnClickListener a){return button(BUTTON_NEUTRAL,s,a);}
        public Builder setPositiveButton(int s,DialogInterface.OnClickListener a){return setPositiveButton(context.getText(s),a);}
        public Builder setNegativeButton(int s,DialogInterface.OnClickListener a){return setNegativeButton(context.getText(s),a);}
        public Builder setNeutralButton(int s,DialogInterface.OnClickListener a){return setNeutralButton(context.getText(s),a);}
        public YourTubeDialog create(){
            YourTubeDialog dialog=new YourTubeDialog(this);
            if(back!=null) dialog.setOnCancelListener(d->{
                if(context instanceof android.app.Activity) {
                    android.app.Activity host=(android.app.Activity)context;
                    if(host.isFinishing() || host.isDestroyed()) return;
                }
                back.run();
            });
            return dialog;
        }
        public YourTubeDialog show(){YourTubeDialog dialog=create();dialog.show();return dialog;}
    }
}

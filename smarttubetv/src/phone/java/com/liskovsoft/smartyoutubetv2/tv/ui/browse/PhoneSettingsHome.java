package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.utils.MenuScrollView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.widget.LinearLayout.VERTICAL;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;
import java.util.*;

/** Keeps each setting’s search terms and action together regardless of section order. */
final class PhoneSettingsHome extends PhoneUi.Panel {
    private static final class Entry {
        final String hint;
        final Runnable action;

        Entry(String hint,Runnable action){
            this.hint=hint;
            this.action=action;
        }
    }

    private final Map<String,Entry> entriesByKey=new HashMap<>();
    PhoneSettingsHome(Activity host,boolean large,boolean contrast){
        super(host,large,contrast);
    }

    void add(String key,String hint,Runnable action){
        entriesByKey.put(key,new Entry(hint,action));
    }

    private LinearLayout row(){return PhoneUi.row(host,PhoneUi.BG);}

    void show(MobileSettingsPages dialog,EditText field,LinearLayout.LayoutParams searchParams){
        LinearLayout body=row();body.setOrientation(VERTICAL);body.setGravity(Gravity.TOP);body.setFitsSystemWindows(true);
        LinearLayout bar=row();bar.addView(PhoneUi.icon(host,R.drawable.phone_settings_back,"Back",dialog::dismiss),dp(48),dp(48));
        TextView heading=label("Settings",23,-1);heading.setTypeface(Typeface.DEFAULT_BOLD);bar.addView(heading);
        body.addView(bar,-1,dp(58));
        dialog.searchField=field;
        body.addView(field,searchParams);
        ScrollView view=new MenuScrollView(host);LinearLayout rows=row();rows.setOrientation(VERTICAL);view.addView(rows);body.addView(view,-1,-1);
        Map<View,List<View>> sections=new LinkedHashMap<>();
        PhoneSettingIndex index=new PhoneSettingIndex();
        HorizontalScrollView suggestions=new HorizontalScrollView(host);
        suggestions.setHorizontalScrollBarEnabled(false);
        LinearLayout chips=row();
        suggestions.addView(chips,-2,-2);
        suggestions.setVisibility(GONE);
        rows.addView(suggestions,-1,dp(48));
        for(String[] group:MobileSettingsPages.GROUPS){
            LinearLayout headingRow=row();headingRow.setOrientation(VERTICAL);
            if(!sections.isEmpty()){
                View divider=new View(host);divider.setBackgroundColor(0xff303036);
                headingRow.addView(divider,-1,dp(1));
            }
            TextView header=label(group[0],17,-1);header.setTypeface(Typeface.DEFAULT_BOLD);
            header.setPadding(dp(18),dp(20),dp(12),dp(8));
            androidx.core.view.ViewCompat.setAccessibilityHeading(header,true);
            headingRow.addView(header,-1,-2);rows.addView(headingRow,-1,-2);
            List<View> entries=new ArrayList<>();sections.put(headingRow,entries);
            for(int j=1;j<group.length;j++){
                String key=group[j];
                String name=MobileSettingsPages.title(key);
                TextView setting=label(name,16,-1);
                setting.setPaddingRelative(dp(20),dp(12),dp(18),dp(12));
                setting.setMinHeight(dp(56));setting.setMaxLines(Integer.MAX_VALUE);
                SettingsIcons.attach(setting,key,dp(22),dp(22));
                Entry entry=entriesByKey.get(key);
                dialog.describe(key,entry.hint);
                index.add(key,name+" "+entry.hint);
                setting.setTag(key);
                entries.add(setting);
                PhoneMotion.responsive(setting);
                setting.setOnClickListener(v->{
                    android.view.inputmethod.InputMethodManager input=(android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                    if(input!=null)input.hideSoftInputFromWindow(field.getWindowToken(),0);
                    field.clearFocus();entry.action.run();
                });
                rows.addView(setting,-1,-2);
            }
        }
        TextView none=label("No matching settings",15,INK);none.setVisibility(GONE);rows.addView(none);
        field.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){
                String term=s.toString().trim().toLowerCase(Locale.ROOT);
                int matches=0;
                chips.removeAllViews();
                for(String completion:index.complete(term)){
                    TextView choice=dialog.searchSuggestion(completion);
                    choice.setSingleLine();
                    choice.setContentDescription("Fill in "+completion);
                    PhoneMotion.responsive(choice);
                    choice.setOnClickListener(v->{
                        field.setText(completion);
                        field.setSelection(completion.length());
                    });
                    chips.addView(choice,-2,dp(48));
                }
                suggestions.scrollTo(0,0);
                suggestions.setVisibility(chips.getChildCount()>0?VISIBLE:GONE);
                for(Map.Entry<View,List<View>> section:sections.entrySet()){
                    boolean visible=false;
                    for(View child:section.getValue()){
                        boolean match=term.isEmpty() || index.matches(child.getTag().toString(),term);
                        child.setVisibility(match?VISIBLE:GONE);
                        if(match){matches++;visible=true;}
                    }
                    section.getKey().setVisibility(visible?VISIBLE:GONE);
                }
                none.setVisibility(matches==0?VISIBLE:GONE);view.scrollTo(0,0);
            }
        });
        dialog.root(body);
    }
}

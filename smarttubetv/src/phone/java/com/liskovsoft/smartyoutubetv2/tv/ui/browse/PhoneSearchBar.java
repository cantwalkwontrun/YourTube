package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.prefs.SearchData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import java.util.List;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;

/** Search input, voice recognition and page-specific search actions. */
final class PhoneSearchBar {
    private final PhoneScreen rootScreen;

    PhoneSearchBar(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    EditText searchField(String hint){
        EditText field=PhoneSearch.field(rootScreen.host,hint);
        applyTypingPreference(field);
        return field;
    }
    void attachSearch(EditText input){
        FrameLayout box=new FrameLayout(rootScreen.host);
        input.setPaddingRelative(rootScreen.dp(16),0,rootScreen.dp(48),0);
        box.addView(input,-1,-1);
        ImageView clear=rootScreen.icon(R.drawable.yt_action_close,"Clear search",()->{
            input.setText("");
            if(rootScreen.page==HistorySearch.PAGE && input==rootScreen.searchInput){
                rootScreen.navigationUi.backToPage(3);
                return;
            }
            input.requestFocus();
        });
        clear.setPadding(rootScreen.dp(14),rootScreen.dp(14),rootScreen.dp(14),rootScreen.dp(14));
        box.addView(clear,new FrameLayout.LayoutParams(rootScreen.dp(48),rootScreen.dp(48),Gravity.END|Gravity.CENTER_VERTICAL));
        clear.setVisibility(input.length()==0?GONE:VISIBLE);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable text){clear.setVisibility(text.length()==0?GONE:VISIBLE);}
        });
        rootScreen.searchPanel.addView(box,searchParams());
    }
    LayoutParams searchParams(){
        LayoutParams params=new LayoutParams(-1,rootScreen.dp(48));
        params.setMargins(rootScreen.dp(12),0,rootScreen.dp(12),rootScreen.dp(10));
        return params;
    }
    boolean historyPage(){return rootScreen.page==3 || rootScreen.page==HistorySearch.PAGE;}
    boolean searchPage(){
        // Signed-out History can open a temporary global search, just like Home.
        if(historyPage())return YouTubeServiceManager.instance().getSignInService().isSigned();
        return rootScreen.page==2 || rootScreen.page==PhonePages.PLAYLIST_RESULTS || (rootScreen.page==0 && !rootScreen.query.isEmpty());
    }
    void closeSearch(){closeSearch(true);}
    void closeSearch(boolean refresh){
        if(rootScreen.searchInput==null)return;
        android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)rootScreen.host.getSystemService(Activity.INPUT_METHOD_SERVICE);
        if(keyboard!=null && rootScreen.searchInput.hasFocus())keyboard.hideSoftInputFromWindow(rootScreen.searchInput.getWindowToken(),0);
        if(rootScreen.channelStrip!=null && rootScreen.searchInput.getTag()==rootScreen.channelStrip){
            rootScreen.searchInput.setText("");
            rootScreen.channelStrip.detachSearch(rootScreen.searchInput);
        }
        rootScreen.searchInput.clearFocus();
        rootScreen.searchPanel.setVisibility(GONE);
        rootScreen.searchPanel.removeAllViews();
        rootScreen.searchInput=null;
        if(refresh && rootScreen.page==PhoneTabs.DOWNLOADS && !rootScreen.first)rootScreen.downloadPageUi.filterDownloads();
    }
    void search(){
        if(rootScreen.searchInput==null){
            openSearch();
            YourTubeMotion.enter(rootScreen.searchPanel,rootScreen.dp(6));
        }
        EditText input=rootScreen.searchInput;
        input.requestFocus();
        input.selectAll();
        if(!rootScreen.flag("keyboardOff"))input.post(()->{
            if(input!=rootScreen.searchInput || !input.hasFocus())return;
            android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)rootScreen.host.getSystemService(Activity.INPUT_METHOD_SERVICE);
            if(keyboard!=null)keyboard.showSoftInput(input,0);
        });
    }
    void openSearch(){
        boolean history=historyPage() && searchPage();
        boolean saved=rootScreen.page==2 || rootScreen.page==PhonePages.PLAYLIST_RESULTS;
        EditText input=searchField(history?"Search history":saved?"Search saved playlists":"Search YouTube");
        rootScreen.searchInput=input;
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        if(searchPage())input.setText(rootScreen.query);
        input.setOnEditorActionListener((v,id,event)->{
            if(event!=null && event.getAction()!=android.view.KeyEvent.ACTION_DOWN)return true;
            String term=input.getText().toString().trim();
            if(history && term.isEmpty()){
                if(rootScreen.page==HistorySearch.PAGE)rootScreen.navigationUi.backToPage(3);
                else{
                    android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)rootScreen.host.getSystemService(Activity.INPUT_METHOD_SERVICE);
                    if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
                    input.clearFocus();
                }
            }else if(history)rootScreen.navigationUi.show(HistorySearch.PAGE,term);
            else if(saved || !term.isEmpty())rootScreen.navigationUi.show(saved?PhonePages.PLAYLIST_RESULTS:0,term);
            else if(searchPage())rootScreen.navigationUi.show(0,"");
            else closeSearch();
            return true;
        });
        attachSearch(input);
        if(!history){
            LinearLayout actions=rootScreen.row();
            actions.setPadding(rootScreen.dp(12),0,rootScreen.dp(12),0);
            searchAction(actions,saved?"Search YouTube":"Saved playlists",()->{
                String term=input.getText().toString().trim();
                if(saved && term.isEmpty()){rootScreen.navigationUi.show(0,"");search();}
                else rootScreen.navigationUi.show(saved?0:PhonePages.PLAYLIST_RESULTS,term);
            });
            if(!saved){
                searchAction(actions,"Voice",this::voice);
                View mic=actions.getChildAt(actions.getChildCount()-1);
                mic.setTag("searchVoice");
                mic.setVisibility(rootScreen.options.voice?VISIBLE:GONE);
            }
            rootScreen.searchPanel.addView(actions,-1,-2);
            actions.setVisibility(GONE);
            input.setOnFocusChangeListener((v,focused)->{
                if(focused)actions.setVisibility(VISIBLE);
            });
        }
        rootScreen.searchPanel.setVisibility(VISIBLE);
    }
    private void searchAction(LinearLayout actions,String name,Runnable run){
        int icon="Voice".equals(name)?R.drawable.yt_pref_mic:
                "Saved playlists".equals(name)?R.drawable.yt_pref_list:R.drawable.phone_search;
        TextView item=rootScreen.watchUi.chip(name,icon,run);
        item.setSingleLine(false);
        item.setMaxLines(2);
        item.setPadding(rootScreen.dp(6),rootScreen.dp(6),rootScreen.dp(6),rootScreen.dp(6));
        LayoutParams lp=new LayoutParams(0,-2,1);
        lp.setMarginEnd(rootScreen.dp(6));
        actions.addView(item,lp);
    }
    void refreshSearchControls(){
        if(rootScreen.settingsPages!=null && rootScreen.settingsPages.searchField!=null)applyTypingPreference(rootScreen.settingsPages.searchField);
        if(rootScreen.searchInput==null)return;
        View mic=rootScreen.searchPanel.findViewWithTag("searchVoice");
        if(mic!=null)mic.setVisibility(rootScreen.options.voice?VISIBLE:GONE);
        applyTypingPreference(rootScreen.searchInput);
    }
    private void applyTypingPreference(EditText input){
        int mask=android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        int type=(input.getInputType() & ~mask) | (SearchData.instance(rootScreen.host).isTypingCorrectionDisabled()?mask:0);
        if(type==input.getInputType())return;
        int start=input.getSelectionStart(),end=input.getSelectionEnd();
        input.setInputType(type);
        if(start>=0 && end>=0)input.setSelection(start,end);
    }
    private void voice(){
        if(!rootScreen.options.voice)return;
        android.content.Intent intent=new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        if(!(rootScreen.host instanceof com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity))return;
        // Our FragmentActivity swallows ActivityNotFoundException in the two-argument overload.
        try{rootScreen.host.startActivityForResult(intent,725,null);}
        catch(android.content.ActivityNotFoundException | SecurityException | IllegalStateException e){
            PhoneNotice.show(rootScreen.host,"Voice search unavailable. Type your search instead.");
            return;
        }
        String scope=rootScreen.sessionOwner();
        java.lang.ref.WeakReference<PhoneScreen> request=new java.lang.ref.WeakReference<>(rootScreen);
        ((com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity)rootScreen.host).addOnResult((code,result,data)->{
            PhoneScreen screen=request.get();
            if(code!=725 || result!=Activity.RESULT_OK || data==null || screen==null || !screen.isAttachedToWindow()
                    || !scope.equals(screen.sessionOwner()) || !FeedOptions.voiceAllowed(screen.host))return;
            List<String> matches=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if(matches!=null)for(String match:matches){
                if(!TextUtils.isEmpty(match) && !match.trim().isEmpty()){screen.navigationUi.show(0,match.trim());return;}
            }
            screen.notice("No speech detected. Try again.");
        });
    }
}

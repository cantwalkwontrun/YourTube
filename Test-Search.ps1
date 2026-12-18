$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$tv = 'smarttubetv/src/main/java/com/liskovsoft/smartyoutubetv2/tv'
$widget = 'leanback-1.0.0/src/main/java/androidx/leanback/widget'
$out = New-Item -ItemType Directory -Force build/h2search/tests

# Compile real decision methods with small offline stand-ins for Leanback rows and Android services.
function Get-SearchMethod([string]$Source,[string]$Signature) {
    $start = $Source.IndexOf("    $Signature(")
    if ($start -lt 0) { throw "Missing $Signature" }
    $end = $Source.IndexOf("`n    }",$start)
    if ($end -lt 0) { throw "Unterminated $Signature" }
    $Source.Substring($start,$end+6-$start)
}
$fragment = Get-Content "$tv/ui/search/tags/SearchTagsFragment.java" -Raw
$bar = Get-Content "$widget/SearchBar.java" -Raw

'package android.view.inputmethod; public class EditorInfo { public static final int IME_NULL=0, IME_ACTION_NONE=1, IME_ACTION_GO=2, IME_ACTION_SEARCH=3, IME_ACTION_DONE=6; }' | Set-Content "$out/EditorInfo.java"
'package android.content; public class Context { public Object getPackageManager(){ return this; } }' | Set-Content "$out/Context.java"
'package android.content; public class Intent { public static boolean available; public Intent(String action){} public Object resolveActivity(Object pm){ return available ? pm : null; } }' | Set-Content "$out/Intent.java"
'package android.speech; public class RecognizerIntent { public static final String ACTION_RECOGNIZE_SPEECH="speech"; }' | Set-Content "$out/RecognizerIntent.java"
'package android.speech; public class SpeechRecognizer { public static boolean available, broken; public static boolean isRecognitionAvailable(Object ctx){ if(broken)throw new IllegalStateException("Service unavailable"); return available; } }' | Set-Content "$out/SpeechRecognizer.java"
'package com.liskovsoft.smartyoutubetv2.tv.ui.browse; public class FeedOptions { public static boolean allow; public static boolean voiceAllowed(Object ctx){ return ctx!=null && allow; } }' | Set-Content "$out/FeedOptions.java"
@"
package com.liskovsoft.smartyoutubetv2.common.prefs;
public class SearchData {
    public static final int SPEECH_RECOGNIZER_SYSTEM=0, SPEECH_RECOGNIZER_INTENT=1, SPEECH_RECOGNIZER_GOTEV=2;
    public static int engine;
    public static SearchData instance(Object ctx){ return new SearchData(); }
    public int getSpeechRecognizerType(){ return engine; }
}
"@ | Set-Content "$out/SearchData.java"
@"
package androidx.leanback.widget;
import java.util.*;
import android.content.*;
import android.speech.*;
import com.liskovsoft.smartyoutubetv2.common.prefs.SearchData;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.FeedOptions;
import com.liskovsoft.smartyoutubetv2.tv.ui.search.VoiceSearch;
import static androidx.leanback.widget.SearchInput.Action.*;

class Rows {
    int focusCount;
    protected void focusOnResults(){ focusCount++; }
}
class SearchCheck extends Rows {
    SearchCheck mSearchPresenter=this, mSearchData=this, mSpeechOrbView=this, mSearchTextEditor=this;
    static class ObjectAdapter extends ArrayList<Object> {}
    static class VideoGroupObjectAdapter {}
    static class ListRow { Object getAdapter(){ return new VideoGroupObjectAdapter(); } }
    ObjectAdapter rows=new ObjectAdapter();
    ObjectAdapter getResultsAdapter(){ return rows; }
    SearchCheck getRowsSupportFragment(){ return this; }
    boolean pending=true, autofocus=true;
    int submits, selected=-1, visibility, VISIBLE=0, GONE=8;
    String suggestions, query, ime;
    boolean hasPendingActions(){ return pending; }
    void disposeActions(){ pending=false; }
    void loadSearchTags(String text){ suggestions=text; }
    void onSearch(String text){ submits++; query=text; }
    void setSelectedPosition(int i){ assert i>=0; selected=i; }
    boolean isFocusOnResultsEnabled(){ return autofocus; }
    void setVisibility(int v){ visibility=v; }
    void setPrivateImeOptions(String value){ ime=value; }
    SearchCheck mSpeechRecognizer=this, Log=this;
    Object mRecognitionSession, mSpeechRecognitionCallback;
    boolean mRecognizing, mListening, DEBUG;
    String text, mSearchQuery="old query", mHint="type", TAG="";
    void v(String tag,String msg){}
    void setText(String value){ text=value; }
    void setHint(String value){}
    void showNotListening(){}
    boolean providerRemoved;
    int detached;
    void w(String tag,String msg,Throwable t){}
    void setRecognitionListener(Object listener){
        detached++;
        if(providerRemoved) throw new SecurityException();
    }
    void cancel(){ if(providerRemoved) throw new IllegalStateException(); }
$(Get-SearchMethod $bar 'private void detachRecognition')
$(Get-SearchMethod $bar 'public void stopRecognition')
$(Get-SearchMethod $bar 'public Object getRecognitionSession')
$(Get-SearchMethod $fragment 'public boolean onQueryTextChange')
$(Get-SearchMethod $fragment 'public boolean onQueryTextSubmit')
$(Get-SearchMethod $fragment 'protected void focusOnResults')
$(Get-SearchMethod $fragment 'private int findResultsIndex')
$(Get-SearchMethod $bar 'public void setVoiceEnabled')

    public static void main(String[] args){
        SearchCheck check=new SearchCheck();
        check.onQueryTextChange("pasted text");
        assert !check.pending && check.submits==0 && "pasted text".equals(check.suggestions);
        check.onQueryTextSubmit("  ");
        assert check.submits==0;
        check.onQueryTextSubmit("pasted text");
        assert check.submits==1 && "pasted text".equals(check.query);
        check.rows.add("suggestion");
        check.focusOnResults();
        assert check.focusCount==0;
        check.rows.add(new ListRow());
        check.focusOnResults();
        assert check.focusCount==1 && check.selected==1;
        check.rows.remove(0);
        check.autofocus=false;
        check.focusOnResults();
        assert check.focusCount==1;
        check.autofocus=true;
        check.focusOnResults();
        assert check.focusCount==2 && check.selected==0;
        check.mRecognizing=check.mListening=true;
        check.mRecognitionSession=new Object();
        Object session=check.getRecognitionSession();
        check.setVoiceEnabled(false);
        assert !check.mRecognizing && !check.mListening && check.getRecognitionSession()==null;
        assert "old query".equals(check.text) && session!=check.getRecognitionSession();
        assert check.visibility==8 && !check.ime.contains("voiceDismiss");
        check.setVoiceEnabled(true);
        assert check.visibility==0 && check.ime.contains("voiceDismiss");
        check.providerRemoved=true;
        check.mListening=check.mRecognizing=true;
        check.mRecognitionSession=new Object();
        check.stopRecognition();
        assert check.detached==2 && !check.mListening && !check.mRecognizing;
        assert check.getRecognitionSession()==null;
        check.mSpeechRecognitionCallback=new Object();
        check.mRecognizing=true;
        check.mRecognitionSession=new Object();
        check.text="";
        check.stopRecognition();
        assert check.getRecognitionSession()==null && "old query".equals(check.text);
        for(boolean voice : new boolean[]{true,false}){
            for(int action : new int[]{0,3,6}) assert SearchInput.action(action,voice)==SUBMIT;
            assert SearchInput.action(1,voice)==DISMISS;
            assert SearchInput.action(2,voice)==(voice?VOICE:SUBMIT);
            assert SearchInput.action(5,voice)==UNHANDLED;
        }
        assert SearchInput.transcript(null)==null;
        assert SearchInput.transcript(Collections.emptyList())==null;
        assert SearchInput.transcript(Arrays.asList(null,"ignore"))==null;
        assert SearchInput.transcript(Arrays.asList("  "))==null;
        assert "a".equals(SearchInput.transcript(Arrays.asList("a","b")));
        Context context=new Context();
        for(int i=0;i<32;i++){
            SearchData.engine=i%4;
            Intent.available=(i&4)!=0;
            SpeechRecognizer.available=(i&8)!=0;
            FeedOptions.allow=(i&16)!=0;
            boolean supported=SearchData.engine==1 ? Intent.available : SearchData.engine!=3 && SpeechRecognizer.available;
            assert VoiceSearch.available(context)==supported;
            assert VoiceSearch.enabled(context)==(supported && FeedOptions.allow);
        }
        SearchData.engine=0;
        SpeechRecognizer.available=true;
        SpeechRecognizer.broken=true;
        FeedOptions.allow=true;
        assert !VoiceSearch.enabled(context);
        assert !VoiceSearch.enabled(null);
        System.out.println("Passed search edits, row focus, keyboard actions, cancellation, transcripts and 32 voice combinations");
    }
}
"@ | Set-Content "$out/SearchCheck.java"
$fixtures = (Get-ChildItem "$out/*.java").FullName
javac -encoding UTF-8 -d $out "$widget/SearchInput.java" "$tv/ui/search/VoiceSearch.java" $fixtures
if ($LASTEXITCODE) { throw 'Search fixture compilation failed' }
java -ea -cp $out androidx.leanback.widget.SearchCheck
if ($LASTEXITCODE) { throw 'Search fixture failed' }

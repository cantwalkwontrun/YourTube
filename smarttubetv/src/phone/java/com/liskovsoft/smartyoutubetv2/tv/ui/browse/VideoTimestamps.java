package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.Layout;
import android.text.Selection;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.URLSpan;
import android.text.util.Linkify;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Binds web links and playback timestamps without replacing existing clickable spans. */
final class VideoTimestamps {
    interface Seek { void to(long millis); }

    // Consume URL tokens before looking for minutes:seconds or hours:minutes:seconds.
    private static final Pattern TIME=Pattern.compile(
            "(?i)(?:https?://|www\\.)\\S+|(?<![\\p{L}\\p{N}:])(?:([0-9]{1,3}):([0-5][0-9])|([0-9]{1,3})):([0-5][0-9])(?![\\p{L}\\p{N}]|:[0-9])");

    // LinkMovementMethod normally consumes down events even in blank space.
    // Keep taps outside links available to the preview card and drags to the scroll view.
    private static final LinkMovementMethod LINKS=new LinkMovementMethod(){
        @Override public boolean onTouchEvent(TextView view,Spannable text,MotionEvent event){
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_CANCEL){
                Selection.removeSelection(text);
                return false;
            }
            if(action!=MotionEvent.ACTION_DOWN && action!=MotionEvent.ACTION_UP)return false;
            Layout layout=view.getLayout();
            float x=event.getX()-view.getTotalPaddingLeft()+view.getScrollX();
            int y=(int)event.getY()-view.getTotalPaddingTop()+view.getScrollY();
            if(layout!=null && y>=0 && y<layout.getHeight()){
                int line=layout.getLineForVertical(y);
                if(x>=layout.getLineLeft(line) && x<layout.getLineRight(line)){
                    int offset=layout.getOffsetForHorizontal(line,x);
                    for(ClickableSpan span:text.getSpans(offset,offset,ClickableSpan.class)){
                        int start=text.getSpanStart(span),end=text.getSpanEnd(span);
                        if(action==MotionEvent.ACTION_DOWN){
                            Selection.setSelection(text,start,end);
                            return true;
                        }
                        if(Selection.getSelectionStart(text)==start && Selection.getSelectionEnd(text)==end){
                            Selection.removeSelection(text);
                            span.onClick(view);
                            return true;
                        }
                    }
                }
            }
            Selection.removeSelection(text);
            return false;
        }
    };

    static Seek local(Context context){
        PlaybackView player=PlaybackPresenter.instance(context).getPlayer();
        return local(context,player==null?null:player.getVideo());
    }

    static Seek local(Context context,Video video){
        if(video==null || video.videoId==null || video.videoId.isEmpty())return null;
        String id=video.videoId;
        return millis->{
            PlaybackView player=PlaybackPresenter.instance(context).getPlayer();
            if(!NearbyLink.casting() && player!=null && player.getVideo()!=null &&
                    id.equals(player.getVideo().videoId) && inRange(millis,player.getDurationMs()))
                player.setPositionMs(millis);
        };
    }

    static boolean inRange(long millis,long duration){
        return millis>=0 && (duration<=0 || millis<duration);
    }

    private static final class WebLink extends URLSpan {
        WebLink(String url){super(url);}

        @Override public void onClick(View widget){
            Context context=widget.getContext();
            if(GeneralData.instance(context).isChildModeEnabled())return;
            Intent open=new Intent(Intent.ACTION_VIEW,Uri.parse(getURL())).addCategory(Intent.CATEGORY_BROWSABLE);
            if(!(context instanceof Activity))open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try{
                context.startActivity(open);
            }catch(ActivityNotFoundException | SecurityException e){
                Toast.makeText(context,"No app can open this link",Toast.LENGTH_SHORT).show();
            }
        }
    }

    private static SpannableString webLinks(TextView view,CharSequence text){
        if(android.text.TextUtils.indexOf(text,'.')<0 || GeneralData.instance(view.getContext()).isChildModeEnabled())return null;
        // Linkify clears existing URL spans. Detect on plain text and merge without replacing existing actions.
        SpannableString detected=new SpannableString(text.toString());
        if(!Linkify.addLinks(detected,Linkify.WEB_URLS))return null;
        SpannableString links=new SpannableString(text);
        for(URLSpan url:detected.getSpans(0,detected.length(),URLSpan.class)){
            int start=detected.getSpanStart(url),end=detected.getSpanEnd(url);
            Uri uri=Uri.parse(url.getURL()).normalizeScheme();
            if(!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme()))continue;
            if(links.getSpans(start,end,ClickableSpan.class).length>0)continue;
            links.setSpan(new WebLink(uri.toString()),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return links;
    }

    static void bind(TextView view,Seek seek){
        CharSequence text=view.getText();
        SpannableString links=webLinks(view,text);
        Matcher match=TIME.matcher(text);
        while(seek!=null && match.find()){
            if(match.start(4)<0)continue;
            CharSequence existing=links!=null?links:text;
            if(existing instanceof Spanned && ((Spanned)existing).getSpans(match.start(),match.end(),ClickableSpan.class).length>0)continue;
            int minutes=match.start(1)<0?Integer.parseInt(match.group(3)):
                    Integer.parseInt(match.group(1))*60+Integer.parseInt(match.group(2));
            long millis=(minutes*60L+Integer.parseInt(match.group(4)))*1000;
            if(links==null)links=new SpannableString(text);
            links.setSpan(new ClickableSpan(){
                @Override public void onClick(View widget){seek.to(millis);}
            },match.start(),match.end(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if(links==null)return;
        view.setText(links);
        view.setLinkTextColor(0xff3ea6ff);
        view.setMovementMethod(LINKS);
        // Let the preview card handle taps on ordinary text and the parent handle scrolling.
        view.setClickable(false);
        view.setLongClickable(false);
    }
}

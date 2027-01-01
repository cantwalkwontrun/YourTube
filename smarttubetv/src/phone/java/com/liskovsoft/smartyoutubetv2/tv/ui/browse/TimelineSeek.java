package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.view.MotionEvent;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import java.util.List;
import java.util.Collections;

/** Keeps seek gestures and segment markers in sync with the current playback timeline. */
@android.annotation.SuppressLint("ViewConstructor")
final class TimelineSeek extends androidx.appcompat.widget.AppCompatSeekBar {
    boolean cancelled,touching;
    private List<SeekBarSegment> marks=Collections.emptyList();
    private long revision;
    TimelineSeek(Activity host,int thickness){
        super(host,null,android.R.attr.seekBarStyle);
        setMax(10000);
        setProgressDrawable(new PhoneTimeline(thickness,()->marks));
        setSplitTrack(false);
        setContentDescription("Playback position");
    }
    void setMarks(List<SeekBarSegment> source,long version){
        if(marks==source && revision==version)return;
        marks=source;
        revision=version;
        invalidate();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN)cancelled=false;
        if(action==MotionEvent.ACTION_CANCEL)cancelled=true;
        touching=true;
        try{return super.dispatchTouchEvent(event);}
        finally{touching=false;}
    }
}

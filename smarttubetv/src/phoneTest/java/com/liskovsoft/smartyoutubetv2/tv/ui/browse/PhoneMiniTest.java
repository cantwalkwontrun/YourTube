package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PhoneMiniTest {
    private void size(PhoneMini mini,int width,int height){
        mini.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        mini.layout(0,0,width,height);
    }

    @Test public void pausedMiniShowsMarkersAcrossTheFullTrackAndRespectsSettings(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneMini mini=new PhoneMini(activity,()->{});
        mini.setVisibility(View.VISIBLE);
        size(mini,360,740);
        View bar=ReflectionHelpers.getField(mini,"progress");
        assertEquals(mini.pictureView().getWidth(),bar.getWidth());
        PhoneTimeline track=(PhoneTimeline)bar.getBackground();
        track.setBounds(0,0,100,2);
        PlaybackFragment player=new PlaybackFragment(){
            @Override public long getPositionMs(){return 2500;}
            @Override public long getDurationMs(){return 10000;}
        };
        mini.updateProgress(player,false,true);
        assertEquals(2500,track.getLevel());
        SeekBarSegment marker=new SeekBarSegment();
        marker.startProgress=.75f;
        marker.endProgress=.875f;
        marker.color=0xff12ab34;
        player.setSponsorMarkers(Collections.singletonList(marker));
        List<RectF> spans=new ArrayList<>();
        Canvas canvas=new Canvas(){
            @Override public void drawRect(float l,float t,float r,float b,Paint paint){
                if(paint.getColor()==marker.color)spans.add(new RectF(l,t,r,b));
            }
        };
        mini.updateProgress(player,false,true);
        track.draw(canvas);
        assertEquals(1f,bar.getScaleX(),0f);
        assertEquals(Collections.singletonList(new RectF(75,0,87.5f,2)),spans);
        spans.clear();
        mini.updateProgress(player,false,false);
        track.draw(canvas);
        assertTrue(spans.isEmpty());
        assertEquals(2500,track.getLevel());
        mini.updateProgress(player,false,true);
        player.setSponsorMarkers(null);
        mini.updateProgress(player,false,true);
        track.draw(canvas);
        assertTrue(spans.isEmpty());
    }

    @Test public void videoSizeChangesRefitSameTextureWithoutAnotherLayout(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneMini mini=new PhoneMini(activity,()->{});
        mini.setVisibility(View.VISIBLE);
        TextureView picture=(TextureView)mini.pictureView();
        float[] values=new float[9];

        // The first size may arrive before the texture has any bounds.
        mini.onVideoSizeChanged(1920,1080,0,1f);
        size(mini,360,740);
        picture.getTransform(null).getValues(values);
        assertEquals(16f/9*picture.getHeight()/picture.getWidth(),values[Matrix.MSCALE_X],.001f);

        mini.onVideoSizeChanged(1080,1920,0,1f);
        picture.getTransform(null).getValues(values);
        assertEquals(9f/16*picture.getHeight()/picture.getWidth(),values[Matrix.MSCALE_X],.001f);
        assertEquals(1f,values[Matrix.MSCALE_Y],.001f);
        mini.hide();
        assertTrue(picture.getTransform(null).isIdentity());
        mini.setVisibility(View.VISIBLE);
        mini.onVideoSizeChanged(1920,1080,90,1f);
        picture.getTransform(null).getValues(values);
        assertEquals(9f/16*picture.getHeight()/picture.getWidth(),values[Matrix.MSCALE_X],.001f);
    }

    @Test public void asymmetricCutoutsKeepMiniInsideWindowAndMatchCollapseDestination(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneMini mini=new PhoneMini(activity,()->{});
        mini.setVisibility(View.VISIBLE);
        for(int width:new int[]{280,700,248}){
            mini.sideInsets(40,48);
            size(mini,width,600);
            View panel=mini.getChildAt(0);
            assertTrue(panel.getX()>=40 && panel.getX()+panel.getWidth()<=width-48);
            assertEquals(mini.destination(width,600,0,0).left,panel.getX(),.01f);
        }
    }

    @Test public void bothCornersRemainReachableWithOneSidedCutouts(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneMini mini=new PhoneMini(activity,()->{});
        mini.setVisibility(View.VISIBLE);
        View panel=mini.getChildAt(0);
        for(boolean left:new boolean[]{true,false}){
            mini.sideInsets(left?64:0,left?0:64);
            size(mini,280,600);
            long start=left?1000:2000;
            for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP}){
                int x=action==MotionEvent.ACTION_DOWN?80:left?10:150;
                long time=start+(action==MotionEvent.ACTION_DOWN?0:action==MotionEvent.ACTION_MOVE?40:80);
                MotionEvent event=MotionEvent.obtain(start,time,action,x,50,0);
                try{assertTrue(panel.dispatchTouchEvent(event));}finally{event.recycle();}
            }
            // Check the selected corner independently of the snap animation.
            assertEquals(left?72:42,mini.destination(280,600,0,0).left);
        }
    }

    @Test public void enteringPipDuringDragFillsWindowAndRestoresCorner(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneMini mini=new PhoneMini(activity,()->{});
        mini.setVisibility(View.VISIBLE);
        size(mini,360,740);
        View panel=mini.getChildAt(0);
        float cornerX=panel.getX(),cornerY=panel.getY();
        MotionEvent down=MotionEvent.obtain(1000,1000,MotionEvent.ACTION_DOWN,130,55,0);
        MotionEvent move=MotionEvent.obtain(1000,1040,MotionEvent.ACTION_MOVE,55,15,0);
        panel.dispatchTouchEvent(down);
        panel.dispatchTouchEvent(move);
        down.recycle();
        move.recycle();
        assertTrue(panel.getX()<cornerX);
        mini.pip(true);
        size(mini,240,135);
        assertEquals(0f,panel.getX(),.01f);
        assertEquals(0f,panel.getY(),.01f);
        assertEquals(240,panel.getWidth());
        assertEquals(135,panel.getHeight());
        mini.pip(false);
        size(mini,360,740);
        assertEquals(cornerX,panel.getX(),.01f);
        assertEquals(cornerY,panel.getY(),.01f);
    }
}

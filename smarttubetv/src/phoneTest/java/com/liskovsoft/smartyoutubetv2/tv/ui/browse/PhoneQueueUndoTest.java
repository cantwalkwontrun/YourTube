package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.view.View;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import java.util.Arrays;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhoneQueueUndoTest {
    private Playlist queue;

    @Before public void setup(){
        queue=Playlist.instance();
        queue.clear();
        queue.setCurrent(Video.from("playing"));
    }
    @After public void reset(){queue.clear();}

    @Test public void undoPillRestoresOccurrenceOnceAndPreservesLoop(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        View root=activity.findViewById(android.R.id.content);
        Video next=Video.from("next");
        queue.restoreTail(Arrays.asList(next));
        assertTrue(queue.queueControl(queue.orderRevision(),"loopQueue"));
        Playlist.Removal removal=queue.removeQueueRow(queue.orderRevision(),1,next.videoId);
        assertNotNull(removal);
        assertFalse(queue.isLoopingQueue());
        PhoneNotice.removed(activity,()->assertTrue(removal.undo()));
        TextView pill=root.findViewWithTag("phone.notice");
        assertTrue(pill.getText().toString().contains("Undo"));
        PhoneNotice.show(activity,"Download complete");
        assertSame(pill,root.findViewWithTag("phone.notice"));
        assertEquals("Download complete",((TextView)root.findViewWithTag("phone.notice.secondary")).getText().toString());
        pill.performClick();
        assertNull(pill.getParent());
        assertSame(next,queue.getNext());
        assertTrue(queue.isLoopingQueue());
        assertFalse(removal.undo());
    }

    @Test public void staleOrReplacedUndoCannotReinsertAnItem(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        View root=activity.findViewById(android.R.id.content);
        Video next=Video.from("next");
        queue.restoreTail(Arrays.asList(next));
        Playlist.Removal removal=queue.removeQueueRow(queue.orderRevision(),1,next.videoId);
        PhoneNotice.removed(activity,()->fail("Replaced pill handled a tap"));
        TextView old=root.findViewWithTag("phone.notice");
        PhoneNotice.queue(activity,"Added to queue");
        old.performClick();
        queue.schedule(Video.from("replacement"),false);
        assertFalse(removal.undo());
        assertEquals("replacement",queue.getNext().videoId);
    }

    private JSONObject respond(NearbyLink tv,JSONObject command)throws Exception{
        String receiver=ReflectionHelpers.getField(tv,"instance");
        JSONObject request=new JSONObject().put("receiver",receiver).put("protocol",2)
                .put("fullQueue",true).put("cmd",command);
        return ReflectionHelpers.callInstanceMethod(tv,"respond",
                ReflectionHelpers.ClassParameter.from(JSONObject.class,request));
    }

    @Test public void castUndoIsBoundToTheReceiptAndRestoresTheCorrectDuplicate()throws Exception{
        NearbyLink tv=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(Context.class,RuntimeEnvironment.getApplication()));
        ReflectionHelpers.setField(tv,"casting",true);
        Video a=Video.from("same"),b=Video.from("same");
        queue.restoreTail(Arrays.asList(a,b));
        JSONObject remove=new JSONObject().put("action","editRow").put("value",0).put("index",2)
                .put("id",b.videoId).put("revision",queue.orderRevision()).put("op","remove");
        assertTrue(respond(tv,remove).optBoolean("undoRemoval"));
        assertTrue(respond(tv,remove).optBoolean("undoRemoval"));
        assertEquals(2,queue.queueSize());
        JSONObject undo=new JSONObject().put("action","undoRemoval").put("value",queue.orderRevision())
                .put("id","wrong").put("op","stale");
        assertTrue(respond(tv,undo).has("error"));
        assertEquals(2,queue.queueSize());
        undo.put("id","remove").put("op","undo");
        assertEquals("Restored to queue",NearbyQueue.confirmation(undo,respond(tv,undo)));
        assertFalse(respond(tv,undo).has("error"));
        assertEquals(3,queue.queueSize());
        assertSame(a,queue.getAll().get(1));
        assertSame(b,queue.getAll().get(2));
    }
}

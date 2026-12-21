package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.app.Application;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.CommentsReceiver;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhoneThreadsTest {
    @Test public void threadListIsDirectScrollContent(){
        Application app=RuntimeEnvironment.getApplication();
        LinearLayout root=new LinearLayout(app);
        ScrollView scroll=new ScrollView(app);
        LinearLayout list=new LinearLayout(app);
        root.addView(scroll);
        scroll.addView(list);
        CommentsReceiver receiver=(CommentsReceiver)java.lang.reflect.Proxy.newProxyInstance(
                CommentsReceiver.class.getClassLoader(),new Class<?>[]{CommentsReceiver.class},(proxy,method,args)->null);
        new PhoneThreads(list,receiver);
        assertSame(list,scroll.getChildAt(0));
    }
    @Test public void replyVotesWorkWithoutANestedThread(){
        Application app=RuntimeEnvironment.getApplication();
        java.util.List<String> calls=new java.util.ArrayList<>();
        CommentsReceiver receiver=(CommentsReceiver)java.lang.reflect.Proxy.newProxyInstance(
                CommentsReceiver.class.getClassLoader(),new Class<?>[]{CommentsReceiver.class},(proxy,method,args)->{
                    calls.add(method.getName());
                    return null;
                });
        PhoneThreads threads=new PhoneThreads(new LinearLayout(app),receiver);
        CommentItem reply=(CommentItem)java.lang.reflect.Proxy.newProxyInstance(
                CommentItem.class.getClassLoader(),new Class<?>[]{CommentItem.class},(proxy,method,args)->{
                    if(method.getReturnType()==boolean.class)return method.getName().equals("canVote") || method.getName().equals("isDisliked");
                    return null;
                });
        PhoneThreads.CommentVote vote=threads.new CommentVote(reply);
        assertTrue(vote.getChildAt(1).isSelected());
        assertEquals("Remove dislike",vote.getChildAt(1).getContentDescription());
        calls.clear();
        vote.getChildAt(0).performClick();
        vote.getChildAt(1).performClick();
        assertEquals(java.util.Arrays.asList("onCommentLongClicked","onCommentDislike"),calls);
    }
    @Test public void replyLabels(){
        assertEquals("1 reply",PhoneThreads.replyLabel("1"));
        assertEquals("48 replies",PhoneThreads.replyLabel("48"));
        assertEquals("11 replies",PhoneThreads.replyLabel("11\u00a0replies"));
        assertEquals("View replies",PhoneThreads.replyLabel(null));
    }
}

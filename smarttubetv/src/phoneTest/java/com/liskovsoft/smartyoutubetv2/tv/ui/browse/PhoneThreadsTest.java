package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.app.Application;
import android.app.Activity;
import android.app.Dialog;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowValueAnimator;
import org.robolectric.util.ReflectionHelpers;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;
import com.liskovsoft.mediaserviceinterfaces.data.CommentGroup;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.CommentsReceiver;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CommentsController;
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
    private static CommentGroup emptyPage(String next){
        return new CommentGroup(){
            public java.util.List<CommentItem> getComments(){return java.util.Collections.emptyList();}
            public String getNextCommentsKey(){return next;}
        };
    }
    private static final class ScrollingComments {
        final Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        final ScrollView scroll=new ScrollView(host);
        final LinearLayout list=new LinearLayout(host);
        final java.util.List<String> loads=new java.util.ArrayList<>();
        final PhoneThreads threads;
        ScrollingComments(){
            list.setOrientation(LinearLayout.VERTICAL);
            scroll.addView(list);
            host.setContentView(scroll,new ViewGroup.LayoutParams(320,240));
            threads=new PhoneThreads(list,(CommentsReceiver)java.lang.reflect.Proxy.newProxyInstance(
                    CommentsReceiver.class.getClassLoader(),new Class<?>[]{CommentsReceiver.class},(p,m,args)->{
                        if(m.getName().equals("onLoadMore"))loads.add(((CommentGroup)args[0]).getNextCommentsKey());
                        if(m.getName().equals("getErrorMessage"))return "No comments";
                        return null;
                    }));
        }
        void layout(){
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            scroll.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(240,View.MeasureSpec.EXACTLY));
            scroll.layout(0,0,320,240);
            scroll.getViewTreeObserver().dispatchOnGlobalLayout();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        }
    }
    @Test @Config(qualifiers="mdpi")
    public void scrollingNearTheEndRequestsOnceAndRetriesOnlyOnTap(){
        ScrollingComments f=new ScrollingComments();
        f.list.addView(new View(f.host),-1,1200);
        f.threads.onCommentGroup(emptyPage("A"));
        f.layout();
        assertTrue(f.loads.isEmpty());
        f.scroll.scrollTo(0,850);
        ReflectionHelpers.callInstanceMethod(f.scroll.getViewTreeObserver(),"dispatchOnScrollChanged");
        ReflectionHelpers.callInstanceMethod(f.scroll.getViewTreeObserver(),"dispatchOnScrollChanged");
        f.layout();
        assertEquals(java.util.Collections.singletonList("A"),f.loads);
        f.threads.onCommentGroup(null);
        f.layout();
        assertEquals(1,f.loads.size());
        assertEquals("Retry comments",((android.widget.Button)f.list.getChildAt(1)).getText().toString());
        assertTrue(f.list.getChildAt(1).performClick());
        assertEquals(java.util.Arrays.asList("A","A"),f.loads);
        f.threads.onCommentGroup(emptyPage("A"));
        f.layout();
        assertEquals(1,f.list.getChildCount());
        assertEquals(2,f.loads.size());
    }
    @Test public void shortPagesFillViewportButEmptyPagesCannotLoop(){
        ScrollingComments f=new ScrollingComments();
        for(String key:new String[]{"A","B","C"}){
            f.threads.onCommentGroup(emptyPage(key));
            f.layout();
        }
        assertEquals(java.util.Arrays.asList("A","B"),f.loads);
        assertTrue(f.list.getChildAt(0).performClick());
        assertEquals(java.util.Arrays.asList("A","B","C"),f.loads);
    }
    @Test public void collapsedAndDetachedConversationsNeverFetchInBackground(){
        ScrollingComments f=new ScrollingComments();
        LinearLayout nested=new LinearLayout(f.host);
        f.list.addView(nested,-1,-2);
        nested.setVisibility(View.GONE);
        ReflectionHelpers.callInstanceMethod(f.threads,"nextPage",from(LinearLayout.class,nested),
                from(int.class,0),from(Runnable.class,()->f.loads.add("reply")));
        f.layout();
        assertTrue(f.loads.isEmpty());
        nested.setVisibility(View.VISIBLE);
        f.layout();
        assertEquals(java.util.Collections.singletonList("reply"),f.loads);
        f.threads.onCommentGroup(emptyPage("root"));
        f.scroll.removeView(f.list);
        f.layout();
        assertEquals(1,f.loads.size());
    }
    @Test public void failedPageRetriesItsCursorButACycleEndsTheList(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        LinearLayout list=new LinearLayout(host);
        host.setContentView(list);
        java.util.List<String> loads=new java.util.ArrayList<>();
        CommentsReceiver receiver=(CommentsReceiver)java.lang.reflect.Proxy.newProxyInstance(
                CommentsReceiver.class.getClassLoader(),new Class<?>[]{CommentsReceiver.class},(proxy,method,args)->{
                    if(method.getName().equals("onLoadMore"))loads.add(((CommentGroup)args[0]).getNextCommentsKey());
                    if(method.getName().equals("getErrorMessage"))return "No comments";
                    return null;
                });
        PhoneThreads threads=new PhoneThreads(list,receiver);
        String[] pages={"A",null,"B","A"};
        String[] labels={"More comments","Retry comments","More comments","No comments"};
        for(int i=0;i<pages.length;i++){
            threads.onCommentGroup(pages[i]==null?null:emptyPage(pages[i]));
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(1,list.getChildCount());
            android.widget.TextView item=(android.widget.TextView)list.getChildAt(0);
            assertEquals(labels[i],item.getText().toString());
            if(i<pages.length-1){
                assertTrue(item.performClick());
                assertFalse("A queued second tap must not request another page",item.performClick());
            }else assertFalse(item.isClickable());
        }
        assertEquals(java.util.Arrays.asList("A","A","B"),loads);
    }
    @Test @Config(qualifiers="w320dp-h640dp-port-mdpi",shadows=PhoneMenuHighlightTest.RealStates.class)
    public void moreCommentsIsAHighlightedButtonWithALeadingIconInBothDirections(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        CommentsReceiver receiver=(CommentsReceiver)java.lang.reflect.Proxy.newProxyInstance(
                CommentsReceiver.class.getClassLoader(),new Class<?>[]{CommentsReceiver.class},(p,m,args)->null);
        for(boolean rtl:new boolean[]{false,true}){
            LinearLayout list=new LinearLayout(host);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setLayoutDirection(rtl?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
            host.setContentView(list);
            new PhoneThreads(list,receiver).onCommentGroup(emptyPage("next"));
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            list.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            list.layout(0,0,320,list.getMeasuredHeight());
            android.widget.Button button=(android.widget.Button)list.getChildAt(0);
            assertEquals("More comments",button.getText().toString());
            assertTrue(button.isClickable() && button.isFocusable());
            assertTrue(button.getWidth()>=280 && button.getHeight()>=48);
            assertNotNull(button.getCompoundDrawables()[rtl?2:0]);
            assertTrue(button.getCompoundDrawablePadding()>0);
            assertNotNull(button.getBackground());
            android.graphics.drawable.Drawable idle=button.getForeground().getCurrent();
            button.setPressed(true);
            assertNotSame(idle,button.getForeground().getCurrent());
            button.setPressed(false);
        }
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
    @Test @Config(qualifiers="w360dp-h740dp-port-mdpi")
    public void replySheetDismissesFromAnActionWithoutHidingTheReply(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        ShadowValueAnimator.setDurationScale(0f);
        CommentsReceiver receiver=(CommentsReceiver)java.lang.reflect.Proxy.newProxyInstance(
                CommentsReceiver.class.getClassLoader(),new Class<?>[]{CommentsReceiver.class},(p,m,args)->null);
        LinearLayout list=new LinearLayout(host);
        PhoneThreads threads=new PhoneThreads(list,receiver);
        CommentItem reply=(CommentItem)java.lang.reflect.Proxy.newProxyInstance(
                CommentItem.class.getClassLoader(),new Class<?>[]{CommentItem.class},(p,m,args)->{
                    if(m.getReturnType()==boolean.class)return false;
                    if(m.getName().equals("getId"))return "reply-id";
                    if(m.getName().equals("getAuthorName"))return "Author";
                    return null;
                });
        View row=ReflectionHelpers.callInstanceMethod(threads,"comment",from(CommentItem.class,reply),from(int.class,1));
        list.removeAllViews();
        list.addView(row);
        host.setContentView(list);
        java.util.ArrayList<View> options=new java.util.ArrayList<>();
        row.findViewsWithText(options,"Comment options for Author",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        View menu=options.get(0);
        assertTrue(menu.isFocusable());
        menu.performClick();
        Dialog dialog=ShadowDialog.getLatestDialog();
        ViewGroup root=dialog.findViewById(android.R.id.content);
        ScrollView sheet=(ScrollView)root.getChildAt(0);
        sheet.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(400,View.MeasureSpec.AT_MOST));
        sheet.layout(0,0,360,sheet.getMeasuredHeight());
        ViewGroup items=(ViewGroup)sheet.getChildAt(0);
        View hide=items.getChildAt(items.getChildCount()-1);
        assertTrue(hide.isFocusable());
        int start=hide.getTop()+hide.getHeight()/2;
        long time=0;
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP}){
            MotionEvent e=MotionEvent.obtain(0,time+=20,action,140,action==MotionEvent.ACTION_DOWN?start:start+70,0);
            sheet.dispatchTouchEvent(e);
            e.recycle();
        }
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertFalse(dialog.isShowing());
        assertEquals(View.VISIBLE,row.getVisibility());
        menu.performClick();
        dialog=ShadowDialog.getLatestDialog();
        // Let the new window attach so Android can track Back across down and up.
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(dialog.isShowing());
        assertTrue(dialog.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BACK)));
        assertTrue(dialog.isShowing());
        assertTrue(dialog.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BACK)));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertFalse(dialog.isShowing());
        assertEquals(View.VISIBLE,row.getVisibility());

        // Advancing to the next video detaches the old conversation and its options.
        menu.performClick();
        dialog=ShadowDialog.getLatestDialog();
        assertTrue(dialog.isShowing());
        host.setContentView(new View(host));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertFalse(dialog.isShowing());
        menu.performClick();
        Dialog latest=ShadowDialog.getLatestDialog();
        assertTrue(latest==null || !latest.isShowing());
    }

    @Test @Config(qualifiers="w320dp-h640dp-port-mdpi")
    public void narrowRepliesKeepTheirTargetAndReceiveVotesWithoutAnId(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        CommentsReceiver receiver=(CommentsReceiver)java.lang.reflect.Proxy.newProxyInstance(
                CommentsReceiver.class.getClassLoader(),new Class<?>[]{CommentsReceiver.class},(p,m,args)->null);
        LinearLayout list=new LinearLayout(host);
        PhoneThreads threads=new PhoneThreads(list,receiver);
        boolean[] liked={false};
        CommentItem reply=(CommentItem)java.lang.reflect.Proxy.newProxyInstance(
                CommentItem.class.getClassLoader(),new Class<?>[]{CommentItem.class},(p,m,args)->{
                    if(m.getName().equals("getNestedCommentsKey"))return "nested";
                    if(m.getName().equals("getLikeCount"))return "123456789";
                    if(m.getName().equals("getReplyCount"))return "9";
                    if(m.getName().equals("isLiked"))return liked[0];
                    if(m.getReturnType()==boolean.class)return m.getName().equals("canVote");
                    return null;
                });
        View row=ReflectionHelpers.callInstanceMethod(threads,"comment",from(CommentItem.class,reply),from(int.class,1));
        list.removeAllViews();
        list.addView(row);
        host.setContentView(list);
        java.util.ArrayList<View> labels=new java.util.ArrayList<>();
        row.findViewsWithText(labels,"9 replies",View.FIND_VIEWS_WITH_TEXT);
        View toggle=labels.get(0);
        LinearLayout tools=(LinearLayout)toggle.getParent();
        for(int width:new int[]{208,440}){
            row.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            assertTrue(toggle.getMeasuredWidth()>=48);
            assertEquals(width==208?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL,tools.getOrientation());
        }
        View like=((ViewGroup)tools.getChildAt(0)).getChildAt(0);
        assertFalse(like.isSelected());
        liked[0]=true;
        threads.onSync(reply);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(like.isSelected());
    }

    @Test @Config(qualifiers="w360dp-h740dp-port-mdpi")
    public void commentMenuClearsTextAndVotesOnBothSides(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        CommentsReceiver receiver=(CommentsReceiver)java.lang.reflect.Proxy.newProxyInstance(
                CommentsReceiver.class.getClassLoader(),new Class<?>[]{CommentsReceiver.class},(p,m,args)->null);
        PhoneThreads threads=new PhoneThreads(new LinearLayout(host),receiver);
        CommentItem item=(CommentItem)java.lang.reflect.Proxy.newProxyInstance(
                CommentItem.class.getClassLoader(),new Class<?>[]{CommentItem.class},(p,m,args)->{
                    if(m.getName().equals("getNestedCommentsKey"))return "thread";
                    if(m.getName().equals("getMessage"))return "Comment";
                    if(m.getReturnType()==boolean.class)return m.getName().equals("canVote");
                    return null;
                });
        for(boolean rtl:new boolean[]{false,true}){
            ViewGroup row=ReflectionHelpers.callInstanceMethod(threads,"comment",from(CommentItem.class,item),from(int.class,0));
            row.setLayoutDirection(rtl?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
            host.setContentView(row);
            row.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            row.layout(0,0,360,row.getMeasuredHeight());
            ViewGroup block=(ViewGroup)row.getChildAt(1);
            ViewGroup body=(ViewGroup)block.getChildAt(0);
            View menu=block.getChildAt(1);
            assertEquals(rtl?0:block.getWidth()-48,menu.getLeft());
            for(int i=0;i<2;i++){
                View section=body.getChildAt(i);
                if(rtl)assertEquals(menu.getRight(),section.getLeft()+section.getPaddingLeft());
                else assertEquals(menu.getLeft(),section.getRight()-section.getPaddingRight());
            }
            ViewGroup tools=(ViewGroup)body.getChildAt(1);
            android.widget.TextView toggle=(android.widget.TextView)tools.getChildAt(1);
            assertEquals("View replies",toggle.getText().toString());
            assertTrue(toggle.getCompoundDrawables()[rtl?0:2].isAutoMirrored());
        }
    }

    @Test public void reopeningAThreadWithoutAnIdRestoresTheConfirmedVote(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        CommentsController controller=new CommentsController(host,null);
        CommentsReceiver receiver=controller.inlineComments();
        CommentItem original=(CommentItem)java.lang.reflect.Proxy.newProxyInstance(
                CommentItem.class.getClassLoader(),new Class<?>[]{CommentItem.class},(p,m,args)->
                    m.getName().equals("getNestedCommentsKey")?"thread-cursor":null);
        CommentItem confirmed=(CommentItem)java.lang.reflect.Proxy.newProxyInstance(
                CommentItem.class.getClassLoader(),new Class<?>[]{CommentItem.class},(p,m,args)->null);
        java.util.Map<String,CommentItem> votes=ReflectionHelpers.getField(controller,"confirmedVotes");
        votes.put("thread-cursor",confirmed);
        assertSame(confirmed,receiver.confirmed(original));
        assertSame(confirmed,controller.inlineComments().confirmed(original));
        controller.onNewVideo(null);
        assertSame(original,receiver.confirmed(original));
    }

    @Test public void hidingLastRootShowsEmptyStateOnlyAfterPaginationEnds(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        CommentsReceiver receiver=(CommentsReceiver)java.lang.reflect.Proxy.newProxyInstance(
                CommentsReceiver.class.getClassLoader(),new Class<?>[]{CommentsReceiver.class},(p,m,args)->
                    m.getName().equals("getErrorMessage")?"No comments":null);
        for(String next:new String[]{null,"more"}){
            LinearLayout list=new LinearLayout(host);
            host.setContentView(list);
            PhoneThreads threads=new PhoneThreads(list,receiver);
            CommentItem root=(CommentItem)java.lang.reflect.Proxy.newProxyInstance(
                    CommentItem.class.getClassLoader(),new Class<?>[]{CommentItem.class},(p,m,args)->{
                        if(m.getName().equals("getId"))return "last-root-"+next;
                        if(m.getName().equals("getMessage"))return "Comment";
                        if(m.getReturnType()==boolean.class)return false;
                        return null;
                    });
            threads.onCommentGroup(new CommentGroup(){
                public java.util.List<CommentItem> getComments(){return java.util.Collections.singletonList(root);}
                public String getNextCommentsKey(){return next;}
            });
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            java.util.ArrayList<View> labels=new java.util.ArrayList<>();
            list.findViewsWithText(labels,"Comment options",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            labels.get(0).performClick();
            labels.clear();
            ShadowDialog.getLatestDialog().getWindow().getDecorView().findViewsWithText(labels,"Hide comment",View.FIND_VIEWS_WITH_TEXT);
            labels.get(0).performClick();
            assertTrue(PhoneThreads.hidden(host).contains(root.getId()));
            if(next!=null){
                assertEquals(1,list.getChildCount());
                android.widget.Button more=(android.widget.Button)list.getChildAt(0);
                assertEquals("More comments",more.getText().toString());
                assertTrue(more.performClick());
                threads.onCommentGroup(emptyPage(null));
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            }
            assertEquals(1,list.getChildCount());
            assertEquals("No comments",((android.widget.TextView)list.getChildAt(0)).getText().toString());
        }
    }

    @Test public void hidingLastReplyOffersRetryOnReopen(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        LinearLayout list=new LinearLayout(host);
        host.setContentView(list);
        CommentsReceiver receiver=(CommentsReceiver)java.lang.reflect.Proxy.newProxyInstance(
                CommentsReceiver.class.getClassLoader(),new Class<?>[]{CommentsReceiver.class},(p,m,args)->null);
        PhoneThreads threads=new PhoneThreads(list,receiver);
        CommentItem parent=(CommentItem)java.lang.reflect.Proxy.newProxyInstance(
                CommentItem.class.getClassLoader(),new Class<?>[]{CommentItem.class},(p,m,args)->{
                    if(m.getName().equals("getNestedCommentsKey"))return "first-page";
                    if(m.getReturnType()==boolean.class)return false;
                    return null;
                });
        CommentItem reply=(CommentItem)java.lang.reflect.Proxy.newProxyInstance(
                CommentItem.class.getClassLoader(),new Class<?>[]{CommentItem.class},(p,m,args)->{
                    if(m.getName().equals("getId"))return "last-reply";
                    if(m.getReturnType()==boolean.class)return false;
                    return null;
                });
        View row=ReflectionHelpers.callInstanceMethod(threads,"comment",from(CommentItem.class,parent),from(int.class,0));
        list.addView(row);
        java.util.ArrayList<View> labels=new java.util.ArrayList<>();
        row.findViewsWithText(labels,"View replies",View.FIND_VIEWS_WITH_TEXT);
        View toggle=labels.get(0);
        ViewGroup body=(ViewGroup)toggle.getParent().getParent();
        ViewGroup replies=(ViewGroup)body.getChildAt(body.getChildCount()-1);
        View child=ReflectionHelpers.callInstanceMethod(threads,"comment",from(CommentItem.class,reply),from(int.class,1));
        replies.addView(child);
        toggle.performClick();
        labels.clear();
        child.findViewsWithText(labels,"Comment options",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        labels.get(0).performClick();
        labels.clear();
        ShadowDialog.getLatestDialog().getWindow().getDecorView().findViewsWithText(labels,"Hide comment",View.FIND_VIEWS_WITH_TEXT);
        labels.get(0).performClick();
        assertTrue(PhoneThreads.hidden(host).contains("last-reply"));
        toggle.performClick();
        toggle.performClick();
        assertEquals(View.VISIBLE,replies.getVisibility());
        assertEquals("No replies available",((android.widget.TextView)replies.getChildAt(0)).getText().toString());
        assertEquals("Try again",((android.widget.TextView)replies.getChildAt(1)).getText().toString());
        assertTrue(replies.getChildAt(1).isClickable());
    }

    @Test public void replyLabels(){
        assertEquals("1 reply",PhoneThreads.replyLabel("1"));
        assertEquals("48 replies",PhoneThreads.replyLabel("48"));
        assertEquals("11 replies",PhoneThreads.replyLabel("11\u00a0replies"));
        assertEquals("View replies",PhoneThreads.replyLabel(null));
    }
}

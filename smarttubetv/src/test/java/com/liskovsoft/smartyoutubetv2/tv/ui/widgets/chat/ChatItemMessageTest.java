package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.chat;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,manifest=Config.NONE)
public class ChatItemMessageTest {
    private CommentItem fake(int repeats){
        return (CommentItem)java.lang.reflect.Proxy.newProxyInstance(CommentItem.class.getClassLoader(),
            new Class[]{CommentItem.class},(o,m,args)->{
                switch(m.getName()){
                    case "getMessage":return String.join("",Collections.nCopies(repeats,"Sample message. "));
                    case "getAuthorName":return "Sample";
                    case "getId":return "original-comment-id";
                    case "getNestedCommentsKey":return "synthetic-thread";
                    case "isDisliked":case "canVote":return true;
                    case "voteParams":return "synthetic-action";
                    default:if(m.getReturnType()==boolean.class)return false;
                    return null;
                }
            });
    }
    @Test public void shortCommentControl(){
        CommentItem original=fake(2);
        assertSame(original,ChatItemMessage.fromSplit(RuntimeEnvironment.getApplication(),original).get(0).getCommentItem());
    }
    @Test public void longCommentIdentity(){
        CommentItem original=fake(120);
        List<ChatItemMessage> lines=ChatItemMessage.fromSplit(RuntimeEnvironment.getApplication(),original);
        assertTrue(lines.size()>1);
        for(ChatItemMessage line:lines)assertEquals(original.getId(),line.getCommentItem().getId());
    }
    @Test public void longCommentVoteState(){
        CommentItem original=fake(120);
        List<ChatItemMessage> lines=ChatItemMessage.fromSplit(RuntimeEnvironment.getApplication(),original);
        assertTrue(lines.size()>1);
        assertTrue("Dislike state lost on split",lines.get(0).getCommentItem().isDisliked());
    }

    @Test public void displayKeysUniqueAndStableAcrossVoteRefresh(){
        CommentItem original=fake(170);
        List<ChatItemMessage> rows=ChatItemMessage.fromSplit(RuntimeEnvironment.getApplication(),original);
        List<ChatItemMessage> refreshed=ChatItemMessage.fromSplit(RuntimeEnvironment.getApplication(),fake(170));
        Set<String> keys=new HashSet<>();
        for(int i=0;i<rows.size();i++){
            ChatItemMessage row=rows.get(i);
            assertSame(original,row.getCommentItem());
            assertTrue(keys.add(row.getId()));
            assertEquals(row.getId(),refreshed.get(i).getId());
            assertEquals("synthetic-action",row.getCommentItem().voteParams(true,true));
            assertEquals("synthetic-thread",row.getCommentItem().getNestedCommentsKey());
            assertTrue(row.getText().length()<800);
        }
    }
}

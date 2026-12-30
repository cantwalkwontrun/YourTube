package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.*;
import com.liskovsoft.smartyoutubetv2.tv.R;
import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.CommentGroup;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.CommentsReceiver;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.HiddenComments;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import java.util.*;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.disposables.Disposable;
import static com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CommentsController.voteKey;

/** Each conversation owns its reply cursor, independent of top-level pagination. */
final class PhoneThreads implements CommentsReceiver.Callback {
    private final LinearLayout list;
    private final Context context;
    private final CommentsReceiver receiver;
    private final boolean compact;
    private final CompositeDisposable requests=new CompositeDisposable();
    private final Map<String,CommentVote> votes=new HashMap<>();
    private final Set<String> roots=new HashSet<>();
    private final Set<String> commentPages=new HashSet<>();
    private android.app.Dialog optionsSheet;
    private final View loading;
    private CommentGroup previous;
    private int emptyPages;
    PhoneThreads(LinearLayout list,CommentsReceiver receiver){
        this.list=list;
        context=list.getContext();
        this.receiver=receiver;
        compact="1".equals(AppPrefs.instance(context).getProfileData("mobile.v1.compactComments"));
        loading=new LoadingLogo(context);
        list.addView(loading,-1,dp(64));
        list.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(View v){}
            @Override public void onViewDetachedFromWindow(View v){
                requests.dispose();
                receiver.setCallback(null);
                if(optionsSheet!=null)optionsSheet.dismiss();
            }
        });
        receiver.setCallback(this);
        receiver.onStart();
    }
    private int dp(int n){return Math.round(n*context.getResources().getDisplayMetrics().density);}
    private int textSize(int size){
        return size+("1".equals(AppPrefs.instance(context).getProfileData("mobile.v1.large"))?2:0);
    }
    private TextView text(CharSequence value,int size,int color){
        TextView view=new TextView(context);
        view.setText(value);view.setTextColor(color);view.setTextSize(textSize(size));
        view.setIncludeFontPadding(false);
        return view;
    }
    private TextView action(String label){
        TextView t=text(label,13,0xffeeeeee);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPaddingRelative(0,0,dp(10),0);
        t.setMinHeight(dp(48));
        PhoneMotion.responsive(t);
        return t;
    }
    private void nextPage(LinearLayout parent,int emptyCount,Runnable fetch){
        ViewParent ancestor=parent.getParent();
        while(ancestor!=null && !(ancestor instanceof ScrollView))ancestor=ancestor.getParent();
        // Don't keep chasing fresh cursors if the server only sends hidden or repeated rows.
        if(ancestor==null || emptyCount>=3){
            boolean root=parent==list;
            pageButton(parent,root?"More comments":"More replies",root?R.drawable.yt_pref_chat:R.drawable.yt_action_down,()->{
                if(root)emptyPages=0;else ((ReplyList)parent).emptyPages=0;
                fetch.run();
            });
            return;
        }
        parent.addView(new PageTrigger((ScrollView)ancestor,fetch),-1,1);
    }

    // Each continuation owns one marker. Only fetch while its thread is open and near the viewport.
    private final class PageTrigger extends View implements ViewTreeObserver.OnGlobalLayoutListener,
            ViewTreeObserver.OnScrollChangedListener,Runnable {
        private final ScrollView scroll;
        private final Runnable fetch;
        private final Rect bounds=new Rect();
        private boolean queued;

        PageTrigger(ScrollView scroll,Runnable fetch){
            super(PhoneThreads.this.context);
            this.scroll=scroll;
            this.fetch=fetch;
        }
        @Override protected void onAttachedToWindow(){
            super.onAttachedToWindow();
            getViewTreeObserver().addOnGlobalLayoutListener(this);
            getViewTreeObserver().addOnScrollChangedListener(this);
        }
        @Override protected void onDetachedFromWindow(){
            getViewTreeObserver().removeOnGlobalLayoutListener(this);
            getViewTreeObserver().removeOnScrollChangedListener(this);
            removeCallbacks(this);
            queued=false;
            super.onDetachedFromWindow();
        }
        private boolean nearEnd(){
            if(requests.isDisposed() || !isAttachedToWindow() || !isShown() || getHeight()==0 || scroll.getHeight()==0)return false;
            getDrawingRect(bounds);
            scroll.offsetDescendantRectToMyCoords(this,bounds);
            int y=bounds.top-scroll.getScrollY();
            return y>=0 && y<=scroll.getHeight()+dp(160);
        }
        @Override public void onGlobalLayout(){onScrollChanged();}
        @Override public void onScrollChanged(){
            if(!queued && nearEnd())queued=post(this);
        }
        @Override public void run(){
            queued=false;
            if(!nearEnd())return;
            ((ViewGroup)getParent()).removeView(this);
            fetch.run();
        }
    }
    private void pageButton(LinearLayout parent,String title,int icon,Runnable click){
        boolean root=parent==list;
        Button button=new Button(context,null,0);
        button.setText(title);
        button.setTextColor(0xfff1f1f1);
        button.setTextSize(textSize(root?15:14));
        button.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        button.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        button.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        button.setMinHeight(dp(48));
        android.graphics.drawable.GradientDrawable fill=new android.graphics.drawable.GradientDrawable();
        fill.setColor(0xff272727);
        fill.setCornerRadius(dp(12));
        button.setBackground(fill);
        button.setClipToOutline(true);
        int inset=dp(root?14:10);
        button.setPaddingRelative(inset,dp(8),inset,dp(8));
        SettingsIcons.attachResource(button,icon,dp(20),dp(10));
        PhoneMotion.responsive(button);
        button.setOnClickListener(v->{
            if(requests.isDisposed() || v.getParent()!=parent)return;
            v.setOnClickListener(null);
            parent.removeView(v);
            click.run();
        });
        LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,-2);
        int margin=dp(root?12:4);
        row.setMargins(margin,dp(6),margin,dp(6));
        parent.addView(button,row);
    }
    @Override public void onBackup(CommentsReceiver.Backup backup){}
    @Override public void onSync(CommentItem item){
        list.post(()->{
            if(requests.isDisposed())return;
            CommentVote view=votes.get(voteKey(item));
            if(view!=null)view.bind(item);
        });
    }
    @Override public void onCommentGroup(CommentGroup group){
        list.post(()->{
            if(requests.isDisposed())return;
            list.removeView(loading);
            if(group==null || group.getComments()==null){
                pageButton(list,"Retry comments",R.drawable.yt_action_refresh,()->{
                    list.addView(loading,-1,dp(64));
                    if(previous==null)receiver.onStart();else receiver.onLoadMore(previous);
                });
                return;
            }
            previous=group;
            Set<String> hiddenIds=hidden(context);
            int before=list.getChildCount();
            for(CommentItem item:group.getComments()){
                if(item==null || TextUtils.isEmpty(item.getMessage()) || hiddenIds.contains(item.getId()))continue;
                if(item.getId()!=null && !roots.add(item.getId()))continue;
                ThreadRow row=comment(item,0);
                list.addView(row,-1,-2);
            }
            emptyPages=list.getChildCount()==before?emptyPages+1:0;
            // Stop repeated continuations, including cycles. A failed page can still retry.
            String next=group.getNextCommentsKey();
            if(!TextUtils.isEmpty(next) && commentPages.add(next))
                nextPage(list,emptyPages,()->{
                    list.addView(loading,-1,dp(52));
                    receiver.onLoadMore(group);
                });
            showEmptyIfNeeded();
        });
    }
    private void showEmptyIfNeeded(){
        if(list.getChildCount()==0)list.addView(text(receiver.getErrorMessage(),14,0xffbbbbc5));
    }
    final class CommentVote extends LinearLayout {
        private final ImageView thumb,down;
        private final LinearLayout up;
        private final TextView count;
        private CommentItem bound;
        private android.animation.ObjectAnimator bounce;

        CommentVote(CommentItem item){
            super(context);
            setGravity(Gravity.CENTER_VERTICAL);
            up=new LinearLayout(context);
            up.setGravity(Gravity.CENTER_VERTICAL);
            up.setMinimumWidth(dp(48));
            addView(up,-2,dp(48));
            thumb=new ImageView(context);
            up.addView(thumb,dp(17),dp(17));
            count=text("",11,Color.WHITE);
            count.setPaddingRelative(dp(5),0,dp(10),0);
            count.setSingleLine(true);
            count.setMaxWidth(dp(65));
            count.setEllipsize(TextUtils.TruncateAt.END);
            up.addView(count,-2,-2);
            down=new ImageView(context);
            down.setPadding(dp(15),dp(15),dp(15),dp(15));
            addView(down,dp(48),dp(48));
            PhoneMotion.responsive(up);
            PhoneMotion.responsive(down);
            up.setOnClickListener(v->receiver.onCommentLongClicked(bound));
            down.setOnClickListener(v->receiver.onCommentDislike(bound));
            CommentItem confirmed=receiver.confirmed(item);
            bind(confirmed!=null?confirmed:item);
        }

        void bind(CommentItem item){
            boolean liked=item.isLiked();
            boolean disliked=item.isDisliked();
            boolean animate=bound!=null && ((liked && !up.isSelected()) || (disliked && !down.isSelected()))
                    && isShown() && YourTubeMotion.enabled(this);
            bound=item;
            up.setSelected(liked);
            down.setSelected(disliked);
            down.setImageResource(disliked?R.drawable.phone_thumb_filled:R.drawable.phone_watch_dislike);

            down.setContentDescription(disliked?"Remove dislike":"Dislike comment");
            thumb.setImageResource(liked?R.drawable.phone_thumb_filled:R.drawable.phone_watch_like);
            count.setText(item.getLikeCount());
            String label=liked?"Remove like":"Like comment";
            boolean enabled=item.canVote();
            if(!enabled)label="Likes";
            up.setEnabled(enabled);
            down.setVisibility(enabled?VISIBLE:GONE);
            up.setContentDescription(label+(TextUtils.isEmpty(item.getLikeCount())?"":", "+item.getLikeCount()));
            if(bounce!=null){
                bounce.end();
                bounce=null;
            }
            down.setRotation(disliked?180f:0f);
            if(animate){
                float base=disliked?180f:0f;
                bounce=android.animation.ObjectAnimator.ofPropertyValuesHolder(disliked?down:thumb,
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,1f,.88f,1.32f,.97f,1f),
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,1f,.88f,1.32f,.97f,1f),
                    android.animation.PropertyValuesHolder.ofFloat(View.ROTATION,base,base+7f,base-18f,base+3f,base));
                bounce.setDuration(320);
                bounce.start();
            }
        }
    }
    private final Paint connector=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curve=new Path();
    private final class ThreadRow extends LinearLayout {
        final int avatar;
        View toggle;
        ThreadRow(int size){
            super(context);
            avatar=size;
        }
        @Override protected void dispatchDraw(Canvas canvas){
            if(toggle!=null){
                View portrait=getChildAt(0);
                int x=(portrait.getLeft()+portrait.getRight())/2;
                int y=toggle.getTop()+toggle.getHeight()/2+getPaddingTop();
                int r=dp(16);
                Path line=curve;
                line.rewind();
                line.moveTo(x,getPaddingTop()+dp(avatar+4));
                line.lineTo(x,y-r);
                line.quadTo(x,y,x+(getLayoutDirection()==LAYOUT_DIRECTION_RTL?-r:r),y);
                Paint paint=connector;
                paint.setColor(0xff454545);
                paint.setStrokeWidth(dp(1));
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                canvas.drawPath(line,paint);
            }
            super.dispatchDraw(canvas);
        }
    }
    static int hiddenRevision;
    static Set<String> hidden(Context context){
        return HiddenComments.ids(context);
    }
    private void hideComment(CommentItem item,ThreadRow row){
        if(!HiddenComments.hide(context,item.getId())){
            PhoneNotice.show(context,"Couldn’t hide comment");
            return;
        }
        hiddenRevision++;
        if(row.getParent() instanceof ReplyList){
            ReplyList replies=(ReplyList)row.getParent();
            replies.removeView(row);
            replies.showEmptyIfNeeded();
        }else{
            list.removeView(row);
            showEmptyIfNeeded();
        }
        PhoneNotice.show(context,"Comment hidden on this profile");
    }

    private void options(CommentItem item,ThreadRow row){
        if(requests.isDisposed() || optionsSheet!=null && optionsSheet.isShowing())return;
        android.app.Dialog sheet=new android.app.Dialog(context,android.R.style.Theme_Material_Dialog_NoActionBar);
        optionsSheet=sheet;
        sheet.setOnDismissListener(dialog->{if(optionsSheet==sheet)optionsSheet=null;});
        NearbyLink.routeVolumeKeys(sheet);
        ScrollView scroll=new PhoneMenuSheet(context,sheet::dismiss);
        LinearLayout items=new LinearLayout(context);
        items.setOrientation(LinearLayout.VERTICAL);
        items.setPadding(dp(12),dp(12),dp(12),dp(20));
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xff212121);bg.setCornerRadius(dp(20));items.setBackground(bg);
        View grip=new View(context);
        android.graphics.drawable.GradientDrawable line=new android.graphics.drawable.GradientDrawable();
        line.setColor(0xff555555);line.setCornerRadius(dp(3));grip.setBackground(line);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(44),dp(4));
        lp.gravity=Gravity.CENTER_HORIZONTAL;lp.bottomMargin=dp(6);items.addView(grip,lp);
        for(String title:new String[]{"Copy comment","Share","Hide comment"}){
            if(TextUtils.isEmpty(item.getId()) && title.equals("Hide comment"))continue;
            TextView button=text(title,16,Color.WHITE);
            button.setGravity(Gravity.CENTER_VERTICAL);
            button.setPadding(dp(10),0,dp(10),0);
            MenuIcons.attach(button,title.startsWith("Hide")?"Hide":title,dp(21),dp(24));
            button.setOnClickListener(view->{
                sheet.dismiss();
                if(requests.isDisposed())return;
                switch(title){
                    case "Copy comment":
                        ClipboardManager clipboard=(ClipboardManager)context.getSystemService(Context.CLIPBOARD_SERVICE);
                        clipboard.setPrimaryClip(ClipData.newPlainText("Comment",item.getMessage()));
                        if(android.os.Build.VERSION.SDK_INT<33)PhoneNotice.show(context,"Comment copied");
                        break;
                    case "Share":
                        Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,item.getMessage());
                        context.startActivity(Intent.createChooser(share,"Share comment").addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION));
                        break;
                    case "Hide comment":hideComment(item,row);break;
                }
            });
            PhoneMotion.responsive(button);
            button.setMinHeight(dp(52));
            items.addView(button,-1,-2);
        }
        scroll.addView(items);
        sheet.setContentView(scroll);
        Window window=sheet.getWindow();
        window.setWindowAnimations(0);
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM);
        window.setLayout(-1,-2);
        sheet.show();
        YourTubeMotion.enter(items,dp(16));
    }
    private ThreadRow comment(CommentItem item,int depth){
        int avatar=depth==0?24:20;
        ThreadRow row=new ThreadRow(avatar);
        int inset=depth==0?12:4;
        row.setPaddingRelative(dp(inset),dp(depth==0 && !compact?4:2),dp(depth==0?4:0),0);
        FrameLayout portrait=new FrameLayout(context);
        android.graphics.drawable.GradientDrawable circle=new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(0xff393b46);portrait.setBackground(circle);portrait.setClipToOutline(true);
        String author=item.getAuthorName()==null?"":item.getAuthorName();
        String letters=author.replaceFirst("^@","");
        TextView initial=text(letters.isEmpty()?"?":letters.substring(0,letters.offsetByCodePoints(0,1)),12,-1);
        initial.setGravity(Gravity.CENTER);
        portrait.addView(initial,-1,-1);
        if(!TextUtils.isEmpty(item.getAuthorPhoto())){
            ImageView photo=new ImageView(context);portrait.addView(photo,-1,-1);
            String url=item.getAuthorPhoto();
            Glide.with(photo).load(url.startsWith("//")?"https:"+url:url).circleCrop().into(photo);
        }
        row.addView(portrait,dp(avatar),dp(avatar));
        PhoneScreen.commentAuthor(portrait,item);
        portrait.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int extra=dp((44-avatar)/2);
            row.setTouchDelegate(new TouchDelegate(new Rect(l-extra,t-extra,r+extra,b+extra),portrait));
        });
        LinearLayout body=new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPaddingRelative(dp(depth==0?8:5),0,0,0);

        String date=item.getPublishedDate();
        // Overlay the menu across the text and controls so its touch target doesn't pad short comments.
        FrameLayout block=new FrameLayout(context);
        row.addView(block,new LinearLayout.LayoutParams(0,-2,1));
        block.addView(body,-1,-2);
        LinearLayout words=new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPaddingRelative(0,0,dp(48),0);
        TextView byline=text(author+(TextUtils.isEmpty(date)?"":" \u00b7 "+date),11,
            item.isChannelOwner()?0xff8ac7ff:0xffaaaaaa);
        byline.setMaxLines(2);byline.setEllipsize(TextUtils.TruncateAt.END);words.addView(byline);
        TextView content=text(item.getMessage(),compact?13:14,0xfff1f1f1);
        content.setPadding(0,dp(5),0,0);
        words.addView(content,-1,-2);
        body.addView(words,-1,-2);
        ImageView menu=new ImageView(context);
        menu.setImageResource(R.drawable.phone_comment_more);
        menu.setPaddingRelative(dp(20),dp(3),dp(10),dp(27));
        menu.setContentDescription("Comment options for "+author);
        menu.setOnClickListener(v->options(item,row));
        PhoneMotion.responsive(menu);
        block.addView(menu,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.END|Gravity.TOP));

        if(item.canVote() || !TextUtils.isEmpty(item.getNestedCommentsKey()) || !TextUtils.isEmpty(item.getLikeCount())){
            CommentVote vote=new CommentVote(item);
            String key=voteKey(item);
            if(!TextUtils.isEmpty(key))votes.put(key,vote);
            LinearLayout tools=new LinearLayout(context){
                @Override protected void onMeasure(int width,int height){
                    // In narrow panes the vote buttons can otherwise consume the entire reply target.
                    int available=MeasureSpec.getSize(width)-getPaddingLeft()-getPaddingRight();
                    boolean wrap=getChildCount()>1 && MeasureSpec.getMode(width)!=MeasureSpec.UNSPECIFIED
                            && available<dp(130+88);
                    setOrientation(wrap?VERTICAL:HORIZONTAL);
                    super.onMeasure(width,height);
                }
            };
            tools.setPaddingRelative(0,0,dp(48),0);
            tools.addView(vote,-2,-2);
            body.addView(tools,-1,-2);
            if(!item.isEmpty() && !TextUtils.isEmpty(item.getNestedCommentsKey()) && depth<2){
                ReplyList replies=new ReplyList(item.getNestedCommentsKey(),item.getId(),depth+1);
                replies.setOrientation(LinearLayout.VERTICAL);
                replies.setVisibility(View.GONE);
                replies.setPaddingRelative(dp(10),0,0,0);
                String title=replyLabel(item.getReplyCount());
                TextView expand=action(title);
                android.graphics.drawable.Drawable arrow=androidx.core.content.ContextCompat.getDrawable(context,R.drawable.phone_comment_arrow).mutate();
                arrow.setAutoMirrored(true);
                arrow.setBounds(0,0,dp(14),dp(14));
                expand.setCompoundDrawablesRelative(null,null,arrow,null);
                expand.setCompoundDrawablePadding(dp(4));
                row.toggle=tools;
                expand.setOnClickListener(v->{
                    boolean opening=replies.getVisibility()!=View.VISIBLE;
                    replies.setVisibility(opening?View.VISIBLE:View.GONE);
                    expand.setText(opening?"Hide replies":title);
                    expand.setCompoundDrawablesRelative(null,null,opening?null:arrow,null);
                    if(opening){
                        if(replies.getChildCount()==0)replies.restart();
                        YourTubeMotion.enter(replies,dp(5));
                    }
                });
                expand.setMinWidth(dp(48));
                expand.setPaddingRelative(dp(6),0,dp(4),0);
                tools.addView(expand,-2,-2);
                body.addView(replies,-1,-2);
            }
        }
        return row;
    }
    static String replyLabel(String raw){
        String value=raw==null?"":raw.replace('\u00a0',' ').trim();
        if(value.isEmpty())return "View replies";
        if(value.matches("[0-9]+"))return value+("1".equals(value)?" reply":" replies");
        return value;
    }
    private void load(ReplyList replies,String cursor,String parent,int depth){
        View wait=new LoadingLogo(context);replies.addView(wait,-1,dp(44));
        Disposable request=YouTubeServiceManager.instance().getCommentsService().getCommentsObserve(cursor)
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .firstOrError().subscribe(group->{
                replies.removeView(wait);
                if(group.getComments()==null){
                    pageButton(replies,"Retry replies",R.drawable.yt_action_refresh,()->load(replies,cursor,parent,depth));
                    return;
                }
                replies.pages.add(cursor);
                Set<String> hiddenIds=hidden(context);
                int before=replies.getChildCount();
                for(CommentItem item:group.getComments()){
                    if(item==null || TextUtils.isEmpty(item.getMessage()) || hiddenIds.contains(item.getId()))continue;
                    if(item.getId()!=null && (item.getId().equals(parent) || !replies.ids.add(item.getId())))continue;
                    replies.addView(comment(item,depth),-1,-2);
                }
                replies.emptyPages=replies.getChildCount()==before?replies.emptyPages+1:0;
                String next=group.getNextCommentsKey();
                if(!TextUtils.isEmpty(next) && !replies.pages.contains(next))
                    nextPage(replies,replies.emptyPages,()->load(replies,next,parent,depth));
                replies.showEmptyIfNeeded();
            },e->{
                replies.removeView(wait);
                pageButton(replies,"Retry replies",R.drawable.yt_action_refresh,()->load(replies,cursor,parent,depth));
            });
        requests.add(request);
    }
    private final class ReplyList extends LinearLayout {
        final Set<String> pages=new HashSet<>();
        final Set<String> ids=new HashSet<>();
        private final String firstCursor,parent;
        private final int depth;
        int emptyPages;
        ReplyList(String firstCursor,String parent,int depth){
            super(context);
            this.firstCursor=firstCursor;
            this.parent=parent;
            this.depth=depth;
        }
        void restart(){
            emptyPages=0;
            pages.clear();
            ids.clear();
            load(this,firstCursor,parent,depth);
        }
        void showEmptyIfNeeded(){
            if(getChildCount()!=0)return;
            TextView unavailable=text("No replies available",13,0xffb4b6c0);
            unavailable.setGravity(Gravity.CENTER);
            addView(unavailable,-1,-2);
            pageButton(this,"Try again",R.drawable.yt_action_refresh,()->{
                removeView(unavailable);
                restart();
            });
        }
        @Override protected void dispatchDraw(Canvas canvas){
            connector.setColor(0xff454545);
            connector.setStrokeWidth(dp(1));
            connector.setStyle(Paint.Style.STROKE);
            connector.setStrokeCap(Paint.Cap.ROUND);
            curve.rewind();
            boolean rtl=getLayoutDirection()==LAYOUT_DIRECTION_RTL;
            float x=rtl?getWidth()-dp(1):dp(1),r=dp(9),previous=x;
            for(int i=0;i<getChildCount();i++){
                View child=getChildAt(i);
                if(!(child instanceof ThreadRow) || child.getVisibility()!=VISIBLE)continue;
                ThreadRow reply=(ThreadRow)child;
                float y=reply.getTop()+reply.getPaddingTop()+dp(reply.avatar)/2f;
                curve.moveTo(x,previous);
                curve.lineTo(x,y-r);
                curve.quadTo(x,y,x+(rtl?-r:r),y);
                previous=y-r;
            }
            canvas.drawPath(curve,connector);
            super.dispatchDraw(canvas);
        }
    }
}

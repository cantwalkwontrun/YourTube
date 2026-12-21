package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.*;
import android.graphics.drawable.GradientDrawable;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.CommentGroup;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.CommentsReceiver;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import java.util.*;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.disposables.Disposable;

/** Each conversation owns its reply cursor, independent of top-level pagination. */
final class PhoneThreads implements CommentsReceiver.Callback {
    private final LinearLayout list;
    private final Context context;
    private final CommentsReceiver receiver;
    private final boolean compact;
    private final CompositeDisposable requests=new CompositeDisposable();
    private final Map<String,CommentVote> votes=new HashMap<>();
    private final Set<String> roots=new HashSet<>();
    private final View loading;
    private CommentGroup previous;
    private final List<ThreadRow> rows=new ArrayList<>();
    private boolean newest;

    private TextView chip(String name){
        TextView chip=text(name,12,-1);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(13),dp(6),dp(13),dp(6));
        chip.setMinHeight(dp(48));
        PhoneMotion.responsive(chip);
        return chip;
    }
    private void select(TextView chip,boolean active){
        chip.setSelected(active);
        chip.setTextColor(active?0xff101010:0xfff1f1f1);
        GradientDrawable fill=new GradientDrawable();
        fill.setColor(active?0xfff1f1f1:0xff272727);
        fill.setCornerRadius(dp(8));
        chip.setBackground(fill);
    }
    private void addSortBar(ScrollView scroll){
        LinearLayout feed=new LinearLayout(context);
        feed.setOrientation(LinearLayout.VERTICAL);
        scroll.removeView(list);
        scroll.addView(feed,-1,-2);
        LinearLayout bar=new LinearLayout(context);
        bar.setPadding(dp(16),dp(4),dp(16),dp(8));
        TextView top=chip("Top"),recent=chip("Newest");
        recent.setContentDescription("Newest of loaded comments");
        select(top,true);select(recent,false);
        View.OnClickListener sort=v->{
            if(v.isSelected())return;
            newest=v==recent;
            select(top,!newest);select(recent,newest);
            reorder();
            scroll.scrollTo(0,0);
            if(newest)PhoneNotice.show(context,"Newest of loaded comments");
        };
        top.setOnClickListener(sort);recent.setOnClickListener(sort);
        bar.addView(top);
        bar.addView(new View(context),dp(8),1);
        bar.addView(recent);
        feed.addView(bar,-1,-2);
        View line=new View(context);line.setBackgroundColor(0xff393939);
        feed.addView(line,-1,Math.max(1,dp(1)));
        feed.addView(list,-1,-2);
    }
    private void reorder(){
        List<ThreadRow> ordered=new ArrayList<>(rows);
        if(newest)Collections.sort(ordered,(a,b)->Long.compare(a.age,b.age));
        for(ThreadRow row:rows)list.removeView(row);
        for(int i=0;i<ordered.size();i++)list.addView(ordered.get(i),i);
    }
    private static final java.util.regex.Pattern AGE=java.util.regex.Pattern.compile(
        "(\\d+)\\s*(second|minute|hour|day|week|month|year|sec|min|hr|mo|yr|[smhdwy])s?\\b");
    static long age(String date){
        if(date==null)return Long.MAX_VALUE;
        String value=date.toLowerCase(Locale.ROOT).replace('\u00a0',' ');
        if(value.contains("just now"))return 0;
        java.util.regex.Matcher m=AGE.matcher(value);
        if(!m.find() || m.group(1).length()>9)return Long.MAX_VALUE;
        long n=Long.parseLong(m.group(1));
        String unit=m.group(2);
        if(unit.startsWith("mo"))return n*2592000;
        switch(unit.charAt(0)){
            case 'y':return n*31536000;
            case 'w':return n*604800;
            case 'd':return n*86400;
            case 'h':return n*3600;
            case 'm':return n*60;
            default:return n;
        }
    }

    PhoneThreads(LinearLayout list,CommentsReceiver receiver){
        this.list=list;
        context=list.getContext();
        this.receiver=receiver;
        compact="1".equals(AppPrefs.instance(context).getProfileData("mobile.v1.compactComments"));
        if(list.getParent() instanceof ScrollView && list.getParent().getParent() instanceof LinearLayout)
            addSortBar((ScrollView)list.getParent());
        loading=new LoadingLogo(context);
        list.addView(loading,-1,dp(64));
        list.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(View v){}
            @Override public void onViewDetachedFromWindow(View v){
                requests.dispose();
                receiver.setCallback(null);
            }
        });
        receiver.setCallback(this);
        receiver.onStart();
    }
    private int dp(int n){return Math.round(n*context.getResources().getDisplayMetrics().density);}
    private TextView text(CharSequence value,int size,int color){
        TextView view=new TextView(context);
        view.setText(value);view.setTextColor(color);view.setTextSize(size+("1".equals(com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(context).getProfileData("mobile.v1.large"))?2:0));
        view.setIncludeFontPadding(false);
        return view;
    }
    private TextView action(String label,Runnable click){
        TextView t=text(label,13,0xffeeeeee);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(0,0,dp(10),0);
        t.setMinHeight(dp(48));
        PhoneMotion.responsive(t);
        t.setOnClickListener(v->click.run());
        return t;
    }
    private void more(LinearLayout parent,String title,Runnable click){
        TextView button=action(title,click);
        button.setGravity(Gravity.CENTER);
        button.setOnClickListener(v->{parent.removeView(v);click.run();});
        parent.addView(button,-1,-2);
    }
    @Override public void onBackup(CommentsReceiver.Backup backup){}
    @Override public void onSync(CommentItem item){
        list.post(()->{
            CommentVote view=votes.get(item.getId());
            if(view!=null)view.bind(item);
        });
    }
    @Override public void onCommentGroup(CommentGroup group){
        list.post(()->{
            if(requests.isDisposed())return;
            list.removeView(loading);
            if(group==null || group.getComments()==null){
                more(list,"Retry comments",()->{
                    list.addView(loading,-1,dp(64));
                    if(previous==null)receiver.onStart();else receiver.onLoadMore(previous);
                });
                return;
            }
            previous=group;
            for(CommentItem item:group.getComments()){
                if(item==null || TextUtils.isEmpty(item.getMessage()))continue;
                if(item.getId()!=null && !roots.add(item.getId()))continue;
                ThreadRow row=comment(item,0);
                rows.add(row);
                list.addView(row,-1,-2);
            }
            if(newest)reorder();
            if(!TextUtils.isEmpty(group.getNextCommentsKey()))
                more(list,"More comments",()->{list.addView(loading,-1,dp(52));receiver.onLoadMore(group);});
            if(list.getChildCount()==0)list.addView(text(receiver.getErrorMessage(),14,0xffbbbbc5));
        });
    }
    private final class CommentVote extends LinearLayout {
        private final ImageView thumb;
        private final TextView count;
        private CommentItem bound;
        private android.animation.ObjectAnimator bounce;

        CommentVote(CommentItem item){
            super(context);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumWidth(dp(48));
            setMinimumHeight(dp(48));
            thumb=new ImageView(context);
            addView(thumb,dp(17),dp(17));
            count=text("",11,Color.WHITE);
            count.setPaddingRelative(dp(5),0,dp(10),0);
            addView(count,-2,-2);
            bind(item);
            if(!TextUtils.isEmpty(item.getNestedCommentsKey())){
                PhoneMotion.responsive(this);
                setOnClickListener(v->receiver.onCommentLongClicked(bound));
            }
        }

        void bind(CommentItem item){
            boolean liked=item.isLiked();
            boolean animate=bound!=null && !isSelected() && liked && isShown() && YourTubeMotion.enabled(this);
            bound=item;
            setSelected(liked);
            thumb.setImageResource(liked?R.drawable.phone_thumb_filled:R.drawable.phone_watch_like);
            count.setText(item.getLikeCount());
            String label=liked?"Remove like":"Like comment";
            if(TextUtils.isEmpty(item.getNestedCommentsKey()))label="Likes";
            setContentDescription(label+(TextUtils.isEmpty(item.getLikeCount())?"":", "+item.getLikeCount()));
            if(bounce!=null){
                bounce.end();
                bounce=null;
            }
            if(animate){
                bounce=android.animation.ObjectAnimator.ofPropertyValuesHolder(thumb,
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,1f,.88f,1.32f,.97f,1f),
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,1f,.88f,1.32f,.97f,1f),
                    android.animation.PropertyValuesHolder.ofFloat(View.ROTATION,0f,7f,-18f,3f,0f));
                bounce.setDuration(320);
                bounce.start();
            }
        }
    }
    private final Paint connector=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curve=new Path();
    private final class ThreadRow extends LinearLayout {
        final long age;
        final int avatar;
        View toggle;
        ThreadRow(String date,int size){
            super(context);
            age=age(date);
            avatar=size;
        }
        @Override protected void dispatchDraw(Canvas canvas){
            if(toggle!=null){
                int x=getPaddingLeft()+dp(avatar)/2;
                int y=toggle.getTop()+toggle.getHeight()/2+getPaddingTop();
                int r=dp(16);
                Path line=curve;
                line.rewind();
                line.moveTo(x,getPaddingTop()+dp(avatar+4));
                line.lineTo(x,y-r);
                line.quadTo(x,y,x+r,y);
                Paint paint=connector;
                paint.setColor(0xff454545);
                paint.setStrokeWidth(dp(1));
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawPath(line,paint);
            }
            super.dispatchDraw(canvas);
        }
    }
    private void options(CommentItem item){
        new YourTubeDialog.Builder(context).setTitle(item.getAuthorName())
            .setPositiveButton("Copy comment",(dialog,which)->{
                ClipboardManager clipboard=(ClipboardManager)context.getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("Comment",item.getMessage()));
                if(android.os.Build.VERSION.SDK_INT<33)PhoneNotice.show(context,"Comment copied");
            }).setNeutralButton("Share",(dialog,which)->{
                Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT,item.getMessage());
                context.startActivity(Intent.createChooser(share,"Share comment"));
            }).setNegativeButton("Cancel",null).show();
    }
    private ThreadRow comment(CommentItem item,int depth){
        int avatar=depth==0?24:20;
        ThreadRow row=new ThreadRow(item.getPublishedDate(),avatar);
        int inset=depth==0?12:4;
        row.setPadding(dp(inset),dp(compact?7:12),dp(depth==0?10:0),dp(compact?1:5));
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
            Glide.with(photo).load(item.getAuthorPhoto()).circleCrop().into(photo);
        }
        row.addView(portrait,dp(avatar),dp(avatar));
        LinearLayout body=new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(depth==0?12:8),0,0,0);
        row.addView(body,new LinearLayout.LayoutParams(0,-2,1));
        String date=item.getPublishedDate();
        FrameLayout block=new FrameLayout(context);
        LinearLayout words=new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(0,0,dp(48),0);
        TextView byline=text(author+(TextUtils.isEmpty(date)?"":" \u00b7 "+date),11,
            item.isChannelOwner()?0xff8ac7ff:0xffaaaaaa);
        byline.setMaxLines(2);byline.setEllipsize(TextUtils.TruncateAt.END);words.addView(byline);
        TextView content=text(item.getMessage(),compact?13:14,0xfff1f1f1);
        content.setPadding(0,dp(3),0,0);content.setLineSpacing(dp(2),1);
        words.addView(content,-1,-2);
        block.addView(words,-1,-2);
        ImageView menu=new ImageView(context);
        menu.setImageResource(R.drawable.phone_comment_more);
        menu.setPadding(dp(10),dp(2),0,dp(15));
        menu.setContentDescription("Comment options for "+author);
        menu.setOnClickListener(v->options(item));
        PhoneMotion.responsive(menu);
        block.addView(menu,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.END));
        body.addView(block,-1,-2);
        if(!TextUtils.isEmpty(item.getNestedCommentsKey()) || !TextUtils.isEmpty(item.getLikeCount())){
            CommentVote vote=new CommentVote(item);
            if(item.getId()!=null)votes.put(item.getId(),vote);
            LinearLayout tools=new LinearLayout(context);
            tools.addView(vote,-2,-2);
            body.addView(tools,-1,-2);
            if(!item.isEmpty() && !TextUtils.isEmpty(item.getNestedCommentsKey()) && depth<2){
                LinearLayout replies=new LinearLayout(context);
                replies.setOrientation(LinearLayout.VERTICAL);
                replies.setVisibility(View.GONE);
                replies.setBackground(new ThreadLine(dp(1)));
                replies.setPadding(dp(5),0,0,0);
                String title=replyLabel(item.getReplyCount());
                TextView expand=action(title,()->{});
                expand.setMinHeight(dp(48));
                android.graphics.drawable.Drawable arrow=androidx.core.content.ContextCompat.getDrawable(context,R.drawable.phone_comment_arrow);
                arrow.setBounds(0,0,dp(14),dp(14));
                expand.setCompoundDrawables(null,null,arrow,null);
                expand.setCompoundDrawablePadding(dp(4));
                row.toggle=expand;
                expand.setOnClickListener(v->{
                    boolean opening=replies.getVisibility()!=View.VISIBLE;
                    replies.setVisibility(opening?View.VISIBLE:View.GONE);
                    expand.setText(opening?"Hide replies":title);
                    expand.setCompoundDrawables(null,null,opening?null:arrow,null);
                    if(opening){
                        if(replies.getChildCount()==0)load(replies,item.getNestedCommentsKey(),item.getId(),depth+1,new HashSet<>());
                        YourTubeMotion.enter(replies,dp(5));
                    }
                });
                body.addView(expand,-2,-2);
                ImageView bubble=new ImageView(context);
                bubble.setImageResource(R.drawable.phone_watch_comment);
                bubble.setPadding(dp(12),dp(8),dp(12),dp(8));
                bubble.setContentDescription("Toggle thread, "+title);
                bubble.setOnClickListener(v->expand.performClick());
                PhoneMotion.responsive(bubble);
                tools.addView(bubble,dp(48),dp(48));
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
    private void load(LinearLayout replies,String cursor,String parent,int depth,Set<String> seen){
        View wait=new LoadingLogo(context);replies.addView(wait,-1,dp(44));
        Disposable request=YouTubeServiceManager.instance().getCommentsService().getCommentsObserve(cursor)
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .firstOrError().subscribe(group->{
                replies.removeView(wait);
                if(group.getComments()!=null)for(CommentItem item:group.getComments()){
                    if(item==null || TextUtils.isEmpty(item.getMessage()))continue;
                    if(item.getId()!=null && (item.getId().equals(parent) || !seen.add(item.getId())))continue;
                    replies.addView(comment(item,depth),-1,-2);
                }
                String next=group.getNextCommentsKey();
                if(!TextUtils.isEmpty(next) && !cursor.equals(next))
                    more(replies,"More replies",()->load(replies,next,parent,depth,seen));
                if(replies.getChildCount()==0){
                    TextView unavailable=text("No replies available",13,0xffb4b6c0);
                    unavailable.setGravity(Gravity.CENTER);
                    replies.addView(unavailable,-1,-2);
                    more(replies,"Try again",()->{
                        replies.removeView(unavailable);
                        load(replies,cursor,parent,depth,seen);
                    });
                }
            },e->{
                replies.removeView(wait);
                more(replies,"Retry replies",()->load(replies,cursor,parent,depth,seen));
            });
        requests.add(request);
    }
    private static final class ThreadLine extends android.graphics.drawable.ColorDrawable {
        private final int width;
        ThreadLine(int width){super(0xff484953);this.width=width;}
        @Override public void draw(Canvas canvas){
            int count=canvas.save();
            canvas.clipRect(0,0,width,getBounds().height());
            super.draw(canvas);
            canvas.restoreToCount(count);
        }
    }
}

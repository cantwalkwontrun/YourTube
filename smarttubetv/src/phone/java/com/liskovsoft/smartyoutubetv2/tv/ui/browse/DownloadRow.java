package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneCards.CompactVideoRow;
import java.util.Objects;

/** Reused download rows dispatch actions against the most recently bound video. */
@android.annotation.SuppressLint("ViewConstructor")
final class DownloadRow extends CompactVideoRow {
    private final boolean selecting,reorder;
    private final PhoneDownloads.Order order;
    private final Long fileBytes;
    private Video bound;
    private ImageView grip;

    DownloadRow(Activity host,Video video,PhoneDownloads.Order order,Long fileBytes,boolean selecting,boolean reorder){
        super(host);
        this.order=order;
        this.fileBytes=fileBytes;
        this.selecting=selecting;
        this.reorder=reorder;
        bound=video;
        setTag(video.videoId);
    }

    boolean rebind(Video next,PhoneDownloads.Order downloadOrder,Long bytes,boolean selectingDownloads,boolean canMove){
        if(!TextUtils.equals(bound.videoId,next.videoId) || selecting!=selectingDownloads || reorder!=canMove || order!=downloadOrder
                || order==PhoneDownloads.Order.SIZE && !Objects.equals(fileBytes,bytes)
                || !Objects.equals(bound.downloadOwner,next.downloadOwner)
                || !TextUtils.equals(bound.channelId,next.channelId)
                || Float.compare(bound.percentWatched,next.percentWatched)!=0 || bound.getDurationMs()!=next.getDurationMs()
                || !TextUtils.equals(bound.title,next.title) || !TextUtils.equals(bound.author,next.author)
                || !TextUtils.equals(bound.cardImageUrl,next.cardImageUrl) || !TextUtils.equals(bound.badge,next.badge)
                || !TextUtils.equals(bound.secondTitle,next.secondTitle) || bound.isAuthorVerified!=next.isAuthorVerified
                || (bound.offlineSegments==null)!=(next.offlineSegments==null))return false;
        bound=next;
        return true;
    }
    interface Select {void change(boolean checked);}
    interface Move {void move(DownloadRow row,Video video,int delta);}
    interface Open {void show(Video video);}

    private int dp(int value){return PhoneUi.dp(getContext(),value);}

    void selection(boolean checked,Select select){
        CheckBox check=new CheckBox(getContext());
        check.setBackground(null);
        PhoneMotion.responsive(check);
        setOnClickListener(z->check.toggle());
        setOnLongClickListener(z->{check.toggle();return true;});
        check.setContentDescription("Select "+bound.title);
        check.setChecked(checked);
        check.setOnCheckedChangeListener((button,value)->select.change(value));
        addView(check,dp(44),-1);
        setPadding(0,dp(7),dp(12),dp(7));
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    void reorderGrip(ScrollView scroll,LinearLayout feed,Runnable menu,Move move){
        grip=PhoneUi.icon(getContext(),R.drawable.phone_grip,"Reorder "+bound.title,menu);
        QueueDrag.styleGrip(grip,reorder);
        if(reorder)grip.setOnTouchListener(new QueueDrag(scroll,feed,this,1,delta->move.move(this,bound,delta)));
        addView(grip,dp(32),-1);
        updateGrip(reorder);
    }

    void updateGrip(boolean multiple){
        if(grip==null)return;
        boolean enabled=reorder && multiple;
        grip.setEnabled(enabled);
        grip.setAlpha(enabled?1f:.55f);
    }

    Video video(){return bound;}

    void details(CardMetadata meta,boolean contrast,boolean large){
        String caption=null;
        if(order==PhoneDownloads.Order.SIZE && fileBytes!=null)
            caption=android.text.format.Formatter.formatShortFileSize(getContext(),fileBytes);
        else if(TextUtils.isEmpty(bound.author) && meta.stats.isEmpty() && bound.offlineSegments!=null)
            caption="Available offline";
        if(caption!=null){
            TextView label=PhoneUi.label(getContext(),caption,12,CardMetadata.VIEWS,large,contrast);
            label.setPadding(0,dp(4),0,0);
            labels.addView(label,-1,-2);
        }
    }

    void actions(Open play,Open options){
        setOnClickListener(z->play.show(bound));
        setOnLongClickListener(z->{options.show(bound);return true;});
        ImageView more=PhoneUi.icon(getContext(),R.drawable.phone_card_more,"Options for "+bound.title,()->options.show(bound));
        LayoutParams pos=new LayoutParams(dp(48),dp(48));
        pos.gravity=Gravity.TOP;
        more.setPadding(dp(15),0,dp(15),dp(30));
        addView(more,pos);
    }
}

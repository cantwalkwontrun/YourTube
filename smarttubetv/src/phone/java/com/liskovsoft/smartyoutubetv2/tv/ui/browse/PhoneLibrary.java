package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.widget.LinearLayout.LayoutParams;
import static android.view.View.GONE;
import static android.widget.LinearLayout.VERTICAL;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;
import java.util.List;

/** Playlist covers and independently scrollable profile shelves. */
final class PhoneLibrary extends PhoneUi.Panel {
    interface Current { boolean valid(); }
    interface Open { void show(MediaItem item,Video video); }
    interface Options { void show(Video video); }
    private final PhoneCards videoCards;

    PhoneLibrary(Activity host,boolean large,boolean contrast,PhoneCards cards){
        super(host,large,contrast);
        videoCards=cards;
    }

    private LinearLayout row(){return PhoneUi.row(host,PhoneUi.BG);}

    private FrameLayout playlistCover(MediaItem item){
        FrameLayout cover=new FrameLayout(host);
        cover.setBackground(PhoneUi.shape(host,0xff252525,9));
        cover.setClipToOutline(true);
        if(!TextUtils.isEmpty(item.getCardImageUrl())){
            ImageView art=new ImageView(host);
            cover.addView(art,-1,-1);
            videoCards.thumbnail(art,item.getCardImageUrl());
        }
        int icon=PhonePlaylistBadge.icon(item);
        boolean featured=icon==R.drawable.yt_action_later || icon==R.drawable.phone_watch_like;
        String count=PhonePlaylistBadge.count(item);
        TextView badge=label(count,featured?13:11,Color.WHITE);
        badge.setGravity(Gravity.CENTER);
        badge.setSingleLine();
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setIncludeFontPadding(false);
        badge.setPadding(dp(5),dp(3),dp(5),dp(3));
        android.graphics.drawable.Drawable glyph=androidx.core.content.ContextCompat.getDrawable(host,icon).mutate();
        int size=dp(featured?24:16);
        glyph.setBounds(0,0,size,size);
        badge.setCompoundDrawablePadding(count.isEmpty()?0:dp(4));
        if(featured){
            View shade=new View(host);
            shade.setBackgroundColor(0x99000000);
            cover.addView(shade,-1,-1);
            if(count.isEmpty())badge.setCompoundDrawablesRelative(glyph,null,null,null);
            else badge.setCompoundDrawablesRelative(null,glyph,null,null);
            cover.addView(badge,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        }else{
            badge.setBackgroundResource(R.drawable.yt_thumbnail_badge);
            badge.setCompoundDrawablesRelative(glyph,null,null,null);
            FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.BOTTOM);
            pos.setMarginEnd(dp(6));
            pos.bottomMargin=dp(6);
            cover.addView(badge,pos);
        }
        if(!count.isEmpty()){
            boolean podcast=icon==R.drawable.phone_playlist_podcast;
            badge.setContentDescription(count+(podcast?" episode":" video")+("1".equals(count)?"":"s"));
        }
        return cover;
    }

    LinearLayout playlistRow(MediaItem item,Runnable open){
        LinearLayout entry=row();
        entry.setPadding(dp(12),dp(9),dp(12),dp(9));
        if(!TextUtils.isEmpty(item.getPlaylistId()))entry.setTag(item.getPlaylistId());
        entry.addView(playlistCover(item),dp(122),dp(72));
        LinearLayout info=row();info.setOrientation(VERTICAL);
        TextView name=label(item.getTitle(),16,Color.WHITE);name.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(name,-1,-2);
        CharSequence detail=item.getSecondTitle();
        if(TextUtils.isEmpty(detail))detail=item.getAuthor();
        if(!TextUtils.isEmpty(detail) && !TextUtils.equals(item.getTitle(),detail))info.addView(label(detail,13,INK),-1,-2);
        entry.addView(info,new LayoutParams(0,-2,1));
        PhoneMotion.responsive(entry);
        entry.setOnClickListener(v->open.run());
        return entry;
    }

    LinearLayout section(LinearLayout feed,String title,int target,PhonePages.Page source,Current current,Runnable open){
        LinearLayout header=row();
        header.setMinimumHeight(dp(52));
        header.setContentDescription("View all "+title);
        TextView heading=label(title,19,Color.WHITE);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        MenuIcons.attach(heading,title,dp(21),dp(10));
        header.addView(heading,new LayoutParams(0,-2,1));
        TextView all=label("View all",14,Color.WHITE);
        all.setGravity(Gravity.CENTER);
        all.setBackground(PhoneUi.shape(host,PhoneUi.CHIP,18));
        all.setMinHeight(dp(34));
        all.setPaddingRelative(dp(14),dp(4),dp(14),dp(4));
        LayoutParams buttonParams=new LayoutParams(-2,-2);
        buttonParams.setMarginEnd(dp(12));
        header.addView(all,buttonParams);
        header.setFocusable(true);
        header.setOnClickListener(v->open.run());
        PhoneMotion.responsive(header);
        feed.addView(header,-1,-2);
        HorizontalScrollView rail=new HorizontalScrollView(host){
            @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
                super.onScrollChanged(x,y,oldX,oldY);
                if(source==null || !current.valid())return;
                if(target==3)source.profileHistoryX=x;
                else source.profileListsX=x;
            }
        };
        rail.setHorizontalScrollBarEnabled(false);
        rail.setPaddingRelative(dp(4),0,dp(12),dp(6));
        rail.setClipToPadding(false);
        LinearLayout cards=row();cards.setGravity(Gravity.TOP);
        // Reserve the last measured rail height so Back can restore the vertical
        // scroll offset before the two independent network responses arrive.
        if(source!=null){
            cards.setMinimumHeight(target==3?source.profileHistoryHeight:source.profileListsHeight);
            cards.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                if(!current.valid() || cards.getChildCount()==0)return;
                if(target==3)source.profileHistoryHeight=b-t;
                else source.profileListsHeight=b-t;
            });
        }
        rail.addView(cards,-2,-2);feed.addView(rail,-1,-2);
        return cards;
    }
    static void hideProfileCards(LinearLayout cards){
        if(cards.getParent() instanceof HorizontalScrollView)((HorizontalScrollView)cards.getParent()).setVisibility(GONE);
    }
    void populate(PhonePages.Page dest,LinearLayout rail,List<MediaItem> items,boolean lists,
                  boolean showProgress,Current current,Open open,Options more){
        if(items==null){hideProfileCards(rail);return;}
        rail.setMinimumHeight(0);
        for(MediaItem item:items){
            if(item==null || !lists && TextUtils.isEmpty(item.getVideoId()))continue;
            Video video=lists?null:Video.from(item);
            LinearLayout tile=row();tile.setOrientation(VERTICAL);
            tile.setPaddingRelative(dp(8),0,0,dp(8));
            tile.setFocusable(true);
            FrameLayout cover;
            if(lists)cover=playlistCover(item);
            else{
                cover=new FrameLayout(host);
                ImageView image=new ImageView(host);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                if(!TextUtils.isEmpty(item.getCardImageUrl()))videoCards.thumbnail(image,item.getCardImageUrl());
                else image.setImageResource(R.drawable.yt_pref_list);
                SponsorBadge.bind(image,video.videoId,video.channelId);
                cover.addView(image,-1,-1);
                if(showProgress)cover.addView(videoCards.progress(video,false),new FrameLayout.LayoutParams(-1,dp(3),Gravity.BOTTOM));
            }
            tile.addView(cover,-1,dp(90));tile.addView(label(item.getTitle(),14,-1),-1,-2);
            if(!lists){
                TextView creator=label(item.getAuthor(),12,INK);
                VerifiedUploader.bind(creator,item.isAuthorVerified());
                tile.addView(creator,-1,-2);
                tile.setOnLongClickListener(view->{
                    if(current.valid())more.show(video);
                    return true;
                });
            }
            PhoneMotion.responsive(tile);
            tile.setOnClickListener(view->{
                if(current.valid())open.show(item,video);
            });
            rail.addView(tile,dp(168),-2);
            if(rail.getChildCount()>=10)break;
        }
        if(rail.getChildCount()==0){hideProfileCards(rail);return;}
        int offset=lists?dest.profileListsX:dest.profileHistoryX;
        if(offset>=0){
            HorizontalScrollView strip=(HorizontalScrollView)rail.getParent();
            strip.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
                @Override public void onLayoutChange(View v,int l,int t,int r,int bottom,int oldL,int oldT,int oldR,int oldBottom){
                    v.removeOnLayoutChangeListener(this);
                    if(current.valid())strip.scrollTo(offset,0);
                }
            });
        }
    }
}

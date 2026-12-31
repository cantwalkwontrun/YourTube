package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.View;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CommentsController;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

/** Each watch page owns its requests and controls when the preview is hidden. */
final class CommentPreview {
    final LinearLayout box;
    private final Activity host;
    private final TextView heading;
    private final boolean large,contrast;

    private final VideoTimestamps.Seek seek;

    CommentPreview(Activity host,boolean large,boolean contrast){
        this(host,large,contrast,null);
    }

    CommentPreview(Activity host,boolean large,boolean contrast,VideoTimestamps.Seek seek){
        this.seek=seek;
        this.host=host;
        this.large=large;
        this.contrast=contrast;
        box=PhoneUi.row(host,Color.TRANSPARENT);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(PhoneUi.shape(host,0xff242424,14));
        heading=PhoneUi.label(host,"Comments",15,Color.WHITE,large,contrast);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPaddingRelative(dp(12),dp(8),dp(12),dp(8));
        heading.setMinHeight(dp(PhoneUi.TARGET));
        box.addView(heading,-1,-2);
    }

    private int dp(int value){return PhoneUi.dp(host,value);}

    void load(String videoId,String key,
                                 CommentsController controller,io.reactivex.disposables.CompositeDisposable pending){
        if(TextUtils.isEmpty(videoId))return;
        pending.add(io.reactivex.Maybe.fromCallable(()->com.liskovsoft.googleapi.service.YouTubeDataService.commentTotal(videoId))
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(total->{
                    String n=java.text.NumberFormat.getIntegerInstance().format(total);
                    android.text.SpannableString text=new android.text.SpannableString("Comments  "+n);
                    text.setSpan(new android.text.style.ForegroundColorSpan(0xffaaaaaa),10,text.length(),0);
                    heading.setText(text);
                },ignored->{ /* No count is preferable to a guessed total. */ }));
        if(TextUtils.isEmpty(key))return;
        pending.add(YouTubeServiceManager.instance().getCommentsService().getCommentsObserve(key)
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .firstOrError().subscribe(group->{
                    if(group.getComments()==null || box.getParent()==null)return;
                    if(controller!=null)controller.rememberFirstPage(key,group);
                    java.util.Set<String> hiddenIds=PhoneThreads.hidden(host);
                    for(CommentItem comment:group.getComments()){
                        if(comment==null || TextUtils.isEmpty(comment.getMessage()) || hiddenIds.contains(comment.getId()))continue;
                        show(comment);
                        break;
                    }
                },ignored->{ /* The full comments list can retry on demand. */ }));
    }

    void show(CommentItem item){
        if(box.getParent()==null)return;
        LinearLayout preview=PhoneUi.row(host,Color.TRANSPARENT);
        String id=item.getId(),photo=item.getAuthorPhoto();
        preview.setTag(id==null?"":id);
        if(box.isSelected())preview.setVisibility(View.GONE);
        preview.setPadding(dp(12),0,dp(12),dp(12));
        ImageView image=new ImageView(host);
        preview.addView(image,dp(32),dp(32));
        if(TextUtils.isEmpty(photo))image.setImageResource(R.drawable.phone_person);
        else Glide.with(host).load(photo.startsWith("//")?"https:"+photo:photo).circleCrop().error(R.drawable.phone_person).into(image);
        PhoneScreen.commentAuthor(image,item);
        TextView message=PhoneUi.label(host,item.getMessage(),13,PhoneUi.INK,large,contrast);
        VideoTimestamps.bind(message,seek);
        message.setMaxLines(2);
        message.setEllipsize(TextUtils.TruncateAt.END);
        message.setPadding(dp(10),0,0,0);
        preview.addView(message,new LinearLayout.LayoutParams(0,-2,1));
        box.addView(preview,-1,-2);
    }

}

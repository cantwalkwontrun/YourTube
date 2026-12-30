package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SuggestionsController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.DownloadStore;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import io.reactivex.Observable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.widget.LinearLayout.VERTICAL;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.RED;

/** Download list, selection, ordering and transfer commands. */
final class PhoneDownloadPage {
    private final PhoneScreen rootScreen;

    PhoneDownloadPage(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    long downloadsRevision;
    final List<Video> pausedDownloads=new ArrayList<>();
    PhoneDownloads.Page downloadSnapshot;
    private PhoneDownloads.Order downloadOrder=PhoneDownloads.Order.MANUAL;
    final Set<String> selectedDownloads=new HashSet<>();
    boolean selectingDownloads;
    private TextView downloadTitle;
    private ImageView deleteSelected;
    void downloadsToolbar(){
        rootScreen.header.removeAllViews();
        if(rootScreen.page!=PhoneTabs.DOWNLOADS){
            rootScreen.header.addView(rootScreen.headerStrip,-1,-1);
            return;
        }
        rootScreen.action(rootScreen.header,R.drawable.phone_settings_back,"Back",()->{
            if(!PhoneScreen.back(rootScreen.host))rootScreen.host.onBackPressed();
        });
        downloadTitle=rootScreen.label("Downloads",20,-1);
        downloadTitle.setPadding(0,0,0,0);
        downloadTitle.setMaxLines(1);
        downloadTitle.setTypeface(Typeface.DEFAULT_BOLD);
        rootScreen.header.addView(downloadTitle,new LayoutParams(0,-1,1));
        if(selectingDownloads){
            deleteSelected=rootScreen.icon(R.drawable.yt_action_remove,"Delete selected downloads",()->{
                List<Video> selected=new ArrayList<>();
                for(Video v:rootScreen.downloads)if(selectedDownloads.contains(v.videoId))selected.add(v);
                confirmDelete(selected,false);
            });
            rootScreen.header.addView(deleteSelected,rootScreen.dp(48),rootScreen.dp(48));
            selectionCount();
        }else{
            rootScreen.channelUi.toolbarCast=new CastIcon(rootScreen.host);
            rootScreen.header.addView(rootScreen.castingUi.castButton(rootScreen.channelUi.toolbarCast),rootScreen.dp(48),rootScreen.dp(48));
            rootScreen.action(rootScreen.header,R.drawable.phone_search,"Search downloads",this::searchDownloads);
            rootScreen.action(rootScreen.header,R.drawable.phone_card_more,"Download options",()->{
                String[] actions=rootScreen.downloads.isEmpty()?new String[]{"Settings"}
                        :new String[]{"Select downloads","Delete all downloads","Settings"};
                rootScreen.menus.menu(null,actions,index->{
                    if(index==actions.length-1)rootScreen.settingsUi.settings();
                    else if(index==0)selectDownloads(true);
                    else confirmDelete(new ArrayList<>(rootScreen.downloads),true);
                });
            });
        }
    }
    void selectDownloads(boolean enabled){
        selectedDownloads.clear();
        selectingDownloads=enabled;
        downloadsToolbar();
        renderDownloads();
    }
    private void selectionCount(){
        int count=selectedDownloads.size();
        downloadTitle.setText(rootScreen.getResources().getQuantityString(R.plurals.phone_downloads_selected,count,count));
        deleteSelected.setEnabled(count>0);
        deleteSelected.setAlpha(count>0?1f:.35f);
    }
    private void downloadsDeleted(String account,Set<String> ids){
        // A tap before the next progress tick must not rebuild the queue from deleted rows.
        if(rootScreen.page==PhoneTabs.DOWNLOADS && rootScreen.owner.equals(rootScreen.sessionOwner()) && account.equals(DownloadStore.owner())){
            for(Iterator<Video> it=rootScreen.downloads.iterator();it.hasNext();){
                Video item=it.next();
                if(account.equals(item.downloadOwner) && ids.contains(item.videoId))it.remove();
            }
            if(rootScreen.isAttachedToWindow()){
                renderDownloads();
                downloadPage();
            }
        }
        if(!Playlist.instance().removeDeletedDownloads(account,ids,rootScreen.queueUi.localQueueActive()))return;
        SuggestionsController controller=rootScreen.presenter.getController(SuggestionsController.class);
        if(controller!=null)controller.refreshPlaybackQueue();
    }
    private void confirmDelete(List<Video> items,boolean all){
        if(items.isEmpty())return;
        String prompt=all?"Delete all downloads ("+items.size()+") from this device?":
                items.size()==1?"Delete download from this device?\n"+items.get(0).title:
                "Delete "+items.size()+" selected downloads from this device?";
        rootScreen.menus.menu(prompt,new String[]{"Cancel",all?"Delete all downloads":"Delete download"+(items.size()==1?"":"s")},index->{
            if(index!=1)return;
            PhoneDownloads.removeAll(rootScreen.host,items,this::downloadsDeleted);
            if(selectingDownloads)selectDownloads(false);
        });
    }
    private void searchDownloads(){
        if(rootScreen.searchInput!=null){rootScreen.searchUi.closeSearch();return;}
        EditText input=rootScreen.searchUi.searchField("Search downloads");
        rootScreen.searchInput=input;
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.addTextChangedListener(new android.text.TextWatcher(){
            private String previous="";
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){
                if(input!=rootScreen.searchInput)return;
                String term=searchTerm(s);
                if(term.equals(previous))return;
                previous=term;
                if(rootScreen.first)return;
                rootScreen.scroll.scrollTo(0,0);
                filterDownloads(term);
            }
        });
        rootScreen.searchUi.attachSearch(input);
        rootScreen.searchPanel.setVisibility(VISIBLE);
        rootScreen.searchUi.search();
    }
    private void sortDownloads(){
        PhoneDownloads.Order[] orders=PhoneDownloads.Order.values();
        String[] names=new String[orders.length];
        for(int i=0;i<names.length;i++)names[i]=orders[i].label;
        names[PhoneDownloads.Order.MANUAL.ordinal()]="Custom order · Drag to reorder";
        String scope=rootScreen.owner;
        rootScreen.menus.menu(null,names,downloadOrder.ordinal(),index->{
            if(rootScreen.page!=PhoneTabs.DOWNLOADS || !scope.equals(rootScreen.sessionOwner()) || orders[index]==downloadOrder)return;
            rootScreen.preferences.write("downloadOrder",orders[index].name());
            rootScreen.scroll.scrollTo(0,0);
            downloadPage();
        });
    }
    private String storageSize(long bytes){
        return android.text.format.Formatter.formatShortFileSize(rootScreen.host,bytes);
    }
    private void downloadSummary(LinearLayout parent){
        if(downloadSnapshot==null || selectingDownloads)return;
        LinearLayout summary=rootScreen.row();
        summary.setPaddingRelative(rootScreen.dp(12),0,rootScreen.dp(12),0);
        if(rootScreen.downloads.size()>1){
            TextView sort=rootScreen.watchUi.chip(downloadOrder.label,0,this::sortDownloads);
            android.graphics.drawable.Drawable arrow=androidx.core.content.ContextCompat.getDrawable(rootScreen.host,R.drawable.phone_watch_collapse);
            arrow.setBounds(0,0,rootScreen.dp(18),rootScreen.dp(18));
            sort.setCompoundDrawablesRelative(null,null,arrow,null);
            sort.setCompoundDrawablePadding(rootScreen.dp(4));
            sort.setContentDescription("Sort downloads · "+downloadOrder.label);
            sort.setMaxWidth(rootScreen.dp(160));
            summary.addView(sort,-2,-2);
        }
        String usage=storageSize(downloadSnapshot.used)+" used";
        if(downloadSnapshot.free>=0)usage+=" · "+storageSize(downloadSnapshot.free)+" free";
        TextView storage=rootScreen.label(usage,13,INK);
        storage.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        storage.setPaddingRelative(rootScreen.dp(8),rootScreen.dp(4),0,rootScreen.dp(4));
        storage.setMaxLines(Integer.MAX_VALUE);
        storage.setEllipsize(null);
        summary.addView(storage,new LayoutParams(0,-2,1));
        parent.addView(summary,-1,-2);
    }
    void downloadPage(){
        if(rootScreen.first){
            rootScreen.feed.removeAllViews();
            rootScreen.feed.setGravity(Gravity.CENTER);
            rootScreen.feed.addView(rootScreen.feedLoader.listLoader(),rootScreen.dp(64),rootScreen.dp(64));
        }
        downloadsRevision=PhoneDownloads.revision;
        String scope=rootScreen.owner;
        if(rootScreen.loading!=null)rootScreen.loading.dispose();
        PhoneDownloads.Order order=PhoneDownloads.Order.from(rootScreen.preferences.read("downloadOrder",""));
        rootScreen.loading=Observable.fromCallable(()->PhoneDownloads.page(rootScreen.host.getApplicationContext(),order))
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(items->{
                if(!scope.equals(rootScreen.sessionOwner()) || rootScreen.page!=PhoneTabs.DOWNLOADS)return;
                rootScreen.first=false;
                rootScreen.downloads.clear();
                pausedDownloads.clear();
                downloadSnapshot=items;
                downloadOrder=order;
                for(Video v:items.rows)(v.playDownload?rootScreen.downloads:pausedDownloads).add(v);
                if(selectingDownloads){
                    Set<String> live=new HashSet<>();
                    for(Video v:rootScreen.downloads)live.add(v.videoId);
                    selectedDownloads.retainAll(live);
                    selectionCount();
                }
                renderDownloads();
            },error->{
                if(!scope.equals(rootScreen.sessionOwner()) || rootScreen.page!=PhoneTabs.DOWNLOADS)return;
                // Keep filtering from reviving a stale list after an unsuccessful disk read.
                rootScreen.first=true;
                rootScreen.downloads.clear();
                pausedDownloads.clear();
                downloadSnapshot=null;
                downloadRows.clear();
                transfers.clear();
                selectedDownloads.clear();
                selectingDownloads=false;
                downloadsToolbar();
                rootScreen.feed.removeAllViews();
                rootScreen.button(rootScreen.feed,"Retry loading downloads",()->rootScreen.navigationUi.display(rootScreen.pages.current,true));
            });
    }
    final Map<Video,DownloadOverlay> transfers=new IdentityHashMap<>();
    final Map<String,DownloadRow> downloadRows=new HashMap<>();
    void renderDownloads(){
        // Each disk read returns new Video objects. Retain unchanged views and artwork,
        // but route clicks through the latest record, including updated skip segments.
        Map<String,DownloadRow> previous=new HashMap<>(downloadRows);
        downloadRows.clear();
        for(Video video:rootScreen.downloads){
            DownloadRow row=previous.get(video.videoId);
            if(row!=null && row.rebind(video,downloadOrder,downloadBytes(video),selectingDownloads,rootScreen.downloads.size()>1))downloadRows.put(video.videoId,row);
        }
        filterDownloads();
    }
    void bindDownloadStatus(){
        if(rootScreen.transfer==null)return;
        int message=PhoneDownloads.statusMessage();
        if(message==0){
            rootScreen.transfer.setVisibility(GONE);
            return;
        }
        CharSequence text=rootScreen.getResources().getText(message);
        if(!TextUtils.equals(text,rootScreen.transfer.getText()))rootScreen.transfer.setText(text);
        rootScreen.transfer.setVisibility(VISIBLE);
    }
    private static String searchTerm(CharSequence text){
        return TextUtils.isEmpty(text)?"":text.toString().trim().toLowerCase(Locale.ROOT);
    }
    void filterDownloads(){
        // A new snapshot or selection mode still needs rendering for an unchanged query.
        filterDownloads(rootScreen.searchInput==null?"":searchTerm(rootScreen.searchInput.getText()));
    }
    private void filterDownloads(String term){
        rootScreen.feed.removeAllViews();
        rootScreen.transfer=rootScreen.label("",15,RED);
        rootScreen.transfer.setGravity(Gravity.CENTER);
        rootScreen.transfer.setMinHeight(rootScreen.dp(48));
        rootScreen.transfer.setMaxLines(Integer.MAX_VALUE);
        rootScreen.transfer.setEllipsize(null);
        bindDownloadStatus();
        LinearLayout active=rootScreen.row();
        active.setOrientation(VERTICAL);
        downloadSummary(active);
        active.addView(rootScreen.transfer,-1,-2);
        rootScreen.feed.addView(active,-1,-2);
        transfers.clear();
        List<Video> pending=PhoneDownloads.pending();
        Set<String> saved=new HashSet<>();
        if(!pending.isEmpty() || !pausedDownloads.isEmpty()){
            for(Video video:rootScreen.downloads)saved.add(video.videoId);
        }
        for(Video v:pending){
            if(saved.contains(v.videoId))continue;
            if(!matchesDownload(v,term))continue;
            PhoneDownloads.Progress progress=PhoneDownloads.status(v);
            if(progress.percent==-3)continue;
            DownloadOverlay overlay=new DownloadOverlay(rootScreen.host,progress);
            transfers.put(v,overlay);
            active.addView(downloadRow(v,overlay),-1,-2);
        }
        List<Video> visible=rootScreen.downloads;
        if(!term.isEmpty()){
            visible=new ArrayList<>();
            for(Video v:rootScreen.downloads)if(matchesDownload(v,term))visible.add(v);
        }
        for(Video v:pending)saved.add(v.videoId);
        boolean hasPaused=false;
        for(Video v:pausedDownloads){
            if(saved.contains(v.videoId) || !matchesDownload(v,term))continue;
            hasPaused=true;
            LinearLayout paused=rootScreen.row();
            TextView retry=rootScreen.label("Retry paused download · "+v.title,16,-1);
            retry.setMinHeight(rootScreen.dp(52));
            SettingsIcons.attachResource(retry,R.drawable.yt_action_refresh,rootScreen.dp(22),rootScreen.dp(12));
            retry.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            retry.setOnClickListener(view->PhoneDownloads.retry(rootScreen.host,v));
            PhoneMotion.responsive(retry);
            paused.addView(retry,new LayoutParams(0,-2,1));
            rootScreen.action(paused,R.drawable.yt_action_close,"Cancel paused download · "+v.title,()->
                rootScreen.menus.menu(v.title,new String[]{"Keep paused","Cancel download"},index->{
                    if(index==1)PhoneDownloads.discardPaused(rootScreen.host,v);
                }));
            active.addView(paused,-1,-2);
        }
        boolean none=visible.isEmpty() && transfers.isEmpty() && !hasPaused;
        rootScreen.feed.setGravity(none?Gravity.CENTER:Gravity.TOP);
        if(none){
            TextView empty=rootScreen.label(term.isEmpty()?"No downloads yet":"No matching downloads",17,-1);
            empty.setGravity(Gravity.CENTER);
            rootScreen.feed.addView(empty,-1,-2);
            if(term.isEmpty()){
                TextView help=rootScreen.label("Long-press a video and choose Download to watch offline.",15,INK);
                help.setGravity(Gravity.CENTER);
                rootScreen.feed.addView(help,-1,-2);
            }
        }
        for(Video video:visible){
            DownloadRow entry=downloadRows.get(video.videoId);
            if(entry==null){
                entry=downloadRow(video,null);
                downloadRows.put(video.videoId,entry);
            }
            entry.updateGrip(visible.size()>1);
            rootScreen.feed.addView(entry,-1,-2);
        }
    }
    private static boolean matchesDownload(Video v,String term){
        if(term.isEmpty())return true;
        String text=Objects.toString(v.title,"")+" "+Objects.toString(v.author,"");
        return text.toLowerCase(Locale.ROOT).contains(term);
    }
    private void moveDownload(View line,Video video,int delta){
        if(downloadOrder!=PhoneDownloads.Order.MANUAL)return;
        int from=rootScreen.feed.indexOfChild(line);
        // The first child is the transfer status, even while hidden.
        if(from<1 || rootScreen.feed.getChildCount()<3)return;
        int to=Math.max(1,Math.min(rootScreen.feed.getChildCount()-1,from+delta));
        if(from==to)return;
        Object id=rootScreen.feed.getChildAt(to).getTag();
        for(Video target:rootScreen.downloads)if(target.videoId.equals(id)){
            int destination=rootScreen.downloads.indexOf(target);
            rootScreen.downloads.remove(video);
            rootScreen.downloads.add(destination,video);
            rootScreen.feed.removeViewAt(from);
            rootScreen.feed.addView(line,to);
            PhoneDownloads.move(rootScreen.host,video,target);
            return;
        }
    }
    // Downloads and cast recommendations share the same responsive thumbnail and byline.
    private Long downloadBytes(Video video){
        return downloadSnapshot==null?null:downloadSnapshot.sizes.get(video.videoId);
    }

    private DownloadRow downloadRow(Video v,DownloadOverlay overlay){
        DownloadRow line=new DownloadRow(rootScreen.host,v,downloadOrder,downloadBytes(v),selectingDownloads,rootScreen.downloads.size()>1);
        line.setPadding(0,rootScreen.dp(7),0,rootScreen.dp(7));
        if(overlay!=null){
            line.setPadding(rootScreen.dp(14),rootScreen.dp(7),rootScreen.dp(14),rootScreen.dp(7));
        }else if(selectingDownloads){
            String id=v.videoId;
            line.selection(selectedDownloads.contains(id),checked->{
                if(checked)selectedDownloads.add(id);else selectedDownloads.remove(id);
                selectionCount();
            });
        }else if(downloadOrder!=PhoneDownloads.Order.MANUAL){
            line.setPaddingRelative(rootScreen.dp(12),rootScreen.dp(7),0,rootScreen.dp(7));
        }else{
            line.reorderGrip(rootScreen.scroll,rootScreen.feed,()->{
                int index=rootScreen.feed.indexOfChild(line);
                List<String> moves=new ArrayList<>();
                if(index>1)moves.add("Move up");
                if(index+1<rootScreen.feed.getChildCount())moves.add("Move down");
                if(!moves.isEmpty())rootScreen.menus.menu(null,moves.toArray(new String[0]),i->
                    moveDownload(line,line.video(),moves.get(i).equals("Move up")?-1:1));
            },this::moveDownload);
        }
        java.io.File local=overlay==null && downloadSnapshot!=null && DownloadStore.allowed(rootScreen.host,v)
                ?downloadSnapshot.thumbnailSource(v):null;
        CardMetadata meta=rootScreen.videoCards.bind(line,v,local,overlay,rootScreen.showProgress,rootScreen.largeText);
        if(overlay==null){
            line.details(meta,rootScreen.options.highContrast,rootScreen.largeText);
            if(!selectingDownloads)line.actions(this::playOffline,this::downloadOptions);
            PhoneMotion.responsive(line);
        }
        return line;
    }

    private void playOffline(Video v){
        if(v.offlineSegments==null){downloadOptions(v);return;}
        if(!DownloadStore.allowed(rootScreen.host,v)){
            rootScreen.notice("Download unavailable for this account");return;
        }
        if(NearbyLink.castDownload(v))return;
        Playlist.instance().openDownloads(rootScreen.downloads,v);
        rootScreen.presenter.openVideo(v);
    }
    void downloadSettings(){
        rootScreen.preferences.downloadSettings(()->{
            rootScreen.settingsPages.dismiss();
            rootScreen.navigationUi.show(PhoneTabs.DOWNLOADS,"");
        });
    }
    private void downloadNotifications(){
        if(android.os.Build.VERSION.SDK_INT>=33 &&
                rootScreen.host.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED &&
                !rootScreen.flag("downloadNotificationAsked")){
            rootScreen.preferences.write("downloadNotificationAsked","1");
            rootScreen.host.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},7361);
        }
    }
    void requestDownload(Video video){
        if(DownloadNetwork.limit(rootScreen.host)<0){rootScreen.notice("Downloads blocked on mobile data and metered Wi-Fi");return;}
        int quality=rootScreen.preferences.downloadQuality();
        if(quality>=0){downloadNotifications();PhoneDownloads.start(rootScreen.host,video,quality);return;}
        String scope=rootScreen.sessionOwner();
        new DownloadQualitySheet(rootScreen.host,rootScreen.largeText,rootScreen.options.highContrast).show(video,new DownloadQualitySheet.Selection(){
            public boolean active(){return rootScreen.isAttachedToWindow() && scope.equals(rootScreen.sessionOwner());}
            public void download(int height,boolean remember){
                if(remember)rootScreen.preferences.write("downloadQuality",String.valueOf(height));
                downloadNotifications();
                PhoneDownloads.startExact(rootScreen.host,video,height);
            }
        });
    }
    void downloadOptions(Video v){
        if(v.offlineSegments==null){
            rootScreen.menus.menu("Repair download index? The video stays on your phone. Refresh skips afterwards.",
                new String[]{"Repair index","Remove download","Cancel"},j->{
                    if(j==0)PhoneDownloads.repair(rootScreen.host,v);
                    else if(j==1)rootScreen.menus.menu("Remove download?",new String[]{"Cancel","Remove from phone"},k->{
                        if(k==1)PhoneDownloads.removeAll(rootScreen.host,Collections.singletonList(v),this::downloadsDeleted);
                    });
                });
            return;
        }
        List<String> actions=new ArrayList<>();
        if(!GeneralData.instance(rootScreen.host).isChildModeEnabled()){
            Collections.addAll(actions,"Play next","Add to queue",PlaylistSave.WATCH_LATER,"Save to playlist");
        }
        Collections.addAll(actions,"Delete download","Refresh offline SponsorBlock segments");
        rootScreen.menus.menu(null,actions.toArray(new String[0]),i->{
            switch(actions.get(i)){
                case "Play next":rootScreen.queueActions.schedule(v,true);break;
                case "Add to queue":rootScreen.queueActions.schedule(v,false);break;
                case PlaylistSave.WATCH_LATER:PlaylistSave.watchLater(rootScreen.host,v);break;
                case "Save to playlist":rootScreen.videoActions.savePlaylist(v,false);break;
                case "Delete download":confirmDelete(Collections.singletonList(v),false);break;
                case "Refresh offline SponsorBlock segments":
                    java.lang.ref.WeakReference<PhoneScreen> screen=new java.lang.ref.WeakReference<>(rootScreen);
                    PhoneDownloads.refresh(rootScreen.host,v,rootScreen.presenter.getController(SponsorBlockController.class),()->{
                        PhoneScreen target=screen.get();
                        if(target!=null && target.isAttachedToWindow() && target.page==PhoneTabs.DOWNLOADS)
                            target.downloadPageUi.bindDownloadStatus();
                    });
                    break;
            }
        });
    }
}

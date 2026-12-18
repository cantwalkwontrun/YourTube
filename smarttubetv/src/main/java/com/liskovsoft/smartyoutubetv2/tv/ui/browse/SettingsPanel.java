package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import android.view.*;
import com.liskovsoft.smartyoutubetv2.common.R.drawable;
import android.view.accessibility.AccessibilityNodeInfo;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import android.widget.*;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorPanel;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.*;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.YourTubeSurface.*;

final class SettingsPanel {
    final YourTubeSurface ui;
    final FeedOptions options;
    final FeedFilter f;
    final List<SettingsItem> legacy;
    final LinearLayout rows;
    final TextView search, title, explanation;
    final LinearLayout helpPanel;
    private boolean helpAvailable() {
        return !GeneralData.instance(ui.host).isOkButtonLongPressDisabled();
    }
    final ScrollView scroll;
    String query = "", selected = "", section = "";
    private boolean active() {
        return rows.isAttachedToWindow() && ui.authorisedSettings() && ui.presenter.isSettingsSection();
    }
    private final int layout, textSize, margin;
    private final boolean contrast, reduced;

    SettingsPanel(YourTubeSurface surface, List<SettingsItem> items, LinearLayout body, String initialQuery) {
        ui = surface;
        query = initialQuery;
        options = ui.options;
        layout = options.layout;
        textSize = options.text;
        margin = options.margin;
        contrast = options.highContrast;
        reduced = options.reduceMotion;
        f = options.f;
        legacy = items;
        LinearLayout left = ui.line(true);
        left.setPadding(0,ui.px(10),ui.px(18),0);
        body.addView(left,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        search = ui.button("Search settings", this::find);
        search.setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_search,0,0,0);
        search.setCompoundDrawablePadding(ui.px(12));
        left.addView(search,MATCH_PARENT,ui.px(54));
        scroll = new ScrollView(ui.host);
        rows = ui.line(true);
        rows.setGravity(Gravity.TOP);
        scroll.addView(rows);
        left.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        LinearLayout help = ui.line(true);
        helpPanel=help;
        help.setGravity(Gravity.TOP);
        help.setPadding(ui.px(22),ui.px(25),ui.px(22),ui.px(25));
        title = ui.label("",25,WHITE,true);
        title.setSingleLine(false);
        title.setMaxLines(3);
        explanation = ui.label("",20,MUTED,false);
        explanation.setSingleLine(false);
        explanation.setLineSpacing(ui.px(3),1);
        help.addView(ui.label("PRESS RIGHT FOR HELP",15,0xffff6875,true),MATCH_PARENT,ui.px(42));
        help.addView(title);
        explanation.setPadding(0,ui.px(16),0,0);
        help.addView(explanation);
        body.setGravity(Gravity.TOP);
        body.addView(help,ui.px(382),WRAP_CONTENT);
        search.setOnKeyListener((v,code,event)->{
            if (code!=KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if (event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0 && active())
                new YourTubeDialog.Builder(ui.host).setTitle(title.getText()).setMessage(explanation.getText())
                    .setNegativeButton("Back",null).show();
            return true;
        });
        search.setOnFocusChangeListener((v,on) -> {
            if (on) describe("Search settings","Find a Home filter or settings category. Try “watched”, “duration” or “sponsor”. Back clears your search.");
        });
        refresh();
    }
    private void describe(String name,String help) {
        title.setText(name);
        explanation.setText(help);
        YourTubeMotion.enter(explanation,ui.px(5));
    }
    boolean clearSearch() {
        if (query.isEmpty()) return false;
        query="";
        search.requestFocus();
        refresh();
        scroll.scrollTo(0,0);
        return true;
    }
    private void find() {
        if (!active()) return;
        EditText edit = new EditText(ui.host);
        edit.setSingleLine();
        edit.setText(query);
        edit.setHint("Try upload age or subtitles");
        edit.selectAll();
        YourTubeDialog dialog = new YourTubeDialog.Builder(ui.host).setTitle("Search settings").setView(edit)
            .setPositiveButton("Search",(d,i)->{
                if (!active()) return;
                query=edit.getText().toString().trim();
                refresh();
                scroll.scrollTo(0,0);
                if (rows.getChildCount()>0) rows.getChildAt(0).requestFocus();
            }).setNeutralButton("Clear",(d,i)->clearSearch()).setNegativeButton("Cancel",null).create();
        edit.setOnEditorActionListener((v,action,e)->{dialog.getButton(-1).performClick();return true;});
        dialog.show();
        edit.requestFocus();
    }
    private void heading(String name) {
        section=name;
        if (query.isEmpty()) {
            TextView heading = ui.label(name,23,WHITE,true);
            heading.setSingleLine(false);
            heading.setMinHeight(ui.px(49));
            rows.addView(heading,MATCH_PARENT,WRAP_CONTENT);
        }
    }
    private String nested(SettingsItem item) {
        return query.isEmpty()?"":NestedSettings.terms(ui.host,item.imageResId);
    }
    private void row(String name,String value,String help,Runnable action,String... alternatives) {
        if (!query.isEmpty() && !SettingsSearch.matches(query,name,value,help,section,Arrays.toString(alternatives))) return;
        String key=section+"/"+name;
        TextView text = ui.label(name,19,WHITE,true);
        TextView status = ui.label(value,18,MUTED,true);
        // Keep short toggle values alongside their label. Longer values get their own
        // line when enlarged, and rows can grow instead of clipping translated text.
        boolean stacked = status.getPaint().measureText(value) > ui.px(options.font()>1.1f ? 88 : 200);
        LinearLayout row = ui.line(stacked);
        row.setMinimumHeight(ui.px(options.font()>1.1f ? 68 : 54));
        row.setPadding(ui.px(16),ui.px(8),ui.px(16),ui.px(8));
        text.setSingleLine(false);
        if (stacked) {
            status.setSingleLine(false);
            status.setPadding(0,ui.px(3),0,0);
            row.addView(text,MATCH_PARENT,WRAP_CONTENT);
            row.addView(status,MATCH_PARENT,WRAP_CONTENT);
        } else {
            status.setPadding(ui.px(10),0,0,0);
            row.addView(text,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
            row.addView(status,WRAP_CONTENT,WRAP_CONTENT);
        }
        ui.focusStyle(row,PANEL);
        boolean contrast=options.highContrast;
        int idle=contrast?0xff08090c:PANEL;
        row.setBackground(ui.box(idle,10,contrast?0xff686d78:0));
        status.setTextColor(contrast?WHITE:"On".equals(value)?0xffff6875:MUTED);
        row.setOnFocusChangeListener((v,on) -> {
            row.setBackground(ui.box(on?WHITE:idle,10,contrast?(on?RED:0xff686d78):0));
            text.setTextColor(on ? 0xff101014 : WHITE);
            status.setTextColor(on ? 0xff101014 : contrast?WHITE:"On".equals(value) ? 0xffff6875 : MUTED);
            if (on) { selected=key; describe(name,help); }
        });
        String readable=value.replace("›","").trim();
        boolean toggle="On".equals(value) || "Off".equals(value);
        row.setContentDescription(name+(toggle || readable.isEmpty()?"":", "+readable)+". "+help);
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        status.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfo node) {
                super.onInitializeAccessibilityNodeInfo(view,node);
                node.setClassName(toggle?Switch.class.getName():Button.class.getName());
                if (toggle) {
                    node.setCheckable(true);
                    node.setChecked("On".equals(value));
                }
            }
        });
        row.setOnClickListener(v -> {if (active()) {selected=key;action.run();}});
        Runnable showHelp=()->{
            if (active()) new YourTubeDialog.Builder(ui.host).setTitle(name)
                .setMessage((readable.isEmpty()?"":readable+"\n\n")+help)
                .setNegativeButton("Back",null).show();
        };
        if (helpAvailable()) row.setOnLongClickListener(v -> {
            showHelp.run();
            return true;
        });
        row.setOnKeyListener((v,code,event)->{
            if (code!=KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if (event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0) showHelp.run();
            return true;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        lp.bottomMargin=ui.px(6);
        rows.addView(row,lp);
        row.setTag(key);
    }
    private void save() {
        if (!active()) return;
        options.save(ui.host);
        refresh();
    }
    interface Flag { void accept(boolean value); }
    private void homeToggle(String name,boolean local,int flag,String help,Flag set) {
        MediaServiceData data=MediaServiceData.instance();
        if (!data.isContentHidden(flag)) {
            toggle(name,local,help,()->set.accept(!local));
            return;
        }
        row(name,"On · General",help+" Turning this off also changes the shared Home filter for all profiles.",
            ()->new YourTubeDialog.Builder(ui.host).setTitle(name)
                .setMessage("Turn off the shared General filter on Home for all profiles? YourTube will also turn off this Home rule in the current settings. Other sections keep their own filters.")
                .setNegativeButton("Cancel",null).setPositiveButton("Turn off",(d,i)->{
                    if (!active()) return;
                    set.accept(false);
                    if (options.save(ui.host)) data.setContentHidden(flag,false);
                    refresh();
                }).show());
    }
    private void toggle(String name,boolean enabled,String help,Runnable change) {
        row(name,enabled ? "On" : "Off",help,()->{change.run();save();});
    }
    private static int find(int[] values,int value) {
        for (int i=0;i<values.length;i++) if (value==values[i]) return i;
        return -1;
    }
    private static final int[] LENGTH_PRESETS={1,3,5,10,15,20,30,45,60,90,120,180,240};
    private static final int CUSTOM_GROUP_SIZE=15;

    private void durationRow(boolean min) {
        String title=min?"Minimum length":"Maximum length";
        int current=min?f.min:f.max;
        boolean strict=min?options.strictMinDuration():options.strictMaxDuration();
        String relation=min?(strict?"Over":"At least"):(strict?"Under":"At most");
        String status=current==0?"No limit":relation+" "+current+" min";
        String terms=min?"longer more than over above":"shorter less than under below";
        String help="Home only. Choose a preset or Custom for 1–240 minutes. A limit hides live, upcoming and unknown-length videos on Home. Other sections stay unchanged.";
        row(title,status+"  ›",help,()->chooseDuration(min,title,current),
                SettingsSearch.durationTerms(min),terms,ui.host.getString(com.liskovsoft.smartyoutubetv2.common.R.string.video_duration),
                ui.host.getString(min?com.liskovsoft.smartyoutubetv2.common.R.string.video_duration_over_20:
                        com.liskovsoft.smartyoutubetv2.common.R.string.video_duration_under_4));
        int example=current==0?10:current;
        String strictHelp=(min?"Over ":"Under ")+example+" min excludes videos exactly "+example+" min long. Turn off to include them.";
        if (current==0) strictHelp+=" This takes effect when you set a "+(min?"minimum":"maximum")+" length.";
        row(min?"Strict minimum":"Strict maximum",strict?"On":"Off",strictHelp,()->{
            if (!strict && f.min>0 && f.min==f.max) {
                new YourTubeDialog.Builder(ui.host).setTitle("Equal length limits")
                        .setMessage("Choose different lengths before turning this on. With both limits the same, no video would match.")
                        .setNegativeButton("Back",null).show();
                return;
            }
            if (min) options.setStrictMinDuration(!strict); else options.setStrictMaxDuration(!strict);
            save();
        },"duration length minutes runtime time filter exclude exact",terms);
    }

    private void chooseDuration(boolean min,String title,int current) {
        // Either strict bound excludes equal limits. Always keep No limit available.
        int gap=options.strictMinDuration() || options.strictMaxDuration()?1:0;
        int low=min || f.min==0?1:f.min+gap;
        int high=!min || f.max==0?240:f.max-gap;
        if (low>high) {
            new YourTubeDialog.Builder(ui.host).setTitle(title)
                    .setMessage(min?"Increase the maximum above 1 minute or turn off strict limits first.":
                            "Reduce the minimum below 240 minutes or turn off strict limits first.")
                    .setNegativeButton("Back",null).show();
            return;
        }
        SortedSet<Integer> values=new TreeSet<>();
        values.add(0);
        for (int value:LENGTH_PRESETS) if (value>=low && value<=high) values.add(value);
        if (current>=low && current<=high) values.add(current);
        List<Integer> minutes=new ArrayList<>(values);
        List<String> labels=new ArrayList<>();
        for (int n:minutes) labels.add(n==0?"No limit":n+" min");
        labels.add(1,"Custom minutes…");
        int selected=minutes.indexOf(current);
        ui.tools.choose(title,labels.toArray(new String[0]),selected>0?selected+1:selected,i->{
            if (!active()) return;
            if (i==1) customDuration(min,title,current,low,high);
            else setDuration(min,minutes.get(i==0?0:i-1));
        });
    }

    private void customDuration(boolean min,String title,int current,int low,int high) {
        // Two short D-pad lists avoid a keyboard or scrolling through 240 values.
        int size=CUSTOM_GROUP_SIZE;
        String[] ranges=new String[(high-low)/size+1];
        for (int i=0;i<ranges.length;i++) {
            int start=low+i*size, end=Math.min(start+size-1,high);
            ranges[i]=(start==end?String.valueOf(start):start+"–"+end)+" min";
        }
        LivingRoom.Choice selectRange=i->{
            if (!active()) return;
            int start=low+i*size;
            String[] labels=new String[Math.min(size,high-start+1)];
            for (int j=0;j<labels.length;j++) labels[j]=(start+j)+" min";
            int selected=current>=start && current<start+labels.length?current-start:-1;
            ui.tools.choose(title,labels,selected,j->setDuration(min,start+j));
        };
        if (ranges.length==1) selectRange.pick(0);
        else ui.tools.choose(title,ranges,current>=low && current<=high?(current-low)/size:-1,selectRange);
    }

    private void setDuration(boolean min,int value) {
        if (!active()) return;
        if (min) f.min=value; else f.max=value;
        save();
    }
    private void choice(String name,String help,int index,String[] labels,LivingRoom.Choice action) {
        row(name,labels[index]+"  ›",help,()->ui.tools.choose(name,labels,index,i->{
            if (!active()) return;
            action.pick(i);
            save();
        }),labels);
    }

    private void appearance() {
        heading("Screen and player");
        GeneralData general=GeneralData.instance(ui.host);
        choice("Clock format","Choose 24-hour time (18:30) or 12-hour time (6:30 PM) for all YourTube profiles. The TV system clock stays unchanged.",
                general.is24HourLocaleEnabled()?0:1, new String[]{"24-hour","12-hour"},i->{
                    general.set24HourLocaleEnabled(i==0);
                    ui.updateClockFormat();
                });
        choice("Interface size","Automatic uses the available display area. Use Compact for a smaller TV. Reopen Home or the player to apply.",options.layout,
            new String[]{"Automatic","Compact","Standard","Large"},i->options.layout=i);
        choice("Screen margins","Inset Home and player controls if the edges are cut off.",options.margin,
            new String[]{"None","Small","Medium","Wide","Extra wide"},i->options.margin=i);
        choice("Casting panel","Keep all Home columns with a compact bar, show a sidebar with previews or hide the panel.",options.mini?options.panel:2,
            new String[]{"Compact bar","Sidebar","Hidden"},i->{options.panel=i;options.mini=i!=2;});
        choice("Queue thumbnails","Change the number of cards visible across the player.",options.tile,
            new String[]{"Small","Medium","Large"},i->options.tile=i);
        heading("Accessibility");
        choice("Text size","Scale text on Home, in settings, dialogs and the player. Reopen the player for the new size.",options.text,
            new String[]{"85%","100%","115%","130%"},i->options.text=i);
        toggle("Reduce motion",options.reduceMotion,
            "Turn off YourTube focus zoom and animated transitions. Android can also disable animations. Reopen the player to update existing controls.",
            ()->options.reduceMotion=!options.reduceMotion);
        toggle("High contrast",options.highContrast,
            "Make text and focus indicators stand out on Home, in settings, dialogs and the player. Reopen the player for changes.",
            ()->options.highContrast=!options.highContrast);
        options.timeout=Math.max(0,Math.min(15,options.player.getUiHideTimeoutSec()));
        String[] timeouts=new String[16];
        timeouts[0]="Never";
        for (int i=1;i<timeouts.length;i++) timeouts[i]=i+" s";
        choice("Controls timeout","Auto-hide the controls after this many seconds of playback. Never leaves them visible until you close them.",options.timeout,
            timeouts,i->{options.timeout=i;options.player.setUiHideTimeoutSec(i);});
    }

    private void deArrow() {
        com.liskovsoft.smartyoutubetv2.common.prefs.DeArrowData da=com.liskovsoft.smartyoutubetv2.common.prefs.DeArrowData.instance(ui.host);
        heading("DeArrow");
        toggle("DeArrow",da.isDeArrowEnabled(),"Look up video IDs with DeArrow to replace clickbait. Off keeps your choices. If both are off, enabling restores both. Applies on fresh feeds.",()->{
            da.setDeArrowEnabled(!da.isDeArrowEnabled());
            da.persistNow();
        });
        String saved=da.isDeArrowEnabled()?"On":"Saved · Off";
        row("DeArrow titles",da.isReplaceTitlesEnabled()?saved:"Off","Community titles. Saved choices resume when DeArrow turns on. Enabling titles turns on DeArrow and disables original-language overrides.",()->{
            da.setReplaceTitlesEnabled(!da.isReplaceTitlesEnabled());
            da.persistNow();refresh();
        });
        row("DeArrow thumbnails",da.isReplaceThumbnailsEnabled()?saved:"Off","Use community images where available. Enabling a replacement also turns DeArrow on.",()->{
            da.setReplaceThumbnailsEnabled(!da.isReplaceThumbnailsEnabled());da.persistNow();refresh();
        });
        row("DeArrow preview","Compare  ›","Compare an available replacement with the original. Hold OK on a Home card to reveal its original.",()->ui.tools.compare(null));
    }

    void refresh() {
        if (layout!=options.layout || textSize!=options.text || margin!=options.margin ||
                contrast!=options.highContrast || reduced!=options.reduceMotion) {
            ui.reflowSettings(this);
            return;
        }
        boolean restore=rows.hasFocus();
        helpPanel.setBackground(ui.box(options.highContrast?0xff08090c:PANEL,15,options.highContrast?0xff686d78:0));
        explanation.setTextColor(options.highContrast?WHITE:MUTED);
        rows.removeAllViews();
        search.setText(query.isEmpty() ? "Search settings" : "Search: "+query);
        heading("Home feed");
        row("Upload age",options.ageLabel(f.age)+"  ›",
            "Current limit is "+options.ageLabel(f.age)+".\n\n"+(f.age==0 ? "Home includes older uploads." : "Home hides uploads at least "+FeedOptions.ageDuration(f.age)+" old.")+"\n\nChannel rules take priority. History and queues stay unchanged.",
            ()->ui.tools.choose("Upload age",FeedOptions.LABELS,find(FeedOptions.AGES,f.age),i->{
                if (!active()) return;
                f.age=FeedOptions.AGES[i];save();
            }),FeedOptions.LABELS);
        toggle("Hide undated uploads",f.hideUndated,
                "With an age limit, only show uploads whose age can be verified. This can hide videos when YouTube omits the date or uses an unfamiliar format. Any age, live and upcoming videos are unaffected.",
                ()->f.hideUndated=!f.hideUndated);
        homeToggle("Hide watched videos",f.hideWatched,MediaServiceData.CONTENT_WATCHED_HOME,
            "Use YouTube progress and local playback history to hide watched videos. Your history stays intact.",value->f.hideWatched=value);
        if (f.hideWatched || !query.isEmpty()) {
            int[] thresholds={0,5,10,25,50,75,80,90,95,100};
            String[] names={"Any progress","5%","10%","25%","50%","75%","80%","90%","95%","100%"};
            String summary=!f.hideWatched?"Inactive":f.freshOnly?"Any progress":f.threshold+"%";
            row("Count as watched",summary+"  ›","Any progress hides videos as soon as you start them. Choose 90% to keep unfinished videos."+
                (!f.hideWatched?" Turn on Hide watched videos to use this threshold.":""),
                ()->ui.tools.choose("Count as watched",names,find(thresholds,f.freshOnly?0:f.threshold),i->{
                    if (!active()) return;
                    f.freshOnly=i==0;
                    if (i>0) f.threshold=thresholds[i];
                    save();
                }),names);
        }
        row("Channel rules",options.rules.length()+" rules  ›","Override the upload age for a channel or hide all its uploads. Hold OK on a Home video to add a rule. Choose an existing rule here to edit or remove it.",()->options.manage(ui.host,this::active,this::refresh));
        homeToggle("Hide Shorts",f.shorts,MediaServiceData.CONTENT_SHORTS_HOME,"Remove videos identified as Shorts from Home.",value->f.shorts=value);
        heading("Playback");
        for (SettingsItem item:legacy) if (item.imageResId==com.liskovsoft.smartyoutubetv2.tv.R.drawable.settings_block)
            row("SponsorBlock",SponsorBlockData.instance(ui.host).isSponsorBlockEnabled()?"On  ›":"Off  ›",
                "Skip sponsored segments, intros and outros. Choose an action for each category, show timeline markers or exclude channels.",item.onClick,nested(item));
        row("SponsorBlock channel profiles","Manage  ›","Set skip behaviour by channel. Add a channel by ID or edit an existing profile. Choose a non-default setting to save it.",
            ()->SponsorPanel.manage(ui.host,this::active),query.isEmpty()?"":SponsorPanel.profileTerms());
        heading("More Home filters");
        durationRow(true);
        durationRow(false);
        toggle("Hide live streams",f.live,"Hide broadcasts currently live on Home.",()->f.live=!f.live);
        homeToggle("Hide upcoming streams",f.upcoming,MediaServiceData.CONTENT_UPCOMING_HOME,"Hide scheduled broadcasts and premieres until they start.",value->f.upcoming=value);
        heading("Search");
        toggle("Voice search",options.voice,(ui.host.canSpeak()?"Use the remote microphone for video search.":"No speech service detected. YourTube will open keyboard search.")+" Keyboard search stays available. This does not change the system assistant.",()->options.voice=!options.voice);
        LivingRoom tools=ui.tools;
        appearance();
        deArrow();
        heading("Queue and casting");
        row("Up next","Manage  ›","Move or remove upcoming videos on this TV. When casting, edit the shared queue on your phone.",tools::queue);
        row("Hold OK menu","Customise  ›","Choose which shortcuts appear when you hold OK on Home. Move, hide or restore actions.",()->tools.customise(this::save),"play next add to end watch later long press shortcut sponsorblock reveal original");

        String[] previewLabels={"None","1 video","2 videos","3 videos"};
        if (options.panel==1) choice("Queue preview","Choose how many upcoming videos appear in the casting sidebar.",options.preview,
            previewLabels,i->options.preview=i);
        else if (!query.isEmpty()) row("Queue preview","Sidebar only  ›","Select Sidebar in Casting panel to display video previews.",()->
            tools.choose("Casting panel",new String[]{"Compact bar","Sidebar","Hidden"},options.panel,i->{
                if (!active()) return;
                options.panel=i;options.mini=i!=2;save();
            }),previewLabels);
        row("Casting diagnostics","Status  ›","Check the listener, last message and queue events. Refresh a stale queue or reconnect without removing the TV code link.",tools::diagnostics);
        heading("Viewing");
        com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData player=com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData.instance(ui.host);
        row("Playback speed",player.getSpeed()+"×  ›","Set playback speed from 0.25× to 3×. Video and channel overrides can still apply.",()->tools.speed(this::refresh),
            "0.5× 0.75× 1× 1.25× 1.5× 1.75× 2× 2.25× 2.5× 2.75×");
        heading("Captions and markers");
        int[] scales={70,90,100,120,150,180,200};
        String[] sizes={"70%","90%","100%","120%","150%","180%","200%"};
        int captionScale=Math.round(100*player.getSubtitleScale());
        row("Caption size",captionScale+"%  ›","Scale subtitle text for the next video. Open Subtitles for colours and position.",()->tools.choose("Caption size",sizes,find(scales,captionScale),i->{
            if (!active()) return;
            player.setSubtitleScale(scales[i]/100f);refresh();
        }),Arrays.toString(sizes),"accessibility subtitles closed captions");
        toggle("Watch progress",options.markers,"Show red progress bars on partially watched Home videos. Choose a watched threshold above Any progress to see them.",()->options.markers=!options.markers);
        String[] styles={"White dot","Red ring","Large ring"};
        choice("Playhead marker","Change the seek bar marker. Takes effect when the player opens.",options.knob,styles,i->options.knob=i);
        heading("Data");
        String scope=options.prefs.isMultiProfilesEnabled()?"Changes affect this profile.":"Changes affect all profiles.";
        row("Channel import and export","JSON  ›","Transfer YouTube Master Suite channel filters. Preview a merge or replacement before saving. "+scope,()->new SuiteFiles(ui,this::refresh).menu(true));
        row("YourTube preferences","Backup  ›","Back up, restore, reset or undo changes to feed filters, menus, voice search, display and controls timeout. Account and device connections are excluded. "+scope,()->new SuiteFiles(ui,this::refresh).menu(false));
        heading("All settings");
        for (SettingsItem item:legacy) {
            if (item.imageResId == com.liskovsoft.smartyoutubetv2.tv.R.drawable.settings_block) continue;
            if (item.imageResId==com.liskovsoft.smartyoutubetv2.tv.R.drawable.settings_dearrow) {row("DeArrow advanced","›","Original language and fallback thumbnail choices.",item.onClick,nested(item));continue;}
            row(item.title,"›",helpFor(item),item.onClick,nested(item));
        }
        if (rows.getChildCount()==0) rows.addView(ui.button("No matches · Clear search",this::clearSearch),MATCH_PARENT,ui.px(60));
        if (restore) {
            View v=rows.findViewWithTag(selected);
            if (v!=null) v.requestFocus();
            else if (!rows.requestFocus(View.FOCUS_DOWN)) search.requestFocus();
        }
    }
    private String helpFor(SettingsItem item) {
        int id=item.imageResId;
        if (id==drawable.settings_account) return "Sign in, switch profiles or manage account access.";
        if (id==drawable.settings_cast) return "Link a phone with a TV code and manage casting.";
        if (id==drawable.settings_language) return "Choose the app language and content region.";
        if (id==drawable.settings_player) return "Change playback behaviour, controls and video quality.";
        if (id==drawable.settings_subtitles) return "Adjust captions, text size and subtitle appearance.";
        if (id==drawable.settings_backup) return "Back up your preferences or restore a saved copy.";
        if (id==drawable.settings_search) return "Choose how video search and suggestions work.";
        if (id==drawable.settings_afr) return "Match the TV refresh rate to the video. The picture may briefly go black.";
        if (id==drawable.settings_dearrow) return "Use community titles and thumbnails to reduce clickbait.";
        if (id==drawable.settings_app) return "Manage startup, history, profiles and app behaviour.";
        if (id==drawable.settings_about) return "View app information and credits.";
        return "Open "+item.title+" to review its options.";
    }
}

package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import com.liskovsoft.smartyoutubetv2.common.utils.MenuScrollView;

import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CastJournal;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.RemoteController;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import android.content.res.ColorStateList;
import android.view.*;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.youtubeapi.lounge.CastName;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.R.drawable;
import android.view.accessibility.AccessibilityNodeInfo;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import android.widget.*;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.*;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.*;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.YourTubeSurface.*;

/** Renders searchable settings and handles section navigation. */
final class SettingsPanel {
    private static final ColorStateList STATUS = statusColors(MUTED);
    private static final ColorStateList STATUS_ON = statusColors(0xffff6875);
    private static ColorStateList statusColors(int normal) {
        return new ColorStateList(new int[][]{{android.R.attr.state_pressed},{android.R.attr.state_focused},{}},
                new int[]{WHITE,WHITE,normal});
    }

    final YourTubeSurface ui;
    final FeedOptions options;
    final FeedFilter f;
    final List<SettingsItem> legacy;
    final LinearLayout rows;
    final TextView search, jump, title, explanation, currentSection;
    private final Map<String,View> sections=new LinkedHashMap<>();
    final LinearLayout helpPanel;
    private boolean helpAvailable() {
        return !GeneralData.instance(ui.host).isOkButtonLongPressDisabled();
    }
    final ScrollView scroll;
    String query = "", selected = "", section = "";
    final SettingsPages pages=new SettingsPages(this);
    View preferredRow;
    boolean active() {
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
        search = ui.button(ui.host.getString(R.string.yt_search), this::find);
        ui.filledFocus(search,PANEL);
        search.setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_search,0,0,0);
        search.setCompoundDrawablePadding(ui.px(12));
        LinearLayout toolbar=ui.line(false);
        jump=ui.button(ui.host.getString(R.string.yt_jump),this::jumpToSection);
        SettingsIcons.attach(jump,"Navigation",ui.px(20),ui.px(8));
        jump.setSingleLine(false);
        jump.setMaxLines(2);
        jump.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,ui.px(16)*options.font());
        jump.setOnFocusChangeListener((v,on)->{if(on)describe(ui.host.getString(R.string.yt_jump),ui.host.getString(R.string.yt_jump_help));});
        search.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,ui.px(17)*options.font());
        toolbar.addView(search,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        toolbar.addView(jump,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        left.addView(toolbar,MATCH_PARENT,ui.px(options.font()>1.1f?74:58));
        currentSection=ui.label("",16,MUTED,true);
        left.addView(currentSection,MATCH_PARENT,ui.px(34));
        scroll = new MenuScrollView(ui.host);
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
        TextView cue=ui.label(ui.rtl()?"Left for full help":ui.host.getString(R.string.yt_help),16,0xffff6875,true);
        cue.setSingleLine(false);
        help.addView(cue,MATCH_PARENT,WRAP_CONTENT);
        help.addView(title);
        explanation.setPadding(0,ui.px(16),0,0);
        help.addView(explanation);
        body.setGravity(Gravity.TOP);
        body.addView(help,ui.px(382),WRAP_CONTENT);
        search.setOnKeyListener((v,code,event)->{
            if (code!=ui.inwardKey()) return false;
            if (jump.getVisibility()==VISIBLE) { jump.requestFocus();return true; }
            if (event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0 && active())
                new YourTubeDialog.Builder(ui.host).setTitle(title.getText()).setMessage(explanation.getText())
                    .setNegativeButton("Back",null).show();
            return true;
        });
        search.setOnFocusChangeListener((v,on) -> {
            if (on) describe(ui.host.getString(R.string.yt_search),pages.opened()?
                    "Search this page. Press Back to clear the search or return to the previous page.":
                    ui.host.getString(R.string.yt_search_help));
        });
        refresh();
    }
    private void describe(String name,String help) {
        title.setText(name);
        explanation.setText(help);
        // D-pad repeats can arrive before the previous lift has settled.
        if(explanation.getAlpha()==1f && explanation.getTranslationY()==0)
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
    private void jumpToSection() {
        if (!active() || pages.opened()) return;
        if (!query.isEmpty()) { query=""; refresh(); }
        String[] names=sections.keySet().toArray(new String[0]);
        ui.tools.choose(ui.host.getString(R.string.yt_jump),names,i->{
            if (!active() || pages.opened()) return;
            View target=sections.get(names[i]);
            if (target!=null) target.requestFocus();
        });
    }
    private void find() {
        if (!active() || pages.confirmation()) return;
        EditText edit = new EditText(ui.host);
        edit.setSingleLine();
        edit.setText(query);
        edit.setHint("Try upload age or subtitles");
        edit.selectAll();
        YourTubeDialog dialog = new YourTubeDialog.Builder(ui.host).setTitle(ui.host.getString(R.string.yt_search)).setView(edit)
            .setPositiveButton("Search",(d,i)->{
                if (!active()) return;
                if (pages.confirmation()) return;
                query=edit.getText().toString().trim();
                refresh();
                scroll.scrollTo(0,0);
                if (!rows.requestFocus(View.FOCUS_DOWN)) search.requestFocus();
            }).setNeutralButton("Clear",(d,i)->clearSearch()).setNegativeButton("Cancel",null).create();
        edit.setOnEditorActionListener((v,action,e)->{dialog.getButton(-1).performClick();return true;});
        dialog.show();
        edit.requestFocus();
    }
    void heading(String name) {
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
    void row(String name,String value,String help,Runnable action,String... alternatives) {
        optionRow(name,value,help,null,null,action,alternatives);
    }
    private void switchRow(boolean checked,String name,String value,String help,Runnable action,String... alternatives){
        optionRow(name,value,help,null,checked,action,alternatives);
    }
    void optionRow(String name,String value,String help,Boolean radioChecked,Boolean switchChecked,Runnable action,String... alternatives) {
        if (!query.isEmpty() && !SettingsSearch.matches(query,name,value,help,section,Arrays.toString(alternatives))) return;
        String group=section;
        String key=section+"/"+name;
        TextView text = ui.label(name,19,WHITE,true);
        int icon=radioChecked!=null ? SettingsIcons.choiceIcon(ui.host,section,name) : 0;
        if(icon!=0)SettingsIcons.attachResource(text,icon,ui.px(24),ui.px(13));
        else SettingsIcons.attach(text,name,ui.px(24),ui.px(13));
        TextView status = ui.label(value,18,WHITE,true);
        // A pointer can press the row without moving D-pad focus to it.
        if (!options.highContrast) {
            status.setDuplicateParentStateEnabled(true);
            status.setTextColor("On".equals(value)?STATUS_ON:STATUS);
        }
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
        row.setFocusable(true);
        YourTubeMotion.responsive(row,false);
        boolean contrast=options.highContrast;
        ui.filledFocus(row,contrast?0xff08090c:PANEL);
        row.setOnFocusChangeListener((v,on) -> {
            if (on) { currentSection.setText(group); selected=key; describe(name,help); }
        });
        String readable=value.replace("›","").trim();
        boolean toggle=switchChecked!=null;
        row.setContentDescription(name+(toggle && ("On".equals(value) || "Off".equals(value)) || radioChecked!=null || readable.isEmpty()?"":", "+readable)+". "+help);
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        status.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfo node) {
                super.onInitializeAccessibilityNodeInfo(view,node);
                node.setClassName(radioChecked!=null?RadioButton.class.getName():toggle?Switch.class.getName():Button.class.getName());
                if (toggle || radioChecked!=null) {
                    node.setCheckable(true);
                    node.setChecked(radioChecked!=null?radioChecked:switchChecked);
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
            if (code!=ui.inwardKey()) return false;
            if (event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0) showHelp.run();
            return true;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        lp.bottomMargin=ui.px(6);
        rows.addView(row,lp);
        row.setTag(key);
        if (!sections.containsKey(group)) sections.put(group,row);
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
        row(name,"On · Shared",help+" Turning this off also changes the shared Home filter for all profiles.",
            ()->new YourTubeDialog.Builder(ui.host).setTitle(name)
                .setMessage("Turn off the shared filter on Home for all profiles? YourTube will also turn off this Home rule in the current settings. Other sections keep their own filters.")
                .setNegativeButton("Cancel",null).setPositiveButton("Turn off",(d,i)->{
                    if (!active()) return;
                    set.accept(false);
                    if (options.save(ui.host)) data.setContentHidden(flag,false);
                    refresh();
                }).show());
    }
    private void toggle(String name,boolean enabled,String help,Runnable change) {
        switchRow(enabled,name,enabled ? "On" : "Off",help,()->{change.run();save();});
    }
    private static int find(int[] values,int value) {
        for (int i=0;i<values.length;i++) if (value==values[i]) return i;
        return -1;
    }
    private void choice(String name,String help,int index,String[] labels,LivingRoom.Choice action) {
        row(name,labels[index]+"  ›",help,()->ui.tools.choose(name,labels,index,i->{
            if (!active()) return;
            action.pick(i);
            save();
        }),labels);
    }

    private void sidebarSections() {
        if (!active() || GeneralData.instance(ui.host).isChildModeEnabled()) return;
        SidebarService sidebar=SidebarService.instance(ui.host);
        // Like History, the sidebar follows the viewer even with shared settings.
        AppPrefs prefs=AppPrefs.instance(ui.host);
        String scope=prefs.historyScope();
        LinearLayout list=ui.line(true);
        boolean[] changed={false};
        List<Map.Entry<Integer,Integer>> entries=new ArrayList<>(sidebar.getDefaultSections().entrySet());
        Collections.sort(entries,(a,b)->Boolean.compare(SidebarService.defaultTvSection(b.getValue()),
                SidebarService.defaultTvSection(a.getValue())));
        for (Map.Entry<Integer,Integer> entry:entries) {
            int id=entry.getValue();
            if (!SidebarService.editableSection(ui.host,id)) continue;
            androidx.appcompat.widget.SwitchCompat toggle=new androidx.appcompat.widget.SwitchCompat(
                    new androidx.appcompat.view.ContextThemeWrapper(ui.host,androidx.appcompat.R.style.Theme_AppCompat));
            toggle.setText(entry.getKey());
            toggle.setTag(id);
            toggle.setChecked(sidebar.isSectionPinned(id));
            toggle.setTextColor(WHITE);
            toggle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,ui.px(18)*options.font());
            toggle.setMinHeight(ui.px(54));
            toggle.setPaddingRelative(ui.px(14),ui.px(6),ui.px(14),ui.px(6));
            toggle.setSwitchPadding(ui.px(16));
            ui.focusStyle(toggle,PANEL);
            toggle.setOnCheckedChangeListener((button,checked)->{
                if (!active() || GeneralData.instance(ui.host).isChildModeEnabled() ||
                        !scope.equals(prefs.historyScope())) {
                    toggle.setChecked(sidebar.isSectionPinned(id));
                    return;
                }
                sidebar.enableSection(id,checked);
                changed[0]=true;
            });
            list.addView(toggle,MATCH_PARENT,WRAP_CONTENT);
        }
        YourTubeDialog dialog=new YourTubeDialog.Builder(ui.host)
                .setTitle(com.liskovsoft.smartyoutubetv2.common.R.string.side_panel_sections)
                .setView(list).setPositiveButton(android.R.string.ok,null).create();
        // Rebuilding Leanback headers after every press closes the editor and loses focus.
        dialog.setOnDismissListener(d->{
            if (changed[0] && active() && scope.equals(prefs.historyScope()))
                ui.presenter.updateSections();
        });
        dialog.show();
        list.getChildAt(0).requestFocus();
    }

    private void appearance() {
        heading(ui.host.getString(R.string.yt_display));
        toggle(ui.host.getString(R.string.yt_sidebar),!options.pinSidebar,
                ui.host.getString(R.string.yt_slide,ui.host.getString(ui.rtl()?R.string.yt_right:R.string.yt_left)),
                ()->options.pinSidebar=!options.pinSidebar);
        GeneralData general=GeneralData.instance(ui.host);
        if (!general.isChildModeEnabled()) {
            StringBuilder terms=new StringBuilder("left bar navigation side panel");
            for (Map.Entry<Integer,Integer> entry:SidebarService.instance(ui.host).getDefaultSections().entrySet())
                if (SidebarService.editableSection(ui.host,entry.getValue())) terms.append(' ').append(ui.host.getString(entry.getKey()));
            row(ui.host.getString(com.liskovsoft.smartyoutubetv2.common.R.string.side_panel_sections),"›",
                    "Show or hide sections in the sidebar. Profile and Settings stay available.",
                    this::sidebarSections,terms.toString());
        }
        choice(ui.host.getString(R.string.yt_clock),ui.host.getString(R.string.yt_clock_help),
                general.is24HourLocaleEnabled()?0:1, ui.host.getResources().getStringArray(R.array.yt_clocks),i->{
                    general.set24HourLocaleEnabled(i==0);
                    ui.updateClockFormat();
                });
        toggle("Show date under clock",options.showDate,
                "Show the weekday and date below the time wherever the clock is visible. This does not change the TV clock.",
                ()->{options.showDate=!options.showDate;ui.updateClockFormat();});
        choice(ui.host.getString(R.string.yt_grid),ui.host.getString(R.string.yt_grid_help),
                options.gridSize,ui.host.getResources().getStringArray(R.array.yt_grids),i->options.gridSize=i);
        choice(ui.host.getString(R.string.yt_layout),ui.host.getString(R.string.yt_layout_help),options.layout,
            ui.host.getResources().getStringArray(R.array.yt_sizes),i->options.layout=i);
        choice(ui.host.getString(R.string.yt_margin),ui.host.getString(R.string.yt_margin_help),options.margin,
            ui.host.getResources().getStringArray(R.array.yt_margins),i->options.margin=i);
        choice("Playback on Home","When you press Back to return to YourTube Home, keep playing in the compact bar or pause. Clock or screensaver mode keeps playing until the screensaver appears. Select the title to return. Casting uses your chosen panel.",
                options.homePlayback,SettingsSchema.PLAYBACK,i->options.homePlayback=i);
        choice(ui.host.getString(R.string.yt_casting),ui.host.getString(R.string.yt_casting_help),options.mini?options.panel:2,
            ui.host.getResources().getStringArray(R.array.yt_panels),i->{options.panel=i;options.mini=i!=2;});
        String[] previewLabels=ui.host.getResources().getStringArray(R.array.yt_previews);
        if (options.panel==1) choice(ui.host.getString(R.string.yt_preview),ui.host.getString(R.string.yt_preview_help),options.preview,
            previewLabels,i->options.preview=i);
        else if (!query.isEmpty()) row(ui.host.getString(R.string.yt_preview),"Sidebar only  ›","Select Sidebar in Casting panel to display video previews.",()->
            ui.tools.choose(ui.host.getString(R.string.yt_casting),ui.host.getResources().getStringArray(R.array.yt_panels),options.panel,i->{
                if (!active()) return;
                options.panel=i;options.mini=i!=2;save();
            }),previewLabels);
        choice(ui.host.getString(R.string.yt_tiles),ui.host.getString(R.string.yt_tiles_help),options.tile,
            ui.host.getResources().getStringArray(R.array.yt_thumbs),i->options.tile=i);
        heading(ui.host.getString(R.string.yt_access));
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
        switchRow(da.isReplaceTitlesEnabled(),"DeArrow titles",da.isReplaceTitlesEnabled()?saved:"Off","Community titles. Saved choices resume when DeArrow turns on. Enabling titles turns on DeArrow and disables original-language overrides.",()->{
            da.setReplaceTitlesEnabled(!da.isReplaceTitlesEnabled());
            da.persistNow();refresh();
        });
        switchRow(da.isReplaceThumbnailsEnabled(),"DeArrow thumbnails",da.isReplaceThumbnailsEnabled()?saved:"Off","Use community images where available. Enabling a replacement also turns DeArrow on.",()->{
            da.setReplaceThumbnailsEnabled(!da.isReplaceThumbnailsEnabled());da.persistNow();refresh();
        });
        row("DeArrow preview","Compare  ›","Compare an available replacement with the original. Hold OK on a Home video to reveal its original.",()->ui.tools.compare(null));
    }

    private void editCastName(){
        String previous=CastName.get(ui.host,CastName.DEFAULT);
        SimpleEditDialog.show(ui.host,"Cast name","For example, Living room TV",previous,value->{
            if(!active())return true;
            if(!CastName.save(ui.host,value)){
                Toast.makeText(ui.host,"Use a name with 1 to 40 characters.",Toast.LENGTH_LONG).show();
                return false;
            }
            String current=CastName.get(ui.host,CastName.DEFAULT);
            if(!previous.equals(current)){
                RemoteController remote=PlaybackPresenter.instance(ui.host).getController(RemoteController.class);
                boolean busy=remote!=null && remote.isCastConnected();
                if(remote!=null && !busy)remote.reconnectReceiver();
                refresh();
                Toast.makeText(ui.host,busy?"Name saved for the next connection.":"Name saved. If YouTube still shows the old name, link again with a TV code.",Toast.LENGTH_LONG).show();
            }
            return true;
        });
    }

    void refresh() {
        ui.applySidebar();
        if (layout!=options.layout || textSize!=options.text || margin!=options.margin ||
                contrast!=options.highContrast || reduced!=options.reduceMotion) {
            ui.reflowSettings(this);
            return;
        }
        ui.updateClockFormat();
        boolean restore=rows.hasFocus();
        helpPanel.setBackground(ui.box(options.highContrast?0xff08090c:PANEL,15,options.highContrast?0xff686d78:0));
        explanation.setTextColor(options.highContrast?WHITE:MUTED);
        sections.clear();
        if (pages.confirmation()) query="";
        search.setVisibility(pages.confirmation()?GONE:VISIBLE);
        jump.setVisibility(pages.opened()?GONE:VISIBLE);
        ((View)search.getParent()).setVisibility(pages.confirmation()?GONE:VISIBLE);
        currentSection.setText("");
        rows.removeAllViews();
        search.setText(query.isEmpty() ? ui.host.getString(R.string.yt_search) : "Search: "+query);
        preferredRow=null;
        if (pages.opened()) pages.render(); else rootRows();
        restoreFocus(restore);
        if (currentSection.length()==0 && !sections.isEmpty()) currentSection.setText(sections.keySet().iterator().next());
    }
    private void rootRows() {
        heading(ui.host.getString(R.string.yt_home_feed));
        row(ui.host.getString(R.string.yt_channel_rules),options.rules.length()+" rules  ›",
            ui.host.getString(R.string.yt_channel_help),
            ()->options.manage(ui.host,this::active,this::refresh,ui.homeChannels),FeedOptions.LABELS);
        homeToggle(ui.host.getString(R.string.yt_watch),f.hideWatched,MediaServiceData.CONTENT_WATCHED_HOME,
            ui.host.getString(R.string.yt_watch_help),value->f.hideWatched=value);
        if (f.hideWatched || MediaServiceData.instance().isContentHidden(MediaServiceData.CONTENT_WATCHED_HOME) || !query.isEmpty()) {
            int[] thresholds={0,5,10,25,50,75,80,90,95,100};
            String[] names={ui.host.getString(R.string.yt_any),"5%","10%","25%","50%","75%","80%","90%","95%","100%"};
            String summary=!f.hideWatched?ui.host.getString(R.string.yt_inactive):f.freshOnly?ui.host.getString(R.string.yt_any):f.threshold+"%";
            row(ui.host.getString(R.string.yt_count),summary+"  ›",ui.host.getString(R.string.yt_count_help)+
                (!f.hideWatched? " "+ui.host.getString(R.string.yt_count_on):""),
                ()->ui.tools.choose(ui.host.getString(R.string.yt_count),names,find(thresholds,f.freshOnly?0:f.threshold),i->{
                    if (!active()) return;
                    f.hideWatched=true;
                    f.freshOnly=i==0;
                    if (i>0) f.threshold=thresholds[i];
                    save();
                }),names);
        }
        toggle(ui.host.getString(R.string.yt_progress),options.markers,ui.host.getString(R.string.yt_progress_help),()->options.markers=!options.markers);
        homeToggle(ui.host.getString(R.string.yt_shorts),f.shorts,MediaServiceData.CONTENT_SHORTS_HOME,ui.host.getString(R.string.yt_shorts_help),value->f.shorts=value);
        toggle(ui.host.getString(R.string.yt_live),f.live,ui.host.getString(R.string.yt_live_help),()->f.live=!f.live);
        homeToggle(ui.host.getString(R.string.yt_upcoming),f.upcoming,MediaServiceData.CONTENT_UPCOMING_HOME,ui.host.getString(R.string.yt_upcoming_help),value->f.upcoming=value);
        HomeFilters home=options.home;
        String[] ruleTitles=ui.host.getResources().getStringArray(R.array.yt_rules),ruleHelp=ui.host.getResources().getStringArray(R.array.yt_rule_help);
        for (HomeFilters.Rule rule:HomeFilters.Rule.values()) {
            if (rule==HomeFilters.Rule.MIXES) {
                homeToggle(ruleTitles[rule.ordinal()],home.hides(rule),MediaServiceData.CONTENT_MIXES,ruleHelp[rule.ordinal()],value->home.set(rule,value));
            } else {
                toggle(ruleTitles[rule.ordinal()],home.hides(rule),ruleHelp[rule.ordinal()],()->home.set(rule,!home.hides(rule)));
            }
            if (rule==HomeFilters.Rule.PAID) {
                choice(ui.host.getString(R.string.yt_films),ui.host.getString(R.string.yt_films_help),
                        home.films,ui.host.getResources().getStringArray(R.array.yt_film_options),i->home.films=i);
            }
        }
        choice(ui.host.getString(R.string.yt_views),ui.host.getString(R.string.yt_views_help),
                home.views,HomeFilters.VIEWS,i->home.views=i);
        heading("Search");
        inherited(drawable.settings_search);
        toggle("Voice search",options.voice,(ui.host.canSpeak()?"Use the remote microphone for video search.":"No speech service detected. YourTube will open keyboard search.")+" Keyboard search stays available. This does not change the system assistant.",()->options.voice=!options.voice);
        LivingRoom tools=ui.tools;
        appearance();
        heading("SponsorBlock");
        for (SettingsItem item:legacy) if (item.imageResId==com.liskovsoft.smartyoutubetv2.tv.R.drawable.settings_block)
            row("SponsorBlock",SponsorBlockData.instance(ui.host).isSponsorBlockEnabled()?"On  ›":"Off  ›",
                "Skip sponsored segments, intros and outros. Choose an action for each category, show timeline markers or exclude channels.",()->pages.open(item),nested(item));
        Runnable changed=()->{
            com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController sb=PlaybackPresenter.instance(ui.host).getController(com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController.class);
            if(sb!=null)sb.refresh();
        };
        row("Highlights, chapters and labels","›","Jump to highlights, show current segments and manage thumbnail badges.",()->SponsorAdvanced.playback(ui.host,changed));
        row("Advanced skip rules and presets","›","Match segments by time, channel or video.",()->RuleSettings.open(ui.host,changed));
        row("Category colours","›","Choose timeline and draft colours.",()->SponsorAdvanced.colours(ui.host,changed));
        row("Service and drafts","›","Server, skip reporting, downvotes and saved drafts.",()->ServiceSettings.open(ui.host,changed));
        row("SponsorBlock compatibility","›","Check for new categories and guidance.",()->CatalogSettings.open(ui.host,changed));
        row("SponsorBlock backup","›","Import or export skip preferences.",()->BackupSettings.open(ui.host,changed));
        row("Reset SponsorBlock preferences","›","Restore default playback and channel rules.",()->SponsorAdvanced.reset(ui.host,changed));
        row("SponsorBlock contributor account","Manage  ›","Link an existing private ID, create a new one or view your contribution statistics.",
            ()->com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorAccount.open(ui.host,this::active));
        row("SponsorBlock channel profiles","Manage  ›","Set skip behaviour by channel. Add a channel by ID or edit an existing profile. Choose a non-default setting to save it.",
            ()->SponsorPanel.manage(ui.host,this::active),query.isEmpty()?"":SponsorPanel.profileTerms());
        deArrow();
        for (SettingsItem item:legacy) if (item.imageResId==drawable.settings_dearrow)
            row("DeArrow advanced","›","Original language and fallback thumbnail choices.",()->pages.open(item),nested(item));
        heading("Queue and casting");
        row(RemoteSetup.SHOW_CODE,"›","On your phone or tablet, tap Cast in YourTube to scan this QR code or enter the TV code.",
                ()->RemoteSetup.showCode(ui.host),"link with tv code add devices pair pairing connect phone tablet scan qr wifi wi-fi remote nearby link watch on tv");
        row("Cast name",CastName.get(ui.host,CastName.DEFAULT),
            "Name this TV for casting from YouTube. Use a room name, up to 40 characters. Enter YourTube to reset.",
            this::editCastName,"device name rename TV receiver screen name installation name");
        row("YourTube remote",NearbyLink.status(ui.host),"Use YourTube on a phone or tablet to control playback, volume and the queue over Wi-Fi or Bluetooth.",
                ()->NearbyLink.choose(ui.host),"nearby link phone tablet pair device remote control filter sync wi-fi wifi network bluetooth");
        inherited(drawable.settings_cast);
        row("Up next",tools.phone()?"Phone · Read only  ›":"Manage  ›","Move or remove upcoming videos on this TV. When casting, edit the shared queue on your phone.",tools::queue);
        row("Hold OK menu","Customise  ›","Choose which shortcuts appear when you hold OK on Home. Move, hide or restore actions.",()->tools.customise(this::save),"play next add to end watch later long press shortcut sponsorblock reveal original");

        boolean logging=CastJournal.enabled(ui.host);
        switchRow(logging,"Queue logging",CastJournal.status(),"Off by default. Records cast video IDs, queue order, timing and reconnects locally on this TV. Keeps up to 1 MiB, replacing the oldest logs first. Turning it off clears logs for all profiles.",
                ()->{CastJournal.enable(ui.host,!CastJournal.enabled(ui.host));refresh();},
                "diagnostics troubleshooting local cast queue log");
        String viewer=AppPrefs.instance(ui.host).castScope();
        row("Saved cast queue","Clear  ›","This TV remembers your cast queue and position without a time limit. Disconnecting clears them. Edit an active queue on your phone.",
                ()->new YourTubeDialog.Builder(ui.host).setTitle("Clear saved cast queue?")
                        .setMessage("This removes the saved queue and playback position from this TV. Your phone stays paired.")
                        .setNegativeButton("Cancel",null)
                        .setPositiveButton("Clear",(dialog,which)->{
                            if(!active() || !viewer.equals(AppPrefs.instance(ui.host).castScope()))return;
                            RemoteController remote=PlaybackPresenter.instance(ui.host).getController(RemoteController.class);
                            boolean cleared=remote!=null && remote.clearInactiveCastQueue();
                            new YourTubeDialog.Builder(ui.host).setTitle("Saved cast queue")
                                    .setMessage(cleared?"Saved queue cleared.":"Casting is active. Edit the queue on your phone or select Disconnect device on the TV.")
                                    .setPositiveButton("OK",null).show();
                        }).show());
        row("Casting diagnostics","Status  ›","Check the listener, last message and queue events. Refresh a stale queue or reconnect without removing the TV code link.",tools::diagnostics);
        heading("Viewing");
        inherited(drawable.settings_afr);
        inherited(drawable.settings_player);
        com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData player=com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData.instance(ui.host);
        row("Playback speed",player.getSpeed()+"×  ›","Set playback speed from 0.25× to 3×. Video and channel overrides can still apply.",()->tools.speed(this::refresh),
            "0.5× 0.75× 1× 1.25× 1.5× 1.75× 2× 2.25× 2.5× 2.75×");
        boolean skipShorts=player.isSkipShortsEnabled();
        switchRow(skipShorts,"Skip Shorts during playback",skipShorts?"On":"Off",
                "Skip Shorts when choosing the next video from a section or recommendations. You can still open a Short manually.",
                ()->{player.setSkipShortsEnabled(!player.isSkipShortsEnabled());refresh();},"autoplay");
        heading("Captions and markers");
        inherited(drawable.settings_subtitles);
        int[] scales={70,90,100,120,150,180,200};
        String[] sizes={"70%","90%","100%","120%","150%","180%","200%"};
        int captionScale=Math.round(100*player.getSubtitleScale());
        row("Caption size",captionScale+"%  ›","Scale subtitle text for the next video. Open Subtitles for colours and position.",()->tools.choose("Caption size",sizes,find(scales,captionScale),i->{
            if (!active()) return;
            player.setSubtitleScale(scales[i]/100f);refresh();
        }),Arrays.toString(sizes),"accessibility subtitles closed captions");
        String[] styles={"White dot","Red ring","Large ring"};
        choice("Playhead marker","Change the seek bar marker. Takes effect when the player opens.",options.knob,styles,i->options.knob=i);
        heading("Data");
        row("Backup and sync","Devices and files  ›","Pair by QR code or schedule a settings backup.",()->SyncMenu.open(ui.host));
        inherited(drawable.settings_backup);
        String scope=options.prefs.isMultiProfilesEnabled()?"Changes affect this profile.":"Changes affect all profiles.";
        row("Channel import and export","JSON  ›","Transfer YouTube Master Suite channel filters. Preview a merge or replacement before saving. "+scope,()->new SuiteFiles(ui,this::refresh).menu(true));
        row("YourTube preferences","Backup  ›","Back up, restore, reset or undo changes to feed filters, menus, voice search, display and controls timeout. Account and device connections are excluded. "+scope,()->new SuiteFiles(ui,this::refresh).menu(false));
        heading(ui.host.getString(R.string.yt_accounts));
        row("Open YouTube links","Android  ›","Choose YourTube for supported links on devices with app link settings.",
                ()->com.liskovsoft.smartyoutubetv2.tv.ui.main.YouTubeLinkActivity.showSettings(ui.host));
        toggle("Automatic updates",RepoUpdates.enabled(ui.host),
                "Check GitHub daily when opening YourTube and download verified updates over Wi-Fi or Ethernet. Android may ask you to approve installation. Applies to all profiles.",
                ()->RepoUpdates.enable(ui.host,!RepoUpdates.enabled(ui.host)));
        String ready=RepoUpdates.ready(ui.host);
        row(ready.isEmpty()?"Check for updates":"Verify online and install",ready.isEmpty()?"GitHub  ›":ready+"  ›",
                "Installed version "+com.liskovsoft.smartyoutubetv2.tv.BuildConfig.VERSION_NAME+". "+(ready.isEmpty()?"Check GitHub for a newer signed build.":"Review the verified update and install when ready."),
                ()->RepoUpdates.check(ui.host,true));
        for (SettingsItem item:legacy) {
            int id=item.imageResId;
            if (id==drawable.settings_account || id==drawable.settings_language ||
                    id==drawable.settings_app || id==drawable.settings_main_ui ||
                    id==drawable.settings_about) inherited(item);
        }
        for (SettingsItem item:legacy) {
            int id=item.imageResId;
            if (id!=drawable.settings_account && id!=drawable.settings_language && id!=drawable.settings_app &&
                    id!=drawable.settings_main_ui && id!=drawable.settings_about && id!=drawable.settings_backup &&
                    id!=drawable.settings_cast && id!=drawable.settings_player && id!=drawable.settings_search &&
                    id!=drawable.settings_afr && id!=drawable.settings_subtitles && id!=drawable.settings_block &&
                    id!=drawable.settings_dearrow) inherited(item);
        }
    }
    void openAccounts() {
        if (!active()) return;
        if (pages.opened()) pages.finish();
        for (SettingsItem item:legacy) if (item.imageResId==drawable.settings_account) {
            pages.open(item);
            return;
        }
    }
    private void inherited(int id) {
        for (SettingsItem item:legacy) if (item.imageResId==id) inherited(item);
    }
    private void inherited(SettingsItem item) {
        String name=item.title;
        if (item.imageResId==drawable.settings_main_ui) name=ui.host.getString(R.string.yt_library);
        else if (item.imageResId==drawable.settings_cast) name="YouTube app only";
        else if (item.imageResId==drawable.settings_player) name="Player settings";
        else if (item.imageResId==drawable.settings_search) name="Search preferences";
        else if (item.imageResId==drawable.settings_backup) name="Full backup and restore";
        SettingsItem entry=new SettingsItem(name,item.onClick,item.imageResId);
        row(name,"›",helpFor(item),()->pages.open(entry),item.title,nested(item));
    }
    private void restoreFocus(boolean restore) {
        if (rows.getChildCount()==0) {
            TextView clear=ui.button("No matches · Clear search",this::clearSearch);
            SettingsIcons.attach(clear,"Search",ui.px(22),ui.px(10));
            ui.filledFocus(clear,PANEL);
            rows.addView(clear,MATCH_PARENT,ui.px(60));
        }
        if (restore) {
            // Resuming a confirmation must not leave the destructive action armed.
            View v=pages.confirmation()?preferredRow:rows.findViewWithTag(selected);
            if (v!=null) v.requestFocus();
            else if (!rows.requestFocus(View.FOCUS_DOWN)) search.requestFocus();
        }
    }
    private String helpFor(SettingsItem item) {
        int id=item.imageResId;
        if (id==drawable.settings_account) return "Sign in, switch profiles or manage account access.";
        if (id==drawable.settings_cast) return "Connect the Google YouTube app or manage its casting settings.";
        if (id==drawable.settings_language) return "Choose the app language and content region.";
        if (id==drawable.settings_player) return "Change playback behaviour, controls and video quality.";
        if (id==drawable.settings_subtitles) return "Adjust captions, text size and subtitle appearance.";
        if (id==drawable.settings_backup) return "Save or restore all app data, including accounts. Keep these backups private. For settings only, choose YourTube preferences.";
        if (id==drawable.settings_search) return "Choose how video search and suggestions work.";
        if (id==drawable.settings_afr) return "Match the TV refresh rate to the video. The picture may briefly go black.";
        if (id==drawable.settings_main_ui) return ui.host.getString(R.string.yt_library_help);
        if (id==drawable.settings_app) return "Manage startup, history, profiles and app behaviour.";
        if (id==drawable.settings_about) return "View app information and credits.";
        return "Open "+item.title+" to review its options.";
    }
}

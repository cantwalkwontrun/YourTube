package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.text.TextUtils;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.AppDialogView;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import static com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory.*;

/** Adapts existing option models to the same rows, help, search and focus as Home settings. */
final class SettingsPages implements AppDialogView {
    private static final class Page {
        final String title, parentFilter, parentRow, match;
        final List<OptionCategory> groups;
        final int id;
        final boolean expanded;
        Page(String title,List<OptionCategory> groups,int id,boolean expanded,SettingsPanel panel,String match) {
            this.title=title;
            this.match=match;
            this.groups=groups;
            this.id=id;
            this.expanded=expanded;
            parentFilter=panel.query;
            parentRow=panel.selected;
        }
    }
    private final SettingsPanel panel;
    private final ArrayDeque<Page> stack=new ArrayDeque<>();
    private final Map<OptionCategory,OptionItem> choices=new IdentityHashMap<>();
    private AppDialogPresenter presenter;
    private long revision;
    @Override public long pageRevision() { return revision; }
    private String rootName,rootQuery,rootSelection;

    SettingsPages(SettingsPanel panel) { this.panel=panel; }

    void open(SettingsItem item) {
        if (!panel.active() || presenter!=null) return;
        rootName=item.title;
        rootQuery=panel.query;
        rootSelection=panel.selected;
        presenter=AppDialogPresenter.forSettings(panel.ui.host,this);
        presenter.runSettingsAction(item.onClick);
        if (presenter!=null && stack.isEmpty()) changePage("","");
    }

    boolean confirmation() {
        Page page=stack.peek();
        if (page==null || page.groups.size()!=1) return false;
        OptionCategory group=page.groups.get(0);
        return group.type==TYPE_STRING_LIST && group.options.size()==2 &&
                TextUtils.equals(group.options.get(0).getTitle(),panel.ui.host.getString(R.string.cancel)) &&
                TextUtils.equals(group.options.get(1).getTitle(),panel.ui.host.getString(R.string.btn_confirm));
    }
    boolean opened() { return presenter!=null; }

    @Override public void show(List<OptionCategory> categories, CharSequence title, boolean expandable,
                               boolean transparent, boolean overlay, int id) {
        if (!isShown()) return;
        if (categories==null || categories.isEmpty()) { finish(); return; }
        String name=TextUtils.isEmpty(title) || stack.isEmpty() && categories.size()>1 ? rootName:title.toString().trim();
        // Search guides navigation into a group, never into a subsequent action or confirmation.
        push(name,categories,id,expandable && categories.size()==1,stack.isEmpty()?rootQuery:"");
    }
    private void push(String name,List<OptionCategory> groups,int id,boolean expanded,String match) {
        revision++;
        stack.push(new Page(name,groups,id,expanded,panel,match));
        changePage("","");
        if (panel.active()) YourTubeMotion.page(panel.scroll,panel.ui.px(22));
    }
    private void changePage(String query,String selection) {
        panel.query=query;
        panel.selected=selection;
        panel.refresh();
        if (!panel.active()) return;
        View target=selection.isEmpty()?null:panel.rows.findViewWithTag(selection);
        if (target==null) {
            panel.scroll.scrollTo(0,0);
            target=panel.preferredRow;
        }
        if (target==null || !target.requestFocus()) {
            if (!panel.rows.requestFocus(View.FOCUS_DOWN)) panel.search.requestFocus();
        }
    }

    void render() {
        Page page=stack.peek();
        if (page==null) {
            panel.heading(rootName);
            panel.row("Loading…","Back","Press Back to cancel.",this::finish);
            return;
        }
        panel.heading(page.title);
        View matching=null;
        for (OptionCategory group:page.groups) {
            if (group==null || group.options==null || group.options.isEmpty()) continue;
            boolean list=group.type==TYPE_RADIO_LIST || group.type==TYPE_CHECKBOX_LIST || group.type==TYPE_STRING_LIST;
            String label=TextUtils.isEmpty(group.title)?page.title:group.title.toString();
            int start=panel.rows.getChildCount();
            if (list && !page.expanded) {
                StringBuilder words=new StringBuilder();
                StringBuilder examples=new StringBuilder();
                OptionItem current=group.type==TYPE_RADIO_LIST?selected(group):null;
                int count=0;
                for (OptionItem option:group.options) {
                    if (option==null) continue;
                    if (option.isSelected()) count++;
                    if (!TextUtils.isEmpty(option.getTitle()) && examples.length()<56) {
                        if (examples.length()>0) examples.append(" · ");
                        examples.append(option.getTitle().toString().trim());
                    }
                    words.append(' ').append(option.getTitle());
                    if (option.getDescription()!=null) words.append(' ').append(option.getDescription());
                }
                String status=group.type==TYPE_RADIO_LIST && current!=null?String.valueOf(current.getTitle()):
                        group.type==TYPE_CHECKBOX_LIST?count+" selected":"";
                String hint=group.type==TYPE_RADIO_LIST?"Choose one option.":group.type==TYPE_CHECKBOX_LIST?
                        "Select one or more options. Changes take effect as you select them.":"Open the available actions.";
                hint=groupHelp(label,hint,examples);
                panel.row(label,status+"  ›",hint,()->push(label,Collections.singletonList(group),page.id,true,panel.query.isEmpty()?page.match:panel.query),words.toString());
            } else {
                for (OptionItem option:group.options) if (option!=null) renderItem(page,group,option,label);
            }
            // A group-only search should leave focus on the selected option.
            if (matching==null && !page.match.isEmpty() && panel.query.isEmpty() &&
                    !(page.expanded && SettingsSearch.matches(page.match,label))) {
                int row=start;
                for (OptionItem option:group.options) {
                    if (option==null) continue;
                    if (SettingsSearch.matches(page.match,label,String.valueOf(option.getTitle()),String.valueOf(option.getDescription()))) {
                        matching=panel.rows.getChildAt(row);
                        break;
                    }
                    if (!list || page.expanded) row++;
                }
            }
        }
        if (confirmation()) {
            for (int i=0;i<panel.rows.getChildCount();i++) if (panel.rows.getChildAt(i).isFocusable()) {
                panel.preferredRow=panel.rows.getChildAt(i);
                return;
            }
        } else if (matching!=null) panel.preferredRow=matching;
    }
    private String groupHelp(String label,String fallback,CharSequence examples) {
        android.content.Context ctx=panel.ui.host;
        if (label.equals(ctx.getString(R.string.player_seek_preview)))
            return "Compact controls show one preview when enabled. Carousel options apply to expanded controls.";
        if (label.equals(ctx.getString(R.string.expanded_time_display)))
            return "Choose the extra time shown in expanded controls. Compact controls show elapsed time and duration.";
        if (label.equals(ctx.getString(R.string.video_grid_scale)))
            return ctx.getString(com.liskovsoft.smartyoutubetv2.tv.R.string.yt_scope);
        if (label.equals(ctx.getString(R.string.scale_ui)))
            return "Resize the library interface. For Home and Settings use Interface size under Screen and player.";
        if (label.equals(ctx.getString(R.string.cards_style)))
            return "Change the information shown with thumbnails on library pages such as Subscriptions and History.";
        if (label.equals(ctx.getString(R.string.side_panel_sections)))
            return "Choose which destinations appear in the sidebar. To keep it visible, turn off Auto-hide sidebar.";
        if (label.equals(ctx.getString(R.string.player_buttons)))
            return "Choose playback buttons. Speed stays available on the compact player. Some options affect only the expanded controls.";
        if (label.equals(ctx.getString(R.string.player_seek_type)))
            return "Choose whether to jump when you release the direction button or wait for OK. Back cancels a pending jump.";
        if (label.equals(ctx.getString(R.string.dialog_account_list)))
            return "Choose a profile for this TV. None switches to signed-out viewing.";
        if (label.equals(ctx.getString(R.string.dialog_remove_account)))
            return "Choose the account to sign out of on this TV. You will be asked to confirm.";
        if (label.equals(ctx.getString(R.string.local_backup)))
            return "Save or restore a full backup on this device. It can contain account data. Keep it private.";
        return examples.length()==0 ? fallback : fallback+"\n\n"+examples;
    }

    private OptionItem selected(OptionCategory group) {
        if (!choices.containsKey(group)) {
            OptionItem selected=null;
            for (OptionItem item:group.options) if (item!=null && item.isSelected()) { selected=item; break; }
            choices.put(group,selected);
        }
        return choices.get(group);
    }
    private void renderItem(Page page,OptionCategory group,OptionItem option,String label) {
        boolean radio=group.type==TYPE_RADIO_LIST;
        boolean toggle=group.type==TYPE_SINGLE_SWITCH || group.type==TYPE_CHECKBOX_LIST;
        boolean checked=radio?selected(group)==option:option.isSelected();
        String name=TextUtils.isEmpty(option.getTitle())?label:option.getTitle().toString().trim();
        String status=toggle?(checked?"On":"Off"):radio?(checked?"Selected":""):"›";
        String help=TextUtils.isEmpty(option.getDescription())?
                (radio?"Select this option for "+label+".":toggle?"Press OK to turn this "+(checked?"off.":"on."):label):
                option.getDescription().toString();
        int before=panel.rows.getChildCount();
        panel.optionRow(name,status,help,radio?checked:null,toggle?checked:null,()->{
            if (page!=stack.peek() || !isShown()) return;
            if (group.type==TYPE_LONG_TEXT) {
                new YourTubeDialog.Builder(panel.ui.host).setTitle(label).setMessage(name).setNegativeButton("Back",null).show();
                return;
            }
            presenter.runSettingsAction(()->{
                if (radio) choices.put(group,option);
                if (toggle && !checked) {
                    if (option.getRequired()!=null) for (OptionItem required:option.getRequired()) {
                        if (!required.isSelected()) panel.ui.tools.toast(panel.ui.host.getString(
                                com.liskovsoft.smartyoutubetv2.common.R.string.require_checked,required.getTitle()));
                    }
                    if (option.getRadio()!=null) for (OptionItem peer:option.getRadio())
                        if (peer!=option && peer.isSelected()) peer.onSelect(false);
                }
                option.onSelect(!toggle || !checked);
            });
            if (page!=stack.peek() || !isShown()) return;
            if (radio) goBack(); else panel.refresh();
        });
        if (radio && checked && panel.rows.getChildCount()>before) panel.preferredRow=panel.rows.getChildAt(before);
    }
    @Override public void goBack() {
        if (!canGoBack()) { finish();return; }
        revision++;
        Page old=stack.pop();
        changePage(old.parentFilter,old.parentRow);
        if (panel.active()) YourTubeMotion.page(panel.scroll,-panel.ui.px(22));
    }
    @Override public boolean canGoBack() { return stack.size()>1; }
    @Override public void clearBackstack() {
        if (stack.isEmpty()) return;
        Page top=stack.peek();
        stack.clear();
        stack.push(top);
    }
    @Override public void finish() {
        if (!opened()) return;
        dispose();
        if (panel.active()) changePage(rootQuery,rootSelection);
    }
    void dispose() {
        revision++;
        AppDialogPresenter closing=presenter;
        presenter=null;
        stack.clear();
        choices.clear();
        if (closing!=null) closing.releaseSettings();
    }
    @Override public boolean isShown() { return opened() && panel.active(); }
    @Override public boolean isPaused() { return !isShown(); }
    @Override public boolean isTransparent() { return false; }
    @Override public boolean isOverlay() { return false; }
    @Override public int getViewId() { return stack.isEmpty()?0:stack.peek().id; }
}

package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Dialog;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneActionSheet.Choice;

/** Routes menu actions to the open settings page or an action sheet. */
final class PhoneScreenMenus {
    private final PhoneScreen rootScreen;
    private final java.util.Set<Dialog> sheets=new java.util.HashSet<>();

    void dismissSheets(){
        for(Dialog sheet:new java.util.ArrayList<>(sheets))sheet.dismiss();
        sheets.clear();
    }

    PhoneScreenMenus(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    // A sheet can outlive the account or access mode that supplied its rows.
    private final class MenuSession {
        private final String owner=rootScreen.owner;
        private final MediaServiceManager.Selection selection=MediaServiceManager.instance().selection();
        private final boolean child=GeneralData.instance(rootScreen.host).isChildModeEnabled();
        private final boolean attached=rootScreen.isAttachedToWindow();

        boolean current(){
            return (!attached || rootScreen.isAttachedToWindow()) && !rootScreen.host.isFinishing() && !rootScreen.host.isDestroyed()
                    && rootScreen.lockPanel==null && AccountsData.instance(rootScreen.host).isPasswordAccepted()
                    && owner.equals(rootScreen.owner) && owner.equals(rootScreen.sessionOwner()) && selection.current()
                    && child==GeneralData.instance(rootScreen.host).isChildModeEnabled();
        }
    }

    void menu(String title,String[] names,Choice callback) {
        menu(title,names,-1,callback);
    }
    void menu(String title,String[] names,int selected,Choice callback) {
        menu(title,names,selected,null,0,callback);
    }
    void menu(String title,String[] names,int selected,PhoneCasting.CastPage origin,int playlistCount,Choice callback) {
        menu(title,names,selected,origin,playlistCount,null,callback);
    }
    void menu(String title,String[] names,int selected,PhoneCasting.CastPage origin,int playlistCount,Runnable parent,Choice callback) {
        MenuSession session=new MenuSession();
        Choice guarded=index->{if(session.current())callback.accept(index);};
        if(origin==null && rootScreen.settingsPages!=null && rootScreen.settingsPages.render(title,names,guarded::accept))return;
        Dialog d=new Dialog(rootScreen.host,android.R.style.Theme_Material_Dialog_NoActionBar){
            @Override public void onBackPressed(){
                if(parent==null){super.onBackPressed();return;}
                dismiss();
                if(session.current())parent.run();
            }
        };
        if(origin!=null)origin.trackOptions(d);
        else {
            sheets.add(d);
            d.setOnDismissListener(ignored->sheets.remove(d));
        }
        PhoneActionSheet.show(rootScreen.host,d,title,names,selected,playlistCount,rootScreen.settingsPages!=null,
                rootScreen.largeText,rootScreen.options.highContrast,guarded);
    }
}

package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Dialog;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;

/** A paired controller can navigate only the currently focused YourTube window. */
final class TvRemote {
    private TvRemote() {}

    static int keyCode(String name){
        switch(name){
            case "up":return KeyEvent.KEYCODE_DPAD_UP;
            case "down":return KeyEvent.KEYCODE_DPAD_DOWN;
            case "left":return KeyEvent.KEYCODE_DPAD_LEFT;
            case "right":return KeyEvent.KEYCODE_DPAD_RIGHT;
            case "select":return KeyEvent.KEYCODE_DPAD_CENTER;
            case "back":return KeyEvent.KEYCODE_BACK;
            default:return KeyEvent.KEYCODE_UNKNOWN;
        }
    }

    static boolean dispatch(String name,String query){
        Dialog dialog=YourTubeDialog.focusedWindow();
        MotherActivity host=MotherActivity.focusedWindow();
        if(dialog==null && host==null)return false;
        if("search".equals(name)){
            if(host==null || dialog!=null || query.trim().isEmpty() || query.length()>256)return false;
            SearchPresenter.instance(host).startSearch(query.trim());
            return true;
        }
        int code=keyCode(name);
        if(code==KeyEvent.KEYCODE_UNKNOWN)return false;
        if(dialog!=null && code==KeyEvent.KEYCODE_BACK)return YourTubeDialog.remoteBack();
        return press(dialog!=null?dialog:host,dialog!=null?dialog.getWindow():host.getWindow(),code);
    }

    private static void move(Window window,int direction){
        View focus=window.getCurrentFocus();
        try {
            View next=focus==null?window.getDecorView():focus.focusSearch(direction);
            if(next==null || next==focus)return;
            // Direct key dispatch also bypasses ViewRoot's exit from touch mode.
            if(next.isInTouchMode())next.requestFocusFromTouch();
            else next.requestFocus(direction);
        } catch (IllegalArgumentException | IllegalStateException staleRow) {
            // Leanback can recycle a focused child during dispatch. Still deliver
            // key-up, and don't tear down the cast socket for a stale focus move.
            android.util.Log.w("TvRemote","TV focus changed during navigation",staleRow);
        }
    }

    static boolean press(Window.Callback target,Window window,int code){
        long now=SystemClock.uptimeMillis();
        KeyEvent down=new KeyEvent(now,now,KeyEvent.ACTION_DOWN,code,0);
        boolean consumed=target.dispatchKeyEvent(down);
        // Direct dispatch does not include ViewRoot's default focus traversal.
        if(!consumed){
            switch(code){
                case KeyEvent.KEYCODE_DPAD_LEFT:move(window,View.FOCUS_LEFT);break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:move(window,View.FOCUS_RIGHT);break;
                case KeyEvent.KEYCODE_DPAD_UP:move(window,View.FOCUS_UP);break;
                case KeyEvent.KEYCODE_DPAD_DOWN:move(window,View.FOCUS_DOWN);break;
            }
        }
        target.dispatchKeyEvent(KeyEvent.changeAction(down,KeyEvent.ACTION_UP));
        return true;
    }
}

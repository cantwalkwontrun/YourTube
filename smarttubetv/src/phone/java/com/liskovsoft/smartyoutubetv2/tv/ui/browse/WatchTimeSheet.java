package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import androidx.appcompat.widget.SwitchCompat;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.Arrays;
import java.util.Calendar;
import static android.widget.LinearLayout.LayoutParams;

/** Displays watch totals and controls for the current profile. The host owns its lifetime. */
final class WatchTimeSheet extends Dialog {
    private static final int WHITE = 0xfffafafa, MUTED = 0xffb5b5b5, BLUE = 0xff42a5f5;
    private final Activity host;
    private final WatchTime time;
    private final LinearLayout body;
    private final TextView average, comparison, today, week;
    private final WatchChart chart;
    private Dialog child;
    private final View.OnLayoutChangeListener resize = (v,l,t,r,b,oldL,oldT,oldR,oldB) -> {
        if (r-l > 0 && r-l != oldR-oldL) fit(r-l);
    };
    private final Runnable update = new Runnable() {
        @Override public void run() {
            if (!isShowing()) return;
            refresh();
            body.postDelayed(this, 15_000);
        }
    };

    interface Toggle { boolean change(boolean enabled); }

    WatchTimeSheet(Activity host, WatchTime time, boolean autoplay, Toggle changeAutoplay) {
        super(host, android.R.style.Theme_Material_Dialog_NoActionBar);
        this.host = host;
        this.time = time;
        NearbyLink.routeVolumeKeys(this);
        PhoneMenuSheet scroll = new PhoneMenuSheet(host, this::dismiss);
        scroll.allowHorizontalControls = true;
        scroll.setVerticalScrollBarEnabled(false);
        body = new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(9), 0, dp(16));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xff121212);
        float r = dp(18);
        background.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
        body.setBackground(background);
        scroll.addView(body);
        setContentView(scroll);
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setWindowAnimations(0);
        window.setGravity(Gravity.BOTTOM);

        View grip = new View(host);
        GradientDrawable handle = new GradientDrawable();
        handle.setColor(0xff666666);
        handle.setCornerRadius(dp(2));
        grip.setBackground(handle);
        LayoutParams center = new LayoutParams(dp(42), dp(4));
        center.gravity = Gravity.CENTER_HORIZONTAL;
        body.addView(grip, center);
        LinearLayout header = row(54);
        TextView title = text("Time watched", 18, WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LayoutParams(0,-2,1));
        ImageButton close = new ImageButton(host);
        close.setImageResource(R.drawable.yt_action_close);
        close.setColorFilter(WHITE);
        close.setContentDescription("Close");
        close.setBackground(null);
        PhoneMotion.responsive(close);
        close.setOnClickListener(v -> dismiss());
        header.addView(close, dp(48), dp(48));
        header.setPadding(dp(16),0,dp(2),0);
        divider();

        average = line("", 15, WHITE, 16, 0);
        comparison = line("", 13, MUTED, 2, 0);
        chart = new WatchChart(host);
        LayoutParams plot = new LayoutParams(-1, dp(174));
        plot.setMargins(dp(16), dp(16), dp(16), dp(8));
        body.addView(chart, plot);
        today = total("Today");
        week = total("Last seven days");
        line("Based on videos watched on this device in YourTube, including downloads. Private playback, casting and background audio are excluded.", 13, MUTED, 12, 4);
        if(GeneralData.instance(host).getHistoryState()==GeneralData.HISTORY_DISABLED)
            line("Tracking and reminders are paused while watch history is off.", 14, WHITE, 8, 4);
        TextView clear = line("Clear watch time", 14, BLUE, 12, 12);
        clear.setMinHeight(dp(48));
        PhoneMotion.responsive(clear);
        clear.setOnClickListener(v -> child = new YourTubeDialog.Builder(host)
                .setTitle("Clear watch time?")
                .setMessage("Remove this profile’s totals on this device and restart the break timer? Watch history and reminder settings will stay unchanged.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear", (d, i) -> { if (isShowing()) { time.clear(); refresh(); } })
                .show());
        divider();
        line("Tools to manage your YouTube time", 16, WHITE, 18, 6).setTypeface(Typeface.DEFAULT_BOLD);
        reminderRow(true);
        reminderRow(false);
        if (changeAutoplay != null) {
            SwitchCompat toggle = control("Auto-play on mobile/tablet", autoplay);
            addControl(toggle, "When you finish watching a video, another plays automatically.", toggle::performClick);
            toggle.setOnCheckedChangeListener((v,checked) -> {
                if (!changeAutoplay.change(checked)) dismiss();
            });
        }
        refresh();
    }

    private void refresh() {
        long[] days = time.totals(Calendar.getInstance());
        long previous = 0, recent = 0;
        for (int i = 0; i < 7; i++) {
            previous += days[i];
            recent += days[i + 7];
        }
        average.setText(host.getString(R.string.yt_daily_average, WatchTime.duration(recent / 7)));
        long change = previous == 0 ? 0 : Math.round((recent - previous) * 100d / previous);
        comparison.setText(previous == 0 ? "No previous week to compare yet" :
                change == 0 ? "Same as last week" :
                (change < 0 ? "↓  " : "↑  ") + Math.abs(change) + "% from last week");
        today.setText(WatchTime.duration(days[13]));
        week.setText(WatchTime.duration(recent));
        chart.bind(Arrays.copyOfRange(days, 7, 14));
    }

    private void fit(int width) {
        getWindow().setLayout(Math.min(dp(600), width > 0 ? width : host.getResources().getDisplayMetrics().widthPixels), -2);
    }

    @Override protected void onStart() {
        super.onStart();
        View decor = host.getWindow().getDecorView();
        fit(decor.getWidth());
        decor.addOnLayoutChangeListener(resize);
        body.postDelayed(update, 15_000);
        YourTubeMotion.enter(body, dp(18));
    }

    @Override protected void onStop() {
        host.getWindow().getDecorView().removeOnLayoutChangeListener(resize);
        body.removeCallbacks(update);
        if (child != null) child.dismiss();
        super.onStop();
    }

    private void reminderRow(boolean breaks) {
        SwitchCompat toggle = control(breaks ? "Remind me to take a break" : "Remind me when it’s bedtime", false);
        TextView value = addControl(toggle, "", toggle::performClick);
        Runnable render = () -> {
            boolean on = breaks ? time.interval() > 0 : time.bedtime() >= 0;
            toggle.setChecked(on);
            // A bedtime is a wall-clock choice, including times skipped on the spring DST transition.
            java.text.DateFormat clock = DateFormat.getTimeFormat(host);
            clock.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            String detail = !on ? "Off" : breaks ? "Every " + WatchTime.duration(time.interval() * 60_000L)
                    : clock.format(new java.util.Date(Math.max(0, time.bedtime()) * 60_000L));
            value.setText(detail);
            toggle.setContentDescription(toggle.getText() + ", " + detail);
        };
        render.run();
        toggle.setOnCheckedChangeListener((v, checked) -> {
            if (checked == (breaks ? time.interval() > 0 : time.bedtime() >= 0)) return;
            if (!toggle.isChecked()) {
                if (breaks) time.setInterval(0);
                else time.setBedtime(-1);
            } else if (breaks) {
                int[] intervals = {15, 30, 45, 60, 90, 120, 180};
                String[] choices = new String[intervals.length];
                for (int i = 0; i < choices.length; i++) choices[i] = WatchTime.duration(intervals[i] * 60_000L);
                child = new YourTubeDialog.Builder(host).setTitle("Remind me every")
                        .setItems(choices, (d, i) -> {
                            if (isShowing()) { time.setInterval(intervals[i]); render.run(); }
                        }).show();
            } else {
                child = new TimePickerDialog(host, (picker, h, m) -> {
                    if (isShowing()) { time.setBedtime(h * 60 + m); render.run(); }
                }, 22, 0, DateFormat.is24HourFormat(host));
                NearbyLink.routeVolumeKeys(child);
                child.show();
            }
            render.run();
        });
    }

    private SwitchCompat control(String name, boolean on) {
        SwitchCompat toggle = MobileSettingsPages.newSwitch(host);
        toggle.setText(name);
        toggle.setTextSize(15);
        toggle.setTextColor(WHITE);
        toggle.setMinHeight(dp(48));
        toggle.setSwitchPadding(dp(12));
        toggle.setChecked(on);
        int[][] states = {{android.R.attr.state_checked}, {}};
        toggle.setThumbTintList(new ColorStateList(states, new int[]{BLUE, 0xffcccccc}));
        toggle.setTrackTintList(new ColorStateList(states, new int[]{0xff255982, 0xff555555}));
        return toggle;
    }

    private TextView addControl(SwitchCompat toggle, String hint, Runnable click) {
        LinearLayout group = row(64);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setPadding(dp(16), 0, dp(16), dp(12));
        group.addView(toggle, -1, -2);
        TextView detail = text(hint, 13, MUTED);
        detail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        group.addView(detail, -1, -2);
        group.setOnClickListener(v -> click.run());
        group.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        group.setFocusable(false);
        return detail;
    }

    private int dp(int value) { return Math.round(value * host.getResources().getDisplayMetrics().density); }

    private TextView text(String content, int size, int color) {
        TextView view = new TextView(host);
        view.setText(content);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private TextView line(String content, int size, int color, int top, int bottom) {
        TextView view = text(content, size, color);
        view.setPadding(dp(16),dp(top),dp(16),dp(bottom));
        body.addView(view,-1,-2);
        return view;
    }

    private LinearLayout row(int height) {
        LinearLayout line = new LinearLayout(host);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(height));
        line.setPadding(dp(16),0,dp(16),0);
        body.addView(line,-1,-2);
        return line;
    }

    private TextView total(String name) {
        LinearLayout line = row(50);
        line.addView(text(name, 15, WHITE), new LayoutParams(0,-2,1));
        TextView value = text("", 15, MUTED);
        line.addView(value,-2,-2);
        return value;
    }

    private void divider() {
        View rule = new View(host);
        rule.setBackgroundColor(0xff383838);
        body.addView(rule,-1,dp(1));
    }
}

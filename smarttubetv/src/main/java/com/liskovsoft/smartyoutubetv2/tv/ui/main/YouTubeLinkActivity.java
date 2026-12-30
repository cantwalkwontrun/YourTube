package com.liskovsoft.smartyoutubetv2.tv.ui.main;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pass only the selected destination to the launcher, never the sender's task flags or extras. */
public final class YouTubeLinkActivity extends Activity {
    private static final Pattern LINK = Pattern.compile("(?i)(?:^|[\\s(<])(?:https?://[^\\s<>]+)");
    private static final int MAX_LENGTH = 8192;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Uri target = destination(getIntent());
        if (target != null) {
            startActivity(new Intent(this, SplashActivity.class).setAction(Intent.ACTION_VIEW)
                    .setData(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            Toast.makeText(this, "No supported YouTube link found", Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    static Uri destination(Intent intent) {
        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            Uri data = intent.getData();
            return data == null || data.toString().length() > MAX_LENGTH ? null : normalize(data);
        }
        if (!Intent.ACTION_SEND.equals(intent.getAction()) || !"text/plain".equals(intent.getType())) return null;
        CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (text == null || text.length() > MAX_LENGTH) return null;
        Matcher links = LINK.matcher(text);
        while (links.find()) {
            String url = links.group().trim().replaceFirst("^[<(]", "").replaceFirst("[.,!;)]+$", "");
            Uri target = normalize(Uri.parse(url));
            if (target != null) return target;
        }
        return null;
    }

    private static Uri normalize(Uri uri) {
        if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme())) return null;
        String authority = uri.getEncodedAuthority();
        List<String> path = uri.getPathSegments();
        if (authority == null || path.isEmpty()) return null;
        String host = authority.toLowerCase(Locale.ROOT);
        String first = path.get(0);
        String video;
        Uri.Builder out = Uri.parse("https://www.youtube.com").buildUpon();
        if ("youtu.be".equals(host) && path.size() == 1) {
            video = first;
        } else {
            if (!"youtube.com".equals(host) && !"www.youtube.com".equals(host)
                    && !"m.youtube.com".equals(host) && !"music.youtube.com".equals(host)) return null;
            if (first.matches("@[\\p{L}\\p{M}\\p{N}_.-]{1,100}")) return out.appendPath(first).build();
            switch (first) {
                case "channel":
                    if (path.size() < 2 || !path.get(1).matches("UC[\\w-]{22}")) return null;
                    return out.appendPath(first).appendPath(path.get(1)).build();
                case "playlist":
                    String list = uri.getQueryParameter("list");
                    if (path.size() != 1 || list == null || !list.matches("[a-zA-Z0-9_-]{2,128}")) return null;
                    return out.appendPath(first).appendQueryParameter("list", list).build();
                case "watch":
                    if (path.size() != 1) return null;
                    video = uri.getQueryParameter("v");
                    break;
                case "shorts":
                case "live":
                case "embed":
                    if (path.size() != 2) return null;
                    video = path.get(1);
                    break;
                default: return null;
            }
        }
        if (video == null || !video.matches("[a-zA-Z0-9_-]{11}")) return null;
        // The launcher routes playlists before videos. Keep the video selected in a mixed link.
        out.appendPath("watch").appendQueryParameter("v", video);
        String time = uri.getQueryParameter("t");
        if (time == null) time = uri.getQueryParameter("start");
        String fragment = uri.getFragment();
        if (time == null && fragment != null && fragment.startsWith("t=")) time = fragment.substring(2);
        if (time != null && time.matches("(?:[0-9]{1,8}s?|(?:[0-9]{1,4}h)?(?:[0-9]{1,4}m)?(?:[0-9]{1,4}s)?)")
                && !time.isEmpty()) out.appendQueryParameter("t", time);
        return out.build();
    }

    public static void showSettings(Activity host) {
        new YourTubeDialog.Builder(host).setTitle("Open YouTube links")
                .setMessage("If YouTube already opens links, turn off Open supported links in YouTube’s app settings first.\n\n"
                        + "In YourTube’s Android settings, choose Open by default, enable Open supported links and select addresses under Add link where available.\n\n"
                        + "You can also use Share → YourTube without changing defaults.")
                .setNegativeButton("Close", null)
                .setPositiveButton("Open settings", (dialog, which) -> {
                    Uri app = Uri.fromParts("package", host.getPackageName(), null);
                    if (Build.VERSION.SDK_INT >= 31 && open(host, Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, app)) return;
                    if (!open(host, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
                        Toast.makeText(host, "App settings are unavailable on this device", Toast.LENGTH_LONG).show();
                }).show();
    }

    private static boolean open(Activity host, String action, Uri app) {
        try {
            host.startActivity(new Intent(action, app));
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }
}

package com.liskovsoft.leanbackassistant.channels;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class LauncherPrivacyTest {
    private static final class TvProvider extends ContentProvider {
        final List<Uri> deleted = new ArrayList<>();
        final String owner = RuntimeEnvironment.getApplication().getPackageName();

        @Override public boolean onCreate() { return true; }
        @Override public String getType(Uri uri) { return null; }
        @Override public Uri insert(Uri uri, ContentValues values) { throw new AssertionError(uri); }
        @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new AssertionError(uri); }
        @Override public int delete(Uri uri, String where, String[] args) {
            deleted.add(uri);
            return 2;
        }
        @Override public Cursor query(Uri uri, String[] columns, String where, String[] args, String order) {
            MatrixCursor result = new MatrixCursor(columns);
            row(result, 5, owner, "history_channel_id");
            row(result, 6, owner, "unrelated_channel_id");
            row(result, 7, "another.app", "history_channel_id");
            return result;
        }
        private void row(MatrixCursor cursor, long id, String app, String key) {
            cursor.newRow().add("_id", id).add("package_name", app).add("display_name", "Test")
                    .add("browsable", 1).add("system_channel_key", key).add("internal_provider_id", "2");
        }
    }

    @Test public void emptyFeedRemovesOldProgramsAndAccountChangeClearsOnlyOurRows() {
        Context context = RuntimeEnvironment.getApplication();
        TvProvider provider = new TvProvider();
        provider.attachInfo(context, null);
        ShadowContentResolver.registerProviderInternal("android.media.tv", provider);
        ChannelsProvider.addClipsToChannel(context, 5, Collections.emptyList());
        assertEquals(1, provider.deleted.size());
        assertEquals("5", provider.deleted.get(0).getQueryParameter("channel"));
        ChannelsProvider.clearPreviews(context);
        assertEquals(2, provider.deleted.size());
        assertEquals(provider.deleted.get(0), provider.deleted.get(1));
    }
}

package com.liskovsoft.smartyoutubetv2.common.misc;

import com.liskovsoft.smartyoutubetv2.common.utils.LocalPassword;
import java.io.*;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** JVM-only checks. Never opens the Android preference store or real backups. Run with -ea. */
public final class BackupStoreChecks {
    private interface Checked { void run() throws IOException; }

    private static void reject(Checked task) {
        try {
            task.run();
            throw new AssertionError("Expected invalid data to fail");
        } catch (IOException expected) {
            // Expected rejection.
        }
    }

    private static void put(File root, String path, String data) throws IOException {
        BackupStore.copy(new ByteArrayInputStream(data.getBytes("UTF-8")), new File(root, path));
    }

    private static String get(File root, String path) throws IOException {
        return new String(Files.readAllBytes(new File(root, path).toPath()), "UTF-8");
    }

    public static void main(String[] args) throws Exception {
        if (!BackupStoreChecks.class.desiredAssertionStatus()) throw new AssertionError("Run with -ea");
        for (java.lang.reflect.Method method : BackupStore.class.getDeclaredMethods()) {
            if (java.util.Arrays.asList("publish", "snapshot", "restore", "recover").contains(method.getName())) {
                assert java.lang.reflect.Modifier.isStatic(method.getModifiers())
                        && java.lang.reflect.Modifier.isSynchronized(method.getModifiers()) : method;
            }
        }
        File temp = Files.createTempDirectory("yt-backup-").toFile();
        try {
            File root = new File(temp, "live");
            File destination = new File(temp, "archive");
            File work = new File(temp, "unpacked");
            File archive = new File(temp, "archive.zip");
            String prefs = "shared_prefs/example_preferences.xml";
            String choices = "files/app_prefs/choices";
            put(root, prefs, "<map><string name='a'>valid</string></map>");
            put(root, "shared_prefs/other.xml", "<map/>");
            put(root, choices, "first");
            put(root, "files/other/untouched", "private");
            BackupStore.snapshot(root, destination);
            assert !new File(destination, "shared_prefs/other.xml").exists();
            assert !new File(destination, "files/other").exists();
            ZipHelper.zip(destination, archive, "");
            ZipHelper.unpack(archive, work);
            assert BackupStore.validate(work).equals(BackupStore.validate(destination));
            put(root, choices, "updated");
            put(work, choices, "corrupted");
            reject(() -> BackupStore.restore(work, root, "example"));
            assert "updated".equals(get(root, choices));
            put(work, choices, "first");
            new File(work, choices).delete();
            reject(() -> BackupStore.restore(work, root, "example"));
            assert "updated".equals(get(root, choices));
            put(root, prefs, "<wrong/>");
            reject(() -> BackupStore.snapshot(root, destination));
            assert "first".equals(get(destination, choices));
            put(root, prefs, "<map/>");
            // Android may leave the last valid XML in .bak while a write is in flight.
            String pendingXml = "shared_prefs/yt_service_prefs.xml.bak";
            put(root, pendingXml, "<map/>");
            reject(() -> BackupStore.snapshot(root, destination));
            assert "first".equals(get(destination, choices));
            assert new File(root, pendingXml).delete();
            put(root, "shared_prefs/other.xml.bak", "<map><string name='safe'>kept</string></map>");
            String signedIn = "files/global_prefs/media_service_account_data";
            put(root, choices, "first");
            put(root, signedIn, "fixture");
            put(root, "files/yt_service_prefs/profile_media_service_data", "local session");
            put(root, "files/global_prefs/media_service_data", "cached authorization");
            put(root, "files/app_prefs/accounts_data", "local PIN");
            put(root, "shared_prefs/yt_remote_wifi.xml", "<map><string name='token'>paired secret</string></map>");
            put(root, prefs, "<map><string name='a'>valid</string><string name='accounts_data'>legacy login</string></map>");
            BackupStore.snapshot(root, destination);
            assert !new File(destination, signedIn).exists();
            assert !new File(destination, "files/global_prefs/media_service_data").exists();
            assert !new File(destination, "files/app_prefs/accounts_data").exists();
            assert !new File(destination, "shared_prefs/yt_remote_wifi.xml").exists();
            assert !get(destination, prefs).contains("legacy login");
            ZipHelper.zip(destination, archive, "");
            File portable = new File(temp, "portable");
            ZipHelper.unpack(archive, portable);
            assert !get(portable, prefs).contains("legacy login");
            assert !new File(portable, "files/yt_service_prefs/profile_media_service_data").exists();
            put(root, choices, "updated");
            BackupStore.restore(portable, root, "example");
            assert "local session".equals(get(root, "files/yt_service_prefs/profile_media_service_data"));
            assert "fixture".equals(get(root,signedIn));
            assert "cached authorization".equals(get(root,"files/global_prefs/media_service_data"));
            assert "local PIN".equals(get(root,"files/app_prefs/accounts_data"));
            assert get(root, prefs).contains("legacy login");
            assert "first".equals(get(root, choices));
            assert "updated".equals(get(root, "yourtube-restore-previous/old/" + choices));
            assert "private".equals(get(root, "files/other/untouched"));
            assert "<map/>".equals(get(root, "shared_prefs/other.xml"));

            assert get(root, "shared_prefs/other.xml.bak").contains("kept");

            File legacyRoot = new File(temp, "legacy-root"), legacyXml = new File(temp, "legacy-xml");
            String global = "shared_prefs/com.liskovsoft.sharedutils.prefs.GlobalPreferences.xml";
            String accountB = "0%OB%B%OB%null%OB%true%OB%fixture";
            put(legacyRoot, signedIn, "A");
            put(legacyRoot, choices, "old");
            put(legacyRoot, "files/app_prefs/other", "keep");
            put(legacyXml, prefs, "<map><string name='choices'>new</string><string name='accounts_data'>false%OB%null%OB%null%OB%B&amp;vi;1234</string></map>");
            put(legacyXml, global, "<map><string name='media_service_account_data'>bad</string></map>");
            put(legacyXml, signedIn, "foreign token");
            File fresh = new File(temp, "fresh");
            assert fresh.mkdir();
            BackupStore.restore(legacyXml, fresh, "example");
            assert !new File(fresh, signedIn).exists();
            assert !get(fresh, global).contains("media_service_account_data");
            assert "new".equals(get(fresh, choices));
            BackupStore.restore(legacyXml, legacyRoot, "example");
            assert "A".equals(get(legacyRoot, signedIn));
            assert "new".equals(get(legacyRoot, choices));
            reject(() -> BackupStore.restore(legacyXml, legacyRoot, "example", true));
            assert new File(legacyXml, signedIn).delete();
            put(legacyRoot, "files/app_prefs/accounts_data", "local PIN");
            put(legacyRoot, "files/app_prefs/general_data", "protected");
            put(legacyRoot, "files/app_prefs/profile_general_data", "scoped");
            put(legacyXml, prefs, "<map><string name='choices'>new</string><string name='general_data'>foreign</string>"
                    + "<string name='profile_general_data'>foreign</string><string name='accounts_data'>other</string></map>");
            BackupStore.restore(legacyXml, legacyRoot, "example", true);
            assert "A".equals(get(legacyRoot, signedIn));
            assert "new".equals(get(legacyRoot, choices));
            assert "local PIN".equals(get(legacyRoot, "files/app_prefs/accounts_data"));
            assert "protected".equals(get(legacyRoot, "files/app_prefs/general_data"));
            assert "scoped".equals(get(legacyRoot, "files/app_prefs/profile_general_data"));
            put(legacyXml, prefs, "<map><string name='choices'>new</string><string name='accounts_data'>false%OB%null%OB%null%OB%B&amp;vi;1234</string></map>");
            put(legacyXml, global, "<map><string name='media_service_account_data'>" + accountB + "</string></map>");
            BackupStore.restore(legacyXml, legacyRoot, "example");
            assert "A".equals(get(legacyRoot, signedIn));
            assert "new".equals(get(legacyRoot, choices));
            assert "local PIN".equals(get(legacyRoot, "files/app_prefs/accounts_data"));
            assert "keep".equals(get(legacyRoot, "files/app_prefs/other"));

            // Simulate a process death after swapping the first directory.
            File pending = new File(root, "yourtube-restore-pending");
            put(pending, "old/" + prefs, "<map/>");
            BackupStore.recover(root);
            assert "<map/>".equals(get(root, prefs));
            assert !pending.exists();

            File legacy = new File(temp, "legacy");
            put(legacy, "shared_prefs/old_preferences.xml", "<map><int name='scale' value='1'/></map>");
            BackupStore.restore(legacy, root, "example");
            assert get(root, prefs).contains("scale");
            assert "first".equals(get(root, choices));
            put(legacy, "shared_prefs/old_preferences.xml", "<!DOCTYPE map><map/>");
            reject(() -> BackupStore.restore(legacy, root, "example"));
            assert get(root, prefs).contains("scale");

            String oldPrefs = "shared_prefs/old_preferences.xml";
            for (String xml : new String[] {
                    "<map><int name='scale' value='oops'/></map>",
                    "<map><set name='s'><map/></set></map>",
                    "<map><string name='key'>a</string><string name='key'>b</string></map>",
                    "<map><boolean name='flag' value='yes'/></map>",
                    "<map><string name='multi_profiles'>false</string></map>",
                    "<map><int name='last_profile_name' value='1'/></map>",
                    "<map><unknown name='x'/></map>"}) {
                put(legacy, oldPrefs, xml);
                reject(() -> BackupStore.restore(legacy, root, "example"));
                assert get(root, prefs).contains("scale");
            }
            put(legacy, oldPrefs, "<map><set name='s'><string>a</string></set><long name='time' value='42'/></map>");
            BackupStore.validate(legacy);
            put(legacy, "yourtube-sha256", "invalid=\\uQQQQ");
            reject(() -> BackupStore.validate(legacy));

            try (RandomAccessFile broken = new RandomAccessFile(archive, "rw")) {
                broken.setLength(broken.length() / 2);
            }
            reject(() -> ZipHelper.unpack(archive, new File(temp, "broken")));
            try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(archive))) {
                out.putNextEntry(new ZipEntry("../invalid"));
                out.write(1);
                out.closeEntry();
            }
            reject(() -> ZipHelper.unpack(archive, new File(temp, "invalid-archive")));
            assert !new File(temp, "invalid").exists();
            String one = LocalPassword.encode("test-pin");
            assert !one.equals(LocalPassword.encode("test-pin"));
            assert LocalPassword.matches(one, "test-pin");
            assert !LocalPassword.matches(one, "other");
            assert !LocalPassword.matches(one, one);
            assert LocalPassword.matches("legacy", "legacy");
            assert !LocalPassword.matches("legacy", null);
            assert LocalPassword.matches(null, null);
            System.out.println("Backup staging, rollback, legacy restore, integrity and PIN checks passed");
        } finally {
            BackupStore.discard(temp);
        }
    }
}

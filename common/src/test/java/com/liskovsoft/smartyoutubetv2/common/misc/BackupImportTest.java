package com.liskovsoft.smartyoutubetv2.common.misc;

import android.app.Application;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class BackupImportTest {
    @Test public void selectingAnotherArchiveDoesNotReplaceAPreviousImport() throws Exception {
        Application context = RuntimeEnvironment.getApplication();
        BackupAndRestoreHelper helper = new BackupAndRestoreHelper(context);
        File source = new File(context.getCacheDir(), "source");
        String xml = "shared_prefs/example_preferences.xml";
        File archive = new File(context.getCacheDir(), "same.zip");
        Set<String> originals = new HashSet<>();
        for (String value : new String[]{"one", "two"}) {
            String contents = "<map><string name='test'>" + value + "</string></map>";
            originals.add(contents);
            BackupStore.copy(new ByteArrayInputStream(contents.getBytes(StandardCharsets.UTF_8)), new File(source, xml));
            ZipHelper.zip(source, archive, "data/example/Backup/");
            assertTrue(archive.setLastModified(1600000000000L));
            helper.unpackTempZip(archive);
        }
        File[] imports = BackupStore.children(helper.imports());
        assertEquals(2, imports.length);
        for (File directory : imports) {
            assertTrue(directory.getName().contains("same.zip"));
            File copy = new File(directory, "example/Backup/" + xml);
            assertTrue(originals.remove(new String(Files.readAllBytes(copy.toPath()), StandardCharsets.UTF_8)));
        }
        assertTrue(originals.isEmpty());
    }

    @Test public void sameNameAndTimestampKeepDistinctArchives() {
        String a = BackupAndRestoreHelper.importName("../profile.zip", 0, "1234567890ab");
        String b = BackupAndRestoreHelper.importName("../profile.zip", 0, "1234567890ac");
        assertTrue(a.contains("profile.zip"));
        assertFalse(a.contains("/"));
        assertNotEquals(a, b);
    }
}

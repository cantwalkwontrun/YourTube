package com.liskovsoft.smartyoutubetv2.common.misc;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Stages imports outside the live preference directories. Only app-owned files are eligible. */
public final class BackupStore {
    private static final String CHECKSUMS = "yourtube-sha256";
    private static final String JOURNAL = "yourtube-restore-pending";
    private static final String PREVIOUS = "yourtube-restore-previous";
    private static final String PREF_SUFFIX = "_preferences.xml";
    static final long LIMIT = 128L * 1024 * 1024;
    private static final int MAX_FILES = 8192;
    private static final List<String> PATHS = Arrays.asList("shared_prefs", "files/app_prefs", "files/yt_service_prefs", "files/global_prefs");
    private static final List<String> NAMED = Arrays.asList("yt_service_prefs.xml",
            "com.liskovsoft.appupdatechecker2.preferences.xml", "com.liskovsoft.sharedutils.prefs.GlobalPreferences.xml");

    private BackupStore() {}

    static void require(boolean ok) throws IOException {
        if (!ok) throw new IOException("Backup is incomplete or inaccessible");
    }

    static void mkdir(File file) throws IOException {
        require(file.isDirectory() || file.mkdirs());
    }

    static File[] children(File file) throws IOException {
        File[] children = file.listFiles();
        require(children != null);
        for (File child : children) {
            require(child.getCanonicalFile().equals(new File(file.getCanonicalFile(), child.getName())));
        }
        return children;
    }

    static File temp(File parent) throws IOException {
        mkdir(parent);
        File f = new File(parent, ".yt-stage-" + UUID.randomUUID());
        require(f.mkdir());
        return f;
    }

    // Only for private staging directories generated above or managed rollback copies.
    static void discard(File dir) {
        try {
            if (dir.getParentFile() == null || !dir.getCanonicalFile().equals(
                    new File(dir.getParentFile().getCanonicalFile(), dir.getName()))) return;
            if (dir.isDirectory()) {
                for (File child : children(dir)) discard(child);
            }
            dir.delete();
        } catch (Exception ignored) {
            // Never follow a link to finish cleanup.
        }
    }

    static void copy(InputStream input, File target) throws IOException {
        try (InputStream in = input) {
            require(in != null);
            mkdir(target.getParentFile());
            try (FileOutputStream out = new FileOutputStream(target)) {
                long total = 0;
                byte[] buffer = new byte[32768];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    total += n;
                    require(total <= LIMIT);
                    out.write(buffer, 0, n);
                }
                out.getFD().sync();
            }
        }
    }

    static String digest(InputStream input) throws IOException {
        try (InputStream in = input) {
            require(in != null);
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[32768];
            for (int n; (n = in.read(buffer)) != -1;) hash.update(buffer, 0, n);
            return new java.math.BigInteger(1, hash.digest()).toString(16);
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static void copyFile(File from, File to) throws IOException {
        require(from.isFile() && from.length() <= LIMIT);
        copy(new FileInputStream(from), to);
        require(from.length() == to.length() && digest(new FileInputStream(from)).equals(digest(new FileInputStream(to))));
    }

    private static void validateXml(File file) throws IOException {
        // Android shared preferences are UTF-8 XML maps. Do not resolve external entities.
        try {
            DefaultHandler handler = new DefaultHandler() {
                private final Set<String> keys = new HashSet<>();
                private int depth;
                private boolean inSet;
                private boolean inString;

                @Override public void startElement(String uri, String local, String name, Attributes attrs) throws SAXException {
                    String tag = name.isEmpty() ? local : name;
                    depth++;
                    if (depth == 1 && "map".equals(tag)) return;
                    if (depth == 3 && inSet && "string".equals(tag)) {
                        inString = true;
                        return;
                    }
                    String key = attrs.getValue("name");
                    if (depth != 2 || key == null || !keys.add(key)) throw new SAXException("Invalid preference key or nesting");
                    if (file.getName().endsWith(PREF_SUFFIX)) {
                        boolean flag = "multi_profiles".equals(key) || "web_proxy_enabled".equals(key);
                        boolean text = "last_profile_name".equals(key) || "yt_legacy_profile".equals(key) ||
                                "web_proxy_uri".equals(key) || key.startsWith("yt_owner_") || "accounts_data".equals(key);
                        if ((flag && !"boolean".equals(tag)) || (text && !"string".equals(tag)))
                            throw new SAXException("Wrong preference type");
                    }
                    String value = attrs.getValue("value");
                    switch (tag) {
                        case "set": inSet = true; break;
                        case "string": inString = true; break;
                        case "int": Integer.parseInt(value); break;
                        case "long": Long.parseLong(value); break;
                        case "float": Float.parseFloat(value); break;
                        case "boolean":
                            if (!"true".equals(value) && !"false".equals(value)) throw new SAXException("Invalid boolean");
                            break;
                        default: throw new SAXException("Unsupported preference type");
                    }
                }

                @Override public void characters(char[] chars, int start, int length) throws SAXException {
                    if (!inString) for (int i = start; i < start + length; i++)
                        if (!Character.isWhitespace(chars[i])) throw new SAXException("Unexpected text");
                }

                @Override public void endElement(String uri, String local, String name) {
                    inString = false;
                    if (depth == 2) inSet = false;
                    depth--;
                }

                @Override public InputSource resolveEntity(String publicId, String systemId) throws SAXException {
                    throw new SAXException("External references not allowed");
                }
            };
            try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
                require(file.length() > 0 && file.length() <= 16 * 1024 * 1024);
                byte[] bytes = new byte[(int)file.length()];
                in.readFully(bytes);
                String xml = java.nio.charset.Charset.forName("UTF-8").newDecoder()
                        .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
                require(!xml.contains("<!DOCTYPE") && !xml.contains("<!ENTITY") && xml.indexOf(0) < 0);
                SAXParserFactory.newInstance().newSAXParser().parse(new InputSource(new StringReader(xml)), handler);
            }
        } catch (Exception e) {
            throw new IOException("Invalid preferences", e);
        }
    }

    private static boolean preference(String name) {
        return name.endsWith(PREF_SUFFIX) || NAMED.contains(name);
    }

    private static String xmlName(String name) {
        return name.endsWith(".xml.bak") ? name.substring(0, name.length() - 4) : name;
    }

    private static Properties inventory(File root) throws IOException {
        Properties hashes = new Properties();
        boolean main = false;
        long length = 0;
        for (String path : PATHS) {
            File dir = new File(root, path);
            if (!dir.exists()) continue;
            require(dir.getCanonicalFile().equals(new File(root.getCanonicalFile(), path)));
            for (File file : children(dir)) {
                if (path.equals("shared_prefs")) {
                    // While Android replaces XML the previous committed data can
                    // exist only in .bak. Don't publish a partial snapshot.
                    if (!preference(xmlName(file.getName()))) continue;
                    require(!file.getName().endsWith(".bak"));
                    validateXml(file);
                    if (file.getName().endsWith(PREF_SUFFIX)) {
                        require(!main);
                        main = true;
                    }
                }
                if (file.getName().endsWith(".tmp")) continue;
                length += file.length();
                require(file.isFile() && length <= LIMIT && hashes.size() < MAX_FILES);
                hashes.setProperty(path + "/" + file.getName(), digest(new FileInputStream(file)));
            }
        }
        require(main);
        return hashes;
    }

    static Properties validate(File root) throws IOException {
        Properties actual = inventory(root);
        File manifest = new File(root, CHECKSUMS);
        if (manifest.exists()) {
            require(manifest.isFile() && manifest.getCanonicalFile().equals(new File(root.getCanonicalFile(), CHECKSUMS))
                    && manifest.length() < 4 * 1024 * 1024);
            Properties expected = new Properties();
            try (InputStream in = new FileInputStream(manifest)) {
                expected.load(in);
            } catch (IllegalArgumentException malformed) {
                throw new IOException("Invalid backup manifest", malformed);
            }
            require(actual.equals(expected));
        }
        return actual;
    }

    static synchronized void snapshot(File root, File target) throws IOException {
        File staging = temp(target.getParentFile());
        try {
            Properties expected = inventory(root);
            for (String name : expected.stringPropertyNames())
                copyFile(new File(root, name), new File(staging, name));
            try (FileOutputStream out = new FileOutputStream(new File(staging, CHECKSUMS))) {
                expected.store(out, "YourTube backup v1");
                out.getFD().sync();
            }
            validate(staging);
            publish(staging, target);
        } finally {
            discard(staging);
        }
    }

    static void publish(File staged, File target) throws IOException {
        File old = new File(target.getParentFile(), "." + target.getName() + ".yt-old");
        if (old.exists() && !target.exists()) require(old.renameTo(target));
        if (old.exists()) discard(old);
        require(!old.exists());
        if (target.exists()) require(target.renameTo(old));
        if (!staged.renameTo(target)) {
            if (old.exists()) require(old.renameTo(target));
            throw new IOException("Unable to publish backup");
        }
        discard(old);
    }

    public static synchronized void recover(File root) throws IOException {
        File journal = new File(root, JOURNAL);
        if (!journal.exists()) return;
        for (String path : PATHS) {
            File original = new File(journal, "old/" + path);
            File missing = new File(journal, "absent/" + path);
            File live = new File(root, path);
            if (original.exists() || missing.exists()) {
                if (live.exists()) {
                    File failed = new File(journal, "failed/" + path);
                    mkdir(failed.getParentFile());
                    require(live.renameTo(failed));
                }
                if (original.exists()) require(original.renameTo(live));
                else require(missing.delete());
            }
        }
        discard(journal);
        require(!journal.exists());
    }

    static synchronized void restore(File source, File root, String packageName) throws IOException {
        require(source != null && source.isDirectory());
        recover(root);
        Properties entries = validate(source);
        File stage = temp(root);
        File journal = new File(root, JOURNAL);
        try {
            Set<String> dirs = new LinkedHashSet<>();
            // A checksummed snapshot covers all managed directories. An empty
            // account store must not inherit credentials from the current TV.
            // Older partial imports only replace the directories they contain.
            if (new File(source,CHECKSUMS).isFile()) {
                dirs.addAll(PATHS);
                for (String path:dirs) mkdir(new File(stage,"new/"+path));
            }
            for (String key : entries.stringPropertyNames()) {
                String path = key.substring(0, key.lastIndexOf('/'));
                require(PATHS.contains(path));
                dirs.add(path);
                String name = key.endsWith(PREF_SUFFIX) && path.equals("shared_prefs") ? packageName + PREF_SUFFIX : key.substring(path.length()+1);
                File dest = new File(stage, "new/" + path + "/" + name);
                copyFile(new File(source, key), dest);
                require(entries.getProperty(key).equals(digest(new FileInputStream(dest))));
            }
            // Retain preferences not owned by the backup, including device-local identity.
            File shared = new File(root, "shared_prefs");
            if (shared.isDirectory()) for (File file : children(shared)) {
                String name = file.getName();
                String xml = xmlName(name);
                if (!preference(xml) && xml.endsWith(".xml") && file.isFile())
                    copyFile(file, new File(stage, "new/shared_prefs/" + name));
            }
            validate(new File(stage, "new"));
            require(stage.renameTo(journal));
            try {
                for (String path : dirs) {
                    File live = new File(root, path);
                    mkdir(live.getParentFile());
                    File old = new File(journal, "old/" + path);
                    if (live.exists()) {
                        mkdir(old.getParentFile());
                        require(live.renameTo(old));
                    } else {
                        File absent = new File(journal, "absent/" + path);
                        mkdir(absent.getParentFile());
                        require(absent.createNewFile());
                    }
                    require(new File(journal, "new/" + path).renameTo(live));
                }
                File previous = new File(root, PREVIOUS);
                discard(previous);
                require(journal.renameTo(previous));
            } catch (IOException | RuntimeException failure) {
                recover(root);
                throw failure;
            }
        } finally {
            discard(stage);
        }
    }
}

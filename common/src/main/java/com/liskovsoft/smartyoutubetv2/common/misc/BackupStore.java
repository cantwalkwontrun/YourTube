package com.liskovsoft.smartyoutubetv2.common.misc;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;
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
        validateXml(file, null);
    }

    private static String validateXml(File file, Map<String, String> strings) throws IOException {
        // Android shared preferences are UTF-8 XML maps. Do not resolve external entities.
        try {
            DefaultHandler handler = new DefaultHandler() {
                private final Set<String> keys = new HashSet<>();
                private int depth;
                private boolean inSet;
                private boolean inString;
                private String current;
                private final StringBuilder text = new StringBuilder();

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
                    if ("media_service_account_data".equals(key) && !"string".equals(tag))
                        throw new SAXException("Invalid account type");
                    if (strings != null && "string".equals(tag)) {
                        current = key;
                        text.setLength(0);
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
                    if (current != null) text.append(chars, start, length);
                    if (!inString) for (int i = start; i < start + length; i++)
                        if (!Character.isWhitespace(chars[i])) throw new SAXException("Unexpected text");
                }

                @Override public void endElement(String uri, String local, String name) {
                    if (current != null) {
                        strings.put(current, text.toString());
                        current = null;
                    }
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
                return xml;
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

    // Portable backups carry preferences, never account credentials, local PINs,
    // cached authorization headers or paired-device credentials.
    private static boolean privateEntry(String path, String name) {
        return !path.equals("shared_prefs") && privateXmlKey(name);
    }

    private static boolean privateXmlKey(String key) {
        return key.equals("last_profile_name") || key.equals("media_service_account_data")
                || key.endsWith("_media_service_account_data") || key.equals("oauth2_account_data")
                || key.endsWith("_oauth2_account_data") || key.endsWith("_media_service_data")
                || key.endsWith("_accounts_data") || key.endsWith("_web_proxy_uri")
                || key.equals("media_service_data") || key.equals("accounts_data")
                || key.equals("general_data") || key.endsWith("_general_data")
                || key.equals("web_proxy_uri") || key.startsWith("yt_owner_")
                || key.equals("yt_legacy_profile");
    }

    private static Document document(File file) throws Exception {
        String xml = validateXml(file, null);
        DocumentBuilderFactory parser = DocumentBuilderFactory.newInstance();
        parser.setExpandEntityReferences(false);
        return parser.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }

    private static void safeXml(File imported, File target, File local) throws IOException {
        try {
            Document next = document(imported);
            Element map = next.getDocumentElement();
            if (!"map".equals(map.getTagName())) throw new IOException("Invalid preferences");
            for (Node child = map.getFirstChild(); child != null;) {
                Node after = child.getNextSibling();
                if (child instanceof Element && privateXmlKey(((Element)child).getAttribute("name")))
                    map.removeChild(child);
                child = after;
            }
            if (local != null && local.isFile()) {
                Document current = document(local);
                NodeList values = current.getDocumentElement().getChildNodes();
                for (int i=0;i<values.getLength();i++) {
                    Node child = values.item(i);
                    if (child instanceof Element && privateXmlKey(((Element)child).getAttribute("name")))
                        map.appendChild(next.importNode(child, true));
                }
            }
            mkdir(target.getParentFile());
            TransformerFactory writer = TransformerFactory.newInstance();
            try (FileOutputStream out = new FileOutputStream(target)) {
                writer.newTransformer().transform(new DOMSource(next), new StreamResult(out));
                out.getFD().sync();
            }
            validateXml(target);
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("Invalid preferences", error);
        }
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
            Properties source = inventory(root);
            for (String name : source.stringPropertyNames()) {
                String path = name.substring(0, name.lastIndexOf('/'));
                String leaf = name.substring(path.length()+1);
                if (privateEntry(path, leaf)) continue;
                File original = new File(root, name), exported = new File(staging, name);
                if (path.equals("shared_prefs")) safeXml(original, exported, null);
                else copyFile(original, exported);
            }
            require(source.equals(inventory(root)));
            Properties expected = inventory(staging);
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

    // Imports can replace the source while restore is validating or copying it.
    static synchronized void publish(File staged, File target) throws IOException {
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

    // Preserve unrelated files for partial XML-only imports, but replace
    // shadowing file values in the same transaction as the imported XML.
    private static void migrateLegacy(File root, File stage, Set<String> dirs, boolean settingsOnly) throws IOException {
        for (File xml : children(new File(stage, "new/shared_prefs"))) {
            String path = xml.getName().endsWith(PREF_SUFFIX) ? "files/app_prefs" :
                    xml.getName().equals("yt_service_prefs.xml") ? "files/yt_service_prefs" :
                    xml.getName().equals("com.liskovsoft.sharedutils.prefs.GlobalPreferences.xml") ? "files/global_prefs" : null;
            if (path == null || dirs.contains(path) || (settingsOnly && !path.equals("files/app_prefs"))) continue;
            Map<String, String> values = new HashMap<>();
            validateXml(xml, values);
            if (values.isEmpty()) continue;
            File live = new File(root, path), dest = new File(stage, "new/" + path);
            mkdir(dest);
            if (live.exists()) for (File file : children(live)) {
                if (!file.getName().endsWith(".tmp")) copyFile(file, new File(dest, file.getName()));
            }
            boolean copied = false;
            for (Map.Entry<String, String> entry : values.entrySet()) {
                String key = entry.getKey();
                if (privateXmlKey(key)) continue;
                require(!key.isEmpty() && !key.equals(".") && !key.equals("..") && !key.contains("/")
                        && key.indexOf(92) < 0 && !key.endsWith(".tmp"));
                String value = entry.getValue();
                copy(new ByteArrayInputStream(value.getBytes("UTF-8")), new File(dest, key));
                copied = true;
            }
            if (settingsOnly) require(copied);
            dirs.add(path);
        }
    }

    static synchronized void restore(File source, File root, String packageName) throws IOException {
        restore(source, root, packageName, false);
    }

    static synchronized void restore(File source, File root, String packageName, boolean settingsOnly) throws IOException {
        require(source != null && source.isDirectory());
        recover(root);
        Properties entries = validate(source);
        File stage = temp(root);
        File journal = new File(root, JOURNAL);
        try {
            Set<String> dirs = new LinkedHashSet<>();
            // Replace portable settings while retaining device-local credentials.
            // Older partial imports only replace the directories they contain.
            if (new File(source,CHECKSUMS).isFile()) {
                dirs.addAll(PATHS);
                for (String path:dirs) mkdir(new File(stage,"new/"+path));
            }
            for (String key : entries.stringPropertyNames()) {
                String path = key.substring(0, key.lastIndexOf('/'));
                require(PATHS.contains(path));
                String name = key.endsWith(PREF_SUFFIX) && path.equals("shared_prefs") ? packageName + PREF_SUFFIX : key.substring(path.length()+1);
                File dest = new File(stage, "new/" + path + "/" + name);
                File imported = new File(source, key);
                if (privateEntry(path, name)) continue;
                dirs.add(path);
                copyFile(imported, dest);
                require(entries.getProperty(key).equals(digest(new FileInputStream(dest))));
                if (path.equals("shared_prefs"))
                    safeXml(dest, dest, new File(root, path + "/" + name));
            }
            boolean legacy = !new File(source, CHECKSUMS).exists();
            if (settingsOnly) {
                require(legacy);
                for (String key : entries.stringPropertyNames()) require(key.startsWith("shared_prefs/"));
            }
            if (legacy) migrateLegacy(root, stage, dirs, settingsOnly);
            for (String path : dirs) {
                File local = new File(root, path);
                if (!local.isDirectory()) continue;
                File destination = new File(stage, "new/" + path);
                for (File item : children(local))
                    if (privateEntry(path, item.getName())) copyFile(item, new File(destination, item.getName()));
            }
            // Settings-only recovery swaps only file-backed app settings. Leave
            // local account files, PINs, ownership mappings and all XML in place.
            if (settingsOnly) {
                dirs.remove("shared_prefs");
                require(dirs.size() == 1 && dirs.contains("files/app_prefs"));
            }
            // Retain preferences not owned by the backup, including device-local identity.
            File shared = new File(root, "shared_prefs");
            if (shared.isDirectory()) for (File file : children(shared)) {
                String name = file.getName();
                String xml = xmlName(name);
                if (preference(xml)) require(!name.endsWith(".bak"));
                File dest = new File(stage, "new/shared_prefs/" + name);
                if (xml.endsWith(".xml") && file.isFile() && !dest.exists())
                    copyFile(file, dest);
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

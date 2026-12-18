package com.liskovsoft.smartyoutubetv2.common.misc;

import java.io.*;
import java.util.Enumeration;
import java.util.zip.*;

/** Strict archive I/O. Callers must supply a fresh private staging directory. */
final class ZipHelper {
    private ZipHelper() {}

    static void zip(File source, File destination, String prefix) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(destination)))) {
            append(zip, source, prefix, 0);
        }
        inspect(destination, null);
    }

    private static void append(ZipOutputStream zip, File source, String path, int depth) throws IOException {
        BackupStore.require(depth < 12);
        if (source.isDirectory()) {
            for (File child : BackupStore.children(source))
                append(zip, child, path + child.getName() + (child.isDirectory() ? "/" : ""), depth + 1);
        } else {
            zip.putNextEntry(new ZipEntry(path));
            try (FileInputStream input = new FileInputStream(source)) {
                byte[] buf = new byte[32768];
                for (int n; (n = input.read(buf)) != -1;) zip.write(buf, 0, n);
            }
            zip.closeEntry();
        }
    }

    static void unpack(File source, File staging) throws IOException {
        BackupStore.require(!staging.exists() || BackupStore.children(staging).length == 0);
        BackupStore.mkdir(staging);
        inspect(source, staging);
    }

    private static void inspect(File archive, File staging) throws IOException {
        BackupStore.require(archive.length() > 0 && archive.length() <= BackupStore.LIMIT);
        try (ZipFile zip = new ZipFile(archive)) {
            BackupStore.require(zip.size() > 0 && zip.size() <= 8300);
            long bytes = 0;
            byte[] buffer = new byte[32768];
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                BackupStore.require(!name.startsWith("/") && !name.contains("\\") && !name.contains(":") &&
                        name.split("/").length <= 12 && !("/" + name + "/").contains("/../"));
                if (entry.isDirectory()) continue;
                File file = staging == null ? null : new File(staging, name);
                if (file != null) {
                    BackupStore.require(file.getCanonicalPath().startsWith(staging.getCanonicalPath() + File.separator));
                    BackupStore.mkdir(file.getParentFile());
                    BackupStore.require(file.createNewFile());
                }
                CRC32 crc = new CRC32();
                long size = 0;
                try (InputStream in = zip.getInputStream(entry);
                     OutputStream out = file == null ? null : new FileOutputStream(file)) {
                    for (int n; (n = in.read(buffer)) != -1;) {
                        bytes += n;
                        size += n;
                        BackupStore.require(bytes <= BackupStore.LIMIT);
                        crc.update(buffer, 0, n);
                        if (out != null) out.write(buffer, 0, n);
                    }
                }
                BackupStore.require(entry.getSize() == size && entry.getCrc() == crc.getValue());
            }
        }
    }
}

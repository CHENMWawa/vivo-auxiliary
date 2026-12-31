package io.github.chenmwawa.vivoauxiliary;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.zip.*;

/** VAP v1 DRM record: SHA-256 of the local liboemcrypto.so files to mask, "-" when absent. */
record DrmPlan(String[] hashes) {
    static final String ENTRY = "drm.v1";
    static final String[] LIBS = {
        "/system/lib/liboemcrypto.so", "/system/lib64/liboemcrypto.so",
        "/vendor/lib/liboemcrypto.so", "/vendor/lib64/liboemcrypto.so"
    };

    static DrmPlan scan() throws IOException {
        String[] values = new String[LIBS.length];
        boolean any = false;
        for (int i = 0; i < LIBS.length; i++) {
            Path path = Path.of(LIBS[i]);
            if (!Files.isRegularFile(path)) { values[i] = "-"; continue; }
            values[i] = WindowPlan.sha(Files.readAllBytes(path));
            any = true;
        }
        if (!any) throw new IOException("未找到 liboemcrypto.so");
        return new DrmPlan(values);
    }
    String first() {
        for (String value : hashes) if (!"-".equals(value)) return value;
        return "";
    }
    String id() { return first().substring(0, 8); }
    String command() { return String.join(" ", hashes); }
    void write(OutputStream dest) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(dest)) {
            ZipEntry entry = new ZipEntry(ENTRY); entry.setTime(315532800000L); zip.putNextEntry(entry);
            zip.write((String.join("\n", hashes) + "\n").getBytes(StandardCharsets.US_ASCII));
        }
    }
    static DrmPlan read(InputStream data) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(data)) {
            ZipEntry entry = zip.getNextEntry();
            if (entry == null || !ENTRY.equals(entry.getName())) throw new IOException("格式不符");
            byte[] bytes = zip.readNBytes(261);
            if (bytes.length == 261 || zip.getNextEntry() != null) throw new IOException("格式不符");
            String[] fields = new String(bytes, StandardCharsets.US_ASCII).split("\n", -1);
            if (fields.length != 5 || !fields[4].isEmpty()) throw new IOException("格式不符");
            boolean any = false;
            for (int i = 0; i < 4; i++) {
                if ("-".equals(fields[i])) continue;
                if (!fields[i].matches("[0-9a-f]{64}")) throw new IOException("格式不符");
                any = true;
            }
            if (!any) throw new IOException("格式不符");
            return new DrmPlan(new String[]{fields[0], fields[1], fields[2], fields[3]});
        } catch (IllegalArgumentException e) { throw new IOException("格式不符", e); }
    }
    void verify() throws IOException {
        boolean any = false;
        for (int i = 0; i < LIBS.length; i++) {
            Path path = Path.of(LIBS[i]);
            if ("-".equals(hashes[i])) {
                if (Files.exists(path)) throw new IOException("DRM 库不匹配");
                continue;
            }
            any = true;
            if (!Files.isRegularFile(path) || !hashes[i].equals(WindowPlan.sha(Files.readAllBytes(path))))
                throw new IOException("DRM 库不匹配");
        }
        if (!any) throw new IOException("DRM 库不匹配");
    }
}

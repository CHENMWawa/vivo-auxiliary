package io.github.chenmwawa.vivoauxiliary;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.zip.*;

/** VAP v1 is a location proof, not a script, a JAR, or an arbitrary byte-diff format. */
record WindowPlan(String source, String result, int dex, int definition, int pc) {
    static final File SYSTEM = new File("/system/framework/services.jar");
    static final String ENTRY = "window.v1";

    void write(OutputStream dest) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(dest)) {
            ZipEntry entry = new ZipEntry(ENTRY); entry.setTime(315532800000L); zip.putNextEntry(entry);
            String text = source + "\n" + result + "\n" + dex + "\n" + definition + "\n" + pc + "\n";
            zip.write(text.getBytes(StandardCharsets.US_ASCII));
        }
    }
    static WindowPlan read(InputStream data) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(data)) {
            ZipEntry entry = zip.getNextEntry();
            if (entry == null || !ENTRY.equals(entry.getName())) throw new IOException("格式不符");
            byte[] bytes = zip.readNBytes(180);
            if (bytes.length == 180 || zip.getNextEntry() != null) throw new IOException("格式不符");
            String[] f = new String(bytes,StandardCharsets.US_ASCII).split("\n",-1);
            if (f.length != 6 || !f[5].isEmpty() || !f[0].matches("[0-9a-f]{64}") || !f[1].matches("[0-9a-f]{64}"))
                throw new IOException("格式不符");
            return new WindowPlan(f[0],f[1],Integer.parseInt(f[2]),Integer.parseInt(f[3]),Integer.parseInt(f[4]));
        } catch (IllegalArgumentException e) { throw new IOException("格式不符",e); }
    }
    static MessageDigest digest(String name) {
        try { return MessageDigest.getInstance(name); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    static String sha(byte[] data) {
        var out = new StringBuilder(64);
        for (byte b : digest("SHA-256").digest(data)) out.append(Integer.toHexString(256+(b&255)),1,3);
        return out.toString();
    }
    void apply(byte[] jar) throws IOException {
        if (!source.equals(sha(jar))) throw new IOException("系统框架不匹配");
        WindowDex unit = WindowDex.open(jar,dex);
        if (unit == null || !unit.method(definition) || !unit.matches(pc)) throw new IOException("方法不匹配");
        unit.transform(pc);
        if (!result.equals(sha(jar))) throw new IOException("结果不符");
    }
}

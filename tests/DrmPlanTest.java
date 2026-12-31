package io.github.chenmwawa.vivoauxiliary;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.*;

public final class DrmPlanTest {
    public static void main(String[] args) throws IOException {
        var p=new DrmPlan(new String[]{"a".repeat(64),"-","b".repeat(64),"-"});
        var buf=new ByteArrayOutputStream(); p.write(buf);
        var read=DrmPlan.read(new ByteArrayInputStream(buf.toByteArray()));
        if (!Arrays.equals(p.hashes(),read.hashes()) || !p.command().equals(read.command())) throw new AssertionError();
        for (String name : new String[]{"drm.v1","window.v1","../drm.v1"}) {
            buf.reset();
            try (var z=new ZipOutputStream(buf)) { z.putNextEntry(new ZipEntry(name)); z.write(new byte[400]); }
            try { DrmPlan.read(new ByteArrayInputStream(buf.toByteArray())); throw new AssertionError(); }
            catch (IOException expected) {}
        }
        for (String text : new String[]{"-\n-\n-\n-\n","a\n-\n-\n-\n","a".repeat(64)+"\n-\n-\n-\n\n"}) {
            buf.reset();
            try (var z=new ZipOutputStream(buf)) {
                z.putNextEntry(new ZipEntry("drm.v1"));
                z.write(text.getBytes(StandardCharsets.US_ASCII));
            }
            try { DrmPlan.read(new ByteArrayInputStream(buf.toByteArray())); throw new AssertionError(); }
            catch (IOException expected) {}
        }
        try { p.verify(); throw new AssertionError(); } catch (IOException expected) {}
        System.out.println("PASS DRM plan round trip, wrong file, invalid hash and missing library");
    }
}

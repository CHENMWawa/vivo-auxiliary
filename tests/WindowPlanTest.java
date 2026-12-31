package io.github.chenmwawa.vivoauxiliary;

import java.io.*;
import java.util.zip.*;

public final class WindowPlanTest {
    public static void main(String[] args) throws IOException {
        var p=new WindowPlan("a".repeat(64),"b".repeat(64),3,1,7);
        var buf=new ByteArrayOutputStream(); p.write(buf);
        if (!p.equals(WindowPlan.read(new ByteArrayInputStream(buf.toByteArray())))) throw new AssertionError();
        for (String name : new String[]{"window.v1","services.jar","../window.v1"}) {
            buf.reset();
            try (var z=new ZipOutputStream(buf)) { z.putNextEntry(new ZipEntry(name)); z.write(new byte[400]); }
            try { WindowPlan.read(new ByteArrayInputStream(buf.toByteArray())); throw new AssertionError(); }
            catch (IOException expected) {}
        }
        try { p.apply(new byte[128]); throw new AssertionError(); } catch (IOException expected) {}
        System.out.println("PASS VAP v1 round trip, wrong file, size limit and wrong framework");
    }
}

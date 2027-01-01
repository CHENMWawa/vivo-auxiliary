package io.github.chenmwawa.vivoauxiliary;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;

public final class AnimationZipTest {
    private static AnimationZip index(Path file, String desc) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry("desc.txt"));
            zip.write(desc.getBytes(StandardCharsets.UTF_8));
            for (String name : new String[]{"a/02.png","a/01.png","a/trim.txt","b/01.JpG"})
                zip.putNextEntry(new ZipEntry(name));
        }
        try (var zip = new ZipFile(file.toFile())) { return new AnimationZip(zip); }
    }
    public static void main(String[] args) throws IOException {
        Path file = Files.createTempFile(Path.of("build"), "animation", ".zip");
        try {
            String header = "1080 2400 33\r\n";
            AnimationZip z = index(file, header+"c 2 1 a\np 0 0 b\n");
            if (z.width != 1080 || z.height != 2400 || z.fps != 33 || z.count != 3 || z.bytes != Files.size(file)
                    || !"a/01.png".equals(z.frame(0)) || !"a/02.png".equals(z.frame(2)) || !"a/01.png".equals(z.frame(3))
                    || !"b/01.JpG".equals(z.frame(6)) || !"b/01.JpG".equals(z.frame(9999))) throw new AssertionError();
            if (index(file,header+"f 1 0 a 10").frame(2) != null) throw new AssertionError();
            for (String bad : new String[]{"",header,header+"c 1 0 missing",header+"p x 0 a","1 2 0\np 1 0 a"}) {
                try { index(file,bad); throw new AssertionError(bad); } catch (IOException expected) {}
            }
            System.out.println("PASS animation ZIP index, repeat, pause, end and invalid descriptors");
        } finally { Files.delete(file); }
    }
}

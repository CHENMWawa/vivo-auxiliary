package io.github.chenmwawa.vivoauxiliary;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Index Android's desc.txt timeline without unpacking or rewriting the archive. */
final class AnimationZip {
    private static final Pattern FRAME = Pattern.compile("\\.(png|jpe?g|webp)$", Pattern.CASE_INSENSITIVE);
    record Part(List<String> frames, int repeats, int pause) {}
    final int width, height, fps;
    final List<Part> parts = new ArrayList<>();
    final long bytes;
    int count;

    AnimationZip(File file) throws IOException {
        bytes = file.length();
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry desc = zip.getEntry("desc.txt");
            if (desc == null) throw new IOException("desc.txt");
            Map<String,List<String>> folders = new HashMap<>();
            for (var items = zip.entries(); items.hasMoreElements();) {
                ZipEntry item = items.nextElement(); String name = item.getName();
                int slash = name.lastIndexOf('/');
                if (slash < 0 || !FRAME.matcher(name).find()) continue;
                folders.computeIfAbsent(name.substring(0,slash), k -> new ArrayList<>()).add(name);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(zip.getInputStream(desc), StandardCharsets.UTF_8))) {
                String line = reader.readLine();
                if (line == null) throw new IOException("desc.txt");
                String[] size = line.trim().split("\\s+");
                if (size.length < 3) throw new IOException("size");
                width = Integer.parseInt(size[0]); height = Integer.parseInt(size[1]); fps = Integer.parseInt(size[2]);
                if (width <= 0 || height <= 0 || fps <= 0) throw new IOException("size");
                while ((line = reader.readLine()) != null) {
                    String[] tokens = line.trim().split("\\s+");
                    if (tokens.length < 4 || !tokens[0].matches("[pcf]")) continue;
                    List<String> frames = folders.get(tokens[3]);
                    if (frames == null) throw new IOException("frames");
                    Collections.sort(frames);
                    int repeat = Integer.parseInt(tokens[1]), pause = Integer.parseInt(tokens[2]);
                    if (repeat < 0 || pause < 0) throw new IOException("timing");
                    parts.add(new Part(frames,repeat,pause)); count += frames.size();
                }
            }
        } catch (IllegalArgumentException bad) { throw new IOException(bad); }
        if (parts.isEmpty()) throw new IOException("no frames");
    }
    String frame(long tick) {
        for (Part part : parts) {
            long length = (long)part.frames.size() + part.pause;
            if (part.repeats == 0 || tick / length < part.repeats)
                return part.frames.get((int)Math.min(tick % length,part.frames.size()-1));
            tick -= length * part.repeats;
        }
        return null;
    }
}

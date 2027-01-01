package io.github.chenmwawa.vivoauxiliary;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Frequency limits are in kernel kHz. Zero means release this bound. */
final class CpuConfig {
    record Range(int min, int max) {
        static final Range DEFAULT = new Range(0, 0);
        boolean valid() { return max == 0 || min <= max; }
    }
    record Core(int id, String state, int peak) {}
    record Policy(int id, String cpus, int low, int high, int[] steps) {}
    record Plan(String name, Set<Integer> off, Map<Integer, Range> ranges) {
        static Plan parse(String name, String cores, String freq) {
            Set<Integer> off = new TreeSet<>();
            Map<Integer, Range> ranges = new TreeMap<>();
            if (!cores.isBlank()) for (String n : cores.split(" +")) off.add(Integer.valueOf(n));
            if (!freq.isBlank()) for (String token : freq.split(" +")) {
                String[] t = token.split(":");
                ranges.put(Integer.valueOf(t[0]), new Range(Integer.parseInt(t[1]), Integer.parseInt(t[2])));
            }
            return new Plan(decode(name), off, ranges);
        }
        boolean empty() { return off.isEmpty() && ranges.isEmpty(); }
        String command(boolean apply, boolean boot) {
            StringBuilder cmd = new StringBuilder(apply ? "cpu-apply" : "cpu-save").append(boot ? " 1" : " 0");
            if (!name.isEmpty()) cmd.append(" @").append(encode(name));
            for (int n : off) cmd.append(' ').append(n);
            ranges.forEach((id, r) -> cmd.append(' ').append(id).append(':').append(r.min).append(':').append(r.max));
            return cmd.toString();
        }
    }
    private final Map<String,String> fields = new HashMap<>();
    final List<Core> cores = new ArrayList<>();
    final List<Policy> policies = new ArrayList<>();
    final List<Plan> profiles = new ArrayList<>();
    final List<String> failures = new ArrayList<>();
    final Plan editor, last;
    final boolean active, partial, paused, boot, changed;

    CpuConfig(String output) {
        for (String line : output.split("\n")) {
            String[] kv = line.split("=", 2);
            if (kv.length != 2) continue;
            String v = kv[1];
            switch (kv[0]) {
                case "cpu" -> {
                    String[] f = v.split(" ");
                    cores.add(new Core(Integer.parseInt(f[0]), f[1], f.length > 2 ? Integer.parseInt(f[2]) : 0));
                }
                case "policy" -> {
                    String[] f = v.split("\\|", -1);
                    int[] steps = f[4].isBlank() ? new int[0] : Arrays.stream(f[4].trim().split(" +"))
                            .mapToInt(Integer::parseInt).distinct().sorted().toArray();
                    policies.add(new Policy(Integer.parseInt(f[0]), f[1], number(f[2]), number(f[3]), steps));
                }
                case "profile" -> {
                    String[] f = v.split("\\|", -1);
                    profiles.add(Plan.parse(f[0], f[1], f[2]));
                }
                case "failed" -> failures.add(v.equals("drift") ? "当前方案" : v.startsWith("p") ? "调频组 " + v.substring(1) : "CPU" + v);
                default -> fields.put(kv[0], v);
            }
        }
        changed = flag("changed");
        active = flag("active"); partial = flag("partial"); paused = flag("paused"); boot = flag("boot");
        editor = Plan.parse(get("name"), get("off"), get("freq"));
        last = Plan.parse(get("last"), get("last_off"), get("last_freq"));
    }
    private String get(String key) { return fields.getOrDefault(key, ""); }
    private boolean flag(String key) { return "1".equals(get(key)); }
    private static int number(String s) { return s.isEmpty() ? 0 : Integer.parseInt(s); }
    static String encode(String name) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(name.getBytes(StandardCharsets.UTF_8));
    }
    private static String decode(String name) {
        return new String(Base64.getUrlDecoder().decode(name), StandardCharsets.UTF_8);
    }
    String status() {
        if (partial) return "未完全应用";
        if (changed) return "实际限制已变化";
        if (last.empty()) return "请先配置方案";
        return (active ? "已开启" : "已关闭") + (last.name.isEmpty() ? "" : " · " + last.name);
    }
}

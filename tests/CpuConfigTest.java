package io.github.chenmwawa.vivoauxiliary;

import static io.github.chenmwawa.vivoauxiliary.CpuConfig.*;

public final class CpuConfigTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        String name = "日常 1 | $()' +/ 游戏";
        String label = encode(name);
        check(label.matches("[a-zA-Z0-9_-]+"));
        CpuConfig c = new CpuConfig("boot=1\nactive=1\nname=" + label + "\noff=7\nfreq=4:633600:633600\n"
                + "profile=" + label + "|7|4:633600:633600\nprofile=YQ||\nlast_off=4 5\nlast_freq=0:0:614400\n"
                + "policy=4|4 5 6|633600|2496000|998400 633600 633600 2496000 \npolicy=7|7|||\ncpu=0 fixed \ncpu=7 0 2995200\n");
        check(c.active && c.boot && c.editor.name().equals(name) && c.profiles.get(0).equals(c.editor));
        check(c.editor.command(true, true).equals("cpu-apply 1 @" + label + " 7 4:633600:633600"));
        check(c.last.command(false, false).equals("cpu-save 0 4 5 0:0:614400"));
        check(c.profiles.get(1).empty() && c.cores.get(0).peak() == 0 && c.cores.get(1).peak() == 2995200);
        check(c.policies.get(0).steps().length == 3 && c.policies.get(0).steps()[0] == 633600 && c.policies.get(1).steps().length == 0);
        check(!new Range(2, 1).valid() && new Range(2, 2).valid() && new Range(2, 0).valid());
        var legacy = new CpuConfig("off=7\nboot=1\n");
        check(legacy.boot && legacy.editor.command(false, true).equals("cpu-save 1 7"));
        System.out.println("PASS CPU editor, profiles, kernel steps, command encoding and legacy core choices");
    }
}

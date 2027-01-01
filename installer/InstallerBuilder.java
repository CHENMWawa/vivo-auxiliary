package io.github.chenmwawa.vivoauxiliary;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Run only on explicit configuration changes. The boot scripts only verify and link files. */
public final class InstallerBuilder {
    // An upgrade from pre.5 may start with a window-only image. A reversal is usable
    // only if it reproduces the exact input digest recorded when the VAP was imported.
    private static void restoreWindow(byte[] jar,String original) throws IOException {
        for (int n=1;;n++) {
            WindowDex d=WindowDex.open(jar,n);
            if (d==null) break;
            for (int cls=0;cls<d.definitions();cls++) {
                if (!d.method(cls)) continue;
                int site=-1;
                for (int pc=0;pc<d.units;pc++) if (d.matches(pc,0)) {
                    if (site>=0) throw new IOException("Ambiguous window mask");
                    site=pc;
                }
                if (site<0) break;
                d.put(site+5,0x2000); d.finish();
                if (!original.equals(WindowPlan.sha(jar))) throw new IOException("Window base mismatch");
                return;
            }
        }
        throw new IOException("Window base unavailable");
    }
    private static String generate(byte[] jar,Path output) throws IOException {
        InstallerPatch.apply(jar);
        Files.write(output,jar);
        return WindowPlan.sha(jar);
    }
    static void build(Path system,Path dir,String base,Path window,Path info) throws IOException {
        byte[] jar=Files.readAllBytes(system);
        if (!base.equals(WindowPlan.sha(jar))) {
            InstallerPatch.restore(jar);
            if (!base.equals(WindowPlan.sha(jar))) restoreWindow(jar,base);
        }
        String only=generate(jar,dir.resolve("only.new"));
        String win="-", both="-";
        if (Files.exists(info)) {
            String[] w=read(info);
            if (base.equals(w[0])) {
                jar=Files.readAllBytes(window);
                win=WindowPlan.sha(jar);
                if (!win.equals(w[1])) throw new IOException("Window file mismatch");
                both=generate(jar,dir.resolve("both.new"));
            }
        }
        Files.write(dir.resolve("info.new"),(base+" "+only+" "+win+" "+both+"\n").getBytes(StandardCharsets.US_ASCII));
    }
    private static String[] read(Path file) throws IOException {
        return new String(Files.readAllBytes(file),StandardCharsets.US_ASCII).trim().split(" ");
    }
    public static void main(String[] args) {
        try {
            InstallerManifest.check(args[5]);
            build(Path.of(args[0]),Path.of(args[1]),args[2],Path.of(args[3]),Path.of(args[4]));
        }
        catch (Exception e) { System.err.println("Installer: "+e.getMessage()); System.exit(1); }
    }
}

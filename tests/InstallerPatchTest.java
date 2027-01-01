package io.github.chenmwawa.vivoauxiliary;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Optional: pass a locally obtained, unmodified services.jar. No firmware is bundled. */
public final class InstallerPatchTest {
    private static void reject(byte[] bytes) {
        try { InstallerPatch.apply(bytes); throw new AssertionError("unexpected match"); }
        catch (IOException expected) {}
    }
    public static void main(String[] args) throws IOException {
        reject(new byte[128]);
        if (args.length==0) return;
        byte[] original=Files.readAllBytes(Path.of(args[0])), installed=original.clone();
        if (InstallerPatch.restore(installed)) throw new AssertionError("already patched");
        InstallerPatch.apply(installed);
        if (Arrays.equals(original,installed)) throw new AssertionError("unchanged");
        reject(installed);
        if (!InstallerPatch.restore(installed) || !Arrays.equals(original,installed)) throw new AssertionError("restore");
        byte[] window=original.clone();
        var plan=WindowDecompiler.inspect(window).plan();
        InstallerPatch.apply(installed);
        if (!plan.equals(WindowDecompiler.inspect(installed).plan()) || !Arrays.equals(installed,window))
            throw new AssertionError("VAP changed under installer policy");
        InstallerPatch.apply(window);
        InstallerPatch.apply(original);
        if (!InstallerPatch.restore(original)) throw new AssertionError();
        plan.apply(original);
        InstallerPatch.apply(original);
        if (!Arrays.equals(window,original)) throw new AssertionError("combined output");
        if (!InstallerPatch.restore(window) || !Arrays.equals(window,installed)) throw new AssertionError("window lost");
        System.out.println("PASS installer round trip, no double application, VAP stability and composition");
    }
}

package io.github.chenmwawa.vivoauxiliary;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Locate the local liboemcrypto.so files and describe them for the DRM data pack. */
final class DrmScanner {
    record Analysis(DrmPlan plan,String source) {}

    static Analysis inspect() throws IOException {
        DrmPlan plan=DrmPlan.scan();
        StringBuilder text=new StringBuilder();
        for (int i=0;i<DrmPlan.LIBS.length;i++) {
            if ("-".equals(plan.hashes()[i])) continue;
            if (text.length()>0) text.append('\n');
            text.append(DrmPlan.LIBS[i]).append(" · ").append(Files.size(Path.of(DrmPlan.LIBS[i]))).append(" B");
        }
        return new Analysis(plan,text.toString());
    }
}

package io.github.chenmwawa.vivoauxiliary;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** Only fixed commands and integer parameters cross su. File bytes travel over the pipe. */
final class Module {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final String CONTROL = "export ASH_STANDALONE=1; exec /data/adb/ksu/bin/busybox sh /data/adb/modules/vivo_auxiliary/control.sh ";

    static java.util.Map<String,String> options(String command) throws IOException {
        var values = new java.util.HashMap<String,String>();
        for (String line : call(command).split("\n")) {
            int sep = line.indexOf('=');
            if (sep > 0) values.put(line.substring(0,sep), line.substring(sep+1));
        }
        if (!values.containsKey("online")) throw new IOException("读取配置失败");
        return values;
    }
    static String call(String command) throws IOException {
        var out = new ByteArrayOutputStream();
        transfer(command, null, out);
        return out.toString(StandardCharsets.UTF_8.name()).trim();
    }
    static void transfer(String command, InputStream input, OutputStream output) throws IOException {
        Process proc = new ProcessBuilder("su", "-c", CONTROL + command).redirectError(ProcessBuilder.Redirect.to(new File("/dev/null"))).start();
        try {
            try (OutputStream sink = proc.getOutputStream()) {
                if (input != null) input.transferTo(sink);
            }
            try (InputStream source = proc.getInputStream()) { source.transferTo(output); }
            if (proc.waitFor() != 0) throw new IOException("模块操作失败");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        } finally { proc.destroy(); }
    }
}

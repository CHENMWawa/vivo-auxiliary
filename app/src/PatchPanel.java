package io.github.chenmwawa.vivoauxiliary;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import java.io.*;
import java.nio.file.Files;
import java.util.Map;

/** The two independent data packs use the same controls and document picker. */
final class PatchPanel {
    static final int WINDOW = ToolkitLink.WINDOW, DRM = ToolkitLink.DRM;
    private final MainActivity host;
    private final boolean window;
    private final String name, key;
    private final TextView status, note;
    final Button toolkit;
    final Switch enabled;
    final Button open, remove;

    PatchPanel(MainActivity host, LinearLayout parent, int request) {
        this.host = host;
        window = request == WINDOW;
        name = window ? "window" : "drm";
        key = window ? "window_capture" : "drm_disable";
        enabled = new Switch(host);
        LinearLayout body = host.dropdown(parent, window ? ToolkitLink.SCREENSHOT : ToolkitLink.MEDIA, enabled);
        status = host.subtitle(enabled);
        note = host.text("", 13, host.muted, false);
        body.addView(note);
        toolkit = host.wide(body, "打开 Auxiliary Toolkit", () -> ToolkitLink.open(host, request));
        open = host.wide(body, "导入 Toolkit 数据包", () -> host.startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip"), request));
        host.style(open, host.accent, host.onAccent);
        remove = host.wide(body, "删除补丁", () -> host.show(new AlertDialog.Builder(host)
                .setTitle(window ? "删除截屏补丁？" : "删除 DRM 补丁？")
                .setNegativeButton("取消", null).setPositiveButton("删除", (d, w) -> host.command(name + "-delete"))));
        enabled.setEnabled(false);
        remove.setVisibility(View.GONE);
    }
    void toolkit(boolean installed) { toolkit.setVisibility(installed ? View.VISIBLE : View.GONE); }
    void render(Map<String, String> data) {
        boolean ready = data.containsKey(name + "_ready");
        boolean conflict = window && data.containsKey("window_conflict");
        boolean stale = data.containsKey(name + "_stale");
        boolean on = "1".equals(data.get(key));
        host.hint(status, conflict ? "其他模块占用" : stale ? "补丁未加载" : !ready
                ? "未导入数据包" + (data.containsKey(key + "_pending") ? " · 重启后生效" : "") : host.pending(data, key));
        note.setVisibility(conflict || stale ? View.VISIBLE : View.GONE);
        note.setText(conflict ? "请先停用其他 services.jar 模块并重启" : "补丁未加载，请重新生成数据包");
        remove.setVisibility(ready ? View.VISIBLE : View.GONE);
        open.setEnabled(!conflict);
        toolkit.setEnabled(!conflict);
        enabled.setEnabled(ready && !conflict && !stale);
        host.bind(enabled, key, on && ready && !stale && !conflict, this::confirm);
    }
    private void confirm(Runnable accept) {
        host.show(new AlertDialog.Builder(host).setTitle(window ? ToolkitLink.SCREENSHOT + "？" : ToolkitLink.MEDIA + "？")
                .setMessage(window ? "此修改对全系统生效，原本受 FLAG_SECURE 保护的内容可能出现在截图或录屏中。框架不兼容可能影响启动。此项不改变 DRM 或截图通知。"
                        : "此操作会以空文件覆盖本机的 liboemcrypto.so，使 DRM 保护失效，受保护媒体可能降级或无法播放。此方式为强制替换，并非原生修复；系统不兼容可能影响启动。重启后生效。")
                .setNegativeButton("取消", null).setPositiveButton("确认开启", (d, w) -> accept.run()));
    }
    void picked(Uri uri) { picked(() -> host.getContentResolver().openInputStream(uri)); }
    void picked(Screen.Job<InputStream> source) {
        confirm(() -> {
            host.lock();
            host.hint(status, "正在应用…");
            host.async(() -> {
                try (InputStream in = source.run()) {
                    if (in == null) throw new IOException();
                    return window ? importWindow(in) : importDrm(in);
                }
            }, this::finish,
                    () -> finish(window ? "无法应用截屏数据包" : "无法应用 DRM 数据包"));
        });
    }
    private void finish(String message) {
        host.load();
        host.toast(message);
    }
    private String importWindow(InputStream in) throws IOException {
        WindowPlan plan=WindowPlan.read(in);
        byte[] bytes=Files.readAllBytes(WindowPlan.SYSTEM.toPath());
        try {
            InstallerPatch.restore(bytes);
            plan.apply(bytes);
        } catch (IOException mismatch) { return mismatch.getMessage(); }
        Module.transfer("window-put "+plan.source()+" "+plan.result(),new ByteArrayInputStream(bytes),OutputStream.nullOutputStream());
        return "已导入并启用，重启生效";
    }
    private String importDrm(InputStream in) throws IOException {
        DrmPlan plan=DrmPlan.read(in);
        try { plan.verify(); } catch (IOException mismatch) { return mismatch.getMessage(); }
        Module.transfer("drm-put "+plan.command(),null,OutputStream.nullOutputStream());
        return "已导入并启用，重启生效";
    }
}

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
    static final int WINDOW = 1, DRM = 2;
    private final MainActivity host;
    private final boolean window;
    private final String name, key;
    private final TextView status, note;
    final Switch enabled;
    final Button open, remove;

    PatchPanel(MainActivity host, LinearLayout parent, int request) {
        this.host = host;
        window = request == WINDOW;
        name = window ? "window" : "drm";
        key = window ? "window_capture" : "drm_disable";
        status = host.text("", 14, host.muted, false);
        LinearLayout body = host.dropdown(parent, window ? "窗口截图限制" : "DRM 限制", status);
        note = host.text("", 13, host.muted, false);
        body.addView(note);
        enabled = host.toggle(body, window ? "解除 FLAG_SECURE 限制" : "解除 DRM 限制");
        open = host.wide(body, "导入 Toolkit 数据包", () -> host.startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip"), request));
        host.style(open, host.accent, host.onAccent);
        remove = host.wide(body, "删除补丁", () -> host.show(new AlertDialog.Builder(host)
                .setTitle(window ? "删除窗口补丁？" : "删除 DRM 补丁？")
                .setNegativeButton("取消", null).setPositiveButton("删除", (d, w) -> host.command(name + "-delete"))));
        visible(false);
    }
    private void visible(boolean ready) {
        ((View) enabled.getParent()).setVisibility(ready ? View.VISIBLE : View.GONE);
        remove.setVisibility(ready ? View.VISIBLE : View.GONE);
    }
    void render(Map<String, String> data) {
        boolean ready = data.containsKey(name + "_ready");
        boolean conflict = window && data.containsKey("window_conflict");
        boolean stale = data.containsKey(name + "_stale");
        boolean on = "1".equals(data.get(key));
        status.setText(conflict ? "其他模块占用" : stale ? "补丁未加载" : !ready ? "未导入" : on ? "已启用" : "已停用");
        note.setVisibility(conflict || stale ? View.VISIBLE : View.GONE);
        note.setText(conflict ? "请先停用其他 services.jar 模块并重启" : "补丁未加载，请重新生成数据包");
        visible(ready);
        open.setEnabled(!conflict);
        enabled.setEnabled(!conflict && !stale);
        host.bind(enabled, key, on && ready && !stale && !conflict, this::confirm);
    }
    private void confirm(Runnable accept) {
        host.show(new AlertDialog.Builder(host).setTitle(window ? "解除窗口截图限制？" : "解除 DRM 限制？")
                .setMessage(window ? "此修改对全系统生效，原本受 FLAG_SECURE 保护的内容可能出现在截图或录屏中。框架不兼容可能影响启动。此项不改变 DRM 或截图通知。"
                        : "此操作会以空文件覆盖本机的 liboemcrypto.so，使 DRM 保护失效，受保护媒体可能降级或无法播放。此方式为强制替换，并非原生修复；系统不兼容可能影响启动。重启后生效。")
                .setNegativeButton("取消", null).setPositiveButton("确认开启", (d, w) -> accept.run()));
    }
    void picked(Uri uri) {
        confirm(() -> {
            host.lock();
            status.setText("正在应用…");
            host.async(() -> window ? importWindow(uri) : importDrm(uri), this::finish,
                    () -> finish(window ? "无法应用窗口数据包" : "无法应用 DRM 数据包"));
        });
    }
    private void finish(String message) {
        host.load();
        host.toast(message);
    }
    private String importWindow(Uri uri) throws IOException {
        WindowPlan plan;
        try (var in=host.getContentResolver().openInputStream(uri)) {
            if (in==null) throw new IOException();
            plan=WindowPlan.read(in);
        }
        byte[] bytes=Files.readAllBytes(WindowPlan.SYSTEM.toPath());
        try {
            InstallerPatch.restore(bytes);
            plan.apply(bytes);
        } catch (IOException mismatch) { return mismatch.getMessage(); }
        Module.transfer("window-put "+plan.source()+" "+plan.result(),new ByteArrayInputStream(bytes),OutputStream.nullOutputStream());
        return "已导入并启用，重启生效";
    }
    private String importDrm(Uri uri) throws IOException {
        DrmPlan plan;
        try (var in=host.getContentResolver().openInputStream(uri)) {
            if (in==null) throw new IOException();
            plan=DrmPlan.read(in);
        }
        try { plan.verify(); } catch (IOException mismatch) { return mismatch.getMessage(); }
        Module.transfer("drm-put "+plan.command(),null,OutputStream.nullOutputStream());
        return "已导入并启用，重启生效";
    }
}

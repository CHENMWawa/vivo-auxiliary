package io.github.chenmwawa.vivoauxiliary;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;
import java.util.Map;

public final class WindowActivity extends Screen {
    private TextView status;
    private LinearLayout actions;
    private Switch enabled;
    private Button open, remove;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout body=content("窗口截图限制");
        LinearLayout panel=card(body);
        status=text("",17,ink,true); panel.addView(status);
        actions=column(); panel.addView(actions);
        enabled=toggle(actions,"解除 FLAG_SECURE 限制");
        open=wide(actions,"导入 Toolkit 数据包",() -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip"),1));
        style(open,accent,onAccent);
        remove=wide(actions,"删除补丁",() -> new AlertDialog.Builder(this).setTitle("删除窗口补丁？")
                .setNegativeButton("取消",null).setPositiveButton("删除",(d,w) -> command("window-delete")).show());
        command("home");
    }
    private void busy(String text) { status.setText(text); actions.setVisibility(View.GONE); }
    private void command(String command) {
        busy(command.equals("home") ? "读取中…" : "保存中…");
        async(() -> Module.options(command), data -> {
            show(data);
            if (!command.equals("home")) toast("已保存，重启生效");
        }, () -> status.setText("无法访问模块"));
    }
    static String summary(Map<String,String> values) {
        if (values.containsKey("window_conflict")) return "其他模块占用";
        if (values.containsKey("window_stale")) return "补丁未加载";
        if (!values.containsKey("window_ready")) return "未导入";
        return "1".equals(values.get("window_capture")) ? "已启用" : "已停用";
    }
    private void show(Map<String,String> values) {
        boolean ready=values.containsKey("window_ready"), conflict=values.containsKey("window_conflict");
        boolean stale=values.containsKey("window_stale");
        status.setText(conflict ? "请先停用其他 services.jar 模块并重启" : stale ? "补丁未加载，请重新生成数据包" : summary(values));
        actions.setVisibility(View.VISIBLE);
        open.setEnabled(!conflict);
        enabled.setEnabled(!conflict && !stale);
        bind(ready && !stale && !conflict && "1".equals(values.get("window_capture")));
        ((View)enabled.getParent()).setVisibility(ready ? View.VISIBLE : View.GONE);
        remove.setVisibility(ready ? View.VISIBLE : View.GONE);
    }
    private void bind(boolean on) {
        enabled.setOnCheckedChangeListener(null);
        enabled.setChecked(on);
        enabled.setOnCheckedChangeListener((v,next) -> {
            if (!next) { command("set window_capture 0"); return; }
            bind(false);
            confirm(() -> command("set window_capture 1"));
        });
    }
    private void confirm(Runnable accept) {
        new AlertDialog.Builder(this).setTitle("解除窗口截图限制？")
                .setMessage("此修改对全系统生效，原本受 FLAG_SECURE 保护的内容可能出现在截图或录屏中。框架不兼容可能影响启动。此项不改变 DRM 或截图通知。")
                .setNegativeButton("取消",null).setPositiveButton("确认开启",(d,w) -> accept.run()).show();
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if (result==RESULT_OK) confirm(() -> install(data.getData()));
    }
    private void install(Uri uri) {
        busy("正在应用…");
        async(() -> {
            WindowPlan plan;
            try (var in=getContentResolver().openInputStream(uri)) {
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
        }, message -> { command("home"); toast(message); }, () -> { command("home"); toast("无法应用窗口数据包"); });
    }
}

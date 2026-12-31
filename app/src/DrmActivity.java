package io.github.chenmwawa.vivoauxiliary;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.Map;

public final class DrmActivity extends Screen {
    private TextView status;
    private LinearLayout actions;
    private Switch enabled;
    private Button open, remove;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout body=content("DRM 限制");
        LinearLayout panel=card(body);
        status=text("",17,ink,true); panel.addView(status);
        actions=column(); panel.addView(actions);
        enabled=toggle(actions,"解除 DRM 限制");
        open=wide(actions,"导入 Toolkit 数据包",() -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip"),1));
        style(open,accent,onAccent);
        remove=wide(actions,"删除补丁",() -> new AlertDialog.Builder(this).setTitle("删除 DRM 补丁？")
                .setNegativeButton("取消",null).setPositiveButton("删除",(d,w) -> command("drm-delete")).show());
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
        if (values.containsKey("drm_stale")) return "补丁未加载";
        if (!values.containsKey("drm_ready")) return "未导入";
        return "1".equals(values.get("drm_disable")) ? "已启用" : "已停用";
    }
    private void show(Map<String,String> values) {
        boolean ready=values.containsKey("drm_ready"), stale=values.containsKey("drm_stale");
        status.setText(stale ? "补丁未加载，请重新生成数据包" : summary(values));
        actions.setVisibility(View.VISIBLE);
        enabled.setEnabled(!stale);
        bind(ready && !stale && "1".equals(values.get("drm_disable")));
        ((View)enabled.getParent()).setVisibility(ready ? View.VISIBLE : View.GONE);
        remove.setVisibility(ready ? View.VISIBLE : View.GONE);
    }
    private void bind(boolean on) {
        enabled.setOnCheckedChangeListener(null);
        enabled.setChecked(on);
        enabled.setOnCheckedChangeListener((v,next) -> {
            if (!next) { command("set drm_disable 0"); return; }
            bind(false);
            confirm(() -> command("set drm_disable 1"));
        });
    }
    private void confirm(Runnable accept) {
        new AlertDialog.Builder(this).setTitle("解除 DRM 限制？")
                .setMessage("此操作会以空文件覆盖本机的 liboemcrypto.so，使 DRM 保护失效，受保护媒体可能降级或无法播放。此方式为强制替换，并非原生修复；系统不兼容可能影响启动。重启后生效。")
                .setNegativeButton("取消",null).setPositiveButton("确认开启",(d,w) -> accept.run()).show();
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if (result==RESULT_OK) confirm(() -> install(data.getData()));
    }
    private void install(Uri uri) {
        busy("正在应用…");
        async(() -> {
            DrmPlan plan;
            try (var in=getContentResolver().openInputStream(uri)) {
                if (in==null) throw new IOException();
                plan=DrmPlan.read(in);
            }
            try { plan.verify(); } catch (IOException mismatch) { return mismatch.getMessage(); }
            Module.transfer("drm-put "+plan.command(),null,OutputStream.nullOutputStream());
            return "已导入并启用，重启生效";
        }, message -> { command("home"); toast(message); }, () -> { command("home"); toast("无法应用 DRM 数据包"); });
    }
}

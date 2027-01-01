package io.github.chenmwawa.vivoauxiliary;

import android.app.AlertDialog;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import java.util.Map;
import java.util.function.Consumer;

/** The two settings pages share one read/save cycle. Only enabling needs confirmation. */
abstract class OptionsScreen extends Screen {
    private Button retry;
    private View[] controls;
    private int revision;
    private Map<String, String> values;
    private AlertDialog dialog;

    void options(LinearLayout panel, View... controls) {
        this.controls = controls;
        retry = wide(panel, "读取模块配置", this::load);
        retry.setVisibility(View.GONE);
    }
    @Override protected void onResume() {
        super.onResume();
        load();
    }
    @Override protected void onPause() {
        if (dialog != null) dialog.dismiss();
        super.onPause();
    }
    AlertDialog show(AlertDialog.Builder builder) {
        dialog = builder.show();
        dialog.setOnDismissListener(d -> { if (dialog == d) dialog = null; });
        return dialog;
    }
    void lock() {
        revision++;
        for (View control : controls) control.setEnabled(false);
        retry.setVisibility(View.GONE);
    }
    void load() {
        lock();
        // Returning from the picker can start a read just before the user confirms an import.
        int read = revision;
        async(() -> Module.options("home"), data -> {
            if (read == revision) loaded(data);
        }, () -> {
            if (read == revision) retry.setVisibility(View.VISIBLE);
        });
    }
    private void loaded(Map<String, String> data) {
        values = data;
        for (View control : controls) control.setEnabled(true);
        render(data);
    }
    abstract void render(Map<String, String> data);
    void bind(Switch control, String key, boolean checked, Consumer<Runnable> confirm) {
        control.setOnCheckedChangeListener(null);
        control.setChecked(checked);
        control.setOnCheckedChangeListener((button, on) -> {
            if (!on) { command("set " + key + " 0"); return; }
            bind(control, key, false, confirm);
            confirm.accept(() -> command("set " + key + " 1"));
        });
    }
    void command(String op) {
        lock();
        async(() -> Module.options(op), result -> {
            loaded(result);
            toast("已保存，重启生效");
        }, () -> {
            loaded(values);
            toast(op.equals("set installer_choice 1") ? "未能生成本机安装器补丁" : "保存失败");
        });
    }
}

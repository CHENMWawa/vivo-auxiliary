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
    private Switch[] switches;
    private Map<String, String> values;
    private AlertDialog dialog;

    void options(LinearLayout panel, Switch... switches) {
        this.switches = switches;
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
    private void lock() {
        for (Switch control : switches) control.setEnabled(false);
        retry.setVisibility(View.GONE);
    }
    private void load() {
        lock();
        async(() -> Module.options("home"), this::loaded, () -> retry.setVisibility(View.VISIBLE));
    }
    private void loaded(Map<String, String> data) {
        values = data;
        for (Switch control : switches) control.setEnabled(true);
        render(data);
    }
    abstract void render(Map<String, String> data);
    void bind(Switch control, String key, boolean checked, Consumer<Runnable> confirm) {
        control.setOnCheckedChangeListener(null);
        control.setChecked(checked);
        control.setOnCheckedChangeListener((button, on) -> {
            if (!on) { save(key, false); return; }
            bind(control, key, false, confirm);
            confirm.accept(() -> save(key, true));
        });
    }
    private void save(String key, boolean on) {
        lock();
        async(() -> Module.options("set " + key + (on ? " 1" : " 0")), result -> {
            loaded(result);
            toast("已保存，重启生效");
        }, () -> {
            loaded(values);
            toast(on && key.equals("installer_choice") ? "未能生成本机安装器补丁" : "保存失败");
        });
    }
}

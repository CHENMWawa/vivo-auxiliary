// SPDX-License-Identifier: Apache-2.0
// Native navigation adapted from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

import android.content.Intent;
import android.os.Bundle;
import android.text.util.Linkify;
import android.view.View;
import android.widget.*;
import java.util.Map;

public final class MainActivity extends Screen {
    private BackendCoordinator backend;
    private boolean about;
    private View home, aboutPage;
    private Button homeNav, aboutNav, connect;
    private TextView boot, shut, cpu, bluetooth, window;
    private Switch ota, cota, iris;
    private final Runnable observer = () -> bluetooth.setText(backend.state().state.title);

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        backend = BackendCoordinator.get(this);
        LinearLayout main = column(); home = page(pages, main);
        section(main, "个性化");
        LinearLayout media = card(main);
        boot = item(media, "开机动画", () -> animation("boot"));
        divider(media);
        shut = item(media, "关机动画", () -> animation("shut"));
        section(main, "系统增强");
        LinearLayout system = card(main);
        ota = toggle(system, "屏蔽 OTA 更新"); divider(system);
        cota = toggle(system, "屏蔽 COTA 更新"); divider(system);
        iris = toggle(system, "Iris 缓存复用"); divider(system);
        window = item(system,"窗口截图限制",() -> startActivity(new Intent(this, WindowActivity.class)));
        connect = wide(system, "读取模块配置", this::load);
        section(main, "硬件控制");
        LinearLayout hardware = card(main);
        cpu = item(hardware, "CPU 核心控制", () -> startActivity(new Intent(this, CpuActivity.class)));
        divider(hardware);
        bluetooth = item(hardware, "蓝牙低延迟", () -> startActivity(new Intent(this, BluetoothActivity.class)));
        buildAbout();
        navigate(saved != null && saved.getBoolean("about"));
        lock();
    }
    private TextView item(LinearLayout parent, String title, Runnable click) {
        LinearLayout line = row(parent, title);
        TextView value = text("—", 14, muted, false); line.addView(value);
        line.addView(text("  ›", 22, muted, false));
        line.setOnClickListener(v -> click.run());
        return value;
    }
    private void divider(LinearLayout parent) {
        View v = new View(this); v.setBackgroundColor(surface2); parent.addView(v, -1, dp(1));
    }
    private void animation(String slot) {
        startActivity(new Intent(this, AnimationActivity.class).putExtra("slot", slot));
    }
    private void buildAbout() {
        LinearLayout info = column(); aboutPage = page(pages, info);
        LinearLayout project = card(info); project.addView(text("vivo Auxiliary", 24, ink, true));
        TextView version = text(appVersion() + "  ·  ChatGPT", 14, muted, false);
        version.setPadding(0, dp(6), 0, dp(10)); project.addView(version);
        link(project, "vivo-auxiliary");
        LinearLayout credits = card(info);
        credits.addView(text("蓝牙低延迟 · TWS Latency", 16, ink, true));
        link(credits, "tws-latency");
        credits.addView(text("基于 v0.3.0 · Apache-2.0", 13, muted, false));
        TextView upstream = text("窗口功能启发 · BlassGO\nhttps://github.com/BlassGO/Android-FlagSecure-Disabler",14,ink,false);
        upstream.setPadding(0,dp(14),0,0); upstream.setLinkTextColor(accent);
        Linkify.addLinks(upstream,Linkify.WEB_URLS); credits.addView(upstream);
        LinearLayout nav = new LinearLayout(this); nav.setBackgroundColor(surface);
        nav.setPadding(dp(20),dp(4),dp(20),dp(5)); root.addView(nav);
        homeNav = action("主页", () -> navigate(false)); aboutNav = action("关于", () -> navigate(true));
        homeNav.setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.ic_home, 0, 0);
        aboutNav.setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.ic_info, 0, 0);
        for (Button b : new Button[]{homeNav,aboutNav}) {
            b.setCompoundDrawablePadding(dp(2)); b.setMinHeight(dp(58)); weighted(nav,b);
        }
    }
    private void link(LinearLayout parent, String repo) {
        TextView link = text("https://github.com/CHENMWawa/" + repo, 14, accent, false);
        link.setPadding(0,dp(6),0,dp(6)); link.setLinkTextColor(accent);
        Linkify.addLinks(link,Linkify.WEB_URLS); parent.addView(link);
    }
    private void navigate(boolean showAbout) {
        about = showAbout;
        header.setText(about ? "关于" : "vivo Auxiliary");
        home.setVisibility(about ? View.GONE : View.VISIBLE);
        aboutPage.setVisibility(about ? View.VISIBLE : View.GONE);
        pick(homeNav,!about); pick(aboutNav,about);
    }
    @Override protected void onResume() {
        super.onResume();
        backend.observe(observer); observer.run(); backend.refresh();
        load();
    }
    @Override protected void onPause() { backend.remove(observer); super.onPause(); }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("about",about); super.onSaveInstanceState(out);
    }
    private void lock() {
        ota.setEnabled(false); cota.setEnabled(false); iris.setEnabled(false);
        connect.setVisibility(View.GONE);
    }
    private void load() {
        lock();
        async(() -> Module.options("home"), this::show, () -> connect.setVisibility(View.VISIBLE));
    }
    private void show(Map<String,String> values) {
        boot.setText(animationStatus(values,"boot")); shut.setText(animationStatus(values,"shut"));
        window.setText(WindowActivity.summary(values));
        cpu.setText(count(values.get("online")) + " / " + count(values.get("present")) + " 在线");
        bind(ota,"block_ota",values,true); bind(cota,"block_cota",values,true);
        bind(iris,"iris_cache",values,values.containsKey("iris_ready"));
        iris.setText(iris.isEnabled() ? "" : "未匹配  ");
    }
    private static int count(String range) {
        int n = 0;
        for (String span : range.split(",")) {
            String[] ends = span.split("-");
            n += 1 + Integer.parseInt(ends[ends.length-1]) - Integer.parseInt(ends[0]);
        }
        return n;
    }
    private String animationStatus(Map<String,String> v, String slot) {
        if (!v.containsKey(slot + "_file")) return "系统默认";
        return "0".equals(v.get(slot + "_animation")) ? "已停用" : "自定义";
    }
    private void bind(Switch control, String key, Map<String,String> values, boolean available) {
        control.setOnCheckedChangeListener(null);
        control.setChecked(available && !"0".equals(values.get(key)));
        control.setEnabled(available);
        control.setOnCheckedChangeListener((b,checked) -> {
            lock();
            async(() -> Module.options("set " + key + (checked ? " 1" : " 0")), result -> {
                show(result); toast("已保存，重启生效");
            }, () -> { show(values); toast("保存失败"); });
        });
    }
}

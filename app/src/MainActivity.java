// SPDX-License-Identifier: Apache-2.0
// Native navigation adapted from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.CountDownTimer;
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
    private TextView boot, shut, cpu, bluetooth, window, drm;
    private Switch ota, cota, iris, installer;
    private AlertDialog confirmation;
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
        installer = toggle(system, "解除默认安装器限制"); divider(system);
        window = item(system,"窗口截图限制",() -> startActivity(new Intent(this, WindowActivity.class)));
        drm = item(system,"DRM 限制",() -> startActivity(new Intent(this, DrmActivity.class)));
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
        TextView upstream = text("窗口与 DRM 功能 · BlassGO\nhttps://github.com/BlassGO/Android-FlagSecure-Disabler",14,ink,false);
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
    @Override protected void onPause() {
        if (confirmation != null) confirmation.dismiss();
        backend.remove(observer); super.onPause();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("about",about); super.onSaveInstanceState(out);
    }
    private void lock() {
        ota.setEnabled(false); cota.setEnabled(false); iris.setEnabled(false); installer.setEnabled(false);
        connect.setVisibility(View.GONE);
    }
    private void load() {
        lock();
        async(() -> Module.options("home"), this::show, () -> connect.setVisibility(View.VISIBLE));
    }
    private void show(Map<String,String> values) {
        boot.setText(animationStatus(values,"boot")); shut.setText(animationStatus(values,"shut"));
        window.setText(WindowActivity.summary(values));
        drm.setText(DrmActivity.summary(values));
        cpu.setText(count(values.get("online")) + " / " + count(values.get("present")) + " 在线");
        bind(ota,"block_ota",values); bind(cota,"block_cota",values);
        bind(iris,"iris_cache",values);
        bind(installer,"installer_choice",values);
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
        return "1".equals(v.get(slot + "_animation")) ? "自定义" : "已停用";
    }
    private void bind(Switch control, String key, Map<String,String> values) {
        control.setOnCheckedChangeListener(null);
        boolean selected = "1".equals(values.get(key));
        control.setChecked(selected && (control != iris || values.containsKey("iris_ready")));
        if (control == installer) {
            boolean unavailable = values.containsKey("installer_stale") || values.containsKey("window_conflict");
            control.setText(selected && unavailable ? "未加载" : "");
        }
        control.setEnabled(control != installer || values.containsKey("installer_supported"));
        control.setOnCheckedChangeListener((button,checked) -> {
            if (!checked) { save(key,false,values); return; }
            bind(control,key,values);
            if (control == installer) {
                if (values.containsKey("window_conflict")) { toast("请先停用其他 services.jar 模块并重启"); return; }
                confirmInstaller(() -> save(key,true,values));
            } else confirm(control, values.containsKey("iris_ready"), () -> save(key,true,values));
        });
    }
    private void save(String key, boolean on, Map<String,String> values) {
        lock();
        async(() -> Module.options("set " + key + (on ? " 1" : " 0")), result -> {
            show(result); toast("已保存，重启生效");
        }, () -> { show(values); toast(on && key.equals("installer_choice") ? "未能生成本机安装器补丁" : "保存失败"); });
    }
    private void confirmInstaller(Runnable enable) {
        confirmation = new AlertDialog.Builder(this).setTitle("解除默认安装器限制？")
                .setMessage("请先停用 InxLocker 等安装重定向功能。重启后打开普通 APK，在系统提供的候选中选择可信安装器。文件管理和下载入口可能需要分别选择。"
                        + "\n\n此实验功能修改本机 services.jar 副本中的原厂安装器优先级例外，对所有用户生效。不接管卸载或安装会话确认。框架不兼容可能导致无法启动，可经 KernelSU 安全模式停用模块。")
                .setNegativeButton("取消",null).setPositiveButton("确认开启",(d,w) -> enable.run()).create();
        confirmation.setOnDismissListener(d -> { if (confirmation == d) confirmation = null; });
        confirmation.show();
    }
    private void confirm(Switch control, boolean irisReady, Runnable enable) {
        boolean cache = control == iris;
        String update = control == ota ? "OTA" : "COTA";
        String title = cache ? "开启 Iris 缓存复用？" : "屏蔽 " + update + " 更新？";
        String message = cache
                ? "原理与目的\n系统调节亮度时会获取 Pixelworks Iris 显示服务。此功能通过挂载本机 vivo-services.jar 的修改副本，调整 getService() 的查找顺序：已有 HIDL 服务引用时直接复用，避免反复查询 AIDL 服务。没有缓存时仍按原流程查找。"
                + "\n\n验证范围\n仅在 iQOO 9（V2171A）、OriginOS 5 / Android 15、固件 PD2171_A_15.3.19.0.W10 上观察到亮度调节时复用同一 HIDL 引用。未测量功耗或延迟收益。"
                + "\n\n风险\n方法匹配不代表设备已验证。其他机型或固件上开启可能导致亮度调节异常、系统不稳定，甚至无法开机。若无法启动，请在 KernelSU 安全模式下停用模块。"
                : "屏蔽 " + update + " 更新需要元模块支持目录替换。已在 Hybrid Mount 6.2.5 的 VFS 模式下验证。其他模式下若重启后仍未生效，请将 vivo Auxiliary 的挂载方式切换为 VFS，再次重启。";
        if (cache && !irisReady) {
            new AlertDialog.Builder(this).setTitle("当前框架未匹配 Iris 补丁")
                    .setMessage("无法生成适用于本机的补丁，未开启。\n\n" + message)
                    .setNegativeButton("关闭",null).show();
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setNegativeButton("取消",null).setPositiveButton("确定",(d,w) -> enable.run()).create();
        confirmation = dialog;
        dialog.show();
        CountDownTimer timer = cache ? countdown(dialog.getButton(AlertDialog.BUTTON_POSITIVE)) : null;
        dialog.setOnDismissListener(d -> {
            if (timer != null) timer.cancel();
            if (confirmation == dialog) confirmation = null;
        });
    }
    private CountDownTimer countdown(Button ok) {
        ok.setEnabled(false);
        ok.setText("确定（5 秒）");
        return new CountDownTimer(5000,1000) {
            @Override public void onTick(long left) { ok.setText("确定（" + (left+999)/1000 + " 秒）"); }
            @Override public void onFinish() { ok.setText("确定"); ok.setEnabled(true); }
        }.start();
    }
}

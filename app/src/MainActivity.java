// SPDX-License-Identifier: Apache-2.0
// Native navigation adapted from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

import android.app.AlertDialog;
import android.app.StatusBarManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.transition.TransitionSet;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.ByteArrayInputStream;
import java.util.Map;

public final class MainActivity extends OptionsScreen {
    private BackendCoordinator backend;
    private boolean about;
    private View home, aboutPage;
    private Button homeNav, aboutNav;
    private TextView cloud, cpu, bluetooth, moduleVersion, toolkitVersion, animation;
    private LinearLayout defaults;
    private PatchPanel window, drm;
    private Bundle expanded;
    private Switch iris, installer;
    private String boot = "开机动画", shut = "关机动画";
    private final Runnable observer = () -> bluetooth.setText(backend.state().state.title);

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        backend = BackendCoordinator.get(this);
        LinearLayout main = column();
        home = page(pages, main);
        section(main, "个性化");
        animation = item(menu(main), "设置或导出开关机动画", this::chooseAnimation);

        section(main, "系统增强");
        LinearLayout entries = menu(main);
        cpu = tileItem(entries, R.string.tile_cpu, CpuActivity.class, CpuTileService.class, R.drawable.ic_tile_cpu);
        divider(entries);
        bluetooth = tileItem(entries, R.string.tile_direct, BluetoothActivity.class, DirectTileService.class, R.drawable.ic_tile_direct);
        divider(entries);
        cloud = item(entries, "屏蔽云控", () -> open(CloudActivity.class));

        LinearLayout system = menu(main);
        expanded = saved != null && saved.containsKey("expanded") ? saved.getBundle("expanded") : new Bundle();
        iris = new Switch(this);
        LinearLayout explanation = dropdown(system, "Iris 缓存复用", iris);
        explanation.addView(text("Iris 是部分 vivo、iQOO 设备搭载的独立显示芯片。系统调节亮度时，可能会反复查询它的显示服务。\n\n开启后，系统会优先复用已有的服务连接，减少重复查询。", 14, muted, false));
        divider(system);
        installer = new Switch(this);
        defaults = dropdown(system, "解除默认安装器限制", installer);
        divider(system);
        window = new PatchPanel(this, system, PatchPanel.WINDOW);
        divider(system);
        drm = new PatchPanel(this, system, PatchPanel.DRM);
        options(system, iris, installer, window.enabled, window.open, window.remove, window.toolkit,
                drm.enabled, drm.open, drm.remove, drm.toolkit);
        buildAbout();
        navigate(saved != null && saved.getBoolean("about"));
        if (saved == null && ToolkitLink.from(this, ToolkitLink.TOOL)) receive(getIntent());
    }
    LinearLayout dropdown(LinearLayout parent, String label, Switch control) {
        LinearLayout line = setting(parent, label, control);
        TextView arrow = text("›", 22, muted, false);
        arrow.setGravity(Gravity.CENTER);
        arrow.setRotation(90);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        line.addView(arrow, 1, new LinearLayout.LayoutParams(dp(32), dp(44)));
        LinearLayout body = column();
        body.setPadding(dp(12), 0, 0, dp(12));
        parent.addView(body);
        Runnable display = () -> {
            boolean visible = expanded.getBoolean(label);
            body.setVisibility(visible ? View.VISIBLE : View.GONE);
            arrow.setScaleX(visible ? -1 : 1);
            line.setStateDescription(visible ? "已展开" : "已收起");
        };
        display.run();
        clickable(line, () -> {
            TransitionManager.beginDelayedTransition((LinearLayout) parent.getParent(),
                    new AutoTransition().setOrdering(TransitionSet.ORDERING_TOGETHER).setDuration(160));
            expanded.putBoolean(label, !expanded.getBoolean(label));
            display.run();
            if (body == defaults && body.getVisibility() == View.VISIBLE) readDefaults();
        });
        return body;
    }
    private void readDefaults() {
        async(() -> InstallerDefaults.find(getPackageManager()), this::showDefaults, () -> {
            defaults.removeAllViews();
            defaults.addView(text("无法读取默认安装器", 14, muted, false));
        });
    }
    private void showDefaults(Map<String, String> apps) {
        defaults.removeAllViews();
        if (apps.isEmpty()) {
            defaults.addView(text("未设置默认安装器。解除限制后，打开 APK 时可勾选「设为默认」。", 14, muted, false));
            return;
        }
        apps.forEach((pkg, name) -> {
            TextView current = text("默认安装器 · " + name, 14, muted, false);
            current.setPadding(0, dp(4), 0, 0);
            defaults.addView(current);
            wide(defaults, "去系统设置清除默认值", () -> {
                try { startActivity(InstallerDefaults.settings(pkg)); }
                catch (ActivityNotFoundException e) { toast("系统没有提供默认打开方式页面"); }
            });
        });
        TextView hint = text("清除后，再打开 APK 重新选择。", 13, muted, false);
        hint.setPadding(0, dp(8), 0, 0);
        defaults.addView(hint);
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (result != RESULT_OK) return;
        if (code == ToolkitLink.REQUEST) receive(data);
        if (code == PatchPanel.WINDOW) window.picked(data.getData());
        if (code == PatchPanel.DRM) drm.picked(data.getData());
    }
    private void receive(Intent intent) {
        byte[] pack = intent.getByteArrayExtra(ToolkitLink.DATA);
        int type = intent.getIntExtra(ToolkitLink.TYPE, 0);
        if (pack == null || (type != PatchPanel.WINDOW && type != PatchPanel.DRM)) return;
        PatchPanel panel = type == PatchPanel.WINDOW ? window : drm;
        panel.picked(() -> new ByteArrayInputStream(pack));
    }
    private void open(Class<?> page) { startActivity(new Intent(this, page)); }
    private TextView item(LinearLayout parent, String title, Runnable click) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(52));
        parent.addView(line);
        LinearLayout words = column();
        weighted(line, words);
        words.addView(text(title, 16, ink, false));
        TextView value = text("", 13, muted, false);
        value.setVisibility(View.GONE);
        words.addView(value);
        line.addView(text("  ›", 22, muted, false));
        clickable(line, click);
        return value;
    }
    private TextView tileItem(LinearLayout parent, int label, Class<?> page, Class<?> service, int icon) {
        String title = getString(label);
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(line);
        LinearLayout entry = new LinearLayout(this);
        entry.setMinimumHeight(dp(60));
        entry.setGravity(Gravity.CENTER_VERTICAL);
        weighted(line, entry);
        LinearLayout words = column();
        weighted(entry, words);
        words.addView(text(title, 16, ink, false));
        TextView value = text("—", 13, muted, false);
        words.addView(value);
        entry.addView(text("›  ", 22, muted, false));
        clickable(entry, () -> open(page));

        View rule = new View(this);
        rule.setBackgroundColor(surface2);
        line.addView(rule, dp(1), dp(24));
        ImageButton add = new ImageButton(this);
        add.setBackground(null);
        add.setImageResource(R.drawable.ic_add_tile);
        add.setImageTintList(ColorStateList.valueOf(accent));
        add.setContentDescription("将" + title + "添加到控制中心");
        add.setTooltipText("添加到控制中心");
        line.addView(add, dp(48), dp(48));
        clickable(add, () -> show(new AlertDialog.Builder(this).setTitle("确定添加到控制中心？")
                .setMessage(title).setNegativeButton("取消", null)
                .setPositiveButton("确定", (d, w) -> addTile(service, title, icon))));
        return value;
    }
    private void addTile(Class<?> service, String title, int icon) {
        getSystemService(StatusBarManager.class).requestAddTileService(new ComponentName(this, service), title,
                Icon.createWithResource(this, icon), getMainExecutor(), result -> {
                    if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) toast("已添加");
                    else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) toast("已在控制中心");
                    else if (result != StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED) toast("请在控制中心编辑页添加");
                });
    }
    private void chooseAnimation() {
        show(new AlertDialog.Builder(this).setTitle("设置或导出开关机动画")
                .setItems(new String[]{boot, shut}, (d, which) -> startActivity(new Intent(this, AnimationActivity.class)
                        .putExtra("slot", which == 0 ? "boot" : "shut")))
                .setNegativeButton("取消", null));
    }
    private void buildAbout() {
        LinearLayout info = column();
        aboutPage = page(pages, info);
        LinearLayout project = card(info);
        project.addView(text("vivo Auxiliary", 24, ink, true));
        TextView author = text("ChatGPT", 14, muted, false);
        author.setPadding(0, dp(4), 0, dp(12));
        project.addView(author);
        project.addView(text("管理应用　v" + appVersion(), 14, muted, false));
        moduleVersion = text("KernelSU 模块　—", 14, muted, false);
        toolkitVersion = text("", 14, muted, false);
        project.addView(moduleVersion);
        project.addView(toolkitVersion);
        link(project, "CHENMWawa/vivo-auxiliary");
        LinearLayout credits = card(info);
        credits.addView(text("蓝牙低延迟 · TWS Latency", 16, ink, true));
        link(credits, "CHENMWawa/tws-latency");
        TextView license = text("基于 v0.3.0 · Apache-2.0", 13, muted, false);
        license.setPadding(0, 0, 0, dp(12));
        credits.addView(license);
        divider(credits);
        TextView upstream = text("截屏与 DRM 功能 · BlassGO", 16, ink, true);
        upstream.setPadding(0, dp(12), 0, 0);
        credits.addView(upstream);
        link(credits, "BlassGO/Android-FlagSecure-Disabler");
        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(surface);
        nav.setPadding(dp(20), dp(4), dp(20), dp(5));
        root.addView(nav);
        homeNav = action("主页", () -> navigate(false));
        aboutNav = action("关于", () -> navigate(true));
        homeNav.setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.ic_home, 0, 0);
        aboutNav.setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.ic_info, 0, 0);
        for (Button b : new Button[]{homeNav, aboutNav}) {
            b.setCompoundDrawablePadding(dp(2));
            b.setMinHeight(dp(58));
            weighted(nav, b);
        }
    }
    private void link(LinearLayout parent, String repo) {
        TextView link = text("GitHub · " + repo.substring(repo.indexOf('/') + 1) + "  ↗", 14, accent, false);
        link.setMinHeight(dp(48));
        link.setGravity(Gravity.CENTER_VERTICAL);
        clickable(link, () -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + repo))));
        parent.addView(link);
    }
    private void navigate(boolean showAbout) {
        about = showAbout;
        header.setText(about ? "关于" : "vivo Auxiliary");
        home.setVisibility(about ? View.GONE : View.VISIBLE);
        aboutPage.setVisibility(about ? View.VISIBLE : View.GONE);
        pick(homeNav, !about);
        pick(aboutNav, about);
    }
    @Override protected void onResume() {
        super.onResume();
        if (defaults.getVisibility() == View.VISIBLE) readDefaults();
        boolean linked = ToolkitLink.installed(this, ToolkitLink.TOOL);
        window.toolkit(linked);
        drm.toolkit(linked);
        try {
            String v = getPackageManager().getPackageInfo(ToolkitLink.TOOL, 0).versionName;
            hint(toolkitVersion, "Auxiliary Toolkit　v" + v);
        } catch (PackageManager.NameNotFoundException e) { hint(toolkitVersion, ""); }
        backend.observe(observer);
    }
    @Override protected void onPause() {
        backend.remove(observer);
        super.onPause();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("about", about);
        out.putBundle("expanded", expanded);
        super.onSaveInstanceState(out);
    }
    @Override void render(Map<String, String> data) {
        boot = "开机动画 · " + animationStatus(data, "boot");
        shut = "关机动画 · " + animationStatus(data, "shut");
        hint(animation, data.containsKey("boot_animation_pending") || data.containsKey("shut_animation_pending") ? "重启后生效" : "");
        hint(cloud, CloudActivity.summary(data));
        moduleVersion.setText("KernelSU 模块　" + data.getOrDefault("module_version", "—"));
        window.render(data);
        drm.render(data);
        cpu.setText((data.containsKey("cpu_active") ? "已开启 · " : "")
                + count(data.get("online")) + " / " + count(data.get("present")) + " 在线");
        boolean ready = data.containsKey("iris_ready");
        hint(subtitle(iris), data.containsKey("iris_stale") ? "补丁未加载" : pending(data, "iris_cache"));
        bind(iris, "iris_cache", ready && "1".equals(data.get("iris_cache")), enable -> confirmIris(ready, enable));
        boolean selected = "1".equals(data.get("installer_choice"));
        boolean conflict = data.containsKey("window_conflict");
        hint(subtitle(installer), selected && (conflict || data.containsKey("installer_stale"))
                ? "补丁未加载" : pending(data, "installer_choice"));
        installer.setEnabled(data.containsKey("installer_supported"));
        bind(installer, "installer_choice", selected, enable -> {
            if (conflict) toast("请先停用其他 services.jar 模块并重启");
            else confirmInstaller(enable);
        });
    }
    private static int count(String range) {
        int n = 0;
        for (String span : range.split(",")) {
            String[] ends = span.split("-");
            n += 1 + Integer.parseInt(ends[ends.length - 1]) - Integer.parseInt(ends[0]);
        }
        return n;
    }
    private String animationStatus(Map<String, String> data, String slot) {
        String state = !data.containsKey(slot + "_file") ? "系统默认"
                : "1".equals(data.get(slot + "_animation")) ? "自定义" : "已停用";
        return data.containsKey(slot + "_animation_pending") ? state + "（重启后生效）" : state;
    }
    private void confirmInstaller(Runnable enable) {
        show(new AlertDialog.Builder(this).setTitle("解除默认安装器限制？")
                .setMessage("请先停用 InxLocker 等安装重定向功能。开启并重启后，打开普通 APK 即可选择安装器。如需记住选择，先勾选「设为默认」。"
                        + "\n\n此实验功能修改本机 services.jar 副本中的原厂安装器优先级例外，对所有用户生效。不接管卸载或安装会话确认。框架不兼容可能导致无法启动，可经 KernelSU 安全模式停用模块。")
                .setNegativeButton("取消", null).setPositiveButton("确认开启", (d, w) -> enable.run()));
    }
    private void confirmIris(boolean ready, Runnable enable) {
        if (!ready) {
            show(new AlertDialog.Builder(this).setTitle("无法开启 Iris 缓存复用")
                    .setMessage("当前系统的显示服务未匹配，无法生成本机补丁。").setNegativeButton("关闭", null));
            return;
        }
        String message = "此功能会修改系统显示服务的调用逻辑，目前仅在 iQOO 9（OriginOS 5）上验证过服务复用。"
                + "\n\n不兼容可能导致亮度调节异常、系统不稳定或无法开机。若无法启动，请通过 KernelSU 安全模式停用模块。";
        AlertDialog dialog = show(new AlertDialog.Builder(this).setTitle("开启 Iris 缓存复用？").setMessage(message)
                .setNegativeButton("取消", null).setPositiveButton("确定", (d, w) -> enable.run()));
        Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        ok.setEnabled(false);
        ok.setText("确定（5 秒）");
        new CountDownTimer(5000, 1000) {
            @Override public void onTick(long left) {
                if (!dialog.isShowing()) { cancel(); return; }
                ok.setText("确定（" + (left + 999) / 1000 + " 秒）");
            }
            @Override public void onFinish() { ok.setText("确定"); ok.setEnabled(true); }
        }.start();
    }
}

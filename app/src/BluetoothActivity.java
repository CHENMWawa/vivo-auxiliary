// SPDX-License-Identifier: Apache-2.0
// Modified from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public final class BluetoothActivity extends Screen {
    private BackendCoordinator backend;
    private TextView status, detail, automationStatus;
    private Button primary, refresh, automationEdit, automationPause;
    private ImageView indicator;
    private ProgressBar progress;
    private final Runnable observer = this::render;
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        backend = BackendCoordinator.get(this);
        LinearLayout homeContent = content("蓝牙低延迟");
        LinearLayout hero = card(homeContent);
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); hero.addView(top);
        FrameLayout glyph = new FrameLayout(this); top.addView(glyph, new LinearLayout.LayoutParams(dp(54), dp(54)));
        indicator = new ImageView(this); indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        indicator.setPadding(dp(13), dp(13), dp(13), dp(13)); glyph.addView(indicator, new FrameLayout.LayoutParams(-1, -1));
        progress = new ProgressBar(this); progress.setIndeterminateTintList(ColorStateList.valueOf(accent));
        glyph.addView(progress, new FrameLayout.LayoutParams(dp(27), dp(27), Gravity.CENTER));
        LinearLayout words = column(); words.setPadding(dp(14), 0, 0, 0);
        top.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        words.addView(text("当前状态", 12, muted, true));
        status = text("", 25, ink, true); status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); words.addView(status);
        detail = text("", 14, muted, false); detail.setPadding(0, dp(11), 0, dp(9)); hero.addView(detail);
        LinearLayout buttons = new LinearLayout(this); hero.addView(buttons);
        primary = action("检查状态", backend::primary); weighted(buttons, primary);
        refresh = action("刷新", backend::refresh);
        LinearLayout.LayoutParams ref = new LinearLayout.LayoutParams(-2, -2); ref.setMarginStart(dp(8)); buttons.addView(refresh, ref);
        style(refresh, surface2, ink);

        LinearLayout automationBox = card(homeContent);
        automationBox.addView(text("自动化", 16, ink, true));
        automationStatus = text("", 14, muted, false);
        automationStatus.setPadding(0, dp(5), 0, dp(5)); automationBox.addView(automationStatus);
        LinearLayout ruleButtons = new LinearLayout(this); automationBox.addView(ruleButtons);
        automationEdit = action("设置规则", this::editRules); weighted(ruleButtons, automationEdit);
        automationPause = action("暂停", this::toggleAutomation);
        LinearLayout.LayoutParams pause = new LinearLayout.LayoutParams(0, -2, 1);
        pause.setMarginStart(dp(8)); ruleButtons.addView(automationPause, pause);
        style(automationEdit, surface2, ink); style(automationPause, surface2, ink);

        LinearLayout tiles = card(homeContent); tiles.addView(text("控制中心", 17, ink, true));
        Button addTile = action("添加蓝牙低延迟磁贴", this::addTile);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2); tp.topMargin = dp(10);
        tiles.addView(addTile, tp); style(addTile, surface2, ink);

        render();
    }
    @Override protected void onResume() {
        super.onResume(); backend.observe(observer); backend.refresh(); render();
    }
    @Override protected void onPause() { backend.remove(observer); super.onPause(); }
    private void render() {
        int rules = rules();
        boolean paused = paused();
        automationStatus.setText(rules == 0 ? "未设置规则" : paused ? "已暂停" :
                (rules & DirectPolicy.APPS) != 0 && !DirectConfig.usageAllowed(this) ? "按应用开启需要使用情况访问权限" : "规则已设置");
        automationPause.setText(paused ? "恢复自动化" : "暂停自动化");
        automationPause.setVisibility(rules == 0 ? View.GONE : View.VISIBLE);
        automationPause.setEnabled(!backend.busy()); automationEdit.setEnabled(!backend.busy());
        BackendState.Snapshot current = backend.state();
        status.setText(current.state.title);
        detail.setText(current.detail == null ? "A2DP" : current.detail);
        boolean attention = current.state != BackendState.OFF && current.state != BackendState.UNKNOWN && !current.working() && !current.active();
        indicator.setImageResource(R.drawable.ic_tile_direct);
        indicator.setBackground(shape(current.active() ? goodBg : attention ? amberBg : surface2, 19));
        indicator.setImageTintList(ColorStateList.valueOf(current.active() ? good : attention ? amber : muted));
        indicator.setImageAlpha(current.working() ? 0 : 255);
        progress.setVisibility(current.working() ? View.VISIBLE : View.GONE);
        primary.setText(current.action == Protocol.ON ? "开启" : current.action == Protocol.OFF ? "关闭" : "检查状态");
        style(primary, accent, onAccent);
        primary.setEnabled(!backend.busy()); refresh.setEnabled(!backend.busy());
        refresh.setVisibility(current.action >= 0 ? View.VISIBLE : View.GONE);
    }
    private int rules() { return backend.prefs.getInt(Protocol.RULES, 0); }
    private boolean paused() { return backend.prefs.getBoolean(Protocol.DIRECT_PAUSED, false); }
    private String targets() { return backend.prefs.getString(Protocol.TARGETS, ""); }
    private void toggleAutomation() { backend.configure(rules(), targets(), !paused()); }
    private void editRules() {
        String[] names = {"始终开启", "指定应用在前台时开启", "低延迟意外掉落时恢复", "蓝牙音频设备成为媒体输出时开启"};
        int[] flags = {DirectPolicy.ALWAYS, DirectPolicy.APPS, DirectPolicy.REPAIR, DirectPolicy.CONNECT};
        boolean[] checked = new boolean[flags.length];
        for (int i = 0; i < flags.length; i++) checked[i] = (rules() & flags[i]) != 0;
        Runnable apply = () -> {
            int chosen = 0;
            for (int i = 0; i < flags.length; i++) if (checked[i]) chosen |= flags[i];
            if ((chosen & DirectPolicy.APPS) != 0) chooseApps(chosen);
            else backend.configure(chosen, "", rules() != 0 && paused());
        };
        new AlertDialog.Builder(this).setTitle("自动化")
                .setMultiChoiceItems(names, checked, (d, i, value) -> checked[i] = value)
                .setNegativeButton("取消", null).setPositiveButton("下一步", (d, w) -> apply.run()).show();
    }
    private void chooseApps(int rules) {
        Map<String, String> apps = new LinkedHashMap<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        var launchable = new java.util.ArrayList<>(getPackageManager().queryIntentActivities(launcher, 0));
        launchable.sort(new ResolveInfo.DisplayNameComparator(getPackageManager()));
        for (ResolveInfo item : launchable) {
            String pkg = item.activityInfo.packageName;
            if (!pkg.equals(getPackageName())) apps.putIfAbsent(pkg, item.loadLabel(getPackageManager()).toString());
        }
        Set<String> selected = new LinkedHashSet<>(Arrays.asList(targets().split("\n")));
        selected.remove("");
        for (String pkg : selected) apps.putIfAbsent(pkg, pkg);
        String[] packages = apps.keySet().toArray(new String[0]);
        String[] labels = new String[packages.length];
        boolean[] checked = new boolean[packages.length];
        for (int i = 0; i < packages.length; i++) {
            labels[i] = apps.get(packages[i]);
            checked[i] = selected.contains(packages[i]);
        }
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("选择前台应用")
                .setMultiChoiceItems(labels, checked, (d, i, value) -> {
                    if (value) selected.add(packages[i]); else selected.remove(packages[i]);
                })
                .setNegativeButton("取消", null).setPositiveButton("保存", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (selected.isEmpty()) { toast("请至少选择一个应用"); return; }
            backend.configure(rules, String.join("\n", selected), rules() != 0 && paused());
            dialog.dismiss();
            if (!DirectConfig.usageAllowed(this)) new AlertDialog.Builder(this)
                    .setMessage("请打开使用情况访问权限，以识别选中的前台应用。")
                    .setNegativeButton("稍后", null).setPositiveButton("去设置", (a, b) -> {
                        try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
                        catch (android.content.ActivityNotFoundException e) { toast("请在系统设置中授权"); }
                    }).show();
        }));
        dialog.show();
    }
    private void addTile() {
        getSystemService(StatusBarManager.class).requestAddTileService(
                new ComponentName(this, DirectTileService.class), getString(R.string.tile_direct),
                Icon.createWithResource(this, R.drawable.ic_tile_direct), getMainExecutor(), result -> {
                    if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) toast("已添加");
                    else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) toast("已在控制中心");
                    else if (result != StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED) toast("请在控制中心编辑页添加");
                });
    }
 }

package io.github.chenmwawa.vivoauxiliary;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.*;
import static io.github.chenmwawa.vivoauxiliary.CpuConfig.*;

public final class CpuActivity extends Screen {
    private CpuConfig state;
    private final Map<Integer, Switch> cores = new TreeMap<>();
    private final Map<Integer, Range> limits = new TreeMap<>();
    private LinearLayout list, frequencies, body;
    private Switch master, boot;
    private TextView result, summary;
    private Button choose, refresh, delete;
    private String name;
    private final Runnable refreshState = () -> request("cpu-info");

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        body = content("CPU 控制");
        LinearLayout settings = menu(body);
        master = toggle(settings, "CPU 控制总开关");
        summary = text("", 13, muted, false);
        summary.setPadding(0, 0, 0, dp(10)); settings.addView(summary);
        divider(settings);
        boot = toggle(settings, "开机自动应用");
        LinearLayout panel = card(body);
        choose = wide(panel, "选择方案", this::choose);
        LinearLayout actions = new LinearLayout(this); panel.addView(actions);
        weighted(actions, action("另存为", this::saveAs));
        delete = action("删除方案", this::delete); weighted(actions, delete);
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(top); weighted(top, text("选择要禁用的核心", 14, accent, true));
        refresh = action("刷新", () -> request("cpu-info")); style(refresh, bg, accent); top.addView(refresh);
        list = column(); body.addView(list);
        section(body, "频率控制");
        TextView note = text("上下限相同即请求锁频。厂商调度或温控可能改写限制，部分机型无法锁频。", 13, muted, false);
        note.setPadding(dp(6), 0, dp(6), dp(10)); body.addView(note);
        frequencies = column(); body.addView(frequencies);
        LinearLayout controls = card(body);
        wide(controls, "保存配置", () -> save(name, false));
        style(wide(controls, "保存并立即应用", () -> save(name, true)), accent, onAccent);
        wide(controls, "清空当前配置并恢复", () -> request("cpu-restore"));
        result = text("", 14, muted, false); result.setPadding(dp(8), dp(10), dp(8), 0); controls.addView(result);
    }
    @Override protected void onStart() {
        super.onStart();
        CpuTileService.onChanged = refreshState;
        refreshState.run();
    }
    @Override protected void onStop() {
        if (CpuTileService.onChanged == refreshState) CpuTileService.onChanged = null;
        super.onStop();
    }
    private void setControls(View view, boolean on) {
        view.setEnabled(on);
        if (view instanceof LinearLayout box)
            for (int i = 0; i < box.getChildCount(); i++) setControls(box.getChildAt(i), on);
    }
    private void request(String cmd) {
        // Refreshing actual limits after a tile click must not discard edits.
        boolean refreshOnly = cmd.equals("cpu-info") || cmd.equals("cpu-start") || cmd.equals("cpu-stop");
        Plan draft = state != null && refreshOnly ? selection(name) : null;
        boolean auto = boot.isChecked();
        setControls(body, false);
        message(cmd.equals("cpu-info") ? "读取中…" : "处理中…");
        async(() -> Module.call(cmd), output -> {
            setControls(body, true);
            render(output, cmd, draft, auto);
        }, () -> { message("无法访问模块"); refresh.setEnabled(true); });
    }
    private void showStatus(CpuConfig current) {
        master.setOnCheckedChangeListener(null);
        master.setChecked(current.active);
        master.setEnabled(current.active || !current.last.empty());
        master.setOnCheckedChangeListener((btn, on) -> request(on ? "cpu-start" : "cpu-stop"));
        summary.setText(current.status() + (current.paused && state.boot ? " · 开机应用已暂停" : ""));
    }
    private void message(String value) {
        result.setText(value);
        result.setVisibility(value.isEmpty() ? View.GONE : View.VISIBLE);
    }
    private void render(String output, String cmd, Plan draft, boolean auto) {
        state = new CpuConfig(output);
        showStatus(state);
        boot.setChecked(draft == null ? state.boot : auto);
        edit(draft == null ? state.editor : draft);
        String text = switch (cmd.split(" ")[0]) {
            case "cpu-save" -> "已保存配置";
            case "cpu-apply", "cpu-start" -> state.active ? "已应用配置" : "已恢复";
            case "cpu-stop" -> "已关闭并恢复";
            case "cpu-restore" -> "已清空当前配置并恢复";
            case "cpu-delete" -> "已删除方案";
            default -> "";
        };
        if (state.changed && (cmd.startsWith("cpu-apply") || cmd.equals("cpu-start"))) text = state.status();
        if (!state.failures.isEmpty()) text = String.join("、", state.failures) + " 未能应用";
        message(text);
    }
    private void choose() {
        List<String> names = new ArrayList<>();
        names.add("当前配置");
        for (Plan p : state.profiles) names.add(p.name());
        names.add("新建空白方案");
        new AlertDialog.Builder(this).setTitle("选择方案").setItems(names.toArray(new String[0]), (d, i) -> {
            edit(i == 0 ? state.editor : i == names.size() - 1 ? Plan.parse("", "", "") : state.profiles.get(i - 1));
            message("");
        }).show();
    }
    private void saveAs() {
        EditText input = new EditText(this); input.setSingleLine(); input.setHint("方案名称");
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("另存为").setView(input)
                .setNegativeButton("取消", null).setPositiveButton("保存", null).show();
        dialog.getButton(-1).setOnClickListener(v -> {
            String target = input.getText().toString().trim();
            if (target.isEmpty()) { input.setError("请输入方案名称"); return; }
            for (Plan p : state.profiles) if (p.name().equals(target)) { input.setError("方案已存在"); return; }
            dialog.dismiss(); save(target, false);
        });
    }
    private void delete() {
        new AlertDialog.Builder(this).setTitle("删除方案「" + name + "」？").setNegativeButton("取消", null)
                .setPositiveButton("删除", (d, w) -> request("cpu-delete " + encode(name))).show();
    }
    private Plan selection(String target) {
        Set<Integer> off = new TreeSet<>();
        cores.forEach((n, b) -> { if (b.isChecked()) off.add(n); });
        return new Plan(target, off, new TreeMap<>(limits));
    }
    private void save(String target, boolean apply) {
        request(selection(target).command(apply, boot.isChecked()));
    }
    private void edit(Plan plan) {
        name = plan.name();
        choose.setText((name.isEmpty() ? "当前配置" : "方案 · " + name) + "  ▾");
        delete.setVisibility(name.isEmpty() ? View.GONE : View.VISIBLE);
        list.removeAllViews(); cores.clear();
        Map<Integer, List<Core>> groups = new LinkedHashMap<>();
        for (Core c : state.cores) groups.computeIfAbsent(c.peak(), k -> new ArrayList<>()).add(c);
        for (var group : groups.entrySet()) {
            LinearLayout panel = menu(list);
            if (group.getKey() != 0) heading(panel, String.format(Locale.ROOT, "%.2f GHz", group.getKey() / 1e6));
            for (Core core : group.getValue()) {
                String label = "CPU" + core.id() + ("0".equals(core.state()) ? "  ·  离线" : "  ·  在线");
                if ("fixed".equals(core.state())) { row(panel, label); continue; }
                Switch disable = toggle(panel, label);
                disable.setChecked(plan.off().contains(core.id())); cores.put(core.id(), disable);
            }
        }
        limits.clear(); limits.putAll(plan.ranges());
        frequencies.removeAllViews();
        if (state.policies.isEmpty()) frequencies.addView(text("未读取到调频策略组", 14, muted, false));
        for (Policy p : state.policies) policy(menu(frequencies), p);
    }
    private void heading(LinearLayout panel, String title) {
        TextView label = text(title, 13, muted, true);
        label.setPadding(0, dp(8), 0, 0); panel.addView(label);
    }
    private static String mhz(int khz) {
        if (khz == 0) return "默认";
        return java.math.BigDecimal.valueOf(khz, 3).stripTrailingZeros().toPlainString() + " MHz";
    }
    private void policy(LinearLayout panel, Policy p) {
        panel.removeAllViews();
        heading(panel, "CPU " + p.cpus().replace(" ", " · "));
        if (p.low() > 0 && p.high() > 0) heading(panel, "当前限制  " + mhz(p.low()) + " – " + mhz(p.high()));
        Range range = limits.getOrDefault(p.id(), Range.DEFAULT);
        if (p.steps().length == 0) heading(panel, "未读取到可用频率");
        else {
            bound(panel, p, range, true); divider(panel); bound(panel, p, range, false);
        }
        if (!range.equals(Range.DEFAULT)) wide(panel, "恢复默认", () -> {
            limits.remove(p.id()); policy(panel, p);
        });
    }
    private void bound(LinearLayout panel, Policy p, Range r, boolean min) {
        String title = min ? "最低频率" : "最高频率";
        int selected = min ? r.min() : r.max();
        LinearLayout line = row(panel, title);
        line.addView(text(mhz(selected) + "  ›", 14, muted, false));
        clickable(line, () -> {
            String[] entries = new String[p.steps().length + 1]; entries[0] = "默认";
            int index = selected == 0 ? 0 : -1;
            for (int i = 1; i < entries.length; i++) {
                int n = p.steps()[i - 1]; entries[i] = mhz(n); if (selected == n) index = i;
            }
            new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(entries, index, (dialog, i) -> {
                int n = i == 0 ? 0 : p.steps()[i - 1];
                Range range = min ? new Range(n, r.max()) : new Range(r.min(), n);
                if (!range.valid()) { toast("最低频率不能高于最高频率"); dialog.dismiss(); return; }
                if (range.equals(Range.DEFAULT)) limits.remove(p.id()); else limits.put(p.id(), range);
                dialog.dismiss(); policy(panel, p);
            }).show();
        });
    }
}

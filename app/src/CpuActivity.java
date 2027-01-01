package io.github.chenmwawa.vivoauxiliary;

import android.os.Bundle;
import android.widget.*;
import java.util.*;

public final class CpuActivity extends Screen {
    private final Map<Integer,Switch> cores = new TreeMap<>();
    private LinearLayout list;
    private Switch boot;
    private TextView result;
    private Button save, apply, reset, refresh;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout body = content("CPU 核心控制");
        LinearLayout settings = menu(body);
        boot = toggle(settings,"开机自动应用");
        LinearLayout top = new LinearLayout(this); top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        body.addView(top); weighted(top,text("选择要禁用的核心",14,accent,true));
        refresh = action("刷新", () -> request("cpu-info")); style(refresh,bg,accent); top.addView(refresh);
        list = column(); body.addView(list);
        LinearLayout controls = card(body);
        save = wide(controls,"保存配置", () -> update("cpu-save"));
        apply = wide(controls,"保存并立即应用", () -> update("cpu-apply")); style(apply,accent,onAccent);
        reset = wide(controls,"清空配置并恢复", () -> request("cpu-restore"));
        result = text("",14,muted,false); result.setPadding(dp(8),dp(10),dp(8),0); controls.addView(result);
        request("cpu-info");
    }
    private void update(String action) {
        StringBuilder cmd = new StringBuilder(action).append(boot.isChecked() ? " 1" : " 0");
        cores.forEach((n,b) -> { if (b.isChecked()) cmd.append(' ').append(n); });
        request(cmd.toString());
    }
    private void request(String cmd) {
        buttons(false); refresh.setEnabled(false);
        result.setVisibility(android.view.View.VISIBLE);
        result.setText(cmd.equals("cpu-info") ? "读取中…" : "处理中…");
        async(() -> Module.call(cmd), output -> {
            render(output,cmd); buttons(true); refresh.setEnabled(true);
        }, () -> { result.setText("无法访问模块"); refresh.setEnabled(true); });
    }
    private void buttons(boolean on) {
        boot.setEnabled(on); save.setEnabled(on); apply.setEnabled(on); reset.setEnabled(on);
        cores.values().forEach(b -> b.setEnabled(on));
    }
    private void render(String output,String cmd) {
        list.removeAllViews(); cores.clear(); boot.setChecked(false);
        List<String> off = List.of(), failed = new ArrayList<>();
        Map<String,List<String[]>> groups = new LinkedHashMap<>();
        for (String line : output.split("\n")) {
            String[] kv = line.split("=",2);
            switch (kv[0]) {
                case "boot" -> boot.setChecked("1".equals(kv[1]));
                case "off" -> off = Arrays.asList(kv[1].split(" "));
                case "failed" -> failed.add("CPU"+kv[1]);
                case "cpu" -> {
                    String[] fields = kv[1].split(" ");
                    String speed = fields.length > 2 ? fields[2] : "";
                    groups.computeIfAbsent(speed, k -> new ArrayList<>()).add(fields);
                }
            }
        }
        for (var group : groups.entrySet()) {
            LinearLayout panel = menu(list);
            if (!group.getKey().isEmpty()) {
                TextView speed = text(String.format(Locale.ROOT, "%.2f GHz",
                        Integer.parseInt(group.getKey()) / 1e6), 13, muted, true);
                speed.setPadding(0, dp(8), 0, 0);
                panel.addView(speed);
            }
            for (String[] fields : group.getValue()) {
                String label = "CPU" + fields[0] + ("0".equals(fields[1]) ? "  ·  离线" : "  ·  在线");
                if ("fixed".equals(fields[1])) { row(panel,label); continue; }
                Switch disable = toggle(panel,label);
                disable.setChecked(off.contains(fields[0])); cores.put(Integer.valueOf(fields[0]),disable);
            }
        }
        String message = switch (cmd.split(" ")[0]) {
            case "cpu-save" -> "已保存配置";
            case "cpu-apply" -> "已应用配置";
            case "cpu-restore" -> "已清空配置并恢复";
            default -> "";
        };
        result.setText(failed.isEmpty() ? message : String.join("、",failed)+" 未切换");
        result.setVisibility(result.length() == 0 ? android.view.View.GONE : android.view.View.VISIBLE);
    }
}

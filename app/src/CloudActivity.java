package io.github.chenmwawa.vivoauxiliary;

import android.app.AlertDialog;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import java.util.Map;

public final class CloudActivity extends OptionsScreen {
    private Switch ota, cota;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout body = content("屏蔽云控");
        LinearLayout panel = menu(body);
        ota = toggle(panel, "屏蔽 OTA 更新");
        divider(panel);
        cota = toggle(panel, "屏蔽 COTA 更新");
        options(panel, ota, cota);
        TextView note = text("正在完善中", 14, muted, false);
        note.setPadding(dp(6), 0, dp(6), 0);
        body.addView(note);
    }
    static String summary(Map<String, String> data) {
        int count = ("1".equals(data.get("block_ota")) ? 1 : 0) + ("1".equals(data.get("block_cota")) ? 1 : 0);
        return count == 0 ? "未开启" : "已开启 " + count + " 项";
    }
    @Override void render(Map<String, String> data) {
        bind(ota, "block_ota", "1".equals(data.get("block_ota")), enable -> confirm("OTA", enable));
        bind(cota, "block_cota", "1".equals(data.get("block_cota")), enable -> confirm("COTA", enable));
    }
    private void confirm(String name, Runnable enable) {
        show(new AlertDialog.Builder(this).setTitle("屏蔽 " + name + " 更新？")
                .setMessage("屏蔽 " + name + " 更新需要元模块支持目录替换。已在 Hybrid Mount 6.2.5 的 VFS 模式下验证。其他模式下若重启后仍未生效，请将 vivo Auxiliary 的挂载方式切换为 VFS，再次重启。")
                .setNegativeButton("取消", null).setPositiveButton("确定", (d, w) -> enable.run()));
    }
}

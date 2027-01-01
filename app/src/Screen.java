// SPDX-License-Identifier: Apache-2.0
// Modified from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.util.function.Consumer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

abstract class Screen extends Activity {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    int bg, surface, surface2, ink, muted, accent, onAccent, selected, onSelected, good, goodBg, amber, amberBg;
    LinearLayout root;
    FrameLayout pages;
    TextView header;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        palette();
        root = column(); root.setBackgroundColor(bg);
        root.setOnApplyWindowInsetsListener((v, i) -> {
            Insets bars = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom); return i;
        });
        LinearLayout bar = new LinearLayout(this); bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(6), dp(18), dp(5)); root.addView(bar);
        if (!isTaskRoot()) {
            Button back = action("‹", this::finish); style(back, bg, ink); back.setTextSize(32);
            back.setContentDescription("返回"); bar.addView(back, new LinearLayout.LayoutParams(dp(48),dp(52)));
        }
        header = text("", 26, ink, true); header.setGravity(Gravity.CENTER_VERTICAL); header.setMinHeight(dp(55));
        header.setPadding(dp(6),0,0,0); weighted(bar, header);
        pages = new FrameLayout(this); root.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }
    LinearLayout content(String title) {
        header.setText(title); LinearLayout col = column(); page(pages, col); return col;
    }
    void section(LinearLayout parent, String title) {
        TextView name = text(title, 13, accent, true); name.setPadding(dp(6), dp(6), 0, dp(6)); parent.addView(name);
    }
    LinearLayout row(LinearLayout parent, String label) {
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(52)); weighted(row, text(label,16,ink,false)); parent.addView(row); return row;
    }
    LinearLayout menu(LinearLayout parent) {
        LinearLayout panel = card(parent);
        panel.setPadding(dp(16), dp(5), dp(16), dp(5));
        return panel;
    }
    void divider(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(surface2);
        parent.addView(line, -1, dp(1));
    }
    void clickable(View view, Runnable action) {
        view.setForeground(new RippleDrawable(ColorStateList.valueOf(0x334a79c9), null, shape(ink, 14)));
        view.setOnClickListener(v -> action.run());
    }
    Switch toggle(LinearLayout parent, String label) {
        LinearLayout row = row(parent,label); Switch value = new Switch(this); value.setContentDescription(label);
        row.addView(value); clickable(row, () -> { if (value.isEnabled()) value.performClick(); });
        return value;
    }
    Button wide(LinearLayout parent, String label, Runnable click) {
        Button button = action(label,click); style(button,surface2,ink);
        var lp = new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(8); parent.addView(button,lp); return button;
    }
    interface Job<T> { T run() throws IOException; }
    <T> void async(Job<T> work, Consumer<T> done, Runnable failure) {
        IO.execute(() -> {
            try {
                T result = work.run();
                runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) done.accept(result); });
            } catch (IOException | SecurityException error) {
                runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) failure.run(); });
            }
        });
    }
    String appVersion() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (android.content.pm.PackageManager.NameNotFoundException e) { return ""; }
    }
    void palette() {
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = night ? 0xff111319 : 0xfff7f8fe; surface = night ? 0xff1d222c : 0xffffffff; surface2 = night ? 0xff2a3141 : 0xffecf0fa;
        ink = night ? 0xffe4e8f3 : 0xff171c28; muted = night ? 0xffb8c1d5 : 0xff4e596e;
        accent = night ? 0xffadc6ff : 0xff2f5fc7; onAccent = night ? 0xff082950 : 0xffffffff;
        selected = night ? 0xff223e6e : 0xffd9e6ff; onSelected = night ? 0xffd8e6ff : 0xff1b4086;
        good = night ? 0xff8ce0b6 : 0xff096846; goodBg = night ? 0xff173d31 : 0xffd8f3e4;
        amber = night ? 0xffffc789 : 0xff814500; amberBg = night ? 0xff462d18 : 0xffffecd7;
    }
    void pick(Button b, boolean checked) {
        b.setSelected(checked); style(b, checked ? selected : surface, checked ? onSelected : muted);
        b.setCompoundDrawableTintList(ColorStateList.valueOf(checked ? onSelected : muted));
    }
    ScrollView page(FrameLayout parent, LinearLayout col) {
        col.setPadding(dp(20), dp(4), dp(20), dp(14));
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(col); parent.addView(scroll, new FrameLayout.LayoutParams(-1, -1)); return scroll;
    }
    LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout card(LinearLayout parent) {
        LinearLayout c = column(); c.setBackground(shape(surface, 24)); c.setPadding(dp(16), dp(15), dp(16), dp(15));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin = dp(8); parent.addView(c, p); return c;
    }
    TextView text(String text, int size, int color, boolean bold) {
        TextView v = new TextView(this); v.setText(text); v.setTextSize(size); v.setTextColor(color);
        v.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL)); return v;
    }
    Button action(String text, Runnable action) {
        Button b = new Button(this); b.setText(text); b.setTextSize(14); b.setAllCaps(false); b.setMinimumWidth(0); b.setMinWidth(0);
        b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48)); b.setStateListAnimator(null); b.setOnClickListener(v -> action.run()); return b;
    }
    void style(Button b, int color, int letter) {
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x334a79c9), shape(color, 26), null));
        b.setTextColor(new ColorStateList(new int[][] {new int[] {-android.R.attr.state_enabled}, new int[0]}, new int[] {muted, letter}));
        b.setPadding(dp(10), dp(4), dp(10), dp(4));
    }
    static void weighted(LinearLayout row, View child) { row.addView(child, new LinearLayout.LayoutParams(0, -2, 1)); }
    GradientDrawable shape(int color, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }
    int dp(int value) { return Math.round(getResources().getDisplayMetrics().density * value); }
}

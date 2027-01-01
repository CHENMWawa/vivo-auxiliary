package io.github.chenmwawa.vivoauxiliary;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.Locale;
import java.util.zip.ZipFile;

public final class AnimationActivity extends Screen {
    private static final int OPEN = 1, EXPORT = 2;
    private String slot, title;
    private File stored, draft;
    private Clip saved, pending;
    private boolean reboot;
    private LinearLayout preview, controls, manage;
    private ImageView image;
    private TextView info, status;
    private Switch use;
    private Button play, select, apply, cancel;
    private Player player;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        slot = getIntent().getStringExtra("slot");
        title = "boot".equals(slot) ? "开机动画" : "关机动画";
        String prefix = slot + System.nanoTime();
        stored = new File(getCacheDir(),prefix + ".zip");
        draft = new File(getCacheDir(),prefix + "-new.zip");
        LinearLayout body = content(title);
        preview = card(body);
        image = new ImageView(this); image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.addView(image,-1,dp(280));
        info = text("",14,muted,false); info.setGravity(Gravity.CENTER); info.setPadding(0,dp(10),0,0); preview.addView(info);
        play = wide(preview,"播放预览",this::play);
        LinearLayout panel = card(body);
        status = text("",17,ink,true); panel.addView(status);
        controls = column(); panel.addView(controls);
        use = toggle(controls,"使用自定义动画");
        select = wide(controls,"导入 ZIP",() -> document(OPEN)); style(select,accent,onAccent);
        apply = wide(controls,"应用动画",this::apply); style(apply,accent,onAccent);
        cancel = wide(controls,"取消导入",() -> { pending = null; draft.delete(); render(); });
        manage = column(); controls.addView(manage);
        wide(manage,"导出 ZIP",() -> document(EXPORT));
        wide(manage,"删除动画",() -> new AlertDialog.Builder(this).setTitle("删除"+title+"？")
                .setNegativeButton("取消",null).setPositiveButton("删除",(d,w) -> delete()).show());
        busy("读取中…");
        async(() -> {
            var values = Module.options("home");
            reboot = values.containsKey(slot+"_animation_pending");
            if (!values.containsKey(slot+"_file")) return null;
            try (var out = new FileOutputStream(stored)) { Module.transfer("media-read "+slot,null,out); }
            return new Clip(stored,"1".equals(values.get(slot+"_animation")));
        }, clip -> { saved = clip; render(); },
            () -> status.setText("无法读取动画"));
    }
    private void busy(String message) {
        stop(); preview.setVisibility(View.GONE); controls.setVisibility(View.GONE); status.setText(message);
    }
    private void render() {
        stop();
        Clip clip = pending != null ? pending : saved;
        boolean enabled = saved != null && saved.enabled;
        status.setText(pending != null ? "待应用" : (enabled ? "自定义动画" : "系统默认") + (reboot ? " · 重启后生效" : ""));
        preview.setVisibility(clip == null ? View.GONE : View.VISIBLE);
        image.setImageBitmap(clip == null ? null : clip.first);
        if (clip != null) {
            AnimationZip z = clip.index;
            info.setText(String.format(Locale.ROOT,"%d × %d  ·  %d FPS  ·  %d 帧  ·  %.1f MiB",
                    z.width,z.height,z.fps,z.count,z.bytes/1048576.0));
        }
        controls.setVisibility(View.VISIBLE);
        use.setOnCheckedChangeListener(null); use.setChecked(enabled);
        use.setOnCheckedChangeListener((b,on) -> change("set "+slot+"_animation "+(on ? 1 : 0),() -> saved.enabled = on));
        int showSaved = saved != null && pending == null ? View.VISIBLE : View.GONE;
        ((View)use.getParent()).setVisibility(showSaved); manage.setVisibility(showSaved);
        select.setVisibility(pending == null ? View.VISIBLE : View.GONE);
        apply.setVisibility(pending != null ? View.VISIBLE : View.GONE); cancel.setVisibility(apply.getVisibility());
    }
    private void change(String command,Runnable done) {
        busy("保存中…");
        async(() -> Module.options(command), data -> { done.run(); changed(data); }, () -> fail("保存失败"));
    }
    private void delete() {
        change("media-delete "+slot,() -> { saved = null; stored.delete(); });
    }
    private void apply() {
        busy("保存中…");
        async(() -> {
            try (var in = new FileInputStream(draft)) {
                Module.transfer("media-put "+slot+" "+pending.index.bytes,in,OutputStream.nullOutputStream());
            }
            return pending;
        }, clip -> {
            File old = stored; stored = draft; draft = old; draft.delete();
            saved = clip; pending = null;
            async(() -> Module.options("home"), this::changed, () -> fail("已保存，无法刷新状态"));
        }, () -> fail("应用失败"));
    }
    private void changed(java.util.Map<String, String> data) {
        reboot = data.containsKey(slot+"_animation_pending");
        render(); toast("已保存");
    }
    private void fail(String cause) { render(); toast(cause); }
    private void document(int request) {
        stop();
        Intent intent = new Intent(request == OPEN ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip");
        if (request == EXPORT) intent.putExtra(Intent.EXTRA_TITLE,slot+"animation.zip");
        startActivityForResult(intent,request);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (result != RESULT_OK) return;
        Uri uri = data.getData();
        if (request == OPEN) {
            busy("导入中…");
            async(() -> {
                try (var in = getContentResolver().openInputStream(uri); var out = new FileOutputStream(draft)) {
                    if (in == null) throw new IOException();
                    in.transferTo(out);
                }
                return new Clip(draft,true);
            }, clip -> { pending = clip; render(); }, () -> { draft.delete(); fail("无法读取动画 ZIP"); });
        } else if (request == EXPORT) {
            busy("导出中…");
            async(() -> {
                try (var in = new FileInputStream(stored); var out = getContentResolver().openOutputStream(uri,"wt")) {
                    if (out == null) throw new IOException();
                    return in.transferTo(out);
                }
            }, bytes -> { render(); toast("已导出"); }, () -> fail("导出失败"));
        }
    }

    private static final class Clip {
        final AnimationZip index;
        final Bitmap first;
        final File file;
        final BitmapFactory.Options options = new BitmapFactory.Options();
        boolean enabled;
        Clip(File file, boolean enabled) throws IOException {
            this.file = file;
            this.enabled = enabled;
            try (var zip = new ZipFile(file)) {
                index = new AnimationZip(zip);
                options.inSampleSize = Integer.highestOneBit(Math.max(1, Math.max(index.width, index.height) / 480));
                first = decode(zip, index.frame(0));
            }
        }
        Bitmap decode(ZipFile zip, String name) throws IOException {
            try (InputStream in = zip.getInputStream(zip.getEntry(name))) {
                Bitmap b = BitmapFactory.decodeStream(in,null,options);
                if (b == null) throw new IOException(name);
                return b;
            }
        }
    }
    // Only one decode in flight. Drop late frames instead of queuing bitmaps.
    private final class Player implements Runnable {
        final Clip clip = pending == null ? saved : pending;
        final long start = SystemClock.uptimeMillis();
        ZipFile zip;
        @Override public void run() {
            int fps = clip.index.fps;
            long tick = (SystemClock.uptimeMillis()-start)*fps/1000;
            String name = clip.index.frame(tick);
            if (name == null) { stop(); return; }
            async(() -> {
                if (zip == null) zip = new ZipFile(clip.file);
                return clip.decode(zip,name);
            }, frame -> {
                if (player != this) return;
                image.setImageBitmap(frame);
                image.postDelayed(this,Math.max(0,start+((tick+1)*1000+fps-1)/fps-SystemClock.uptimeMillis()));
            }, () -> { if (player == this) { stop(); toast("预览失败"); } });
        }
        void close() {
            image.removeCallbacks(this);
            IO.execute(() -> { if (zip != null) try { zip.close(); } catch (IOException ignored) {} });
        }
    }
    private void play() {
        if (player != null) { stop(); return; }
        play.setText("停止预览"); player = new Player(); player.run();
    }
    private void stop() {
        if (player == null) return;
        player.close(); player = null; play.setText("播放预览");
    }
    @Override protected void onPause() { stop(); super.onPause(); }
    @Override protected void onDestroy() {
        IO.execute(() -> { stored.delete(); draft.delete(); });
        super.onDestroy();
    }
}

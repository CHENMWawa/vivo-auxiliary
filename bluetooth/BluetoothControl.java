// SPDX-License-Identifier: Apache-2.0
// Modified from TWS Latency v0.3.0 BluetoothHook for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

import android.app.BroadcastOptions;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Process;
import android.os.SystemClock;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.Settings;
import android.util.Log;
import java.util.Objects;
import io.github.chenmwawa.vivoauxiliary.BackendState.Snapshot;
import io.github.chenmwawa.vivoauxiliary.VivoA2dp.Route;
import static io.github.chenmwawa.vivoauxiliary.Protocol.*;

/** All requests, device events and confirmations run on the same Handler. */
final class BluetoothControl {
    private static final Uri CONFIG_URI = Uri.parse("content://" + CONFIG_AUTHORITY);
    private final Context app;
    private final Handler worker;
    private VivoA2dp firmware;
    private final DirectPolicy policy = new DirectPolicy();
    private final Runnable probe = () -> update(false);
    private BluetoothDevice last, owner;
    private int baseline;
    private boolean closing, confirmed, repaired;
    private long deadline, stableSince, lostSince, pendingSince;
    private Snapshot previous;

    BluetoothControl(Context app, Handler worker) {
        this.app = app;
        this.worker = worker;
    }
    void register() {
        app.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                int uid = getSentFromUid();
                if (!isOrderedBroadcast() || !APP.equals(getSentFromPackage()) || uid < Process.FIRST_APPLICATION_UID
                        || !UserHandle.getUserHandleForUid(uid).equals(UserHandle.getUserHandleForUid(0))) return;
                int verb = i.getIntExtra(TOKEN, -1);
                if (verb < STATUS || verb > TOGGLE) return;
                long sent = i.getLongExtra("elapsed", 0);
                Snapshot reply = run(verb, sent);
                Bundle data = new Bundle();
                data.putString(RESULT_STATE, reply.state.name());
                data.putInt(RESULT_ACTION, reply.action);
                setResult(REPLY, reply.detail, data);
                previous = reply;
            }
        }, new IntentFilter(ACTION), SIGNATURE_PERMISSION, worker, Context.RECEIVER_EXPORTED);
        // Device/event observers are not a prerequisite for answering a direct request.
        try {
            observeChanges();
        } catch (RuntimeException e) {
            Log.w(BluetoothEntry.TAG, "Bluetooth event registration", e);
        }
        update(true);
    }
    private void observeChanges() {
        IntentFilter events = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        events.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        events.addAction(ACTIVE_ROUTE);
        events.addAction(CODEC_CHANGED);
        BroadcastReceiver changes = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { update(!CODEC_CHANGED.equals(i.getAction())); }
        };
        app.registerReceiver(changes, events, "android.permission.BLUETOOTH_PRIVILEGED", worker, Context.RECEIVER_EXPORTED);
        app.registerReceiver(changes, new IntentFilter(Intent.ACTION_USER_UNLOCKED), null, worker, Context.RECEIVER_NOT_EXPORTED);
        ContentObserver game = new ContentObserver(worker) {
            @Override public void onChange(boolean self) { update(false); }
        };
        var resolver = app.getContentResolver();
        resolver.registerContentObserver(Settings.System.getUriFor(GAME), false, game);
        resolver.registerContentObserver(Settings.System.getUriFor(MODE), false, game);
        resolver.registerContentObserver(Settings.Secure.getUriFor(MODE), false, game);
    }
    private void update(boolean reload) {
        Snapshot s = run(reload || policy.tracksApps() ? CONFIG : AUTO, SystemClock.elapsedRealtime());
        if (previous != null && previous.state == s.state && previous.action == s.action
                && Objects.equals(previous.detail, s.detail)) return;
        previous = s;
        try {
            Bundle options = BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle();
            app.sendBroadcast(new Intent(CHANGED).setPackage(APP), null, options);
        } catch (RuntimeException e) {
            Log.w(BluetoothEntry.TAG, "State notification", e);
        }
    }
    private static final int AUTO = -1;
    private Snapshot run(int verb, long sent) {
        try {
            if (!app.getSystemService(UserManager.class).isUserUnlocked())
                return new Snapshot(BackendState.BLOCKED, "等待用户解锁");
            if (firmware == null) firmware = new VivoA2dp(app.getClassLoader());
            return apply(verb, sent);
        } catch (ClassNotFoundException | NoSuchFieldException | NoSuchMethodException | IllegalAccessException | LinkageError e) {
            Log.e(BluetoothEntry.TAG, "A2DP interface", e);
            return new Snapshot(BackendState.BLOCKED, "未识别到 vivo 蓝牙接口");
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.e(BluetoothEntry.TAG, "A2DP request", e);
            return new Snapshot(BackendState.FAILED, "蓝牙接口未返回结果", owner == null ? -1 : OFF);
        } finally {
            worker.removeCallbacks(probe);
            if (DirectPolicy.shouldProbe(SystemClock.elapsedRealtime(), owner != null, confirmed, deadline,
                    pendingSince, lostSince != 0)) worker.postDelayed(probe, 500);
            else if (last != null && policy.watches()) worker.postDelayed(probe, 3000);
        }
    }
    private Bundle config(String method) {
        return app.getContentResolver().call(CONFIG_URI, method, null, null);
    }
    private Snapshot apply(int verb, long sent) throws ReflectiveOperationException {
        if (verb == CONFIG) {
            Bundle data = config("read");
            if (data == null) return new Snapshot(BackendState.FAILED, "未读取到自动化设置");
            policy.configure(data.getInt(RULES));
            policy.pause(data.getBoolean(DIRECT_PAUSED));
            policy.foreground(data.getBoolean(MATCH));
        }
        Route route = firmware.read();
        long now = SystemClock.elapsedRealtime();
        observe(route, now);
        Snapshot state = describe(route, now);
        if (verb == STATUS || state.action < 0 || state.state == BackendState.PENDING) return state;
        boolean manual = verb != CONFIG && verb != AUTO;
        if (!manual) {
            if (owner == null && policy.mayEnter()) verb = ON;
            else if (owner != null && !closing && !policy.wants()) verb = OFF;
            // Re-entering on SBC can erase vivo's saved non-SBC codec for this device.
            else if (confirmed && !route.enabled() && !repaired && policy.mayRepair()
                    && route.codec() == baseline) verb = ON;
            else return state;
        } else {
            if (verb == TOGGLE) verb = state.action;
            if (verb != state.action) return state;
        }
        if (route.pending()) return state;
        if (SystemClock.elapsedRealtime() - sent > 5000) return new Snapshot(BackendState.FAILED, "请求已过期", state.action);
        if (verb == OFF && !route.bitpool() && route.codec() == baseline) {
            release();
            state = describe(route, now);
        } else {
            if (!firmware.switchCodec(route, verb == OFF))
                return new Snapshot(BackendState.BUSY, "媒体输出正在切换");
            if (owner == null) {
                owner = route.device();
                baseline = route.codec();
            } else if (verb == ON) repaired = true;
            if (verb == ON) policy.entered();
            closing = verb == OFF;
            confirmed = false;
            stableSince = 0;
            deadline = now + DirectPolicy.SWITCH_TIMEOUT;
            state = DirectPolicy.transition(closing, false, route.label());
        }
        if (manual) {
            if (verb == OFF) policy.manualOff(); else policy.manualOn();
            config(verb == OFF ? "pause" : "resume");
        }
        return state;
    }
    private void observe(Route route, long now) throws ReflectiveOperationException {
        if (!route.pending()) pendingSince = 0;
        else if (pendingSince == 0) pendingSince = now;
        if (owner != null) {
            boolean same = owner.equals(route.device());
            boolean clear = !route.pending() && !route.bitpool();
            if (!same && clear && firmware.released(route.service(), owner, baseline)) {
                if (lostSince == 0) lostSince = now;
                if (now - lostSince >= 2000) {
                    release();
                    policy.forgetManual();
                    policy.routeChanged();
                }
            } else lostSince = 0;
            if (same && closing && clear && route.codec() == baseline) release();
            else if (same && !closing && route.enabled()) {
                confirmed = true;
                if (stableSince == 0) stableSince = now;
                if (now - stableSince >= 15000) repaired = false;
            } else stableSince = 0;
        }
        if (route.device() != null && !route.device().equals(last)) policy.routeChanged();
        last = route.device();
    }
    private void release() {
        owner = null;
        closing = confirmed = repaired = false;
        lostSince = stableSince = 0;
    }
    private Snapshot describe(Route r, long now) {
        if (owner != null && !owner.equals(r.device())) return new Snapshot(BackendState.NO_ROUTE, "原媒体输出已离开");
        if (r.device() == null) return new Snapshot(BackendState.NO_ROUTE, "请选择蓝牙音频设备作为媒体输出");
        if (r.impl() == null) return new Snapshot(BackendState.BUSY, "A2DP 未就绪");
        var resolver = app.getContentResolver();
        if (!blank(Settings.System.getString(resolver, GAME)) || !inactiveMode(Settings.System.getString(resolver, MODE))
                || !inactiveMode(Settings.Secure.getString(resolver, MODE)))
            return new Snapshot(BackendState.BLOCKED, "系统游戏模式正在使用蓝牙");
        if (r.pending() && now - pendingSince >= DirectPolicy.SWITCH_TIMEOUT)
            return new Snapshot(BackendState.FAILED, "系统蓝牙切换未结束");
        if (owner != null && !confirmed) return DirectPolicy.transition(closing, now >= deadline, r.label());
        if (r.pending()) return new Snapshot(BackendState.BUSY, "蓝牙正在切换编码");
        if (r.codec() < 0) return new Snapshot(BackendState.BUSY, "编码未就绪");
        if (owner != null) return r.enabled() ? new Snapshot(BackendState.ON, r.label(), OFF)
                : new Snapshot(BackendState.CLEANUP, "低延迟已掉落", OFF);
        if (r.bitpool()) return new Snapshot(BackendState.EXTERNAL, r.label());
        return new Snapshot(BackendState.OFF, r.label(), ON);
    }
}

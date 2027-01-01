// SPDX-License-Identifier: Apache-2.0
// Single-backend rewrite of TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

import android.app.BroadcastOptions;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.LinkedHashSet;
import static io.github.chenmwawa.vivoauxiliary.BackendState.*;
import static io.github.chenmwawa.vivoauxiliary.Protocol.*;

/** Activity and tile share one request. Only Bluetooth polls the codec. */
final class BackendCoordinator {
    private static BackendCoordinator instance;
    private final Context app;
    private final BluetoothAdapter adapter;
    final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LinkedHashSet<Runnable> listeners = new LinkedHashSet<>();
    private final Runnable check = this::refresh;
    private Snapshot current = new Snapshot(UNKNOWN, null);
    private Reply request;
    private boolean toggleAfterRead;

    static BackendCoordinator get(Context context) {
        if (instance == null) instance = new BackendCoordinator(context.getApplicationContext());
        return instance;
    }
    private BackendCoordinator(Context context) {
        app = context;
        adapter = app.getSystemService(BluetoothManager.class).getAdapter();
        prefs = app.getSharedPreferences("bluetooth", Context.MODE_PRIVATE);
        IntentFilter events = new IntentFilter(CHANGED);
        events.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        app.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (CHANGED.equals(i.getAction()) && !BLUETOOTH.equals(getSentFromPackage())) return;
                if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(i.getAction()) && radioOff()) return;
                if (!listeners.isEmpty()) {
                    main.removeCallbacks(check);
                    main.postDelayed(check, 150);
                }
            }
        }, events, "android.permission.BLUETOOTH_PRIVILEGED", main, Context.RECEIVER_EXPORTED);
    }
    void observe(Runnable observer) {
        listeners.add(observer);
        if (request == null) send(STATUS);
        else observer.run();
    }
    void remove(Runnable observer) { listeners.remove(observer); }
    private void publish(Snapshot snapshot) {
        current = snapshot;
        listeners.forEach(Runnable::run);
    }
    Snapshot state() { return current; }
    boolean busy() { return request != null || current.state == PENDING; }
    void refresh() { if (request == null) send(STATUS); }
    void primary() { if (!busy()) send(current.action < 0 ? STATUS : current.action); }
    void toggle() {
        if (request != null && request.verb == STATUS) toggleAfterRead = true;
        else if (!busy()) send(TOGGLE);
    }
    void configure(int flags, String targets, boolean paused) {
        prefs.edit().putInt(RULES, flags).putString(TARGETS, targets).putBoolean(DIRECT_PAUSED, paused).apply();
        send(CONFIG);
    }
    // A disabled adapter may have no Bluetooth process. Discard replies from the old session.
    private boolean radioOff() {
        if (adapter != null && adapter.isEnabled()) return false;
        main.removeCallbacks(check);
        if (request != null) main.removeCallbacks(request);
        request = null;
        toggleAfterRead = false;
        publish(new Snapshot(DISABLED, "开启系统蓝牙后可切换低延迟"));
        return true;
    }
    private void send(int verb) {
        if (radioOff()) return;
        main.removeCallbacks(check);
        request = new Reply(verb);
        if (verb != STATUS || current.state == UNKNOWN || current.state == DISABLED)
            publish(new Snapshot(verb == STATUS ? READING : WORKING, null));
        else publish(current);
        Intent intent = new Intent(ACTION).setPackage(BLUETOOTH)
                .putExtra(TOKEN, verb)
                .putExtra("elapsed", SystemClock.elapsedRealtime());
        Bundle options = BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle();
        main.postDelayed(request, 6500);
        try {
            app.sendOrderedBroadcast(intent, null, options, request, main, 0, null, null);
        } catch (SecurityException e) {
            request.finish(new Snapshot(BLOCKED, "系统拒绝向蓝牙进程发送请求"));
        }
    }
    private final class Reply extends BroadcastReceiver implements Runnable {
        final int verb;
        Reply(int verb) { this.verb = verb; }
        public void run() { finish(new Snapshot(OFFLINE, "等待蓝牙进程回复超时")); }
        @Override public void onReceive(Context context, Intent intent) {
            Bundle result = getResultExtras(false);
            if (getResultCode() != REPLY || result == null) {
                finish(new Snapshot(OFFLINE, "未收到模块回执，请检查 Zygisk 是否已启用"));
                return;
            }
            BackendState state;
            try { state = BackendState.valueOf(result.getString(RESULT_STATE, "")); }
            catch (IllegalArgumentException e) {
                finish(new Snapshot(FAILED, "无法识别蓝牙模块回执"));
                return;
            }
            finish(new Snapshot(state, getResultData(), result.getInt(RESULT_ACTION, -1)));
        }
        private void finish(Snapshot snapshot) {
            if (request != this || radioOff()) return;
            main.removeCallbacks(this);
            request = null;
            if (toggleAfterRead) {
                toggleAfterRead = false;
                if (snapshot.action >= 0 && snapshot.state != PENDING) { send(TOGGLE); return; }
            }
            publish(snapshot);
            if (snapshot.state == PENDING) main.postDelayed(check, DirectPolicy.SWITCH_TIMEOUT + 250);
        }
    }
}

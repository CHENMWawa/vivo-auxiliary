// SPDX-License-Identifier: Apache-2.0
// Modified from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

/** Bluetooth-process policy. Route identities and the foreground signal are deliberately not persisted. */
final class DirectPolicy {
    static final int ALWAYS = 1, APPS = 2, REPAIR = 4, CONNECT = 8;
    static final long SWITCH_TIMEOUT = 4_000;
    private int rules;
    private boolean suppressed, manual, target, entryUsed;

    void configure(int next) {
        if (next == rules) return;
        rules = next;
        entryUsed = false;
        if ((rules & APPS) == 0) foreground(false);
    }
    void foreground(boolean matches) {
        matches &= (rules & APPS) != 0;
        if (matches && !target) entryUsed = false;
        target = matches;
    }
    void routeChanged() { entryUsed = false; }
    void pause(boolean paused) {
        if (suppressed && !paused) entryUsed = false;
        if (paused) manual = false;
        suppressed = paused;
    }
    boolean tracksApps() { return !suppressed && (rules & APPS) != 0; }
    boolean watches() { return tracksApps() || mayRepair(); }
    void manualOn() { manual = true; suppressed = false; }
    void manualOff() { manual = false; suppressed = true; }
    void forgetManual() { manual = false; }
    boolean wants() { return !suppressed && (manual || automatic()); }
    boolean mayEnter() { return !suppressed && !entryUsed && automatic(); }
    void entered() { entryUsed = true; }
    boolean mayRepair() { return wants() && (rules & (REPAIR | ALWAYS)) != 0; }
    private boolean automatic() { return (rules & (ALWAYS | CONNECT)) != 0 || target; }

    static boolean inFlight(boolean confirmed, long now, long deadline) {
        return !confirmed && now < deadline;
    }
    static boolean shouldProbe(long now, boolean owned, boolean confirmed, long deadline, long pendingSince, boolean routeLost) {
        return (owned && inFlight(confirmed, now, deadline))
                || (pendingSince != 0 && now - pendingSince < SWITCH_TIMEOUT) || routeLost;
    }

    static BackendState.Snapshot transition(boolean closing, boolean expired, String codec) {
        return expired ? new BackendState.Snapshot(BackendState.FAILED,
                closing ? "未确认原编码已恢复，可重试关闭" : "未确认低延迟已开启，可尝试关闭", Protocol.OFF)
                : new BackendState.Snapshot(BackendState.PENDING,
                closing ? "正在恢复编码" : codec, Protocol.OFF);
    }
}

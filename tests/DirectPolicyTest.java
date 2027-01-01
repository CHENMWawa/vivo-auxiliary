// SPDX-License-Identifier: Apache-2.0
// Modified from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

public final class DirectPolicyTest {
    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
    public static void main(String[] args) {
        DirectPolicy p = new DirectPolicy();
        require(!p.wants() && !p.mayEnter(), "opt in only");
        p.configure(DirectPolicy.CONNECT, false, false);
        require(p.mayEnter() && !p.mayRepair(), "connection starts once, without restoring lost flags");
        require(!p.watches(), "connect alone needs no polling");
        p.entered();
        p.configure(DirectPolicy.CONNECT, false, false);
        require(!p.mayEnter(), "an unchanged configuration must not repeat an attempt");
        p.routeChanged();
        require(p.mayEnter(), "new output can start");
        p.configure(DirectPolicy.ALWAYS, false, false);
        require(p.mayEnter() && p.mayRepair(), "always-on both enters and restores");
        require(p.watches(), "always monitors the active output");
        p.manualOff();
        require(!p.watches(), "no automation polling after manual off");
        p.routeChanged();
        int combined = DirectPolicy.ALWAYS | DirectPolicy.APPS;
        p.configure(combined, true, true);
        require(!p.mayEnter() && !p.mayRepair() && !p.wants(), "manual off wins even after a new route or foreground match");
        p.configure(combined, false, true);
        require(p.mayEnter(), "explicit resume");

        p = new DirectPolicy();
        int apps = DirectPolicy.APPS | DirectPolicy.REPAIR;
        p.configure(apps, false, false);
        require(!p.mayEnter() && !p.mayRepair(), "repair alone cannot start an inactive request");
        p.configure(apps, false, true);
        require(p.mayEnter() && p.mayRepair(), "matching app enables and can recover");
        p.entered();
        p.configure(apps, false, true);
        require(!p.mayEnter(), "same foreground app does not re-enter");
        p.configure(apps, false, false);
        require(!p.wants(), "leaving target restores original mode");
        p.configure(apps, false, true);
        require(p.mayEnter(), "returning to a target app starts a new session");
        p.manualOn();
        p.configure(apps, false, false);
        require(p.wants() && p.mayRepair() && !p.mayEnter(), "manual on can be repaired when app leaves");
        p.forgetManual();
        require(!p.wants(), "a disconnected manual device does not enable another device");
        p.configure(combined, false, false);
        require(p.wants(), "other matching automation rule wins over app exit");
        for (boolean closing : new boolean[] {false, true}) {
            var inFlight = DirectPolicy.transition(closing, false, "SBC");
            var expired = DirectPolicy.transition(closing, true, "SBC");
            require(inFlight.state == BackendState.PENDING && expired.state == BackendState.FAILED
                    && expired.action == Protocol.OFF && !expired.active(), "timeout ends pending without losing recovery action");
        }
        long deadline = 100 + DirectPolicy.SWITCH_TIMEOUT;
        require(DirectPolicy.inFlight(false, deadline - 1, deadline), "do not duplicate an unconfirmed write before the deadline");
        require(!DirectPolicy.inFlight(true, deadline - 1, deadline), "a confirmed write is no longer in flight");
        require(!DirectPolicy.inFlight(false, deadline, deadline), "deadline is inclusive");
        require(DirectPolicy.shouldProbe(deadline - 1, false, false, 0, 100, false), "also watch an unowned firmware pending flag");
        require(!DirectPolicy.shouldProbe(deadline, false, false, 0, 100, false), "stuck firmware flag does not cause unbounded fast polling");
        require(DirectPolicy.shouldProbe(deadline, true, true, 0, 0, true), "verify lost-route cleanup after a debounce");
        System.out.println("PASS: opt-in, one-shot connection, always-on, foreground leave, repair, manual override, bounded switch and firmware pending");
    }
}

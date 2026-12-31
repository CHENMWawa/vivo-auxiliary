// SPDX-License-Identifier: Apache-2.0
// Modified from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.Process;
import android.os.UserHandle;
import java.util.Arrays;

/** Narrow Bluetooth-process port: flags and foreground match, never the app list or device data. */
public final class DirectConfig extends ContentProvider {
    private long usageCursor;
    private String lastResumed, lastActivity;

    @Override public boolean onCreate() { return true; }
    @Override public Bundle call(String method, String arg, Bundle in) {
        Context c = getContext();
        int caller = Binder.getCallingUid();
        try {
            if (!Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0))
                    || caller != c.getPackageManager().getPackageUid(Protocol.BLUETOOTH, 0))
                throw new SecurityException("Bluetooth process required");
        } catch (android.content.pm.PackageManager.NameNotFoundException e) { throw new SecurityException("Bluetooth unavailable"); }
        long identity = Binder.clearCallingIdentity();
        try {
            Bundle result = new Bundle();
            SharedPreferences prefs = c.getSharedPreferences("bluetooth", Context.MODE_PRIVATE);
            switch (method) {
                case "read":
                    int rules = prefs.getInt(Protocol.RULES, 0);
                    boolean paused = prefs.getBoolean(Protocol.DIRECT_PAUSED, false);
                    result.putInt(Protocol.RULES, rules);
                    result.putBoolean(Protocol.DIRECT_PAUSED, paused);
                    result.putBoolean(Protocol.MATCH, !paused && (rules & DirectPolicy.APPS) != 0
                            && matches(c, prefs.getString(Protocol.TARGETS, "")));
                    break;
                case "resume":
                case "pause":
                    prefs.edit().putBoolean(Protocol.DIRECT_PAUSED, "pause".equals(method)).apply();
                    break;
                default: throw new IllegalArgumentException(method);
            }
            return result;
        } finally { Binder.restoreCallingIdentity(identity); }
    }
    private boolean matches(Context c, String targets) {
        if (targets.isEmpty() || !usageAllowed(c)) { usageCursor = 0; lastResumed = lastActivity = null; return false; }
        if (!c.getSystemService(PowerManager.class).isInteractive()
                || c.getSystemService(KeyguardManager.class).isKeyguardLocked()) return false;
        long now = System.currentTimeMillis();
        if (usageCursor == 0 || usageCursor > now || now - usageCursor > 86_400_000) {
            usageCursor = now - 86_400_000;
            lastResumed = lastActivity = null;
        }
        UsageEvents events = c.getSystemService(UsageStatsManager.class).queryEvents(usageCursor, now);
        if (events == null) return false;
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.hasNextEvent() && events.getNextEvent(event)) {
            int type = event.getEventType();
            if (type == UsageEvents.Event.ACTIVITY_RESUMED) {
                lastResumed = event.getPackageName();
                lastActivity = event.getClassName();
            } else if ((type == UsageEvents.Event.ACTIVITY_PAUSED || type == UsageEvents.Event.ACTIVITY_STOPPED)
                    && lastResumed != null && lastResumed.equals(event.getPackageName())
                    && java.util.Objects.equals(lastActivity, event.getClassName())) lastResumed = lastActivity = null;
            else if (type == UsageEvents.Event.DEVICE_SHUTDOWN || type == UsageEvents.Event.DEVICE_STARTUP)
                lastResumed = lastActivity = null;
        }
        // Overlap slightly to include events that were still being delivered at the last query.
        usageCursor = Math.max(usageCursor, now - 1_000);
        return lastResumed != null && Arrays.asList(targets.split("\n")).contains(lastResumed);
    }
    static boolean usageAllowed(Context c) {
        return c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }
    @Override public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}

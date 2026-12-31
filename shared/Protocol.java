// SPDX-License-Identifier: Apache-2.0
// Modified from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

final class Protocol {
    static final String APP = "io.github.chenmwawa.vivoauxiliary";
    static final String BLUETOOTH = "com.android.bluetooth";
    static final String ACTION = APP + ".BLUETOOTH";
    static final String CHANGED = APP + ".DIRECT_CHANGED";
    static final String ACTIVE_ROUTE = "android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED";
    static final String CODEC_CHANGED = "android.bluetooth.a2dp.profile.action.CODEC_CONFIG_CHANGED";
    static final String CONFIG_AUTHORITY = APP + ".directconfig";
    static final String RULES = "direct_rules", TARGETS = "direct_targets", MATCH = "matches";
    static final String DIRECT_PAUSED = "direct_paused";
    static final String SIGNATURE_PERMISSION = APP + ".permission.DIRECT";
    static final String TOKEN = "verb", RESULT_STATE = "state", RESULT_ACTION = "action";
    static final int STATUS = 0, ON = 1, OFF = 2, CONFIG = 3, TOGGLE = 4, REPLY = 8231;
    static final String MODE = "is_game_mode", GAME = "current_game_package";
    static boolean blank(String value) { return value == null || value.isEmpty(); }
    static boolean inactiveMode(String value) { return blank(value) || "0".equals(value); }
    private Protocol() {}
}

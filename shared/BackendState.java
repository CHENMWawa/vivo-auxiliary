// SPDX-License-Identifier: Apache-2.0
// Modified from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

/** State shared by the UI, tile and Bluetooth process. Never infer state from display text. */
enum BackendState {
    UNKNOWN("状态未知"), READING("读取中"), WORKING("切换中"),
    OFF("已关闭"), ON("已开启"), PENDING("等待蓝牙切换"),
    CLEANUP("待恢复"), EXTERNAL("其他入口已开启"), BUSY("蓝牙忙"),
    NO_ROUTE("无蓝牙媒体输出"), BLOCKED("暂不可切换"),
    DISABLED("蓝牙未开启"), OFFLINE("蓝牙服务未应答"),
    FAILED("操作未确认");

    final String title;
    BackendState(String title) { this.title = title; }

    static final class Snapshot {
        final BackendState state;
        final String detail;
        final int action;
        Snapshot(BackendState state, String detail) { this(state, detail, -1); }
        Snapshot(BackendState state, String detail, int action) {
            this.state = state; this.detail = detail; this.action = action;
        }
        boolean active() { return state == ON; }
        boolean working() { return state == READING || state == WORKING || state == PENDING; }
    }
}

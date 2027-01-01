// SPDX-License-Identifier: Apache-2.0
// Firmware calls adapted from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

import android.bluetooth.BluetoothCodecStatus;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Resolve public vendor members with the actual Bluetooth application's class loader. */
final class VivoA2dp {
    private final Method manager, service, active, status, connection, enter, exit, property;
    private final Field latency, pending;

    VivoA2dp(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> game = loader.loadClass("com.android.bluetooth.vivo.GameModeManager");
        Class<?> a2dp = loader.loadClass("com.android.bluetooth.a2dp.A2dpService");
        manager = game.getMethod("getInstance");
        latency = game.getField("mSbcLL");
        Class<?> sbc = latency.getType(); // SbcLowLatancy on OriginOS 5
        pending = sbc.getField("is_codec_pending");
        enter = sbc.getMethod("getIntoCodecChange", BluetoothDevice.class);
        exit = sbc.getMethod("getOutCodecChange", BluetoothDevice.class);
        service = a2dp.getMethod("getA2dpService");
        active = a2dp.getMethod("getActiveDevice");
        status = a2dp.getMethod("getCodecStatus", BluetoothDevice.class);
        connection = a2dp.getMethod("getConnectionState", BluetoothDevice.class);
        property = Class.forName("android.os.SystemProperties").getMethod("getBoolean", String.class, boolean.class);
    }

    record Route(Object service, Object impl, BluetoothDevice device, int codec, boolean pending, boolean bitpool) {
        boolean enabled() { return !pending && bitpool && codec == 0; }
        String label() {
            return "A2DP · " + switch (codec) {
                case -1 -> "编码未就绪";
                case 0 -> "SBC";
                case 1 -> "AAC";
                case 2 -> "aptX";
                case 3 -> "aptX HD";
                case 4 -> "LDAC";
                default -> "类型 " + codec;
            };
        }
    }
    Route read() throws ReflectiveOperationException {
        Object svc = service.invoke(null);
        BluetoothDevice device = svc == null ? null : (BluetoothDevice) active.invoke(svc);
        Object mgr = device == null ? null : manager.invoke(null);
        Object impl = mgr == null ? null : latency.get(mgr);
        return new Route(svc, impl, device, codec(svc, device), impl != null && pending.getBoolean(impl),
                (boolean) property.invoke(null, "persist.bluetooth.enablebitpool", false));
    }
    private int codec(Object svc, BluetoothDevice device) throws ReflectiveOperationException {
        BluetoothCodecStatus value = device == null ? null : (BluetoothCodecStatus) status.invoke(svc, device);
        var config = value == null ? null : value.getCodecConfig();
        return config == null ? -1 : config.getCodecType();
    }
    boolean released(Object svc, BluetoothDevice original, int baseline) throws ReflectiveOperationException {
        return svc == null || (int) connection.invoke(svc, original) == BluetoothProfile.STATE_DISCONNECTED
                || codec(svc, original) == baseline;
    }
    boolean switchCodec(Route route, boolean closing) throws ReflectiveOperationException {
        if (!route.device().equals(active.invoke(route.service())) || pending.getBoolean(route.impl())) return false;
        (closing ? exit : enter).invoke(route.impl(), route.device());
        return true;
    }
}

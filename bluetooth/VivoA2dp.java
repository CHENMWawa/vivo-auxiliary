// SPDX-License-Identifier: Apache-2.0
// Firmware calls adapted from TWS Latency v0.3.0 for vivo Auxiliary.
package io.github.chenmwawa.vivoauxiliary;

import android.bluetooth.BluetoothCodecStatus;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Resolve vendor APIs inside the Bluetooth app, not against the manager's SDK stubs. */
final class VivoA2dp {
    private final Method manager, service, active, status, connection, property;
    private final Field latency;
    private CodecSwitch codecSwitch;

    VivoA2dp(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> game = loader.loadClass("com.android.bluetooth.vivo.GameModeManager");
        Class<?> a2dp = loader.loadClass("com.android.bluetooth.a2dp.A2dpService");
        manager = VendorMembers.method(game, "getInstance");
        latency = VendorMembers.field(game, "mSbcLL");
        service = VendorMembers.method(a2dp, "getA2dpService");
        active = VendorMembers.method(a2dp, "getActiveDevice");
        status = VendorMembers.method(a2dp, "getCodecStatus", BluetoothDevice.class);
        Method state;
        try { state = VendorMembers.method(a2dp, "getConnectionState", BluetoothDevice.class); }
        catch (NoSuchMethodException missing) { state = null; }
        connection = state;
        property = Class.forName("android.os.SystemProperties").getMethod("getBoolean", String.class, boolean.class);
    }

    // The field can be declared as a base type. Resolve both directions before allowing a write.
    private record CodecSwitch(Class<?> type, Field pending, Method enter, Method exit) {
        CodecSwitch(Class<?> type) throws ReflectiveOperationException {
            this(type, VendorMembers.field(type, "is_codec_pending"),
                    VendorMembers.method(type, "getIntoCodecChange", BluetoothDevice.class),
                    VendorMembers.method(type, "getOutCodecChange", BluetoothDevice.class));
        }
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
        if (impl != null && (codecSwitch == null || codecSwitch.type != impl.getClass()))
            codecSwitch = new CodecSwitch(impl.getClass());
        return new Route(svc, impl, device, codec(svc, device), impl != null && codecSwitch.pending.getBoolean(impl),
                (boolean) property.invoke(null, "persist.bluetooth.enablebitpool", false));
    }
    private int codec(Object svc, BluetoothDevice device) throws ReflectiveOperationException {
        BluetoothCodecStatus value = device == null ? null : (BluetoothCodecStatus) status.invoke(svc, device);
        var config = value == null ? null : value.getCodecConfig();
        return config == null ? -1 : config.getCodecType();
    }
    boolean released(Object svc, BluetoothDevice original, int baseline) throws ReflectiveOperationException {
        // Without a disconnect signal the original codec must be confirmed.
        return svc == null || (connection != null && (int) connection.invoke(svc, original) == BluetoothProfile.STATE_DISCONNECTED)
                || codec(svc, original) == baseline;
    }
    boolean switchCodec(Route route, boolean closing) throws ReflectiveOperationException {
        if (!route.device().equals(active.invoke(route.service())) || codecSwitch.pending.getBoolean(route.impl())) return false;
        (closing ? codecSwitch.exit : codecSwitch.enter).invoke(route.impl(), route.device());
        return true;
    }
}

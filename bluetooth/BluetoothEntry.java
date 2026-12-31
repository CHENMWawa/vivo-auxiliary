package io.github.chenmwawa.vivoauxiliary;

import android.app.Application;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.lang.reflect.Method;

/** postAppSpecialize precedes ActivityThread.main. Never wait on the app's main thread. */
public final class BluetoothEntry {
    static final String TAG = "AuxBluetooth";

    public static void start() {
        HandlerThread thread = new HandlerThread(TAG);
        thread.start();
        Handler worker = new Handler(thread.getLooper());
        worker.post(new Runnable() {
            final long until = SystemClock.uptimeMillis() + 15000;
            Method current;
            public void run() {
                try {
                    if (current == null && Looper.getMainLooper() != null)
                        current = Class.forName("android.app.ActivityThread").getMethod("currentApplication");
                    Application app = current == null ? null : (Application) current.invoke(null);
                    if (app != null) {
                        new BluetoothControl(app, worker).register();
                        Log.i(TAG, "A2DP receiver ready");
                    } else if (SystemClock.uptimeMillis() < until) {
                        worker.postDelayed(this, 100);
                    } else {
                        Log.e(TAG, "No Bluetooth application");
                        thread.quit();
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    Log.e(TAG, "Bluetooth initialization", e);
                    thread.quit();
                }
            }
        });
    }
}

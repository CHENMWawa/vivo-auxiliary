package io.github.chenmwawa.vivoauxiliary;

import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Only saved APK preferences, never the first candidate or a synthetic install request. */
final class InstallerDefaults {
    private static final String APK = "application/vnd.android.package-archive";

    static Map<String, String> find(PackageManager pm) {
        Map<String, String> apps = new LinkedHashMap<>();
        var filters = new ArrayList<IntentFilter>();
        var targets = new ArrayList<ComponentName>();
        pm.getPreferredActivities(filters, targets, null);
        for (int i = 0; i < filters.size(); i++) {
            String pkg = targets.get(i).getPackageName();
            if (!apk(filters.get(i)) || apps.containsKey(pkg)) continue;
            // The unscoped list also contains last-used choices. A package query returns “always” only.
            var saved = new ArrayList<IntentFilter>();
            pm.getPreferredActivities(saved, new ArrayList<>(), pkg);
            if (saved.stream().noneMatch(InstallerDefaults::apk)) continue;
            try {
                apps.put(pkg, pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString());
            } catch (PackageManager.NameNotFoundException ignored) {}
        }
        return apps;
    }
    private static boolean apk(IntentFilter filter) {
        return (filter.hasAction(Intent.ACTION_INSTALL_PACKAGE) || filter.hasAction(Intent.ACTION_VIEW))
                && filter.countDataTypes() == 1 && APK.equals(filter.getDataType(0));
    }
    static Intent settings(String pkg) {
        return new Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.fromParts("package", pkg, null));
    }
    private InstallerDefaults() {}
}

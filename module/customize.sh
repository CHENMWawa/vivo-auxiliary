# Prepare a device-local copy at install time. Never run ART in the boot scripts.
make_iris() (
    export ANDROID_ROOT=/system ANDROID_DATA=/data ANDROID_ART_ROOT=/apex/com.android.art
    export ANDROID_I18N_ROOT=/apex/com.android.i18n ANDROID_TZDATA_ROOT=/apex/com.android.tzdata
    export BOOTCLASSPATH=$(awk '$2=="BOOTCLASSPATH"{print $3}' /data/system/environ/classpath)
    export DEX2OATBOOTCLASSPATH=$(awk '$2=="DEX2OATBOOTCLASSPATH"{print $3}' /data/system/environ/classpath)
    export CLASSPATH="$MODPATH/iris.dex"
    chmod 0444 "$CLASSPATH"
    /system/bin/app_process /system/bin IrisPatch /system/framework/vivo-services.jar "$MODPATH/iris.jar" "$MODPATH/iris.sha256"
)

if make_iris; then
    set_perm "$MODPATH/iris.jar" 0 0 0644
else
    rm -f "$MODPATH/iris.jar"
    ui_print '- Iris：无法生成本机补丁，跳过此项'
fi
rm -f "$MODPATH/iris.dex"
set_perm "$MODPATH/installer.dex" 0 0 0444

# Before pre.3, missing switches meant on. Only migrate an installed legacy module.
OLD=/data/adb/modules/vivo_auxiliary
if grep -Eq '^versionCode=(10000|10901|11901|11902)$' "$OLD/module.prop" 2>/dev/null; then
    sh "$MODPATH/control.sh" migrate-defaults "$OLD" || abort '! 无法迁移旧版设置'
fi

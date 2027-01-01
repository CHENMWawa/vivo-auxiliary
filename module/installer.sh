#!/system/bin/sh
# Only the manager's locked configuration path invokes this builder.
installer_build() (
    set -e
    window_conflict && exit 1
    base=$(framework_base)
    mkdir -p "$INSTALLER"
    trap 'rm -f "$INSTALLER/only.new" "$INSTALLER/both.new" "$INSTALLER/info.new"' EXIT
    export ANDROID_ROOT=/system ANDROID_DATA=/data ANDROID_ART_ROOT=/apex/com.android.art
    export ANDROID_I18N_ROOT=/apex/com.android.i18n ANDROID_TZDATA_ROOT=/apex/com.android.tzdata
    export BOOTCLASSPATH=$(awk '$2=="BOOTCLASSPATH"{print $3}' /data/system/environ/classpath)
    export DEX2OATBOOTCLASSPATH=$(awk '$2=="DEX2OATBOOTCLASSPATH"{print $3}' /data/system/environ/classpath)
    apk=$(pm path --user 0 com.android.packageinstaller | sed -n '1s/^package://p')
    [ -f "$apk" ]
    export CLASSPATH="$MOD/installer.dex"
    /system/bin/app_process /system/bin io.github.chenmwawa.vivoauxiliary.InstallerBuilder \
        "$FRAMEWORK" "$INSTALLER" "$base" "$1" "$2" "$apk" >&2
    read -r original only paired both < "$INSTALLER/info.new"
    [ "$original" = "$base" ]
    for name in only both; do
        if [ "$name" = only ]; then hash=$only; else hash=$both; fi
        [ "$hash" != - ] || continue
        file=$INSTALLER/$name.new
        [ "$(window_hash "$file")" = "$hash" ]
        chmod 0644 "$file"
        chcon u:object_r:system_file:s0 "$file"
        mv -f "$file" "$INSTALLER/$name.jar"
    done
    mv -f "$INSTALLER/info.new" "$INSTALLER/info"
    rm -f "$INSTALLER/stale"
)

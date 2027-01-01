#!/system/bin/sh
# Root entry used by the manager and the boot task. Configuration is data, never sourced.
set -e
MOD=${0%/*}
DATA=/data/adb/vivo_auxiliary
CPU=/sys/devices/system/cpu
STATE=/dev/vivo_auxiliary_cpu
umask 077
. "$MOD/window.sh"
. "$MOD/installer.sh"
. "$MOD/drm.sh"
mkdir -p "$DATA"
exec 9<"$DATA"
flock 9
cd "$DATA"

# Compare against this boot's mount choices, not the last time the app ran.
pending_changes() {
    local mounted=/dev/vivo_auxiliary_mounts key was want slot dir saved current apk
    [ -f "$mounted" ] || return 0
    saved=$(cat "$mounted")
    current=$(cat config 2>/dev/null || :)
    for key in block_ota block_cota iris_cache installer_choice window_capture drm_disable boot_animation shut_animation; do
        case "$saved" in *"$key=1"*) was=1;; *) was=0;; esac
        case "$current" in *"$key=1"*) want=1;; *) want=0;; esac
        if [ "$was" != "$want" ]; then echo "${key}_pending=1"; continue; fi
        [ "$want" = 1 ] || continue
        case "$key" in
            *_animation)
                slot=${key%_animation}animation.zip
                [ "media/$slot" -ef "$MOD/system/media/$slot" ] || echo "${key}_pending=1";;
            window_capture|drm_disable)
                dir=${key%%_*}
                if [ -f "$dir/info" ]; then
                    grep -Fxq "$dir:$(cat "$dir/info")" "$mounted" || echo "${key}_pending=1"
                fi;;
            iris_cache) [ -f "$MOD/system/framework/vivo-services.jar" ] || echo iris_stale=1;;
            block_*)
                dir=Updater; [ "$key" = block_ota ] || dir=COTA
                for apk in /system/app/"$dir"/*.apk; do
                    if [ -f "$apk" ]; then echo "${key}_visible=1"; break; fi
                done;;
        esac
    done
}
summary() {
    if [ -f config ]; then cat config; fi
    if [ -f "$MOD/module.prop" ]; then sed -n 's/^version=/module_version=/p' "$MOD/module.prop"; fi
    if [ -f "$STATE.on" ]; then echo cpu_active=1; fi
    pending_changes
    for slot in boot shut; do
        if [ -f "media/${slot}animation.zip" ]; then echo "${slot}_file=1"; fi
    done
    if [ -f "$MOD/iris.jar" ]; then echo iris_ready=1; fi
    if [ -f "$WINDOW/info" ]; then echo window_ready=1; fi
    if [ -f "$WINDOW/stale" ]; then echo window_stale=1; fi
    if [ -f "$MOD/installer.dex" ]; then echo installer_supported=1; fi
    if [ -f "$INSTALLER/stale" ]; then echo installer_stale=1; fi
    if window_conflict; then echo window_conflict=1; fi
    if [ -f "$DRM/info" ]; then echo drm_ready=1; fi
    if [ -f "$DRM/stale" ]; then echo drm_stale=1; fi
    read -r online < "$CPU/online"
    read -r present < "$CPU/present"
    echo "online=$online"
    echo "present=$present"
}
option() {
    case "$1" in block_ota|block_cota|iris_cache|boot_animation|shut_animation|window_capture|installer_choice|drm_disable) ;; *) exit 2;; esac
    case "$2" in 0|1) ;; *) exit 2;; esac
    if [ -f config ]; then sed "/^$1=/d" config; fi > config.new
    echo "$1=$2" >> config.new
    mv config.new config
}

case "$1" in
    home) summary;;
    migrate-defaults)
        inherit() { grep -q "^$1=" config 2>/dev/null || option "$1" 1; }
        inherit block_ota
        inherit block_cota
        if [ -f "$2/iris.jar" ] || [ -f "$2/system/framework/vivo-services.jar" ]; then inherit iris_cache; fi
        for slot in boot shut; do
            if [ -f "media/${slot}animation.zip" ]; then inherit "${slot}_animation"; fi
        done;;
    set)
        if [ "$2" = iris_cache ] && [ "$3" = 1 ]; then [ -f "$MOD/iris.jar" ] || exit 1; fi
        if [ "$2" = installer_choice ] && [ "$3" = 1 ]; then installer_build "$WINDOW/services.jar" "$WINDOW/info"; fi
        option "$2" "$3"
        if [ "$2" = installer_choice ] && [ "$3" = 0 ]; then
            rm -f "$INSTALLER/only.jar" "$INSTALLER/both.jar" "$INSTALLER/info" "$INSTALLER/stale"
        fi
        summary;;
    window-put) window_put "$2" "$3"; option window_capture 1;;
    window-delete)
        option window_capture 0
        rm -f "$WINDOW/services.jar" "$WINDOW/info" "$WINDOW/stale" "$INSTALLER/both.jar"
        summary;;
    drm-put) drm_put "$2" "$3" "$4" "$5"; option drm_disable 1;;
    drm-delete)
        option drm_disable 0
        rm -f "$DRM/info" "$DRM/stale"
        summary;;
    media-*)
        case "$2" in boot|shut) slot=$2;; *) exit 2;; esac
        file="media/${slot}animation.zip"
        case "$1" in
            media-read) cat "$file";;
            media-put)
                mkdir -p media
                trap 'rm -f "$file.new"' EXIT
                cat > "$file.new"
                [ "$(stat -c %s "$file.new")" = "$3" ] || exit 1
                chmod 0644 "$file.new"
                chcon u:object_r:system_file:s0 "$file.new"
                mv -f "$file.new" "$file"
                option "${slot}_animation" 1;;
            media-delete) rm -f "$file"; option "${slot}_animation" 0; summary;;
            *) exit 2;;
        esac;;
    cpu-*) . "$MOD/cpu.sh"; cpu_command "$@";;
    *) exit 2;;
esac

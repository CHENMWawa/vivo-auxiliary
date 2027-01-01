#!/system/bin/sh
umask 022
MOD=${0%/*}
DATA=/data/adb/vivo_auxiliary
SYS=$MOD/system

enabled() { grep -qx "$1=1" "$DATA/config" 2>/dev/null; }
block() {
    local dir="$SYS/app/$2"
    if enabled "$1"; then
        mkdir -p "$dir"
        touch "$dir/.replace"
    elif [ -d "$dir" ]; then
        rm -f "$dir/.replace"
        rmdir "$dir"
    fi
}
link_file() {
    local target="$SYS/$3"
    if enabled "$1" && [ -f "$2" ]; then
        [ "$2" -ef "$target" ] && return
        mkdir -p "${target%/*}"
        ln -f "$2" "$target"
    else
        rm -f "$target"
    fi
}

block block_ota Updater
block block_cota COTA
# The visible framework may already be our output on the second mount stage.
iris=$MOD/iris.jar
if enabled iris_cache && [ -f "$iris" ]; then
    current=$(sha256sum /system/framework/vivo-services.jar)
    grep -Fxq "${current%% *}" "$MOD/iris.sha256" || iris=''
fi
link_file iris_cache "$iris" framework/vivo-services.jar
link_file boot_animation "$DATA/media/bootanimation.zip" media/bootanimation.zip
link_file shut_animation "$DATA/media/shutanimation.zip" media/shutanimation.zip

. "$MOD/window.sh"
window_mount
. "$MOD/drm.sh"
drm_mount

# Volatile baseline for undoing a pending change, including after an app restart.
umask 077
{
    if [ -f "$DATA/config" ]; then cat "$DATA/config"; fi
    for dir in window drm; do
        if [ -f "$DATA/$dir/info" ] && [ ! -f "$DATA/$dir/stale" ]; then
            echo "$dir:$(cat "$DATA/$dir/info")"
        fi
    done
} > /dev/vivo_auxiliary_mounts

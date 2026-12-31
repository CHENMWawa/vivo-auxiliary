#!/system/bin/sh
umask 022
MOD=${0%/*}
DATA=/data/adb/vivo_auxiliary
SYS=$MOD/system

# An absent option uses its default: block updates, enable Iris, use imported media.
enabled() { ! grep -qx "$1=0" "$DATA/config" 2>/dev/null; }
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
link_file iris_cache "$MOD/iris.jar" framework/vivo-services.jar
link_file boot_animation "$DATA/media/bootanimation.zip" media/bootanimation.zip
link_file shut_animation "$DATA/media/shutanimation.zip" media/shutanimation.zip

. "$MOD/window.sh"
window_mount

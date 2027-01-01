#!/system/bin/sh
# Both features share one services.jar mount. Never generate a DEX at boot.
FRAMEWORK=/system/framework/services.jar
WINDOW=$DATA/window
INSTALLER=$DATA/installer
ACTIVE=$DATA/services.active

window_conflict() {
    local dir
    for dir in "${MOD%/*}"/*; do
        [ -f "$dir/system/framework/services.jar" ] || continue
        [ "$dir" -ef "$MOD" ] || [ -e "$dir/disable" ] || [ -e "$dir/skip_mount" ] || return 0
    done
    return 1
}
window_hash() {
    local hash
    hash=$(sha256sum "$1") || return 1
    echo "${hash%% *}"
}
# The second mount stage and the manager may already see our last output.
framework_base() {
    local current base result
    current=$(window_hash "$FRAMEWORK") || return 1
    if [ -f "$ACTIVE" ] && read -r base result < "$ACTIVE" && [ "$current" = "$result" ]; then
        echo "$base"
    elif [ -f "$WINDOW/info" ] && read -r base result < "$WINDOW/info" && [ "$current" = "$result" ]; then
        echo "$base"
    else
        echo "$current"
    fi
}
window_put() {
    local base=$1 result=$2
    window_conflict && return 1
    [ "$(framework_base)" = "$base" ] || return 1
    mkdir -p "$WINDOW"
    trap 'rm -f "$WINDOW/new.jar" "$WINDOW/new.info"' EXIT
    cat > "$WINDOW/new.jar"
    [ "$(window_hash "$WINDOW/new.jar")" = "$result" ] || return 1
    chmod 0644 "$WINDOW/new.jar"
    chcon u:object_r:system_file:s0 "$WINDOW/new.jar"
    echo "$base $result" > "$WINDOW/new.info"
    if grep -qx 'installer_choice=1' config 2>/dev/null && [ ! -f "$INSTALLER/stale" ]; then
        installer_build "$WINDOW/new.jar" "$WINDOW/new.info"
    fi
    mv -f "$WINDOW/new.jar" "$WINDOW/services.jar"
    mv -f "$WINDOW/new.info" "$WINDOW/info"
    rm -f "$WINDOW/stale"
}
window_prepare() {
    local ext
    mkdir -p "$oat" || return 1
    for ext in art odex vdex; do
        [ -c "$oat/services.$ext" ] || mknod "$oat/services.$ext" c 0 0 || return 1
    done
    [ "$image" -ef "$target" ] || ln -f "$image" "$target" || return 1
    printf '%s %s\n' "$base" "$result" > "$ACTIVE.new" && mv -f "$ACTIVE.new" "$ACTIVE"
}
window_mount() {
    local target="$SYS/framework/services.jar" oat="$SYS/framework/oat/arm64"
    local base result image='' wbase='' win ibase only paired both want_window=0 want_installer=0
    if [ -f "$WINDOW/info" ] && enabled window_capture; then want_window=1; fi
    if enabled installer_choice; then want_installer=1; fi
    if [ "$want_window$want_installer" != 00 ] && ! window_conflict && base=$(framework_base); then
        if [ "$want_window" = 1 ]; then
            if read -r wbase win < "$WINDOW/info" && [ "$wbase" = "$base" ] && [ "$(window_hash "$WINDOW/services.jar")" = "$win" ]; then
                image=$WINDOW/services.jar; result=$win
            else
                touch "$WINDOW/stale"
            fi
        fi
        if [ "$want_installer" = 1 ]; then
            local source='' expected=''
            if [ -f "$INSTALLER/info" ] && read -r ibase only paired both < "$INSTALLER/info" && [ "$ibase" = "$base" ]; then
                if [ -z "$image" ]; then source=$INSTALLER/only.jar; expected=$only
                elif [ "$paired" = "$win" ]; then source=$INSTALLER/both.jar; expected=$both; fi
            fi
            if [ -f "$source" ] && [ "$(window_hash "$source")" = "$expected" ]; then
                image=$source; result=$expected
                rm -f "$INSTALLER/stale"
            else
                mkdir -p "$INSTALLER"; touch "$INSTALLER/stale"
            fi
        fi
        if [ -n "$image" ]; then
            if window_prepare; then
                if [ "$wbase" = "$base" ] && [ "$image" != "$INSTALLER/only.jar" ]; then rm -f "$WINDOW/stale"; fi
                return 0
            fi
            if [ "$want_window" = 1 ]; then touch "$WINDOW/stale"; fi
            if [ "$want_installer" = 1 ]; then touch "$INSTALLER/stale"; fi
        fi
    fi
    rm -f "$ACTIVE" "$target" "$oat/services.art" "$oat/services.odex" "$oat/services.vdex"
    if [ -d "$oat" ]; then rmdir "$oat" "$SYS/framework/oat"; fi
}

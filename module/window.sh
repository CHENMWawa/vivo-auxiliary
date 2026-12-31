#!/system/bin/sh
# Shared by the manager bridge and the two pre-mount stages.
FRAMEWORK=/system/framework/services.jar
WINDOW=$DATA/window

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
window_put() {
    local base=$1 result=$2
    window_conflict && return 1
    [ "$(window_hash "$FRAMEWORK")" = "$base" ] || return 1
    mkdir -p "$WINDOW"
    trap 'rm -f "$WINDOW/new.jar" "$WINDOW/new.info"' EXIT
    cat > "$WINDOW/new.jar"
    [ "$(window_hash "$WINDOW/new.jar")" = "$result" ] || return 1
    chmod 0644 "$WINDOW/new.jar"
    chcon u:object_r:system_file:s0 "$WINDOW/new.jar"
    echo "$base $result" > "$WINDOW/new.info"
    mv -f "$WINDOW/new.jar" "$WINDOW/services.jar"
    mv -f "$WINDOW/new.info" "$WINDOW/info"
    rm -f "$WINDOW/stale"
}
window_valid() {
    local base result current
    read -r base result < "$WINDOW/info" || return 1
    current=$(window_hash "$FRAMEWORK") || return 1
    [ "$current" = "$base" ] || [ "$current" = "$result" ] || return 1
    [ "$(window_hash "$WINDOW/services.jar")" = "$result" ]
}
window_prepare() {
    local ext
    mkdir -p "$oat" || return 1
    for ext in art odex vdex; do
        [ -c "$oat/services.$ext" ] || mknod "$oat/services.$ext" c 0 0 || return 1
    done
    [ "$WINDOW/services.jar" -ef "$target" ] || ln -f "$WINDOW/services.jar" "$target"
}
window_mount() {
    local target="$SYS/framework/services.jar" oat="$SYS/framework/oat/arm64"
    if [ -f "$WINDOW/info" ] && grep -qx 'window_capture=1' "$DATA/config" && ! window_conflict; then
        if window_valid && window_prepare; then
            rm -f "$WINDOW/stale"
            return 0
        fi
        touch "$WINDOW/stale"
    fi
    rm -f "$target" "$oat/services.art" "$oat/services.odex" "$oat/services.vdex"
    if [ -d "$oat" ]; then rmdir "$oat" "$SYS/framework/oat"; fi
}

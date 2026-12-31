#!/system/bin/sh
# Shared by the manager bridge and the two pre-mount stages.
DRM=$DATA/drm
DRM_ROOT=
DRM_LIBS='/system/lib/liboemcrypto.so /system/lib64/liboemcrypto.so /vendor/lib/liboemcrypto.so /vendor/lib64/liboemcrypto.so'
DRM_EMPTY=e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855

drm_valid_hash() {
    case "$1" in
        -) return 0;;
    esac
    [ ${#1} -eq 64 ] || return 1
    case "$1" in *[!0-9a-f]*) return 1;; esac
    return 0
}
drm_hash() {
    local hash
    hash=$(sha256sum "$DRM_ROOT$1") || return 1
    echo "${hash%% *}"
}
drm_check() {
    local lib hash current present=0
    [ $# -eq 4 ] || return 1
    for lib in $DRM_LIBS; do
        hash=$1; shift
        drm_valid_hash "$hash" || return 1
        if [ "-" = "$hash" ]; then
            [ ! -e "$DRM_ROOT$lib" ] || return 1
        else
            present=1
            current=$(drm_hash "$lib") || return 1
            [ "$current" = "$hash" ] || [ "$current" = "$DRM_EMPTY" ] || return 1
        fi
    done
    [ "$present" = 1 ]
}
drm_put() {
    drm_check "$@" || return 1
    mkdir -p "$DRM" || return 1
    printf '%s %s %s %s\n' "$1" "$2" "$3" "$4" > "$DRM/info.new" || return 1
    mv -f "$DRM/info.new" "$DRM/info"
    rm -f "$DRM/stale"
}
drm_verify() {
    local a b c d
    [ -f "$DRM/info" ] || return 1
    read -r a b c d < "$DRM/info" || return 1
    drm_check "$a" "$b" "$c" "$d"
}
drm_target() {
    case "$1" in
        /system/*) echo "$SYS/${1#/system/}";;
        *) echo "$SYS$1";;
    esac
}
drm_prepare() {
    local a b c d lib target
    read -r a b c d < "$DRM/info" || return 1
    set -- "$a" "$b" "$c" "$d"
    for lib in $DRM_LIBS; do
        a=$1; shift
        target=$(drm_target "$lib")
        if [ "-" = "$a" ]; then
            rm -f "$target"
            rmdir "${target%/*}" 2>/dev/null || :
            continue
        fi
        mkdir -p "${target%/*}" || return 1
        : > "$target" || return 1
        chmod 0644 "$target" || return 1
        case "$lib" in
            /vendor/*) chcon u:object_r:vendor_file:s0 "${target%/*}" "$target" 2>/dev/null || :;;
            *) chcon u:object_r:system_lib_file:s0 "${target%/*}" "$target" 2>/dev/null || :;;
        esac
    done
    if [ -d "$SYS/vendor" ]; then chcon u:object_r:vendor_file:s0 "$SYS/vendor" 2>/dev/null || :; fi
}
drm_remove() {
    local lib target
    for lib in $DRM_LIBS; do
        target=$(drm_target "$lib")
        rm -f "$target"
        rmdir "${target%/*}" 2>/dev/null || :
    done
    rmdir "$SYS/vendor" 2>/dev/null || :
}
drm_mount() {
    if enabled drm_disable && [ -f "$DRM/info" ]; then
        if drm_verify && drm_prepare; then
            rm -f "$DRM/stale"
            return 0
        fi
        touch "$DRM/stale"
    fi
    drm_remove
}

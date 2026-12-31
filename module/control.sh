#!/system/bin/sh
# Root entry used by the manager and the boot task. Configuration is data, never sourced.
set -e
MOD=${0%/*}
DATA=/data/adb/vivo_auxiliary
CPU=/sys/devices/system/cpu
STATE=/dev/vivo_auxiliary_cpu
umask 077
. "$MOD/window.sh"
mkdir -p "$DATA"
exec 9<"$DATA"
flock 9
cd "$DATA"

summary() {
    if [ -f config ]; then cat config; fi
    for slot in boot shut; do
        if [ -f "media/${slot}animation.zip" ]; then echo "${slot}_file=1"; fi
    done
    if [ -f "$MOD/iris.jar" ]; then echo iris_ready=1; fi
    if [ -f "$WINDOW/info" ]; then echo window_ready=1; fi
    if [ -f "$WINDOW/stale" ]; then echo window_stale=1; fi
    if window_conflict; then echo window_conflict=1; fi
    echo "online=$(cat "$CPU/online")"
    echo "present=$(cat "$CPU/present")"
}
option() {
    case "$1" in block_ota|block_cota|iris_cache|boot_animation|shut_animation|window_capture) ;; *) exit 2;; esac
    case "$2" in 0|1) ;; *) exit 2;; esac
    if [ -f config ]; then sed "/^$1=/d" config; fi > config.new
    echo "$1=$2" >> config.new
    mv config.new config
}

cpu_info() {
    if [ -f cpu.conf ]; then cat cpu.conf; fi
    for p in "$CPU"/cpu[0-9]*; do
        n=${p##*cpu}
        if [ -f "$p/online" ]; then value=$(cat "$p/online"); else value=fixed; fi
        echo "cpu=$n $value $(cat "$p/cpufreq/cpuinfo_max_freq" 2>/dev/null)"
    done
}
# Apply online transitions first. Restore only CPUs taken offline by this module.
apply_cpu() {
    local off="$1" tracked='' next='' n file
    if [ -f "$STATE" ]; then tracked=$(cat "$STATE"); fi
    for n in $tracked; do
        case " $off " in *" $n "*) next="$next $n"; continue;; esac
        file="$CPU/cpu$n/online"
        if [ "$(cat "$file")" = 0 ]; then
            echo 1 > "$file" || :
            if [ "$(cat "$file")" != 1 ]; then next="$next $n"; echo "failed=$n"; fi
        fi
    done
    for n in $off; do
        file="$CPU/cpu$n/online"
        [ "$(cat "$file")" = 1 ] || continue
        echo 0 > "$file" || :
        if [ "$(cat "$file")" = 0 ]; then
            case " $next " in *" $n "*) ;; *) next="$next $n";; esac
        else echo "failed=$n"; fi
    done
    echo "${next# }" > "$STATE"
}

case "$1" in
    home) summary;;
    set) option "$2" "$3"; summary;;
    window-put) window_put "$2" "$3"; option window_capture 1;;
    window-delete)
        option window_capture 0
        rm -f "$WINDOW/services.jar" "$WINDOW/info" "$WINDOW/stale"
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
            media-delete) rm -f "$file"; option "${slot}_animation" 0;;
            *) exit 2;;
        esac;;
    cpu-info) cpu_info;;
    cpu-save|cpu-apply)
        op=$1; boot=$2; shift 2
        case "$boot" in 0|1) ;; *) exit 2;; esac
        for n in "$@"; do case "$n" in ''|*[!0-9]*) exit 2;; esac; done
        printf 'boot=%s\noff=%s\n' "$boot" "$*" > cpu.new
        mv cpu.new cpu.conf
        if [ "$op" = cpu-apply ]; then apply_cpu "$*"; fi
        cpu_info;;
    cpu-restore) rm -f cpu.conf; apply_cpu ''; cpu_info;;
    cpu-boot)
        # Late-load and soft reboot can both deliver boot-completed in one kernel boot.
        if [ ! -e "$STATE.log" ] && grep -qx 'boot=1' cpu.conf 2>/dev/null; then
            apply_cpu "$(sed -n 's/^off=//p' cpu.conf)" > "$STATE.log"
        fi;;
    *) exit 2;;
esac

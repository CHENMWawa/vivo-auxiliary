#!/bin/sh
# Run from the project root with BusyBox ash. No real sysfs, properties or mounts.
set -eu
T=$(mktemp -d "${TMPDIR:-/tmp}/va-boot.XXXXXX")
trap 'rm -rf "$T"' EXIT
export T
M=$T/module D=$T/data S=$T/cpu
mkdir "$M" "$S"
mkdir -p "$T/root/system/lib" "$T/root/vendor/lib"
echo system-lib > "$T/root/system/lib/liboemcrypto.so"
echo vendor-lib > "$T/root/vendor/lib/liboemcrypto.so"
for src in "${1:-module}"/*.sh; do
    dest=$M/${src##*/}
    sed -e 's@/data/adb/vivo_auxiliary@"$T/data"@g' -e 's@/sys/devices/system/cpu@"$T/cpu"@g' \
        -e 's@/dev/vivo_auxiliary_mounts@"$T/mounts"@g' -e 's@/system/app/@"$T/root/system/app/"@g' \
        -e 's@/dev/vivo_auxiliary_cpu@"$T/state"@g' -e 's@/system/bin/getprop @cat "$T"/@g' \
        -e 's@/system/framework/vivo-services.jar@"$T/stock.jar"@g' \
        -e 's@^FRAMEWORK=.*@FRAMEWORK="$T/base.jar"@' \
        -e 's@^DRM_ROOT=$@DRM_ROOT="$T/root"@' \
        -e 's@^sleep 15$@sh "$T/delay"@' "$src" > "$dest"
    sh -n "$dest"
done
grep -Fxq 'DATA="$T/data"' "$M/control.sh"
grep -Fxq 'CPU="$T/cpu"' "$M/control.sh"
grep -Fxq 'STATE="$T/state"' "$M/control.sh"
grep -Fxq 'DRM_ROOT="$T/root"' "$M/drm.sh"
for n in 4 6 7; do mkdir "$S/cpu$n"; echo 1 > "$S/cpu$n/online"; done
echo 4,6-7 > "$S/online"; cp "$S/online" "$S/present"
ctl() { sh "$M/control.sh" "$@" >/dev/null; }
boot() { sh "$M/boot-completed.sh"; }
core() { test "$(cat "$S/cpu$1/online")" = "$2"; }
mounts() { sh "$M/late-load.sh"; sh "$M/post-fs-data.sh"; }

# Frequency is optional. A missing online switch means the core is fixed.
mkdir -p "$S/cpu0" "$S/cpu4/cpufreq"
echo 1800000 > "$S/cpu4/cpufreq/cpuinfo_max_freq"
info=$(sh "$M/control.sh" cpu-info)
printf '%s\n' "$info" | grep -qx 'cpu=0 fixed *'
printf '%s\n' "$info" | grep -qx 'cpu=4 1 1800000'
printf '%s\n' "$info" | grep -qx 'cpu=6 1 *'
sh "$M/control.sh" home | grep -qx 'online=4,6-7'
echo 'PASS CPU listing: fixed core, frequency groups and missing optional frequency'

# Resources alone do not activate their switches.
mkdir -p "$D/media" "$D/window" "$D/drm"
touch "$M/iris.jar" "$D/media/bootanimation.zip" "$D/media/shutanimation.zip" "$D/window/info" "$D/drm/info"
touch "$T/stock.jar"
sha256sum "$T/stock.jar" | cut -d' ' -f1 > "$M/iris.sha256"
mounts; boot
test ! -d "$M/system"; test ! -e "$T/state"; test ! -e "$M/system/lib/liboemcrypto.so"
ctl set block_cota 1; mounts
test -f "$M/system/app/COTA/.replace"; test ! -d "$M/system/app/Updater"
ctl set block_cota 0; mounts; test ! -d "$M/system/app/COTA"
ctl migrate-defaults "$M"; mounts
test -f "$M/system/app/Updater/.replace"; test ! -d "$M/system/app/COTA"
test -f "$M/system/framework/vivo-services.jar"; test -f "$M/system/media/bootanimation.zip"
echo 'PASS opt-in mounts, independent switches and migration'

# Exercise the single services.jar selection with tiny mock images, no ART or devices.
(
    MOD=$M DATA=$D SYS=$M/system
    . "$M/window.sh"
    enabled() { grep -qx "$1=1" "$D/config"; }
    window_prepare() { mkdir -p "$SYS/framework"; ln -f "$image" "$target"; echo "$base $result" > "$ACTIVE"; }
    echo stock > "$T/base.jar"; echo win > "$WINDOW/services.jar"
    mkdir -p "$INSTALLER"; echo only > "$INSTALLER/only.jar"; echo both > "$INSTALLER/both.jar"
    b=$(window_hash "$FRAMEWORK"); w=$(window_hash "$WINDOW/services.jar")
    echo "$b $w" > "$WINDOW/info"
    echo "$b $(window_hash "$INSTALLER/only.jar") $w $(window_hash "$INSTALLER/both.jar")" > "$INSTALLER/info"
    targetJar=$SYS/framework/services.jar
    choose() {
        printf 'window_capture=%s\ninstaller_choice=%s\n' "$1" "$2" > "$D/config"
        echo stock > "$FRAMEWORK"; window_mount
        if [ "$3" = stock ]; then test ! -e "$targetJar"; return; fi
        test "$(cat "$targetJar")" = "$3"; cp "$targetJar" "$FRAMEWORK"; window_mount
        test "$(cat "$targetJar")" = "$3"
    }
    choose 0 0 stock; choose 1 0 win; choose 0 1 only; choose 1 1 both
    echo bad > "$INSTALLER/both.jar"; choose 1 1 win; test -f "$INSTALLER/stale"
    echo new > "$FRAMEWORK"; window_mount; test ! -e "$targetJar"; test -f "$WINDOW/stale"
    choose 0 0 stock
    echo 'PASS shared framework selection, repeated mounts, corrupt combination and stale firmware'
)

# DRM data pack enables only the recorded libraries and clears on mismatch.
H1=$(sha256sum "$T/root/system/lib/liboemcrypto.so"); H1=${H1%% *}
H3=$(sha256sum "$T/root/vendor/lib/liboemcrypto.so"); H3=${H3%% *}
ctl drm-put "$H1" - "$H3" -
mounts
test -f "$M/system/lib/liboemcrypto.so"; test ! -s "$M/system/lib/liboemcrypto.so"
test -f "$M/system/vendor/lib/liboemcrypto.so"; test ! -s "$M/system/vendor/lib/liboemcrypto.so"
test ! -d "$M/system/lib64"; test ! -d "$M/system/vendor/lib64"
sh "$M/control.sh" home | grep -qx 'drm_ready=1'
ctl set drm_disable 0; mounts
test ! -e "$M/system/lib/liboemcrypto.so"; test ! -d "$M/system/lib"; test ! -d "$M/system/vendor"
ctl set drm_disable 1; mounts
test -f "$M/system/vendor/lib/liboemcrypto.so"
echo changed > "$T/root/vendor/lib/liboemcrypto.so"; mounts
test ! -e "$M/system/lib/liboemcrypto.so"; test ! -e "$M/system/vendor/lib/liboemcrypto.so"
test -f "$D/drm/stale"
ctl drm-delete
test ! -e "$D/drm/info"; test ! -e "$D/drm/stale"
if sh "$M/control.sh" home | grep -qx 'drm_ready=1'; then false; fi
echo 'PASS DRM pack hash check, selective masks, disable, stale and delete'

# The old callback wakes while Android is starting, or even after a fast restart.
ctl cpu-save 1 7; core 7 1
echo 1 > "$T/sys.boot_completed"; echo 1 > "$T/sys.system_server.start_count"
echo 'echo 0 > "$T/sys.boot_completed"' > "$T/delay"
boot; core 7 1; test ! -e "$T/state.log"
echo 1 > "$T/sys.boot_completed"
echo 'echo 2 > "$T/sys.system_server.start_count"' > "$T/delay"
boot; core 7 1; test ! -e "$T/state.log"
: > "$T/delay"
boot; core 7 0; grep -qx 'start_count=2' "$T/state.log"
echo 1 > "$S/cpu7/online"
boot; core 7 1
echo 3 > "$T/sys.system_server.start_count"
boot; core 7 0
ctl cpu-restore; core 7 1
echo 'PASS interrupted and fast soft reboot, duplicate callback, subsequent Android start'

# Re-read user choices after the delay, without holding the configuration lock.
ctl cpu-save 1 4; echo 4 > "$T/sys.system_server.start_count"
echo 'sh "$T/module/control.sh" cpu-save 0 4 >/dev/null' > "$T/delay"
boot; core 4 1
ctl cpu-save 1 7
echo 'sh "$T/module/control.sh" cpu-save 1 4 >/dev/null' > "$T/delay"
boot; core 4 0; core 7 1
echo 0 > "$S/cpu6/online"
ctl cpu-apply 0 6 7; core 4 1; core 6 0; core 7 0
ctl cpu-restore; core 6 0; core 7 1; test ! -e "$D/cpu.conf"
echo 'PASS re-read switches, CPU4, manual apply and selective restore'

# The boot baseline survives manager refreshes. Undoing a change removes its marker.
mounts
ctl set block_ota 1
sh "$M/control.sh" home | grep -qx 'block_ota_pending=1'
ctl set block_ota 0
if sh "$M/control.sh" home | grep -qx 'block_ota_pending=1'; then false; fi
ctl set boot_animation 1; mounts
mv "$D/media/bootanimation.zip" "$T/first"
echo replacement > "$D/media/bootanimation.zip"
sh "$M/control.sh" home | grep -qx 'boot_animation_pending=1'
mounts
if sh "$M/control.sh" home | grep -q '_pending=1'; then false; fi
sh "$M/control.sh" media-delete boot | grep -qx 'boot_animation_pending=1'
ctl set block_ota 1; mounts
mkdir -p "$T/root/system/app/Updater"; touch "$T/root/system/app/Updater/update.apk"
sh "$M/control.sh" home | grep -qx 'block_ota_visible=1'
rm "$T/root/system/app/Updater/update.apk"
echo 'PASS boot baseline, undo, visible OTA, animation replacement and deletion'

P=$S/cpufreq/policy4
mkdir -p "$P/stats"
echo '4 5 6' > "$P/related_cpus"
echo '400 600 800' > "$P/scaling_available_frequencies"
echo 1000 > "$P/scaling_boost_frequencies"
echo 400 > "$P/scaling_min_freq"; echo 800 > "$P/scaling_max_freq"
limits() { test "$(cat "$P/scaling_min_freq"):$(cat "$P/scaling_max_freq")" = "$1:$2"; }
sh "$M/control.sh" cpu-info | grep -qx 'policy=4|4 5 6|400|800|400 600 800 1000'
ctl cpu-apply 1 @QQ 7 4:600:600; limits 600 600; core 7 0
ctl cpu-apply 1 @QQ 7 4:1000:1000; limits 1000 1000
ctl cpu-save 1 @Qg 4 4:400:400; limits 1000 1000; core 4 1
ctl cpu-toggle; limits 400 800; core 7 1; test -f "$D/cpu.paused"
echo 6 > "$T/sys.system_server.start_count"; : > "$T/delay"; boot; limits 400 800
ctl cpu-toggle; limits 1000 1000; core 7 0
sh "$M/control.sh" cpu-status | grep -qx 'last=QQ'
echo 600 > "$P/scaling_min_freq"
sh "$M/control.sh" cpu-status | grep -qx 'changed=1'
limits 600 1000
ctl cpu-stop; limits 400 800; ctl cpu-start; limits 1000 1000
boot; limits 400 400; core 4 0; core 7 1
test "$(wc -l < "$D/cpu.profiles")" -eq 2
ctl cpu-delete QQ; test "$(wc -l < "$D/cpu.profiles")" -eq 1
ctl cpu-apply 0 4:600:0; limits 600 800
echo 1000 > "$P/scaling_max_freq"; ctl cpu-stop; limits 400 1000
ctl cpu-apply 0 4:0:600; limits 400 600
sh "$M/control.sh" cpu-apply 0 4:500:800 | grep -qx 'failed=p4'
limits 400 600; grep -qx 'freq=4:0:600' "$D/cpu.last"
ctl cpu-stop; limits 400 1000
rm -f "$P/scaling_available_frequencies" "$P/scaling_boost_frequencies"
printf '400 3\n600 0\n1000 17\n' > "$P/stats/time_in_state"
sh "$M/control.sh" cpu-info | grep -qx 'policy=4|4 5 6|400|1000|400 600 1000'
ctl cpu-start; limits 400 600; ctl cpu-restore; limits 400 1000
sh "$M/control.sh" cpu-toggle | grep -qx 'empty=1'
if ctl cpu-save 1 '4:600:0;false'; then false; fi
if ctl cpu-save 0 '@Bad.Name'; then false; fi
if ctl cpu-delete '.*'; then false; fi
test -f "$D/cpu.profiles"; test ! -f "$T/state.on"
echo 'PASS policy and boost steps, exact/one-sided limits, selective release, last applied vs saved, pause, boot, offline stats and invalid inputs'

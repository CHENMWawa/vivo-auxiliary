#!/system/bin/sh
grep -qx 'boot=1' /data/adb/vivo_auxiliary/cpu.conf 2>/dev/null || exit 0
sleep 15
sh "${0%/*}/control.sh" cpu-boot

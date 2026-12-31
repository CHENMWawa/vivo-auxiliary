# PD2171_A_15.3.19.0.W10: local ZIP CRC, DEX header, getService(), central ZIP CRC.
# Applying the same bytes to an already mounted v1.0.0 patch is idempotent.
make_iris() {
    local jar="$MODPATH/iris.jar" hash
    cp /system/framework/vivo-services.jar "$jar" || return 1
    while read -r pos data; do
        printf '%s' "$data" | xxd -r -p | dd of="$jar" bs=1 seek="$pos" conv=notrunc 2>/dev/null
    done <<'PATCH'
14 4f69d6fa
52 a7d70fb31dd631d21f257c0e6996e3ffce9f9a04ad297427
2965690 6201c71e39013c002201c121620256a470206ae62100
16283129 4f69d6fa
PATCH
    hash=$(sha256sum "$jar")
    [ "${hash%% *}" = 868c9999b7bba1548ce06a8d2b9f2f60887c95e20e60779ac76daae84c9f564d ] || return 1
    set_perm "$jar" 0 0 0644
}

if ! make_iris; then
    rm -f "$MODPATH/iris.jar"
    ui_print '- Iris：当前框架未匹配，跳过此项'
fi

# Before pre.3, missing switches meant on. Only migrate an installed legacy module.
OLD=/data/adb/modules/vivo_auxiliary
if grep -Eq '^versionCode=(10000|10901|11901|11902)$' "$OLD/module.prop" 2>/dev/null; then
    sh "$MODPATH/control.sh" migrate-defaults "$OLD" || abort '! 无法迁移旧版设置'
fi

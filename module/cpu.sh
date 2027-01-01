#!/system/bin/sh
# Called under control.sh's lock. cpu.conf is the editor/boot choice; cpu.last is
# the last successful application, independent of subsequent saves and edits.
POLICIES=$CPU/cpufreq

cpu_rates() {
    local normal='' boost=''
    read -r normal 2>/dev/null < "$1/scaling_available_frequencies" || :
    if [ -n "$normal" ]; then
        read -r boost 2>/dev/null < "$1/scaling_boost_frequencies" || :
        echo "$normal${boost:+ $boost}"
    elif [ -f "$1/stats/time_in_state" ]; then
        # On the iQOO 9 the regular frequency table returns ENODEV for an offline cluster.
        awk '$1 ~ /^[0-9]+$/ {printf "%s%s", sep, $1; sep=" "}' "$1/stats/time_in_state"
    fi
    return 0
}
# Recheck on demand, never reassert settings against the thermal controller.
cpu_matches() {
    local n p spec pair min max actual
    for n in $1; do
        read -r actual < "$CPU/cpu$n/online" && [ "$actual" = 0 ] || return 1
    done
    for spec in $2; do
        p=$POLICIES/policy${spec%%:*}; pair=${spec#*:}; min=${pair%:*}; max=${pair#*:}
        if [ "$min" != 0 ]; then read -r actual < "$p/scaling_min_freq" && [ "$min" = "$actual" ] || return 1; fi
        if [ "$max" != 0 ]; then read -r actual < "$p/scaling_max_freq" && [ "$max" = "$actual" ] || return 1; fi
    done
}
cpu_status() {
    local file=cpu.last key value off='' freq=''
    [ -f "$file" ] || file=cpu.conf
    if [ -f "$STATE.on" ]; then echo active=1; else echo active=0; fi
    if [ -f "$STATE.partial" ]; then echo partial=1; fi
    if [ -f cpu.paused ]; then echo paused=1; fi
    if [ -f "$file" ]; then
        while IFS='=' read -r key value; do
            case "$key" in
                name) echo "last=$value";;
                off) off=$value; echo "last_off=$off";;
                freq) freq=$value; echo "last_freq=$freq";;
            esac
        done < "$file"
        if [ -f "$STATE.on" ] && ! cpu_matches "$off" "$freq"; then echo changed=1; fi
    fi
}
cpu_info() {
    local p n value max related lo hi
    cpu_status
    if [ -f cpu.conf ]; then cat cpu.conf; fi
    if [ -f cpu.profiles ]; then cat cpu.profiles; fi
    for p in "$CPU"/cpu[0-9]*; do
        n=${p##*cpu}
        if [ -f "$p/online" ]; then read -r value < "$p/online"; else value=fixed; fi
        read -r max 2>/dev/null < "$p/cpufreq/cpuinfo_max_freq" || max=''
        echo "cpu=$n $value $max"
    done
    for p in "$POLICIES"/policy[0-9]*; do
        read -r related 2>/dev/null < "$p/related_cpus" || continue
        read -r lo 2>/dev/null < "$p/scaling_min_freq" || lo=''
        read -r hi 2>/dev/null < "$p/scaling_max_freq" || hi=''
        echo "policy=${p##*policy}|$related|$lo|$hi|$(cpu_rates "$p")"
    done
}
cpu_failed() { echo "failed=$1"; failed=1; }

# Restore previously managed cores first, so their frequency tables become available.
cpu_online() {
    local n file tracked=''
    if [ -f "$STATE" ]; then read -r tracked < "$STATE"; fi
    for n in $tracked; do
        case " $off " in *" $n "*) next="$next $n"; continue;; esac
        file="$CPU/cpu$n/online"
        if [ "$(cat "$file")" = 0 ]; then
            echo 1 > "$file" || :
            if [ "$(cat "$file")" != 1 ]; then next="$next $n"; cpu_failed "$n"; fi
        fi
    done
}
cpu_offline() {
    local n file
    for n in $off; do
        file="$CPU/cpu$n/online"
        case "$(cat "$file" 2>/dev/null)" in
            0) continue;;
            1) echo 0 > "$file" || :;;
            *) cpu_failed "$n"; continue;;
        esac
        if [ "$(cat "$file")" = 0 ]; then
            case " $next " in *" $n "*) ;; *) next="$next $n";; esac
        else cpu_failed "$n"; fi
    done
    echo "${next# }" > "$STATE"
}

# Track each bound independently. A default bound we never changed belongs to the system.
cpu_bound() {
    [ "$2" = "$3" ] || echo "$3" > "$p/scaling_${1}_freq"
}
cpu_range() {
    local p=$POLICIES/policy$1 saved=$STATE.freq/$1 lo=$2 hi=$3 oldlo oldhi base_lo=0 base_hi=0 rates v
    read -r oldlo < "$p/scaling_min_freq" && read -r oldhi < "$p/scaling_max_freq" || return 1
    if [ -f "$saved" ]; then read -r base_lo base_hi < "$saved"; fi
    if [ "$lo:$hi" != 0:0 ]; then
        rates=$(cpu_rates "$p")
        for v in "$lo" "$hi"; do case " $rates " in *" $v "*) ;; *) [ "$v" = 0 ] || return 1;; esac; done
    fi
    local want_lo=$lo want_hi=$hi
    if [ "$lo" = 0 ]; then lo=$base_lo; [ "$lo" != 0 ] || lo=$oldlo
    elif [ "$base_lo" = 0 ]; then base_lo=$oldlo; fi
    if [ "$hi" = 0 ]; then hi=$base_hi; [ "$hi" != 0 ] || hi=$oldhi
    elif [ "$base_hi" = 0 ]; then base_hi=$oldhi; fi
    [ "$lo" -le "$hi" ] || return 1
    mkdir -p "$STATE.freq" && echo "$base_lo $base_hi" > "$saved" || return 1
    # Widen before tightening, including when jumping between two fixed frequencies.
    if [ "$lo" -gt "$oldhi" ]; then
        cpu_bound max "$oldhi" "$hi" && cpu_bound min "$oldlo" "$lo" || return 1
    else
        cpu_bound min "$oldlo" "$lo" && cpu_bound max "$oldhi" "$hi" || return 1
    fi
    read -r oldlo < "$p/scaling_min_freq" && read -r oldhi < "$p/scaling_max_freq" || return 1
    [ "$lo:$hi" = "$oldlo:$oldhi" ] || return 1
    if [ "$want_lo" = 0 ]; then base_lo=0; fi
    if [ "$want_hi" = 0 ]; then base_hi=0; fi
    if [ "$base_lo:$base_hi" = 0:0 ]; then rm -f "$saved"; else echo "$base_lo $base_hi" > "$saved"; fi
}
cpu_ranges() {
    local f id pair
    for f in "$STATE.freq"/[0-9]*; do
        [ -f "$f" ] || continue
        id=${f##*/}
        case " $freq " in *" $id:"*) continue;; esac
        cpu_range "$id" 0 0 || cpu_failed "p$id"
    done
    for f in $freq; do
        id=${f%%:*}; pair=${f#*:}
        cpu_range "$id" "${pair%:*}" "${pair#*:}" || cpu_failed "p$id"
    done
}

cpu_apply() {
    local file=$1 off='' next='' freq='' failed=0
    if [ -f "$file" ]; then
        off=$(sed -n 's/^off=//p' "$file")
        freq=$(sed -n 's/^freq=//p' "$file")
        case "$off$freq" in *[!0-9:\ ]*) exit 2;; esac
    fi
    cpu_online
    cpu_ranges
    cpu_offline
    if [ "$failed" = 0 ] && ! cpu_matches "$off" "$freq"; then cpu_failed drift; fi
    if [ "$failed" = 1 ]; then
        touch "$STATE.partial"
        if [ -n "$next" ] || [ -n "$(ls -A "$STATE.freq" 2>/dev/null)" ]; then touch "$STATE.on"; fi
        return
    fi
    rm -f "$STATE.partial"
    if [ -n "$off$freq" ]; then
        if [ "$file" != cpu.last ]; then cp "$file" cpu.last.new; mv cpu.last.new cpu.last; fi
        touch "$STATE.on"
        rm -f cpu.paused
    else
        rm -f "$STATE.on"
        if [ -n "$file" ]; then rm -f cpu.last; fi
    fi
}

cpu_save() {
    local boot=$1 token off='' freq='' name=''
    shift
    case "$boot" in 0|1) ;; *) exit 2;; esac
    for token in "$@"; do
        case "$token" in
            @*) name=${token#@}; case "$name" in ''|*[!a-zA-Z0-9_-]*) exit 2;; esac;;
            *:*) echo "$token" | grep -Eq '^[0-9]+:[0-9]+:[0-9]+$' || exit 2; freq="$freq $token";;
            ''|*[!0-9]*) exit 2;;
            *) off="$off $token";;
        esac
    done
    printf 'boot=%s\noff=%s\nfreq=%s\nname=%s\n' "$boot" "${off# }" "${freq# }" "$name" > cpu.new
    mv cpu.new cpu.conf
    if [ -n "$name" ]; then
        if [ -f cpu.profiles ]; then sed "/^profile=$name|/d" cpu.profiles; fi > cpu.new
        echo "profile=$name|${off# }|${freq# }" >> cpu.new
        mv cpu.new cpu.profiles
    fi
}
cpu_command() {
    local op=$1 file
    shift
    case "$op" in
        cpu-info) ;;
        cpu-status) cpu_status; return;;
        cpu-save|cpu-apply)
            cpu_save "$@"
            if [ "$op" = cpu-apply ]; then cpu_apply cpu.conf; fi;;
        cpu-delete)
            case "$1" in ''|*[!a-zA-Z0-9_-]*) exit 2;; esac
            sed -i "/^profile=$1|/d" cpu.profiles
            for file in cpu.conf cpu.last; do
                if [ -f "$file" ]; then sed -i "s/^name=$1\$/name=/" "$file"; fi
            done;;
        cpu-restore)
            cpu_apply ''
            rm -f cpu.conf cpu.last cpu.paused;;
        cpu-toggle|cpu-start|cpu-stop)
            if [ "$op" = cpu-stop ] || { [ "$op" = cpu-toggle ] && [ -f "$STATE.on" ]; }; then
                touch cpu.paused
                cpu_apply ''
            elif [ -f cpu.last ]; then cpu_apply cpu.last
            elif grep -Eq '^(off|freq)=[0-9]' cpu.conf 2>/dev/null; then cpu_apply cpu.conf
            else echo empty=1; fi
            if [ "$op" = cpu-toggle ]; then cpu_status; return; fi;;
        cpu-boot)
            # KernelSU late-load can precede a soft reboot. Check again under the lock.
            [ "$(/system/bin/getprop sys.boot_completed)" = 1 ] || return 0
            [ "$(/system/bin/getprop sys.system_server.start_count)" = "$1" ] || return 0
            [ ! -f cpu.paused ] && grep -qx 'boot=1' cpu.conf 2>/dev/null || return 0
            grep -qx "start_count=$1" "$STATE.log" 2>/dev/null && return 0
            {
                cat cpu.conf
                cpu_apply cpu.conf
                echo "online=$(cat "$CPU/online")"
                echo "start_count=$1"
            } > "$STATE.log"
            return;;
        *) exit 2;;
    esac
    cpu_info
}

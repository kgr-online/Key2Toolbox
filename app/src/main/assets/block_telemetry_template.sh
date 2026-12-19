#!/system/bin/sh
# Block Telemetry & Crashlytics - Key2 Toolbox
#
# Firebase SDKs re-derive their "collection enabled" flag from the app manifest
# on every cold start and persist it back into shared_prefs, so a one-shot boot
# pass gets undone. This runs as a watchdog: a burst of passes shortly after
# boot, then a re-scan every __INTERVAL_MIN__ minutes, plus an extra burst
# whenever an app is installed/removed (packages.list line count changes).
#
# Per-app opt-in: only packages listed in BLOCKLIST (one package name per
# line, written by TelemetryController.setPackageBlocked from the app UI) are
# touched. An app not in the list is left completely alone, even if it has a
# telemetry prefs file - "Detect Apps" finds candidates, the checkbox is what
# actually enrolls one.
#
# Surfaces neutralised (true -> false, injected where the SDK expects the file
# but the app hasn't written the flag yet), per enrolled package:
#   - Crashlytics       firebase_crashlytics_collection_enabled
#   - Analytics / GA     measurement_enabled, measurement_enabled_from_api,
#                        firebase_analytics_collection_enabled
#   - Performance Mon.   firebase_performance_collection_enabled
#   - Firebase master    firebase_data_collection_default_enabled
#
# apply_block runs inside the init (pid 1) mount namespace so it sees the real
# /data/data both at boot AND when launched live from the app's root shell
# (which may sit in a different mount namespace).
LOCK=/data/adb/.block_telemetry.lock
PKGLIST=/data/system/packages.list
BLOCKLIST=/data/adb/.telemetry_blocked
EXCLUDED=/data/adb/.telemetry_excluded
INTERVAL_MIN=__INTERVAL_MIN__
DETECT_EVERY=6   # every 6th re-scan (hourly at 10 min) also enrolls newly detected apps

# Belt-and-braces PID lock: unlike a plain "kill -0 $PID" check (which can
# false-positive on an unrelated process that has since reused the same PID),
# this also confirms /proc/$PID/cmdline still names this same script before
# treating the lock as held.
if [ -f "$LOCK" ]; then
    OLD_PID=$(cat "$LOCK" 2>/dev/null)
    if [ -n "$OLD_PID" ] && grep -q block_telemetry "/proc/$OLD_PID/cmdline" 2>/dev/null; then
        exit 0
    fi
fi
echo $$ > "$LOCK"

INNER='
BLOCKLIST=/data/adb/.telemetry_blocked
[ -s "$BLOCKLIST" ] || exit 0

KEYS="firebase_crashlytics_collection_enabled firebase_analytics_collection_enabled firebase_performance_collection_enabled firebase_data_collection_default_enabled measurement_enabled measurement_enabled_from_api"
RE=$(echo "$KEYS" | sed "s/ /|/g")

while IFS= read -r pkg; do
    [ -n "$pkg" ] || continue
    SP="/data/data/$pkg/shared_prefs"
    [ -d "$SP" ] || continue

    # 1. flip any known telemetry flag from true to false, anywhere in this
    #    enrolled apps shared_prefs.
    grep -lE "\"($RE)\" value=\"true\"" "$SP"/*.xml 2>/dev/null | while read f; do
        [ -f "$f" ] || continue
        for k in $KEYS; do
            sed -i "s/\"$k\" value=\"true\"/\"$k\" value=\"false\"/g" "$f"
        done
    done

    # 2. inject the disable flag into the files the SDK reads on init, when the
    #    file exists but the app has not written the flag yet (fresh install /
    #    first run of an enrolled app).
    CF="$SP/com.google.firebase.crashlytics.xml"
    if [ -f "$CF" ]; then
        grep -q "firebase_crashlytics_collection_enabled" "$CF" || \
            sed -i "s#</map>#    <boolean name=\"firebase_crashlytics_collection_enabled\" value=\"false\" />\n</map>#" "$CF"
    fi
    MF="$SP/com.google.android.gms.measurement.prefs.xml"
    if [ -f "$MF" ]; then
        grep -q "\"measurement_enabled\"" "$MF" || \
            sed -i "s#</map>#    <boolean name=\"measurement_enabled\" value=\"false\" />\n</map>#" "$MF"
        grep -q "\"measurement_enabled_from_api\"" "$MF" || \
            sed -i "s#</map>#    <boolean name=\"measurement_enabled_from_api\" value=\"false\" />\n</map>#" "$MF"
    fi
done < "$BLOCKLIST"
'

# Enrolls every app that carries a Firebase telemetry prefs file ("Block all telemetry now", unattended), except the
# ones the user unticked by hand (EXCLUDED, written by TelemetryController). The app merges the list back on open.
DETECT='
BLOCKLIST=/data/adb/.telemetry_blocked
EXCLUDED=/data/adb/.telemetry_excluded
touch "$BLOCKLIST"; [ -f "$EXCLUDED" ] || : > "$EXCLUDED"
{
    find /data/data -maxdepth 3 \( -name com.google.firebase.crashlytics.xml -o -name com.google.android.gms.measurement.prefs.xml \) 2>/dev/null
    grep -rlE firebase_performance_collection_enabled /data/data/*/shared_prefs 2>/dev/null
} | while read -r f; do
    p=${f#/data/data/}; p=${p%%/*}
    [ -n "$p" ] || continue
    grep -qx "$p" "$BLOCKLIST" && continue
    grep -qx "$p" "$EXCLUDED" && continue
    echo "$p" >> "$BLOCKLIST"
done
'

detect_apps() {
    nsenter --mount=/proc/1/ns/mnt -- sh -c "$DETECT"
}

apply_block() {
    nsenter --mount=/proc/1/ns/mnt -- sh -c "$INNER"
}

burst() {
    n=0
    detect_apps
    while [ "$n" -lt 4 ]; do
        apply_block
        n=$((n + 1))
        [ "$n" -lt 4 ] && sleep 30
    done
}

until [ "$(getprop sys.boot_completed)" = "1" ]; do
    sleep 5
done
sleep 15
burst

last_count=$(wc -l < "$PKGLIST" 2>/dev/null || echo 0)
passes=0

while true; do
    waited=0
    target=$((INTERVAL_MIN * 60))
    while [ "$waited" -lt "$target" ]; do
        sleep 30
        waited=$((waited + 30))
        now_count=$(wc -l < "$PKGLIST" 2>/dev/null || echo 0)
        if [ "$now_count" != "$last_count" ]; then
            last_count=$now_count
            sleep 20
            burst
            break
        fi
    done
    passes=$((passes + 1))
    if [ $((passes % DETECT_EVERY)) -eq 0 ]; then detect_apps; fi
    apply_block
done

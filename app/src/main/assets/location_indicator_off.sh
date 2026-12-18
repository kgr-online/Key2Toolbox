#!/system/bin/sh
# Suppress the status-bar location privacy icon - Key2 Toolbox
#
# The device_config flag does not survive a reboot on its own: the persisted
# sync-disable and the flag value are re-established by the framework during
# boot, so applying once from the app is not enough. This re-applies it after
# boot, checks again at growing intervals to beat late flag pushes (~5 min in
# total), and then does one cheap read every SLOW seconds that only writes when
# the live value has drifted.
#
# Reads are cheaper than writes (one `device_config get` vs two puts), so every
# check reads first and writes only on drift.
#
# The script is its own on/off switch: the app removes it from service.d when
# the feature is turned off, and the script exits at its next wake-up.

SELF="/data/adb/service.d/location_indicator_off.sh"
STEPS="5 10 20 40 80 160"       # seconds between post-boot checks
SLOW=600                        # seconds between checks afterwards

apply() {
    device_config set_sync_disabled_for_tests persistent >/dev/null 2>&1
    device_config put privacy location_indicators_enabled false >/dev/null 2>&1
}
current() { device_config get privacy location_indicators_enabled 2>/dev/null | tr -d '[:space:]'; }
ensure()  { [ "$(current)" = "false" ] || apply; }

# 1) wait for boot to finish (up to ~3 min)
i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$i" -lt 60 ]; do
    [ -f "$SELF" ] || exit 0
    sleep 3
    i=$((i + 1))
done

# 2) apply, then verify at growing intervals to catch late flag pushes
ensure
for s in $STEPS; do
    sleep "$s"
    [ -f "$SELF" ] || exit 0
    ensure
done

# 3) slow safety net
while true; do
    sleep "$SLOW"
    [ -f "$SELF" ] || exit 0
    ensure
done

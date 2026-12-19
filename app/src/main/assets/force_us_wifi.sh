#!/system/bin/sh
# Force WiFi regulatory domain to US - Key2 Toolbox
#
# This build exposes no 5GHz SoftAP channels for any EU regdomain (the driver
# flags every non-DFS 5GHz channel "no IR" there and advertises no DFS master
# support); only US has usable ones. The country override is not persistent: it
# resets on reboot, and the telephony stack publishes the SIM's country shortly
# after boot, so the override has to be applied again once the WiFi service is up.
#
# Cost model (measured on a Key2): `cmd wifi force-country-code` ~135 ms,
# `cmd wifi get-country-code` ~32 ms. So this only READS the country and writes
# only when it drifted. A steady-state check was observed to hold for 150 s
# (48 samples, one telephony update, one WiFi off/on), so after the post-boot
# window the safety net is a slow check, not a per-minute poll.
#
# Strategy: wait for the WiFi service, apply, then re-check at growing
# intervals (~6 min in total) to catch the post-boot country detection, then
# one cheap check every SLOW seconds (airplane-mode / SIM re-registration).
#
# Whenever a check finds the country drifted, one line (uptime + country seen)
# is appended to LOG. It costs nothing while the override holds, and shows
# whether the intervals below need tuning.
#
# This script is its own on/off switch: the app removes it from service.d when
# the feature is toggled off, and the script exits at its next wake-up without
# applying anything.

SELF="/data/adb/service.d/force_us_wifi.sh"
LOG="/data/adb/.force_us_wifi.log"
STEPS="3 6 12 24 48 96 192"     # seconds between post-boot checks
SLOW=600                        # seconds between checks afterwards

apply()   { cmd wifi force-country-code enabled US >/dev/null 2>&1; }
current() { cmd wifi get-country-code 2>/dev/null | sed 's/.*=//' | tr -d '[:space:]'; }

# Read first (~4x cheaper than a write); write and log only on drift.
ensure() {
    c=$(current)
    [ "$c" = "US" ] && return 0
    read -r up _ < /proc/uptime
    echo "up=${up}s country=${c:-none} -> re-applied US" >> "$LOG"
    [ "$(wc -l < "$LOG" 2>/dev/null || echo 0)" -gt 100 ] && { tail -n 50 "$LOG" > "$LOG.tmp" && mv "$LOG.tmp" "$LOG"; }
    apply
}

# 1) wait for the wifi service to come up (up to ~2 min)
i=0
while [ "$i" -lt 60 ]; do
    [ -f "$SELF" ] || exit 0
    cmd wifi status >/dev/null 2>&1 && break
    sleep 2
    i=$((i + 1))
done

# 2) apply, then verify at growing intervals to beat the post-boot detection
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

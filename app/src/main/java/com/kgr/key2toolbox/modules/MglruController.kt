package com.kgr.key2toolbox.modules

import com.kgr.key2toolbox.core.RootShell

/**
 * Switch for MGLRU (Multi-Gen LRU), the alternative page-reclaim algorithm backported to
 * the Key2 4.19 kernel. The kernel is built with CONFIG_LRU_GEN_ENABLED off, so the legacy
 * LRU runs unless opted in.
 *
 * The ROM owns the mechanism: /vendor/etc/init/key2-mglru.rc writes
 * /sys/kernel/mm/lru_gen/enabled when persist.vendor.key2.mglru.enabled is 1 or 0 once
 * boot has completed, and again on any later change of that property. This controller
 * only sets the (persistent) property, so the choice survives reboots, and then checks
 * the kernel; if init did not apply it, it writes the sysfs file directly.
 */
object MglruController {

    private const val PROP = "persist.vendor.key2.mglru.enabled"
    private const val SYSFS = "/sys/kernel/mm/lru_gen/enabled"

    /** True if the kernel exposes the MGLRU switch at all. */
    fun isSupported(): Boolean =
        RootShell.run("[ -e $SYSFS ] && echo y").outString.trim() == "y"

    /** Live kernel state: bit 0 of the lru_gen mask (reads as "0x0000" / "0x0001"), or null. */
    fun liveEnabled(): Boolean? {
        val raw = RootShell.run("cat $SYSFS 2>/dev/null").outString.trim()
        val mask = raw.removePrefix("0x").toIntOrNull(16) ?: return null
        return mask and 1 == 1
    }

    /** Persisted choice: true / false, or null when the property was never set. */
    fun persistedEnabled(): Boolean? =
        when (RootShell.run("getprop $PROP").outString.trim()) {
            "1" -> true
            "0" -> false
            else -> null
        }

    /** Persists [enabled] and applies it now. Returns the resulting live state. */
    fun setEnabled(enabled: Boolean): Boolean? {
        val v = if (enabled) 1 else 0
        RootShell.run("setprop $PROP $v")
        // init reacts to the property change asynchronously; give it a moment.
        repeat(10) {
            if (liveEnabled() == enabled) return enabled
            Thread.sleep(100)
        }
        // Fallback: same write the init rule performs.
        RootShell.run("echo $v > $SYSFS")
        return liveEnabled()
    }
}

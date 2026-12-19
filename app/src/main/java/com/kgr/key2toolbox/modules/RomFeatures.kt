package com.kgr.key2toolbox.modules

import android.content.Context
import com.kgr.key2toolbox.core.AssetInstaller

/**
 * Detects features the ROM already provides, so Toolbox can hide its own duplicate of them.
 *
 * The Key2 LineageOS build ships its own Settings app (com.blackberry.settings). Each native
 * feature has string resources there, so the check is "does that app define this string".
 * It follows the ROM rather than a version number: a build without the feature simply lacks
 * the resource and Toolbox keeps showing its own screen. Resources seen on v1.22a / v1.23a:
 *   keyboard_pin_input_title           (type the lockscreen PIN on the keyboard)
 *   keyboard_adaptive_brightness_title (adaptive keyboard backlight)
 *   host_dt2w_title                    (double-tap to wake; the ROM also maps the
 *                                       secure setting double_tap_to_wake to the touch driver)
 *
 * Needs package visibility of com.blackberry.settings (QUERY_ALL_PACKAGES is declared).
 */
object RomFeatures {

    private const val ROM_SETTINGS_PKG = "com.blackberry.settings"

    // Resolved once per process: the ROM does not change while the app runs.
    private val cache = HashMap<String, Boolean>()

    private fun romHasString(context: Context, name: String): Boolean = synchronized(cache) {
        cache.getOrPut(name) {
            try {
                val res = context.packageManager.getResourcesForApplication(ROM_SETTINGS_PKG)
                res.getIdentifier(name, "string", ROM_SETTINGS_PKG) != 0
            } catch (_: Exception) {
                false // ROM Settings absent or not visible: assume no native support
            }
        }
    }

    fun nativePinInput(context: Context) = romHasString(context, "keyboard_pin_input_title")

    fun nativeKeyboardBacklight(context: Context) =
        romHasString(context, "keyboard_adaptive_brightness_title")

    fun nativeDoubleTapWake(context: Context) = romHasString(context, "host_dt2w_title")

    private var deactivated = false

    /**
     * Switches off Toolbox's own copy of every feature the ROM provides, so the two never run together.
     * Only Toolbox's own artifacts are touched: the ROM's settings and the touch/backlight nodes stay as
     * the user left them (writing 0 to the gesture node, for instance, would also kill the ROM's DT2W).
     * Blocking (root shell): call off the main thread. Runs once per process.
     *  - keyboard backlight: stops the kbd_light.sh loop and removes its boot script
     *  - double-tap to wake: removes the dt2w.sh boot script
     *  - PIN on keyboard: handled by Key2AccessibilityService (it ignores the pref and removes the daemon)
     */
    @Synchronized
    fun deactivateDuplicates(context: Context) {
        if (deactivated) return
        deactivated = true
        if (nativeKeyboardBacklight(context) &&
            (KbdLightController.isPersisted() || KbdLightController.isRunningLive())
        ) {
            KbdLightController.disable(stopLiveNow = true)
        }
        if (nativeDoubleTapWake(context) && Dt2wController.isPersisted()) {
            Dt2wController.disablePersist()
        }
    }
}

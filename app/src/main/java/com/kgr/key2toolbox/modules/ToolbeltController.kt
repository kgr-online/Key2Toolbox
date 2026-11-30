package com.kgr.key2toolbox.modules

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.DrawableRes
import com.kgr.key2toolbox.R
import com.kgr.key2toolbox.core.AssetInstaller
import com.kgr.key2toolbox.core.RootShell
import org.json.JSONArray
import org.json.JSONObject

/**
 * BlackBerry Q20-style "toolbelt": a fixed row of five icons pinned to the bottom
 * of the screen that replaces the system navigation (the gesture pill or the
 * 3-button bar).
 *
 * Split, like [RecentsController], between two worlds:
 *
 *  - The belt window itself, its icons and its tap handling all live in-process
 *    in [com.kgr.key2toolbox.service.ToolbeltOverlayController], driven by the
 *    running [com.kgr.key2toolbox.service.Key2AccessibilityService] (only an
 *    AccessibilityService Context can add a TYPE_ACCESSIBILITY_OVERLAY window).
 *    That code reads the config straight from SharedPreferences ("key2tweaks").
 *
 *  - Hiding the real navigation bar / neutralising the bottom gesture is done by
 *    the LSPosed hook [com.kgr.key2toolbox.xposed.NavBarHookInit] inside
 *    `com.android.systemui`. It can't see our SharedPreferences, so the enabled
 *    state is mirrored into a world-readable [android.provider.Settings.Global]
 *    key ([GLOBAL_ACTIVE]) written with root here; the hook reads it back with no
 *    permission.
 */
object ToolbeltController {

    // --- SharedPreferences (in-process, shared with the accessibility service) ---
    const val PREFS = "key2tweaks"
    const val KEY_ENABLED = "toolbelt_enabled"
    const val KEY_SLOTS = "toolbelt_slots"                 // JSON array, 5 entries
    const val KEY_AUTOHIDE_FULLSCREEN = "toolbelt_autohide_fullscreen"
    const val KEY_COLLAPSIBLE = "toolbelt_collapsible"     // opt-in: allow hide/show (restarts launcher)
    const val KEY_COLLAPSED = "toolbelt_collapsed"         // current hidden state, persisted
    const val KEY_HEIGHT_DP = "toolbelt_height_dp"         // belt height / reserved inset, dp
    const val KEY_ICON_SCALE = "toolbelt_icon_scale"       // icon size, percent of row height
    const val KEY_HAPTIC = "toolbelt_haptic"               // 0 off / 1 light / 2 medium / 3 strong
    const val KEY_COLOR_MODE = "toolbelt_color_mode"       // 0 fixed / 1 material-you / 2 follow-app
    const val KEY_BAR_OPACITY = "toolbelt_bar_opacity"     // percent, 0-100; applies on top of any color mode
        const val KEY_PER_APP_CONFIG = "toolbelt_per_app_config" // JSON map of per-app color/visibility overrides
    const val KEY_BELT_KEEP_APPS = "toolbelt_belt_keep_apps"       // packages where the belt ignores fullscreen auto-hide
    const val KEY_PRIVACY_INDICATOR_OFF = "toolbelt_privacy_indicator_off" // suppress the location privacy icon
    const val KEY_PRIVACY_CAMMIC_OFF = "toolbelt_privacy_cammic_off"       // suppress the camera / microphone chip

    // device_config knob for the status-bar location icon. When an app reads
    // location while a fullscreen app is foreground, the system forces a transient
    // system-bar reveal to show this icon - which pops the nav bar / belt back on
    // top of the app. Turning it off system-wide stops that.
    private const val INDICATOR_SCRIPT = "location_indicator_off.sh"
    private const val INDICATOR_TARGET = "/data/adb/service.d/$INDICATOR_SCRIPT"
    private const val DC_PRIVACY_NS = "privacy"
    private const val DC_LOCATION_INDICATOR = "location_indicators_enabled"
    private const val DC_CAMMIC_INDICATOR = "camera_mic_icons_enabled"
    private const val CAMMIC_SCRIPT = "privacy_flag_off_template.sh"
    private const val CAMMIC_TARGET = "/data/adb/service.d/cammic_indicator_off.sh"

    // --- Settings.Global mirror (read by the launcher hook, written with root) ---
    const val GLOBAL_ACTIVE = "key2_toolbelt_active"       // 1 = replace the nav bar
    const val GLOBAL_NAV_MODE = "key2_toolbelt_nav_mode"   // last seen navigation_mode (0/1/2)
    const val GLOBAL_INSET_PX = "key2_toolbelt_inset_px"   // bottom inset the hook reserves for the belt
    const val SLOT_COUNT = 5

    /** Belt height in dp = the bottom inset reserved from apps while it is shown. */
    const val BELT_TOTAL_DP = 54

    /** Grab-handle strip added above the icons when the belt is collapsible, dp. */
    const val HANDLE_DP = 8

    /** Reserved inset / touch target while collapsed - just the grab strip, dp. */
    const val COLLAPSED_DP = 26

    /** Everything a slot's tap can be wired to. */
    enum class ToolbeltAction(val id: String) {
        NONE("none"),
        HOME("home"),
        BACK("back"),
        RECENTS("recents"),
        NOTIFICATIONS("notifications"),
        QUICK_SETTINGS("quick_settings"),
        POWER_DIALOG("power_dialog"),
        SCREENSHOT("screenshot"),
        LOCK_SCREEN("lock_screen"),
        SPLIT_SCREEN("split_screen"),
        VOICE_ASSIST("voice_assist"),
        /** Send KEYCODE_MENU - opens the foreground app's options menu. */
        OPEN_MENU("open_menu"),
        /** Send KEYCODE_SEARCH - spawns the system / app search. */
        SEARCH("search"),
        /** Open the default phone app straight to the dialpad (ACTION_DIAL). */
        DIALER_KEYPAD("dialer_keypad"),
        /**
         * Open the default phone app's own home/last-used tab (Favorites/Recents),
         * via its launcher intent - not the dialpad. Keeps the pref id "dialer"
         * from before this action was split in two, so existing saved slot
         * configs (and DEFAULT_SLOTS) keep pointing at this behavior unchanged.
         */
        DIALER_HOME("dialer"),
        /** Switch back to the most recently used app. */
        LAST_APP("last_app"),
        /** Collapse / expand the belt (only when "Collapsible" is on). */
        TOGGLE_BELT("toggle_belt"),
        /** Home normally; ends the call while one is in progress. */
        HANGUP_OR_HOME("hangup_or_home"),
        HANGUP("hangup"),
        /** Launch an installed app; the target package is the slot's arg. */
        LAUNCH_APP("launch_app");

        companion object {
            fun fromId(v: String?): ToolbeltAction =
                entries.firstOrNull { it.id == v } ?: NONE
        }
    }

    /** The bundled icon set a slot can display. */
    enum class ToolbeltIcon(val id: String, @DrawableRes val res: Int) {
        NONE("none", R.drawable.ic_toolbelt_blank),
        // phone / logo / back / hangup are the real BlackBerry Q20 key etchings
        // from art/toolbelt-glyphs/ (white variants; the belt tints them anyway).
        PHONE("phone", R.drawable.ic_toolbelt_answer),
        LOGO("logo", R.drawable.ic_toolbelt_logo),
        SQUARE("square", R.drawable.ic_toolbelt_square),
        ARROW("arrow", R.drawable.ic_toolbelt_arrow),
        BACK("back", R.drawable.ic_toolbelt_back),
        HANGUP("hangup", R.drawable.ic_toolbelt_hangup),
        HOME("home", R.drawable.ic_toolbelt_home),
        MENU("menu", R.drawable.ic_toolbelt_menu),
        BELL("bell", R.drawable.ic_toolbelt_bell),
        GEAR("gear", R.drawable.ic_toolbelt_gear),
        ASSIST("assist", R.drawable.ic_toolbelt_assist),
        SEARCH("search", R.drawable.ic_toolbelt_search),
        GRID("grid", R.drawable.ic_toolbelt_grid);

        companion object {
            fun fromId(v: String?): ToolbeltIcon =
                entries.firstOrNull { it.id == v } ?: NONE
        }
    }

    data class Slot(
        val icon: ToolbeltIcon,
        val tap: ToolbeltAction,
        val doubleTap: ToolbeltAction,
        val longTap: ToolbeltAction,
        /** Package to launch when the matching action is LAUNCH_APP. */
        val tapArg: String? = null,
        val doubleArg: String? = null,
        val longArg: String? = null,
    )

    /**
     * Q20 belt defaults:
     *  - phone: open the dialer; long-press = voice assist
     *  - BlackBerry logo: Recents; double = quick settings
     *  - centre: Home
     *  - back: Back; long-press = switch to the last app
     *  - hangup: Home, or end-call while in a call (the Q20 "end" key)
     */
    val DEFAULT_SLOTS: List<Slot> = listOf(
        Slot(ToolbeltIcon.PHONE, ToolbeltAction.DIALER_HOME, ToolbeltAction.NONE, ToolbeltAction.VOICE_ASSIST),
        Slot(ToolbeltIcon.LOGO, ToolbeltAction.RECENTS, ToolbeltAction.NONE, ToolbeltAction.QUICK_SETTINGS),
        Slot(ToolbeltIcon.HOME, ToolbeltAction.HOME, ToolbeltAction.NONE, ToolbeltAction.NOTIFICATIONS),
        Slot(ToolbeltIcon.BACK, ToolbeltAction.BACK, ToolbeltAction.NONE, ToolbeltAction.LAST_APP),
        Slot(ToolbeltIcon.HANGUP, ToolbeltAction.HANGUP_OR_HOME, ToolbeltAction.NONE, ToolbeltAction.NONE),
    )

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun isEnabled(sp: SharedPreferences): Boolean = sp.getBoolean(KEY_ENABLED, false)

    fun autoHideInFullscreen(sp: SharedPreferences): Boolean =
        sp.getBoolean(KEY_AUTOHIDE_FULLSCREEN, true)

    fun isCollapsible(sp: SharedPreferences): Boolean = sp.getBoolean(KEY_COLLAPSIBLE, false)

    fun isCollapsed(sp: SharedPreferences): Boolean =
        isCollapsible(sp) && sp.getBoolean(KEY_COLLAPSED, false)

    fun setCollapsed(context: Context, collapsed: Boolean) {
        prefs(context).edit().putBoolean(KEY_COLLAPSED, collapsed).apply()
    }

    /** Belt height in dp (also the reserved bottom inset). User-adjustable. */
    fun heightDp(sp: SharedPreferences): Int =
        sp.getInt(KEY_HEIGHT_DP, BELT_TOTAL_DP).coerceIn(36, 88)

    /** Icon size as a fraction of the belt row height (0.5 .. 1.0). */
    fun iconScale(sp: SharedPreferences): Float =
        (sp.getInt(KEY_ICON_SCALE, 78) / 100f).coerceIn(0.4f, 1f)

    /** 0 off, 1 light, 2 medium, 3 strong. */
    fun hapticLevel(sp: SharedPreferences): Int =
        sp.getInt(KEY_HAPTIC, 2).coerceIn(0, 3)

    /** Global colour source: fixed black, Material You, or follow the app (light/dark picked from its own pixels). */
    fun colorMode(sp: SharedPreferences): ToolbeltPolicy.ColorMode =
        ToolbeltPolicy.ColorMode.fromId(sp.getInt(KEY_COLOR_MODE, 0))


    /**
     * How opaque the belt's *background bar* is, 0-100. Layers on top of
     * whichever [colorMode] is active - default 100 reproduces today's exact
     * colors unchanged. Icon tint is never affected, only the bar behind it.
     * Clamped to a 15 floor so the belt can't be accidentally made fully
     * invisible (indistinguishable from broken).
     */
    fun barOpacityPercent(sp: SharedPreferences): Int =
        sp.getInt(KEY_BAR_OPACITY, 100).coerceIn(15, 100)

    /** Persisted per-app overrides (the old "keep belt" list is folded in once, see [migrateKeepApps]). */
    fun getPerAppConfigs(sp: SharedPreferences): Map<String, ToolbeltPolicy.AppConfig> {
        val raw = sp.getString(KEY_PER_APP_CONFIG, null) ?: return emptyMap()
        val map = mutableMapOf<String, ToolbeltPolicy.AppConfig>()
        try {
            val json = JSONObject(raw)
            for (pkg in json.keys()) {
                val obj = json.optJSONObject(pkg) ?: continue
                val config = ToolbeltPolicy.AppConfig(
                    ToolbeltPolicy.PerAppColor.fromId(obj.optInt("color", -1)),
                    ToolbeltPolicy.PerAppVisibility.fromId(obj.optInt("visibility", 0)),
                )
                if (!config.isDefault) map[pkg] = config
            }
        } catch (_: Exception) {}
        return map
    }

    fun getAppConfig(sp: SharedPreferences, pkg: String?): ToolbeltPolicy.AppConfig =
        if (pkg == null) ToolbeltPolicy.AppConfig() else getPerAppConfigs(sp)[pkg] ?: ToolbeltPolicy.AppConfig()

    private fun savePerAppConfigs(sp: SharedPreferences, map: Map<String, ToolbeltPolicy.AppConfig>) {
        val json = JSONObject()
        for ((k, v) in map) {
            json.put(k, JSONObject().put("color", v.color.id).put("visibility", v.visibility.id))
        }
        sp.edit().putString(KEY_PER_APP_CONFIG, json.toString()).apply()
    }

    fun setAppConfig(context: Context, pkg: String, config: ToolbeltPolicy.AppConfig) {
        val sp = prefs(context)
        val map = getPerAppConfigs(sp).toMutableMap()
        if (config.isDefault) map.remove(pkg) else map[pkg] = config
        savePerAppConfigs(sp, map)
    }

    /** One-off: turns the former "keep belt in fullscreen" package list into per-app "always show". */
    fun migrateKeepApps(sp: SharedPreferences) {
        val keep = beltKeepApps(sp)
        if (keep.isEmpty()) return
        savePerAppConfigs(sp, ToolbeltPolicy.mergeKeepApps(getPerAppConfigs(sp), keep))
        sp.edit().remove(KEY_BELT_KEEP_APPS).apply()
    }

    fun putGlobalString(context: Context, key: String, value: String) {
        try {
            android.provider.Settings.Global.putString(context.contentResolver, key, value)
        } catch (_: Exception) {
            RootShell.run("settings put global $key '$value'")
        }
    }

    /**
     * Opaque base colour of the bar for the fixed modes. [FOLLOW_APP][ToolbeltPolicy.ColorMode.FOLLOW_APP] is
     * resolved by the overlay from the screen's own pixels, so here it returns the dark neutral as a fallback.
     */
    fun baseBarColor(context: Context, mode: ToolbeltPolicy.ColorMode): Int {
        if (mode != ToolbeltPolicy.ColorMode.MATERIAL) return ToolbeltPolicy.FOLLOW_DARK
        val night = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return try {
            context.getColor(if (night) android.R.color.system_neutral1_800 else android.R.color.system_neutral2_100)
        } catch (_: Throwable) {
            ToolbeltPolicy.FOLLOW_DARK
        }
    }

    /** Scales [color]'s existing alpha by [percent] (0-100); RGB channels untouched. */
    fun withOpacity(color: Int, percent: Int): Int {
        val newAlpha = (android.graphics.Color.alpha(color) * percent / 100f).toInt().coerceIn(0, 255)
        return (newAlpha shl 24) or (color and 0x00FFFFFF)
    }

    /**
     * Enable / disable the whole module. Persists the toggle and pushes the
     * world-readable mirror the launcher hook reads. Restarting the launcher so
     * the hook re-evaluates is left to the caller.
     */
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        pushGlobalActive(enabled)
    }

    fun beltKeepApps(sp: SharedPreferences): Set<String> =
        sp.getStringSet(KEY_BELT_KEEP_APPS, emptySet()) ?: emptySet()

    fun pushGlobalActive(active: Boolean) {
        RootShell.run("settings put global $GLOBAL_ACTIVE ${if (active) 1 else 0}")
    }

    // --- location privacy indicator suppression -------------------------

    fun isPrivacyIndicatorOff(sp: SharedPreferences): Boolean =
        sp.getBoolean(KEY_PRIVACY_INDICATOR_OFF, false)

    /** Parse a `device_config get` line into on/off/unknown. */
    private fun parseFlag(raw: String): Boolean? = when (raw.trim()) {
        "true" -> true
        "false" -> false
        else -> null
    }

    /** Whether the boot script that re-applies the suppression is installed. */
    fun isIndicatorScriptInstalled(): Boolean = AssetInstaller.fileExists(INDICATOR_TARGET)

    // --- camera / microphone privacy chip suppression --------------------
    // Same mechanism as the location icon, other flag: SystemUI reads privacy/camera_mic_icons_enabled (default on)
    // to decide whether to draw the green dot and the chip. Both go away with it, and so does the visual cue that an
    // app is using the camera or microphone.

    fun isCamMicIndicatorOff(sp: SharedPreferences): Boolean = sp.getBoolean(KEY_PRIVACY_CAMMIC_OFF, false)

    fun isCamMicScriptInstalled(): Boolean = AssetInstaller.fileExists(CAMMIC_TARGET)

    /** Live flag. An unset flag means the default (indicators on), so `null` from the shell is reported as true. */
    fun readCamMicIndicatorEnabled(): Boolean =
        parseFlag(RootShell.run("device_config get $DC_PRIVACY_NS $DC_CAMMIC_INDICATOR").outString) ?: true

    /** Turns the camera / microphone chip off (or back on, by deleting the flag so the default applies). Returns the live value. */
    fun applyCamMicIndicator(context: Context, suppress: Boolean): Boolean {
        prefs(context).edit().putBoolean(KEY_PRIVACY_CAMMIC_OFF, suppress).apply()
        val cmd = if (suppress)
            "device_config set_sync_disabled_for_tests persistent; device_config put $DC_PRIVACY_NS $DC_CAMMIC_INDICATOR false"
        else "device_config delete $DC_PRIVACY_NS $DC_CAMMIC_INDICATOR"
        RootShell.run(cmd)
        if (suppress) AssetInstaller.installFromAsset(context, CAMMIC_SCRIPT, CAMMIC_TARGET) {
            it.replace("__SELF__", CAMMIC_TARGET).replace("__FLAG__", DC_CAMMIC_INDICATOR)
        } else AssetInstaller.removeFile(CAMMIC_TARGET)
        return readCamMicIndicatorEnabled()
    }

    /** The live value of the location-indicator flag, read with root. `null` = couldn't read. */
    fun readLocationIndicatorEnabled(): Boolean? =
        parseFlag(RootShell.run("device_config get $DC_PRIVACY_NS $DC_LOCATION_INDICATOR").outString)

    /**
     * Turn the status-bar location icon off (or back on) system-wide with root.
     * When suppressing, also freezes device_config server sync so the flag isn't
     * refreshed back on a reboot or a Phenotype push. Persists the intent to
     * [KEY_PRIVACY_INDICATOR_OFF] and returns the flag value read back afterwards
     * (`true` = icon still on, `false` = suppressed, `null` = read failed).
     */
    fun applyLocationIndicator(context: Context, suppress: Boolean): Boolean? {
        prefs(context).edit().putBoolean(KEY_PRIVACY_INDICATOR_OFF, suppress).apply()
        val target = if (suppress) "false" else "true"
        val cmd = buildString {
            if (suppress) append("device_config set_sync_disabled_for_tests persistent; ")
            append("device_config put $DC_PRIVACY_NS $DC_LOCATION_INDICATOR $target; ")
            append("device_config get $DC_PRIVACY_NS $DC_LOCATION_INDICATOR")
        }
        val lastLine = RootShell.run(cmd).outString.trim().lines().lastOrNull().orEmpty()
        // The flag is reset during boot, so persist the intent with a service.d
        // script that re-applies it (removed again when the icon is restored).
        if (suppress) AssetInstaller.installFromAsset(context, INDICATOR_SCRIPT, INDICATOR_TARGET)
        else AssetInstaller.removeFile(INDICATOR_TARGET)
        return parseFlag(lastLine)
    }

    /**
     * Total reserved height in dp: 0 when off, the grab strip when collapsed, or
     * the belt (+ handle if collapsible) when shown. Every colour mode reserves
     * the space.
     */
    fun reservedDp(sp: SharedPreferences): Int = when {
        !isEnabled(sp) -> 0
        isCollapsed(sp) -> COLLAPSED_DP
        isCollapsible(sp) -> heightDp(sp) + HANDLE_DP
        else -> heightDp(sp)
    }

    /**
     * Push the bottom inset the launcher hook reserves for the belt and return
     * whether it changed (the taskbar only re-reads this on recreation, so the
     * caller restarts the launcher only when this returns true).
     */
    fun pushInset(context: Context): Boolean {
        val px = (reservedDp(prefs(context)) * context.resources.displayMetrics.density).toInt()
        val cur = RootShell.run("settings get global $GLOBAL_INSET_PX").outString.trim().toIntOrNull()
        if (cur == px) return false
        RootShell.run("settings put global $GLOBAL_INSET_PX $px")
        return true
    }

    /** Records the live navigation_mode so the hook knows whether to kill the edge gesture too. */
    fun syncNavMode(context: Context): Int {
        val mode = try {
            android.provider.Settings.Secure.getInt(
                context.contentResolver, "navigation_mode", 0
            )
        } catch (_: Exception) {
            0
        }
        RootShell.run("settings put global $GLOBAL_NAV_MODE $mode")
        return mode
    }

    // --- slot config (de)serialisation ------------------------------------

    fun getSlots(sp: SharedPreferences): List<Slot> {
        val raw = sp.getString(KEY_SLOTS, null) ?: return DEFAULT_SLOTS
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<Slot>(SLOT_COUNT)
            for (i in 0 until SLOT_COUNT) {
                val o = arr.optJSONObject(i)
                if (o == null) {
                    out.add(DEFAULT_SLOTS[i])
                } else {
                    out.add(
                        Slot(
                            icon = ToolbeltIcon.fromId(o.optString("icon")),
                            tap = ToolbeltAction.fromId(o.optString("tap")),
                            doubleTap = ToolbeltAction.fromId(o.optString("double")),
                            longTap = ToolbeltAction.fromId(o.optString("long")),
                            tapArg = o.optString("tapArg").ifEmpty { null },
                            doubleArg = o.optString("doubleArg").ifEmpty { null },
                            longArg = o.optString("longArg").ifEmpty { null },
                        )
                    )
                }
            }
            out
        } catch (_: Exception) {
            DEFAULT_SLOTS
        }
    }

    fun getSlots(context: Context): List<Slot> = getSlots(prefs(context))

    fun setSlots(context: Context, slots: List<Slot>) {
        val arr = JSONArray()
        slots.take(SLOT_COUNT).forEach { s ->
            arr.put(
                JSONObject()
                    .put("icon", s.icon.id)
                    .put("tap", s.tap.id)
                    .put("double", s.doubleTap.id)
                    .put("long", s.longTap.id)
                    .put("tapArg", s.tapArg ?: "")
                    .put("doubleArg", s.doubleArg ?: "")
                    .put("longArg", s.longArg ?: "")
            )
        }
        prefs(context).edit().putString(KEY_SLOTS, arr.toString()).apply()
    }

    fun resetSlots(context: Context) = setSlots(context, DEFAULT_SLOTS)

    /**
     * Overridden to return true by [com.kgr.key2toolbox.xposed.NavBarHookInit]
     * when it loads in our own process, so the UI can tell the user whether the
     * LSPosed side is actually active. Keep the body a plain `return false`.
     */
    @JvmStatic
    fun isXposedActive(): Boolean = false

    /** Restart the launcher so NavBarHookInit's taskbar hooks re-run the inset math. */
    fun restartLauncher(): Boolean {
        val pid = RootShell.run("pidof com.android.launcher3").outString.trim()
            .ifEmpty { RootShell.run("pidof org.lineageos.trebuchet").outString.trim() }
        if (pid.isEmpty()) return false
        return RootShell.run("kill -9 $pid").success
    }
}

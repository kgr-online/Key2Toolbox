package com.kgr.key2toolbox.modules

import android.content.Context
import com.kgr.key2toolbox.core.RootShell
import com.kgr.key2toolbox.service.Key2AccessibilityService

/**
 * Applies a [NavPolicy.State] to the ROM's navigation settings (all through root):
 *  - on-screen navigation bar: LineageSettings.System `force_show_navbar`
 *  - gesture hint: LineageSettings.System `navigation_bar_hint`
 *  - navigation mode: `navigation_mode` plus the navbar overlay (the setting alone does not switch SystemUI)
 *
 * The user's own value of a field is saved the first time we override it (`navpol_orig_<field>`, "null" = unset) and
 * written back as soon as the policy lets go of that field, or of everything (state null, service stopping). Same
 * pattern as [SystemBackGesture], and the saved value is what makes this correct after the process died mid-override.
 * A field is only written when it differs from the live value: a redundant write still makes the launcher's
 * Taskbar rebuild itself.
 */
object NavController {

    private const val NAVBAR = "force_show_navbar"
    private const val HINT = "navigation_bar_hint"
    private const val MODE = "navigation_mode"
    private const val OVERLAY_GESTURAL = "com.android.internal.systemui.navbar.gestural"
    private const val OVERLAY_THREE_BUTTON = "com.android.internal.systemui.navbar.threebutton"

    /** Mode chosen for when the Toolbelt is off ([NavPolicy.Mode] id). */
    const val KEY_MODE = "nav_policy_mode"

    fun mode(sp: android.content.SharedPreferences) = NavPolicy.Mode.fromId(sp.getInt(KEY_MODE, NavPolicy.Mode.SYSTEM.id))

    private fun prefs(context: Context) =
        context.getSharedPreferences(Key2AccessibilityService.PREFS, Context.MODE_PRIVATE)

    private fun origKey(field: String) = "navpol_orig_$field"

    private fun readLineage(field: String): String? {
        val out = RootShell.run("content query --uri content://lineagesettings/system --where \"name='$field'\"").outString
        return Regex("value=([^,\\s]*)").find(out)?.groupValues?.get(1)
    }

    private fun readMode(): String? =
        RootShell.run("settings get secure $MODE").outString.trim().takeIf { it.isNotEmpty() && it != "null" }

    private fun writeLineage(field: String, value: String?) {
        RootShell.run(
            if (value == null) "content delete --uri content://lineagesettings/system --where \"name='$field'\""
            else "content insert --uri content://lineagesettings/system --bind name:s:$field --bind value:s:$value"
        )
    }

    private fun writeMode(value: Int) {
        val overlay = if (value == 2) OVERLAY_GESTURAL else OVERLAY_THREE_BUTTON
        RootShell.run("cmd overlay enable-exclusive --category $overlay; settings put secure $MODE $value")
    }

    /** Sets one field to [want] (null = restore the saved original). [read] / [write] work on the string value. */
    private fun field(
        context: Context, name: String, want: String?, read: () -> String?, write: (String?) -> Unit,
    ) {
        val sp = prefs(context)
        val saved = origKey(name)
        if (want == null) {
            if (!sp.contains(saved)) return                    // never overridden: nothing to give back
            val orig = sp.getString(saved, "null")!!.takeIf { it != "null" }
            if (read() != orig) write(orig)
            sp.edit().remove(saved).apply()
            return
        }
        if (!sp.contains(saved)) sp.edit().putString(saved, read() ?: "null").apply()
        if (read() != want) write(want)
    }

    /** Applies [state] (null = give every managed field back). Blocking, root shells: call off the main thread. */
    @Synchronized
    fun apply(context: Context, state: NavPolicy.State?) {
        try {
            // Mode first: switching the overlay recreates the bars, and the bar flag then lands on the new ones.
            field(context, MODE, state?.navMode?.toString(), ::readMode) { v -> v?.toIntOrNull()?.let(::writeMode) }
            field(context, NAVBAR, state?.navbar?.let { if (it) "1" else "0" }, { readLineage(NAVBAR) }) { writeLineage(NAVBAR, it) }
            field(context, HINT, state?.hintHidden?.let { if (it) "0" else "1" }, { readLineage(HINT) }) { writeLineage(HINT, it) }
            // The launcher hook reads this to know whether the edge gesture must be killed too.
            ToolbeltController.syncNavMode(context)
        } catch (_: Throwable) {
            // Root unavailable: the next reconcile retries.
        }
    }
}

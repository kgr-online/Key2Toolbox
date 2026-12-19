package com.kgr.key2toolbox.modules

/**
 * Pure decision logic for how the phone navigates (no Android types, so it runs in JVM tests): which of the four
 * things we manage should be on, given whether the Toolbelt is enabled, whether it is visible right now, and the
 * mode the user picked for when it is not in use. [NavController] applies the result.
 *
 * Managed: the capacitive-key blocker, the on-screen navigation bar, the system navigation mode (gestures or three
 * buttons) and the gesture-navigation hint. A null field means "put back what the user had".
 */
object NavPolicy {

    /** What the user wants while the Toolbelt is off. [SYSTEM] = leave everything to the ROM's own settings. */
    enum class Mode(val id: Int) {
        SYSTEM(-1), PHYSICAL(0), GESTURES(1), THREE_BUTTON(2);

        companion object {
            fun fromId(id: Int) = entries.firstOrNull { it.id == id } ?: SYSTEM
        }
    }

    /** [navMode] uses Settings.Secure.navigation_mode values (0 = three buttons, 2 = gestures). */
    data class State(
        val blocker: Boolean,          // capacitive Back / Home / Recents switched off
        val navbar: Boolean?,          // on-screen navigation bar (Lineage force_show_navbar)
        val navMode: Int?,
        val hintHidden: Boolean?,      // gesture-navigation hint (Lineage navigation_bar_hint)
    )

    /**
     * Toolbelt on and showing: it IS the navigation, so the keys are blocked, the real bar is on (the launcher hook
     * borrows its inset for the belt), gestures on, hint hidden. Toolbelt on but hidden (fullscreen, lockscreen): only
     * the blocker goes off, so the keys work. The bar, mode and hint must NOT follow the belt's visibility: every
     * change of them makes Launcher3 exit and restart (measured on the KEY2: 16 restarts in 9 minutes of switching
     * between fullscreen and normal apps, with a flash of Recents and a frozen screen), while the blocker is a sysfs
     * write with no side effect.
     * Toolbelt off: the chosen [Mode]; [Mode.SYSTEM] returns null (everything restored).
     */
    fun desired(beltOn: Boolean, beltShown: Boolean, mode: Mode): State? = when {
        beltOn && beltShown -> State(blocker = true, navbar = true, navMode = 2, hintHidden = true)
        beltOn -> State(blocker = false, navbar = true, navMode = 2, hintHidden = true)
        else -> when (mode) {
            Mode.SYSTEM -> null
            Mode.PHYSICAL -> State(blocker = false, navbar = false, navMode = 0, hintHidden = null)
            Mode.GESTURES -> State(blocker = true, navbar = true, navMode = 2, hintHidden = null)
            Mode.THREE_BUTTON -> State(blocker = true, navbar = true, navMode = 0, hintHidden = null)
        }
    }

    /**
     * Whether we must light the capacitive keys ourselves. The ROM's PowerManagerService forces the button light off
     * while the on-screen bar (force_show_navbar) is on, so keys that are active under that bar would stay dark.
     * With the bar off the ROM lights them as usual, so we stay out of it.
     */
    fun buttonLight(state: State?): Boolean = state != null && !state.blocker && state.navbar == true

    /**
     * Key light level 0-255, as the ROM's PowerManagerService computes it from the BlackBerry Settings options:
     * [brightness] (button_brightness, 0..1) times the screen brightness (screen_brightness / 255, at least 0.01) when
     * the light is adaptive, the plain setting when it is fixed. "Only when pressed" cannot be reproduced here (it
     * needs the touch events), so the light stays off then.
     */
    fun buttonLevel(brightness: Float, adaptive: Boolean, screen: Int, onlyWhenPressed: Boolean): Int {
        if (onlyWhenPressed) return 0
        val factor = if (adaptive) maxOf(0.01f, screen / 255f) else 1f
        return Math.round(brightness.coerceIn(0f, 1f) * factor * 255f).coerceIn(0, 255)
    }

    /** True when the keys stay blocked in the steady state, so the boot script should keep them off before the app runs. */
    fun persistsBlocker(beltOn: Boolean, mode: Mode): Boolean = desired(beltOn, true, mode)?.blocker == true
}

package com.kgr.key2toolbox.xposed

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.provider.Settings
import android.view.View
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * LSPosed-only hook that forces the two-row Grid Overview (Recents) layout in the
 * Key2's LineageOS 22.2 launcher (AOSP Launcher3 / QuickStep, packaged as
 * `com.android.launcher3` / TrebuchetQuickStep).
 *
 * How it works on this build (verified by decompiling TrebuchetQuickStep.apk):
 *
 *  - Overview task geometry (`BaseContainerInterface.calculateCarouselTaskSize`,
 *    the grid-size math, ~15 read sites in `RecentsView`) branches on the plain
 *    `DeviceProfile.isTablet` field, NOT on `RecentsView.showAsGrid()`. Forcing
 *    only `showAsGrid()` does nothing visible.
 *  - `isTablet` is derived, early in the `DeviceProfile` constructor and before
 *    any of that geometry is computed, from
 *    `DisplayController.Info.isTablet(WindowBounds)` (`smallestWidthDp >= 600`).
 *    So the one effective lever is that source method: return `true` while Grid
 *    mode is active and every downstream metric is computed on the tablet path.
 *  - There is no `enableGridOnlyOverview` flag on this build (no
 *    `com.android.launcher3.Flags` class), so nothing else to flip.
 *
 * Trade-off: `isTablet` also drives the persistent taskbar and hotseat sizing on
 * the same `DeviceProfile`. [suppressTaskbar] undoes the taskbar; the hotseat /
 * workspace may still shift slightly. A truly surgical fix would patch only the
 * overview read sites (what q25toolbox does with a bind-mounted, smali-patched
 * APK) - Xposed can't intercept individual field reads, so this is as close as a
 * pure hook gets.
 *
 * Config (world-readable `Settings.Global`, written with root by
 * [com.kgr.key2toolbox.modules.RecentsController]):
 *   - key2_recents_layout_mode : 1 = Grid (this hook). 0 Stock / 2 Masonry /
 *     3 Slim List are all no-ops here - 2 and 3 are drawn as our own overlay
 *     ([com.kgr.key2toolbox.service.SlimRecentsOverlayController]), not by
 *     bending Launcher3.
 *   - key2_recents_scrim_alpha : 0.0 .. 1.0  (Overview background opacity)
 *
 * Debug on device:  `adb logcat | grep Key2Toolbox-Xposed`
 */
class RecentsHookInit : IXposedHookLoadPackage {

    companion object {
        private const val TAG = "Key2Toolbox-Xposed"
        private const val SELF_PKG = "com.kgr.key2toolbox"

        const val PREF_RECENTS_MODE = "key2_recents_layout_mode"
        const val PREF_SCRIM_ALPHA = "key2_recents_scrim_alpha"

        /** Launcher animation duration multiplier while Grid is active (0.25 .. 1.5; lower = faster). */
        const val PREF_ANIM_SCALE = "key2_recents_anim_scale"
        const val DEFAULT_ANIM_SCALE = 0.6f

        const val MODE_STOCK = 0
        const val MODE_GRID = 1

        // LineageOS 22 ships AOSP Launcher3 under its own package name; the
        // Trebuchet name is kept only as a guard against a future rename.
        private val TARGET_PACKAGES = setOf(
            "com.android.launcher3",
            "org.lineageos.trebuchet"
        )
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName == SELF_PKG) {
            selfProbe(lpparam.classLoader)
            return
        }
        if (lpparam.packageName !in TARGET_PACKAGES) return

        XposedBridge.log("[$TAG] loaded in ${lpparam.packageName}, installing Recents hooks")
        val cl = lpparam.classLoader
        if (!com.kgr.key2toolbox.core.Platform.isLineage23) {
            // LineageOS 22 (Android 15): requires forcing tablet DeviceProfile to achieve 2-row Overview grid
            forceOverviewTablet(cl)
            fixupOverviewDeviceProfile(cl)
            guardNavButtonLayoutFactory(cl)
            forceShowAsGrid(cl)
        } else {
            XposedBridge.log("[$TAG] LineageOS 23 detected: using native OverviewTiles, skipping tablet spoofing")
        }
        filterLauncherFromOverview(cl)
        scaleOverviewScrim(cl)
        speedUpAnimations()
    }

    // --- config -----------------------------------------------------------

    private fun mode(context: Context): Int = try {
        Settings.Global.getInt(context.contentResolver, PREF_RECENTS_MODE, MODE_STOCK)
    } catch (t: Throwable) {
        MODE_STOCK
    }

    /** Grid is the only mode this hook acts on. STOCK / Masonry / Slim List all fall through. */
    private fun gridActive(): Boolean {
        val ctx = currentApplication() ?: return false
        return mode(ctx) == MODE_GRID
    }

    private fun scrimAlpha(context: Context): Float = try {
        Settings.Global.getFloat(context.contentResolver, PREF_SCRIM_ALPHA, 1.0f)
    } catch (t: Throwable) {
        1.0f
    }

    private fun animScale(context: Context): Float = try {
        Settings.Global.getFloat(context.contentResolver, PREF_ANIM_SCALE, DEFAULT_ANIM_SCALE)
            .coerceIn(0.25f, 1.5f)
    } catch (t: Throwable) {
        DEFAULT_ANIM_SCALE
    }

    // --- hooks ------------------------------------------------------------

    /**
     * The decisive lever: `DisplayController.Info.isTablet(WindowBounds)` -> true
     * while Grid mode is active, so the `DeviceProfile` constructor computes
     * tablet (two-row grid) Overview metrics.
     *
     * Scoped to the launcher / RecentsActivity profile only: when the
     * `DeviceProfile` currently being built belongs to the **Taskbar**
     * ([buildingForTaskbar]), fall through to the stock value. Forcing tablet on
     * the Taskbar's own profile, combined with the [fixupOverviewDeviceProfile]
     * `isTaskbarPresent` clear, leaves it in the `(isTablet && !isTaskbarPresent)`
     * state that `NavButtonLayoutFactory.getUiLayoutter()` has no branch for -> it
     * throws `IllegalStateException("No layoutter found")` on every taskbar-window
     * config change (fullscreen toggle, rotation, dark mode, IME) and the launcher
     * process crash-loops.
     */
    private fun forceOverviewTablet(cl: ClassLoader) {
        try {
            XposedHelpers.findAndHookMethod(
                "com.android.launcher3.util.DisplayController\$Info", cl,
                "isTablet", "com.android.launcher3.util.WindowBounds",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (gridActive() && !buildingForTaskbar()) param.result = true
                    }
                }
            )
            XposedBridge.log("[$TAG] hooked DisplayController.Info.isTablet")
        } catch (t: Throwable) {
            XposedBridge.log("[$TAG] Info.isTablet hook failed: ${t.message}")
        }
    }

    /**
     * Two post-construction fixups on every `DeviceProfile`, applied only while
     * grid mode is active:
     *
     *  1. Taskbar: [forceOverviewTablet] also makes the profile mark the
     *     persistent taskbar present. Clear `isTaskbarPresent` / `taskbarHeight`
     *     so the floating tablet nav bar does not appear (both fields non-final
     *     on this build).
     *  2. Grid dimens: `task_thumbnail_icon_drawable_size_grid`,
     *     `overview_grid_row_spacing` and `overview_grid_side_margin` are all
     *     `0dp` in Launcher3's default (phone) resource bucket - real values
     *     exist only under `sw600dp`. Forcing the tablet path therefore lays the
     *     grid out with 0-size task icons (the reported "no app icons") and no
     *     row gap. Backfill the zeroed fields: the grid icon size from the
     *     non-grid one (44dp), spacing/margin from density-scaled defaults.
     */
    private fun fixupOverviewDeviceProfile(cl: ClassLoader) {
        val dp = try {
            XposedHelpers.findClass("com.android.launcher3.DeviceProfile", cl)
        } catch (t: Throwable) {
            XposedBridge.log("[$TAG] DeviceProfile not found: ${t.message}")
            return
        }
        val density = currentApplication()?.resources?.displayMetrics?.density ?: 2.75f
        fun px(dpValue: Int) = (dpValue * density).toInt()

        var n = 0
        for (ctor in dp.declaredConstructors) {
            try {
                XposedBridge.hookMethod(ctor, object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (!gridActive()) return
                        val o = param.thisObject

                        // Never touch the Taskbar's own DeviceProfile. It
                        // genuinely hosts a taskbar; clearing isTaskbarPresent
                        // here (while forceOverviewTablet has isTablet true) is
                        // what makes NavButtonLayoutFactory.getUiLayoutter()
                        // throw "No layoutter found" and crash-loop the launcher.
                        if (isTaskbarContext(param.args.getOrNull(0)) || buildingForTaskbar()) return

                        runCatching { XposedHelpers.setBooleanField(o, "isTaskbarPresent", false) }
                        runCatching { XposedHelpers.setIntField(o, "taskbarHeight", 0) }
                        runCatching {
                            if (XposedHelpers.getIntField(o, "overviewTaskIconDrawableSizeGridPx") <= 0) {
                                val nonGrid = XposedHelpers.getIntField(o, "overviewTaskIconDrawableSizePx")
                                XposedHelpers.setIntField(
                                    o, "overviewTaskIconDrawableSizeGridPx",
                                    if (nonGrid > 0) nonGrid else px(44)
                                )
                            }
                        }
                        runCatching {
                            if (XposedHelpers.getIntField(o, "overviewRowSpacing") <= 0)
                                XposedHelpers.setIntField(o, "overviewRowSpacing", px(24))
                        }
                        runCatching {
                            if (XposedHelpers.getIntField(o, "overviewGridSideMargin") <= 0)
                                XposedHelpers.setIntField(o, "overviewGridSideMargin", px(12))
                        }
                    }
                })
                n++
            } catch (t: Throwable) {
                XposedBridge.log("[$TAG] DeviceProfile ctor hook failed: ${t.message}")
            }
        }
        XposedBridge.log("[$TAG] overview profile fixup on $n DeviceProfile constructor(s)")
    }

    /**
     * Safety net for the "No layoutter found" launcher crash.
     *
     * `NavButtonLayoutFactory$Companion.getUiLayoutter(deviceProfile, ...)` on
     * this build maps the nav-button layout from `deviceProfile`:
     *
     *   isPhoneMode          -> phone portrait / landscape / seascape / gesture
     *   isTaskbarPresent     -> tablet (or kids / setup) layoutter
     *   else                 -> throw IllegalStateException("No layoutter found")
     *
     * and `isPhoneMode` is false unless `isPhone && !isTaskbarPresent`. So any
     * `DeviceProfile` that ends up `isTablet && !isTaskbarPresent` (which the
     * Grid hooks can produce) crashes the launcher process on the next config
     * change. [forceOverviewTablet] / [fixupOverviewDeviceProfile] already avoid
     * creating that state on the Taskbar profile; this hook is belt-and-braces
     * for any path that still slips through: if the incoming profile would take
     * the throwing branch, flip `isTaskbarPresent` on for the duration of the
     * call so the tablet layoutter is selected, then restore it.
     */
    private fun guardNavButtonLayoutFactory(cl: ClassLoader) {
        var hooked = false
        runCatching {
            val companion = XposedHelpers.findClass(
                "com.android.launcher3.taskbar.navbutton.NavButtonLayoutFactory\$Companion", cl
            )
            XposedBridge.hookAllMethods(companion, "getUiLayoutter", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val dp = param.args.getOrNull(0) ?: return
                    val present = runCatching {
                        XposedHelpers.getBooleanField(dp, "isTaskbarPresent")
                    }.getOrNull() ?: return
                    if (present) return
                    val isPhone = runCatching {
                        XposedHelpers.getBooleanField(dp, "isPhone")
                    }.getOrDefault(false)
                    // A real phone-mode profile has a layoutter already; only the
                    // tablet-without-taskbar profile needs rescuing.
                    if (isPhone) return
                    runCatching { XposedHelpers.setBooleanField(dp, "isTaskbarPresent", true) }
                    param.setObjectExtra("k2_restore_taskbar_present", true)
                    XposedBridge.log("[$TAG] getUiLayoutter: patched isTaskbarPresent for this call")
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.getObjectExtra("k2_restore_taskbar_present") != null) {
                        runCatching {
                            XposedHelpers.setBooleanField(param.args[0], "isTaskbarPresent", false)
                        }
                    }
                }
            })
            hooked = true
        }
        XposedBridge.log("[$TAG] NavButtonLayoutFactory guard attached=$hooked")
    }

    /**
     * `RecentsView.showAsGrid()` gates paging / clear-all placement. With
     * [forceOverviewTablet] it already returns true on its own, but pinning it
     * makes Stock mode deterministic and is cheap.
     */
    private fun forceShowAsGrid(cl: ClassLoader) {
        try {
            XposedHelpers.findAndHookMethod(
                "com.android.quickstep.views.RecentsView", cl, "showAsGrid",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val ctx = (param.thisObject as? View)?.context ?: return
                        param.result = mode(ctx) == MODE_GRID
                    }
                }
            )
            XposedBridge.log("[$TAG] hooked RecentsView.showAsGrid")
        } catch (t: Throwable) {
            XposedBridge.log("[$TAG] showAsGrid hook failed: ${t.message}")
        }
    }

    /**
     * Drop the launcher's own task from the Overview list. On this device the
     * home app is a third party (KISS), so QuickStep's `RecentsActivity` /
     * `Launcher` task is not recognised as "the home task to hide" and leaks
     * into Overview as a blank, thumbnail-less tile - most visibly as the first
     * card when Overview is opened via `GLOBAL_ACTION_RECENTS` from the toolbelt.
     *
     * `RecentsView.applyLoadPlan(List<GroupTask>)` is the single point where the
     * view receives the task list; filter out any GroupTask whose task belongs
     * to `com.android.launcher3` / `org.lineageos.trebuchet` or carries a HOME
     * intent, and hand `applyLoadPlan` the trimmed list. Gated on grid mode so
     * it tracks the rest of this module; widen if it turns out to happen in the
     * stock layout too.
     */
    private fun filterLauncherFromOverview(cl: ClassLoader) {
        val hook = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                if (!gridActive()) return
                val src = param.args.getOrNull(0) as? List<*> ?: return
                val kept = src.filterNot { isLauncherGroupTask(it) }
                if (kept.size != src.size) {
                    param.args[0] = ArrayList(kept)
                    XposedBridge.log("[$TAG] applyLoadPlan: dropped ${src.size - kept.size} launcher/home tile(s)")
                }
            }
        }
        val recentsViewClass = try {
            XposedHelpers.findClass("com.android.quickstep.views.RecentsView", cl)
        } catch (_: Throwable) {
            return
        }

        var hooked = false
        // Lineage 22 (Android 15): applyLoadPlan(List)
        try {
            XposedHelpers.findAndHookMethod(recentsViewClass, "applyLoadPlan", "java.util.List", hook)
            hooked = true
        } catch (_: Throwable) {}

        // Lineage 23 (Android 16): applyLoadPlan(List, int)
        try {
            XposedHelpers.findAndHookMethod(recentsViewClass, "applyLoadPlan", "java.util.List", Int::class.javaPrimitiveType, hook)
            hooked = true
        } catch (_: Throwable) {}

        if (hooked) {
            XposedBridge.log("[$TAG] hooked RecentsView.applyLoadPlan (launcher-tile filter)")
        } else {
            XposedBridge.log("[$TAG] applyLoadPlan hook failed on all signatures")
        }
    }

    private fun isLauncherGroupTask(gt: Any?): Boolean {
        gt ?: return false
        for (field in arrayOf("task1", "task2")) {
            val task = runCatching { XposedHelpers.getObjectField(gt, field) }.getOrNull() ?: continue
            val top = runCatching { XposedHelpers.getObjectField(task, "topActivity") }
                .getOrNull() as? android.content.ComponentName
            if (top?.packageName in TARGET_PACKAGES) return true
            val key = runCatching { XposedHelpers.getObjectField(task, "key") }.getOrNull()
            val intent = runCatching { XposedHelpers.getObjectField(key, "baseIntent") }
                .getOrNull() as? android.content.Intent ?: continue
            if (intent.component?.packageName in TARGET_PACKAGES) return true
            if (intent.hasCategory(android.content.Intent.CATEGORY_HOME)) return true
        }
        return false
    }

    /**
     * Overview background scrim opacity - scale the returned ARGB int's alpha by
     * the configured factor so the wallpaper shows through.
     *
     * In Lineage 22 (Android 15), getScrimColor returns an Int (ARGB).
     * In Lineage 23 (Android 16), getScrimColor returns a ScrimColors(backgroundColor, foregroundColor).
     */
    private fun scaleOverviewScrim(cl: ClassLoader) {
        val scale = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val ctx = param.args.firstOrNull { it is Context } as? Context
                    ?: currentApplication() ?: return
                val factor = scrimAlpha(ctx)
                if (factor >= 0.999f) return
                val result = param.result ?: return

                if (result is Int) {
                    // Lineage 22 (Android 15) path: primitive ARGB int
                    val a = (Color.alpha(result) * factor).toInt().coerceIn(0, 255)
                    param.result = Color.argb(a, Color.red(result), Color.green(result), Color.blue(result))
                } else if (result.javaClass.name.endsWith(".ScrimColors")) {
                    // Lineage 23 (Android 16) path: ScrimColors object (backgroundColor, foregroundColor)
                    try {
                        val bg = XposedHelpers.getIntField(result, "backgroundColor")
                        val fg = XposedHelpers.getIntField(result, "foregroundColor")
                        val aBg = (Color.alpha(bg) * factor).toInt().coerceIn(0, 255)
                        val newBg = Color.argb(aBg, Color.red(bg), Color.green(bg), Color.blue(bg))
                        param.result = XposedHelpers.newInstance(result.javaClass, newBg, fg)
                    } catch (t: Throwable) {
                        XposedBridge.log("[$TAG] ScrimColors alpha scale failed: ${t.message}")
                    }
                }
            }
        }
        val candidates = listOf(
            Triple("com.android.quickstep.fallback.RecentsState", "getScrimColor", "android.content.Context"),
            Triple("com.android.quickstep.views.RecentsState", "getScrimColor", "android.content.Context"),
            Triple("com.android.launcher3.uioverrides.states.OverviewState", "getWorkspaceScrimColor", "com.android.launcher3.Launcher"),
            Triple("com.android.launcher3.LauncherState", "getWorkspaceScrimColor", "com.android.launcher3.Launcher"),
        )
        for ((fqcn, method, param) in candidates) {
            try {
                XposedHelpers.findAndHookMethod(XposedHelpers.findClass(fqcn, cl), method, param, scale)
                XposedBridge.log("[$TAG] hooked $fqcn.$method")
            } catch (t: Throwable) {
                // not all launcher variants expose every one
            }
        }
        // The FallbackActivityInterface path that actually paints the RecentsActivity
        // scrim - hook by name only, whatever the state-class arg type is.
        runCatching {
            XposedBridge.hookAllMethods(
                XposedHelpers.findClass("com.android.quickstep.FallbackActivityInterface", cl),
                "getOverviewScrimColorForState", scale
            )
            XposedBridge.log("[$TAG] hooked FallbackActivityInterface.getOverviewScrimColorForState")
        }
    }

    // --- helpers --------------------------------------------------------

    /**
     * True when a `DeviceProfile` is currently being constructed on behalf of the
     * Taskbar (`TaskbarActivityContext.applyDeviceProfile` ->
     * `DeviceProfile.toBuilder(taskbarContext).build()`), rather than the
     * launcher / RecentsActivity. Used to keep the Grid tablet-mode overrides off
     * the Taskbar's own profile. Stack-based because the deciding call
     * (`DisplayController.Info.isTablet`) gets no context argument.
     */
    private fun buildingForTaskbar(): Boolean = try {
        Thread.currentThread().stackTrace.any {
            it.className.startsWith("com.android.launcher3.taskbar.")
        }
    } catch (t: Throwable) {
        false
    }

    /** True when [obj] is (or wraps) a `com.android.launcher3.taskbar.*` Context. */
    private fun isTaskbarContext(obj: Any?): Boolean {
        var c = obj
        var depth = 0
        while (c != null && depth < 6) {
            if (c.javaClass.name.startsWith("com.android.launcher3.taskbar.")) return true
            c = (c as? android.content.ContextWrapper)?.baseContext ?: break
            depth++
        }
        return false
    }

    /** Let the app's own UI detect that the module is enabled. */
    private fun selfProbe(cl: ClassLoader) {
        try {
            XposedHelpers.findAndHookMethod(
                "com.kgr.key2toolbox.modules.RecentsController", cl, "isXposedActive",
                XC_MethodReplacement.returnConstant(true)
            )
        } catch (t: Throwable) {
            XposedBridge.log("[$TAG] self-probe hook failed: ${t.message}")
        }
    }

    /**
     * Speeds up Overview by scaling the animator duration of the launcher process only.
     *
     * The Overview transitions (state change, task launch, dismiss, the fallback RecentsActivity) take
     * their lengths from constants scattered over a dozen classes (OverviewState 250/380 ms,
     * RecentsView 300 ms, RecentsActivity 336 ms, ...), so there is no single value to patch. They all
     * run as ValueAnimators, whose length is multiplied by a per-process static (what "Animator
     * duration scale" in Developer options sets for every process). Multiplying that static here, in
     * the launcher process alone, shortens them together without touching the rest of the system.
     * Spring/fling animations are not ValueAnimators and keep their feel.
     *
     * Only while Grid mode is active. The user's own animator scale still applies: the result is
     * Settings.Global.animator_duration_scale x [PREF_ANIM_SCALE]. The factor is re-read each time an
     * Overview/launcher activity starts, so a change in the app takes effect on the next open.
     */
    private fun speedUpAnimations() {
        var applying = false
        try {
            XposedHelpers.findAndHookMethod(
                ValueAnimator::class.java, "setDurationScale", Float::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (applying) return // our own call below: already scaled
                        val ctx = currentApplication() ?: return
                        if (mode(ctx) != MODE_GRID) return
                        param.args[0] = (param.args[0] as Float) * animScale(ctx)
                    }
                }
            )
            XposedHelpers.findAndHookMethod(
                Activity::class.java, "onStart",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val name = param.thisObject.javaClass.name
                        if (!name.startsWith("com.android.quickstep.") && !name.startsWith("com.android.launcher3.")) return
                        val ctx = param.thisObject as Context
                        val raw = Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
                        val target = if (mode(ctx) == MODE_GRID) raw * animScale(ctx) else raw
                        applying = true
                        try {
                            // setDurationScale is a hidden API: call it by reflection
                            XposedHelpers.callStaticMethod(ValueAnimator::class.java, "setDurationScale", target)
                        } finally { applying = false }
                    }
                }
            )
            XposedBridge.log("[$TAG] hooked animator duration scale (Grid overview speed-up)")
        } catch (t: Throwable) {
            XposedBridge.log("[$TAG] animation speed-up hook failed: ${t.message}")
        }
    }

    private fun currentApplication(): Context? = try {
        val at = XposedHelpers.callStaticMethod(
            XposedHelpers.findClass("android.app.ActivityThread", null),
            "currentActivityThread"
        )
        XposedHelpers.callMethod(at, "getApplication") as? Context
    } catch (t: Throwable) {
        null
    }
}

package com.kgr.key2toolbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Wifi
import com.kgr.key2toolbox.BuildConfig
import com.kgr.key2toolbox.settings.SettingsScreen
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import com.kgr.key2toolbox.R
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.LaunchedEffect
import com.kgr.key2toolbox.modules.RomFeatures

enum class AppTab(@StringRes val labelRes: Int, val icon: ImageVector) {
    Info(R.string.tab_info, Icons.Filled.Home),
    Keyboard(R.string.tab_keyboard, Icons.Filled.Keyboard),
    Display(R.string.tab_display, Icons.Filled.Smartphone),
    System(R.string.tab_system, Icons.Filled.Build),
    Network(R.string.tab_network, Icons.Filled.Wifi),
    Settings(R.string.tab_settings, Icons.Filled.Settings),
}

val keyboardScreens = listOf(
    Screen.CtrlKey,
    Screen.KbdLight,
    Screen.PinKeyboard,
    Screen.PocketKeyboardLock,
    Screen.ImeBlock,
    Screen.Calculator,
    Screen.ImeSuggestions,
    Screen.ChatComposer,
    Screen.InCallShortcuts,
    Screen.AutoFocus
)

val displayScreens = listOf(
    Screen.Dt2w,
    Screen.CallProximitySleep,
    Screen.ExtraDim,
    Screen.Recents,
    Screen.NavLock, // Navigation: holds the Toolbelt too
    Screen.Gestures,
    Screen.QrEnlarger
)

val networkScreens = listOf(
    Screen.Wifi5g,
    Screen.WirelessAdb,
    Screen.BtIdle,
    Screen.LocationIdle,
    Screen.AirplaneScheduler,
    Screen.Telemetry
)

val systemScreens = listOf(
    Screen.AdBlock,
    Screen.DenylistManager,
    Screen.GmsSensorGuard,
    Screen.K2PF,
    Screen.LedNotify,
    Screen.PlayStoreTagger,
    Screen.TickerNotifications,
    Screen.Zram,
    Screen.ZygiskDetach
)

@Composable
fun HomeScreen() {
    var tab by remember { mutableStateOf(AppTab.Info) }
    var detail by remember { mutableStateOf<Screen?>(null) }
    // One scroll state per tab, kept here: a tab's list leaves the composition while a detail screen is open, and its own
    // state would go with it, so coming back would start at the top.
    val scrolls = AppTab.entries.associateWith { rememberScrollState() }

    // Screens whose feature the ROM already provides natively (see RomFeatures).
    val context = LocalContext.current
    val hiddenByRom = remember(context) {
        buildSet {
            if (RomFeatures.nativeKeyboardBacklight(context)) add(Screen.KbdLight)
            if (RomFeatures.nativePinInput(context)) add(Screen.PinKeyboard)
            if (RomFeatures.nativeDoubleTapWake(context)) add(Screen.Dt2w)
        }
    }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { RomFeatures.deactivateDuplicates(context) }
    }

    // The Toolbelt is opened from Navigation, so back returns there.
    BackHandler(enabled = detail != null) { detail = if (detail == Screen.Toolbelt) Screen.NavLock else null }

    Scaffold(
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { entry ->
                    NavigationBarItem(
                        selected = tab == entry && (entry != AppTab.Info || detail == null),
                        onClick = { tab = entry; detail = null },
                        icon = { Icon(entry.icon, contentDescription = null) },
                        label = { Text(stringResource(entry.labelRes)) }
                    )
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            val current = detail
            if (current != null) {
                DetailHost(current, onNavigate = { detail = it }) { detail = null }
            } else when (tab) {
                AppTab.Info -> InfoScreen(scrolls.getValue(AppTab.Info), onOpenBatteryUsage = { detail = Screen.BatteryUsage })
                AppTab.Keyboard -> CategoryMenu(R.string.tab_keyboard, scrolls.getValue(AppTab.Keyboard), keyboardScreens.filter { it !in hiddenByRom }) { detail = it }
                AppTab.Display -> CategoryMenu(R.string.tab_display, scrolls.getValue(AppTab.Display), displayScreens.filter { it !in hiddenByRom }) { detail = it }
                AppTab.System -> CategoryMenu(R.string.tab_system, scrolls.getValue(AppTab.System), systemScreens) { detail = it }
                AppTab.Network -> CategoryMenu(R.string.tab_network, scrolls.getValue(AppTab.Network), networkScreens) { detail = it }
                AppTab.Settings -> SettingsScreen(currentVersionName = BuildConfig.VERSION_NAME)
            }
        }
    }
}

@Composable
private fun DetailHost(screen: Screen, onNavigate: (Screen) -> Unit, onBack: () -> Unit) {
    when (screen) {
        Screen.CtrlKey -> CtrlKeyScreen(onBack)
        Screen.KbdLight -> KbdLightScreen(onBack)
        Screen.NavLock -> NavLockScreen(onBack, onOpenToolbelt = { onNavigate(Screen.Toolbelt) })
        Screen.PinKeyboard -> PinKeyboardScreen(onBack)
        Screen.ImeBlock -> ImeBlockScreen(onBack)
        Screen.Calculator -> CalculatorScreen(onBack)
        Screen.ImeSuggestions -> ImeSuggestionsScreen(onBack, onNavigateToCtrlKey = { onNavigate(Screen.CtrlKey) })
        Screen.ChatComposer -> ChatComposerScreen(onBack)
        Screen.InCallShortcuts -> InCallShortcutsScreen(onBack)
        Screen.AutoFocus -> AutoFocusScreen(onBack)
        Screen.Dt2w -> Dt2wScreen(onBack)
        Screen.ExtraDim -> ExtraDimScreen(onBack)
        Screen.Recents -> RecentsScreen(onBack)
        Screen.Toolbelt -> ToolbeltScreen(onBack = { onNavigate(Screen.NavLock) })
        Screen.Gestures -> GesturesScreen(onBack)
        Screen.Wifi5g -> Wifi5gScreen(onBack)
        Screen.WirelessAdb -> WirelessAdbScreen(onBack)
        Screen.BtIdle -> BtIdleScreen(onBack)
        Screen.LocationIdle -> LocationIdleScreen(onBack)
        Screen.GmsSensorGuard -> GmsSensorGuardScreen(onBack)
        Screen.CallProximitySleep -> CallProximitySleepScreen(onBack)
        Screen.PocketKeyboardLock -> PocketKeyboardLockScreen(onBack)
        Screen.Telemetry -> TelemetryScreen(onBack)
        Screen.AdBlock -> AdBlockScreen(onBack)
        Screen.DenylistManager -> DenylistScreen(onBack)
        Screen.K2PF -> K2PFScreen(onBack)
        Screen.LedNotify -> LedNotifyScreen(onBack)
        Screen.PlayStoreTagger -> PlayStoreTaggerScreen(onBack)
        Screen.TickerNotifications -> TickerNotificationsScreen(onBack)
        Screen.Zram -> ZramScreen(onBack)
        Screen.ZygiskDetach -> ZygiskDetachScreen(onBack)
        Screen.BatteryUsage -> BatteryUsageScreen(onBack)
        Screen.AirplaneScheduler -> AirplaneSchedulerScreen(onBack)
        Screen.QrEnlarger -> QrEnlargerScreen(onBack, onOpenGestures = { onNavigate(Screen.Gestures) })
        Screen.Home -> Unit
    }
}

@Composable
private fun CategoryMenu(@StringRes titleRes: Int, scrollState: ScrollState, screens: List<Screen>, onNavigate: (Screen) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(titleRes), style = MaterialTheme.typography.headlineMedium)
        screens.forEach { screen ->
            MenuEntry(screen) { onNavigate(screen) }
        }
    }
}

@Composable
fun MenuEntry(screen: Screen, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(screen.title, style = MaterialTheme.typography.titleMedium)
            if (screen.subtitle.isNotEmpty() || screen.access.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    if (screen.subtitle.isNotEmpty()) {
                        Text(
                            screen.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (screen.access.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            screen.access.forEach { at ->
                                Text(
                                    "[" + stringResource(at.labelRes) + "]",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

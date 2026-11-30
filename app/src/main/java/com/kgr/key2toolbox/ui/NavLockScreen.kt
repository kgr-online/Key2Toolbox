package com.kgr.key2toolbox.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kgr.key2toolbox.R
import com.kgr.key2toolbox.modules.NavController
import com.kgr.key2toolbox.modules.NavPolicy
import com.kgr.key2toolbox.modules.NavPolicy.Mode
import com.kgr.key2toolbox.modules.ToolbeltController
import com.kgr.key2toolbox.service.Key2AccessibilityService
import com.kgr.key2toolbox.service.isKey2AccessibilityServiceEnabled

/**
 * How the phone navigates. With the Toolbelt on, [NavPolicy] drives everything from the belt's visibility (nothing to
 * choose here); with it off, one of the modes below applies. The service reads [NavController.KEY_MODE].
 */
@Composable
fun NavLockScreen(onBack: () -> Unit, onOpenToolbelt: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(Key2AccessibilityService.PREFS, Context.MODE_PRIVATE)
    }
    var serviceEnabled by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(NavController.mode(prefs)) }
    val beltOn = ToolbeltController.isEnabled(prefs)

    LaunchedEffect(Unit) { serviceEnabled = isKey2AccessibilityServiceEnabled(context) }

    ScreenScaffold(title = Screen.NavLock.title, onBack = onBack) {
        AccessibilityServiceBanner(serviceEnabled)

        Text(stringResource(R.string.nav_lock_intro), style = MaterialTheme.typography.bodySmall)

        // The Toolbelt lives under Navigation: it is what the rest of this screen follows.
        MenuEntry(Screen.Toolbelt, onOpenToolbelt)

        if (beltOn) {
            Text(stringResource(R.string.nav_policy_belt_on), style = MaterialTheme.typography.bodyMedium)
        }

        Text(
            stringResource(R.string.nav_policy_mode_head),
            style = MaterialTheme.typography.titleMedium,
            color = if (beltOn) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        )
        val options = listOf(
            Triple(Mode.SYSTEM, R.string.nav_policy_mode_system, R.string.nav_policy_mode_system_desc),
            Triple(Mode.PHYSICAL, R.string.nav_policy_mode_physical, R.string.nav_policy_mode_physical_desc),
            Triple(Mode.GESTURES, R.string.nav_policy_mode_gestures, R.string.nav_policy_mode_gestures_desc),
            Triple(Mode.THREE_BUTTON, R.string.nav_policy_mode_three, R.string.nav_policy_mode_three_desc),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((m, title, desc) in options) {
                val pick = {
                    mode = m
                    prefs.edit().putInt(NavController.KEY_MODE, m.id).apply()
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = !beltOn, onClick = pick),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RadioButton(selected = mode == m, onClick = pick, enabled = !beltOn)
                    Column {
                        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Text(
            stringResource(R.string.nav_policy_root_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

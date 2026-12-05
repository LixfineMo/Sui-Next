package rikka.suinext.ui.screen.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import rikka.suinext.R
import rikka.suinext.data.PermissionMode
import rikka.suinext.data.Store
import rikka.suinext.ui.NavState
import rikka.suinext.ui.component.SectionLabel
import rikka.suinext.ui.component.SubPageFrame
import rikka.suinext.ui.util.Actions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

private val TIMEOUTS = listOf("60 秒", "180 秒", "300 秒", "600 秒", "1800 秒")
private val TIMEOUT_VALUES = listOf(60, 180, 300, 600, 1800)

@Composable
fun ServiceSettingsScreen(nav: NavState) {
    val context = LocalContext.current
    val config by Store.service.collectAsState()

    SubPageFrame(
        title = stringResource(R.string.service_settings),
        onBack = { nav.back() },
    ) {
        SectionLabel(stringResource(R.string.default_permission))
        Card(modifier = Modifier.fillMaxWidth()) {
            OverlayDropdownPreference(
                title = stringResource(R.string.default_permission),
                items = PermissionMode.entries.map { stringResource(it.labelRes) },
                selectedIndex = config.defaultMode.ordinal,
                onSelectedIndexChange = {
                    Store.setService(config.copy(defaultMode = PermissionMode.entries[it]))
                },
            )
            SwitchPreference(
                title = stringResource(R.string.restart_on_change),
                checked = config.restartOnChange,
                onCheckedChange = { Store.setService(config.copy(restartOnChange = it)) },
            )
        }
        SectionLabel(stringResource(R.string.adb_root))
        Card(modifier = Modifier.fillMaxWidth()) {
            OverlayDropdownPreference(
                title = stringResource(R.string.adb_root),
                items = listOf(
                    stringResource(R.string.adb_root_off),
                    stringResource(R.string.adb_root_once),
                    stringResource(R.string.adb_root_always),
                ),
                selectedIndex = config.adbRoot,
                onSelectedIndexChange = { Store.setService(config.copy(adbRoot = it)) },
            )
            SwitchPreference(
                title = stringResource(R.string.ksu_no_escape),
                checked = config.ksuNoEscape,
                onCheckedChange = { Store.setService(config.copy(ksuNoEscape = it)) },
            )
            SwitchPreference(
                title = stringResource(R.string.legacy_compat),
                checked = config.legacyCompat,
                onCheckedChange = { Store.setService(config.copy(legacyCompat = it)) },
            )
        }
        SectionLabel(stringResource(R.string.user_service_timeout))
        Card(modifier = Modifier.fillMaxWidth()) {
            OverlayDropdownPreference(
                title = stringResource(R.string.user_service_timeout),
                items = TIMEOUTS,
                selectedIndex = TIMEOUT_VALUES.indexOf(config.userServiceTimeout).coerceAtLeast(0),
                onSelectedIndexChange = { Store.setService(config.copy(userServiceTimeout = TIMEOUT_VALUES[it])) },
            )
            OverlayDropdownPreference(
                title = stringResource(R.string.permission_timeout),
                items = TIMEOUTS,
                selectedIndex = TIMEOUT_VALUES.indexOf(config.permissionTimeout).coerceAtLeast(0),
                onSelectedIndexChange = { Store.setService(config.copy(permissionTimeout = TIMEOUT_VALUES[it])) },
            )
            OverlayDropdownPreference(
                title = stringResource(R.string.log_level),
                items = listOf(
                    stringResource(R.string.log_level_quiet),
                    stringResource(R.string.log_level_normal),
                    stringResource(R.string.log_level_verbose),
                ),
                selectedIndex = config.logLevel,
                onSelectedIndexChange = { Store.setService(config.copy(logLevel = it)) },
            )
        }
        SectionLabel(stringResource(R.string.quick_actions))
        Card(modifier = Modifier.fillMaxWidth()) {
            ArrowRow(stringResource(R.string.reload_shell)) { Actions.reloadShellConfig(context) }
        }
    }
}

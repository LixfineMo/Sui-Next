package rikka.suinext.ui.screen.apps

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Security
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.suinext.R
import rikka.suinext.data.AppConfig
import rikka.suinext.data.AppEntry
import rikka.suinext.data.BridgeClient
import rikka.suinext.data.AppListProvider
import rikka.suinext.data.CallKind
import rikka.suinext.data.PermissionMode
import rikka.suinext.data.Store
import rikka.suinext.ui.NavState
import rikka.suinext.ui.SubPage
import rikka.suinext.ui.component.AppIcon
import rikka.suinext.ui.component.InfoLine
import rikka.suinext.ui.component.SelectPopup
import rikka.suinext.ui.theme.LocalEnableBlur
import rikka.suinext.ui.util.Actions
import rikka.suinext.ui.util.BlurredBar
import rikka.suinext.ui.util.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppDetailScreen(uid: Int, nav: NavState) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(LocalEnableBlur.current)
    val barColor = if (backdrop != null) Color.Transparent else colorScheme.surface
    val apps by produceState(initialValue = emptyList<AppEntry>()) {
        value = withContext(Dispatchers.IO) { AppListProvider.load(context) }
    }
    val entry = apps.firstOrNull { it.uid == uid }
    val configs by Store.appConfigs.collectAsState()
    val config = configs[uid] ?: AppConfig(uid = uid)

    LaunchedEffect(uid) {
        withContext(Dispatchers.IO) {
            BridgeClient.getAllUidModes()?.get(uid)?.let { Store.syncModeFromServer(uid, it) }
            Store.syncExtraFromServer(uid)
        }
    }

    val showMode = remember { mutableStateOf(false) }
    val showHandoff = remember { mutableStateOf(false) }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val handoffApps = remember(apps) { apps.filter { !it.isSystem } }
    val handoffOffLabel = stringResource(R.string.handoff_off)
    val handoffItems = remember(handoffApps, handoffOffLabel) {
        listOf(handoffOffLabel) + handoffApps.map { "${it.label} (${it.packageName})" }
    }
    val handoffIndex = if (config.handoffTarget.isEmpty()) {
        0
    } else {
        handoffApps.indexOfFirst { it.packageName == config.handoffTarget }.let { if (it < 0) 0 else it + 1 }
    }

    Scaffold(
        topBar = {
            BlurredBar(backdrop) {
                TopAppBar(
                    color = barColor,
                    title = entry?.label ?: "UID $uid",
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        IconButton(onClick = { nav.back() }) {
                            Icon(
                                imageVector = MiuixIcons.Back,
                                contentDescription = null,
                                tint = colorScheme.onBackground,
                            )
                        }
                    },
                )
            }
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (entry != null) AppIcon(entry, 72.dp)
                    Text(text = entry?.label ?: "UID $uid", fontSize = 18.sp)
                    Text(
                        text = entry?.packageName ?: "",
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    Box {
                        BasicComponent(
                            title = stringResource(R.string.permission_state),
                            summary = stringResource(config.mode.labelRes),
                            startAction = {
                                Icon(
                                    Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = colorScheme.onBackground,
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                            },
                            onClick = { showMode.value = true },
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        )
                        SelectPopup(
                            show = showMode,
                            items = PermissionMode.entries.map { stringResource(it.labelRes) },
                            selectedIndex = config.mode.ordinal,
                            onSelect = { index ->
                                val next = PermissionMode.entries[index]
                                Store.setMode(uid, next)
                                Store.addLog(uid, CallKind.API, "setPermissionMode")
                            },
                        )
                    }
                    SwitchPreference(
                        title = stringResource(R.string.allow_user_service),
                        checked = config.allowUserService,
                        onCheckedChange = { Store.setConfig(config.copy(allowUserService = it)) },
                    )
                    Box {
                        BasicComponent(
                            title = stringResource(R.string.binder_handoff),
                            summary = if (config.handoffTarget.isEmpty()) {
                                stringResource(R.string.handoff_off)
                            } else {
                                "${stringResource(R.string.handoff_target)} ${config.handoffTarget}"
                            },
                            onClick = { showHandoff.value = true },
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        )
                        SelectPopup(
                            show = showHandoff,
                            items = handoffItems,
                            selectedIndex = handoffIndex,
                            onSelect = { index ->
                                val target = if (index == 0) "" else handoffApps[index - 1].packageName
                                Store.setConfig(config.copy(handoffTarget = target))
                                Store.addLog(uid, CallKind.API, "setBinderHandoff")
                            },
                        )
                    }
                    SwitchPreference(
                        title = stringResource(R.string.log_for_app),
                        checked = config.logEnabled,
                        onCheckedChange = { Store.setConfig(config.copy(logEnabled = it)) },
                    )
                    TextField(
                        value = config.note,
                        onValueChange = { Store.setConfig(config.copy(note = it)) },
                        label = stringResource(R.string.app_note),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    BasicComponent(
                        title = stringResource(R.string.view_app_logs),
                        onClick = { nav.open(SubPage.AppLogs(uid)) },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    )
                    BasicComponent(
                        title = stringResource(R.string.launch_app),
                        onClick = {
                            val pkg = entry?.packageName.orEmpty()
                            val intent = context.packageManager.getLaunchIntentForPackage(pkg)
                            if (intent != null) {
                                context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                Store.addLog(uid, CallKind.API, "launchApplication")
                            } else {
                                Actions.toast(context, context.getString(R.string.action_failed, context.getString(R.string.launch_app)))
                            }
                        },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    )
                    BasicComponent(
                        title = stringResource(R.string.force_stop),
                        onClick = {
                            val pkg = entry?.packageName.orEmpty()
                            Actions.run(context, R.string.force_stop, "forceStop") {
                                BridgeClient.forceStop(pkg)
                            }
                        },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    )
                    BasicComponent(
                        title = stringResource(R.string.copy_package),
                        onClick = {
                            clipboard.setPrimaryClip(ClipData.newPlainText("package", entry?.packageName ?: ""))
                            Actions.toast(context, context.getString(R.string.action_done, context.getString(R.string.copy_package)))
                        },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    )
                    BasicComponent(
                        title = stringResource(R.string.clear_app_logs),
                        onClick = {
                            Store.clearLogs(uid)
                            Actions.toast(context, context.getString(R.string.action_done, context.getString(R.string.clear_app_logs)))
                        },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        InfoLine(stringResource(R.string.app_version), entry?.versionName ?: "")
                        InfoLine(stringResource(R.string.install_time), formatInstallTime(entry?.installTime ?: 0L))
                        InfoLine(stringResource(R.string.target_sdk), entry?.targetSdk?.toString() ?: "")
                        InfoLine(stringResource(R.string.user_id), (uid / 100000).toString())
                        InfoLine(stringResource(R.string.app_uid), uid.toString(), bottomPadding = 0.dp)
                    }
                }
            }
            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

private fun formatInstallTime(time: Long): String =
    if (time <= 0L) "—" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(time))

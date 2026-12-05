package rikka.suinext.ui.screen.logs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import rikka.suinext.data.AppEntry
import rikka.suinext.data.AppListProvider
import rikka.suinext.data.CallKind
import rikka.suinext.data.CallRecord
import rikka.suinext.data.Store
import rikka.suinext.ui.NavState
import rikka.suinext.ui.component.SelectPopup
import rikka.suinext.ui.component.StatusPill
import rikka.suinext.ui.theme.LocalEnableBlur
import rikka.suinext.ui.util.Actions
import rikka.suinext.ui.util.BlurredBar
import rikka.suinext.ui.util.rememberBlurBackdrop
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
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import java.io.File

private data class AppLogGroup(val uid: Int, val label: String, val records: List<CallRecord>)

@Composable
fun LogsScreen(nav: NavState, filterUid: Int? = null, showBack: Boolean = false) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(LocalEnableBlur.current)
    val barColor = if (backdrop != null) Color.Transparent else colorScheme.surface
    val logs by Store.logs.collectAsState()
    val apps by produceState(initialValue = emptyList<AppEntry>()) {
        value = withContext(Dispatchers.IO) { AppListProvider.load(context) }
    }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { Store.syncCallLogs() }
    }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    val showFilter = remember { mutableStateOf(false) }

    val groups = remember(logs, apps, query, filter, filterUid) {
        logs.filter { record ->
            (filterUid == null || record.uid == filterUid) &&
                    (filter == 0 || (filter == 1 && record.kind == CallKind.API) ||
                            (filter == 2 && record.kind == CallKind.COMMAND)) &&
                    (query.isBlank() || record.detail.contains(query, true) ||
                            apps.firstOrNull { it.uid == record.uid }?.label?.contains(query, true) == true ||
                            record.uid.toString().contains(query))
        }.groupBy { it.uid }.map { (uid, list) ->
            AppLogGroup(
                uid = uid,
                label = apps.firstOrNull { it.uid == uid }?.label ?: "UID $uid",
                records = list.sortedByDescending { it.time },
            )
        }.sortedByDescending { group -> group.records.maxOf { it.time } }
    }

    val title = if (filterUid != null) {
        apps.firstOrNull { it.uid == filterUid }?.label ?: "UID $filterUid"
    } else {
        stringResource(R.string.page_logs)
    }
    Scaffold(
        topBar = {
            BlurredBar(backdrop) {
                if (filterUid != null || showBack) {
                    TopAppBar(
                        color = barColor,
                        title = title,
                        scrollBehavior = scrollBehavior,
                        navigationIcon = {
                            IconButton(onClick = { nav.back() }) {
                                Icon(MiuixIcons.Back, contentDescription = null, tint = colorScheme.onBackground)
                            }
                        },
                        actions = {
                            Box {
                                IconButton(onClick = { showFilter.value = true }, holdDownState = showFilter.value) {
                                    Icon(Icons.Rounded.FilterList, contentDescription = null, tint = colorScheme.onSurface)
                                }
                                SelectPopup(
                                    show = showFilter,
                                    items = listOf(
                                        stringResource(R.string.log_filter_all),
                                        stringResource(R.string.log_filter_api),
                                        stringResource(R.string.log_filter_cmd),
                                    ),
                                    selectedIndex = filter,
                                    extraItems = listOf(stringResource(R.string.export_logs) to {
                                        export(context, groups)
                                    }),
                                    onSelect = { filter = it },
                                )
                            }
                            IconButton(onClick = { Store.clearLogs(filterUid) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = colorScheme.onSurface)
                            }
                        },
                    )
                } else {
                    TopAppBar(
                        color = barColor,
                        title = title,
                        scrollBehavior = scrollBehavior,
                        actions = {
                            Box {
                                IconButton(onClick = { showFilter.value = true }, holdDownState = showFilter.value) {
                                    Icon(Icons.Rounded.FilterList, contentDescription = null, tint = colorScheme.onSurface)
                                }
                                SelectPopup(
                                    show = showFilter,
                                    items = listOf(
                                        stringResource(R.string.log_filter_all),
                                        stringResource(R.string.log_filter_api),
                                        stringResource(R.string.log_filter_cmd),
                                    ),
                                    selectedIndex = filter,
                                    extraItems = listOf(stringResource(R.string.export_logs) to {
                                        export(context, groups)
                                    }),
                                    onSelect = { filter = it },
                                )
                            }
                            IconButton(onClick = { Store.clearLogs(filterUid) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = colorScheme.onSurface)
                            }
                        },
                    )
                }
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
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    label = stringResource(R.string.search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            items(groups, key = { it.uid }, contentType = { "log-group" }) { group ->
                LogCard(group)
            }
            item { Spacer(Modifier.height(if (filterUid == null) 100.dp else 40.dp)) }
        }
    }
}

@Composable
private fun LogCard(group: AppLogGroup) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = group.label, fontSize = 15.sp, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                StatusPill("UID ${group.uid}")
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${group.records.size}",
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.height(8.dp))
            group.records.forEach { record ->
                Text(
                    text = "${Store.formatTime(record.time)}：${formatDetail(record)}",
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun formatDetail(record: CallRecord): String = when (record.kind) {
    CallKind.API -> stringResource(R.string.log_api, record.detail)
    CallKind.COMMAND -> stringResource(R.string.log_cmd, record.detail)
}

private fun export(context: android.content.Context, groups: List<AppLogGroup>) {
    val output = File(context.getExternalFilesDir(null), "sui_next_logs.txt")
    val text = buildString {
        groups.forEach { group ->
            append("${group.label} (UID ${group.uid})\n")
            group.records.forEach { record ->
                val detail = when (record.kind) {
                    CallKind.API -> "调用了 ${record.detail} 接口"
                    CallKind.COMMAND -> "执行了\"${record.detail}\""
                }
                append("${Store.formatTime(record.time)}：$detail\n")
            }
            append('\n')
        }
    }
    output.writeText(text)
    Actions.toast(context, output.absolutePath)
}

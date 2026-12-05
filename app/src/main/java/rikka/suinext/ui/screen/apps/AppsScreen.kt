package rikka.suinext.ui.screen.apps

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import rikka.suinext.R
import rikka.suinext.data.AppEntry
import rikka.suinext.data.AppListProvider
import rikka.suinext.data.BridgeClient
import rikka.suinext.data.PermissionMode
import rikka.suinext.data.Store
import rikka.suinext.ui.NavState
import rikka.suinext.ui.SubPage
import rikka.suinext.ui.component.AppIcon
import rikka.suinext.ui.component.SectionLabel
import rikka.suinext.ui.component.SelectPopup
import rikka.suinext.ui.component.StatusPill
import rikka.suinext.ui.theme.LocalEnableBlur
import rikka.suinext.ui.util.BlurredBar
import rikka.suinext.ui.util.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun AppsScreen(nav: NavState) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(LocalEnableBlur.current)
    val barColor = if (backdrop != null) Color.Transparent else colorScheme.surface

    val apps by produceState(initialValue = emptyList<AppEntry>()) {
        val list = withContext(Dispatchers.IO) { AppListProvider.load(context) }
        value = list
        // 弹窗在 SystemUI 进程里授权，服务端持久化的 flags 会变；
        // 低频轮询把结果拉回管理器，授权页不必重进就能看到变化。
        while (true) {
            val flags = withContext(Dispatchers.IO) { BridgeClient.getAllUidModes() }
            if (flags != null) Store.syncModesFromServer(flags)
            delay(800)
        }
    }
    val configs by Store.appConfigs.collectAsState()
    val logs by Store.logs.collectAsState()

    var query by remember { mutableStateOf("") }
    var sortIndex by remember { mutableIntStateOf(0) }
    var reversed by remember { mutableStateOf(false) }
    var showSystem by remember { mutableStateOf(false) }
    var onlyConfigured by remember { mutableStateOf(false) }
    val showSort = remember { mutableStateOf(false) }
    val showMore = remember { mutableStateOf(false) }

    var batchMode by remember { mutableStateOf(false) }
    val selectedUids = remember { mutableStateListOf<Int>() }
    val showChangePermission = remember { mutableStateOf(false) }

    fun exitBatch() {
        batchMode = false
        selectedUids.clear()
        showChangePermission.value = false
    }

    fun toggle(uid: Int) {
        if (uid in selectedUids) selectedUids.remove(uid) else selectedUids.add(uid)
    }

    val batchItems = listOf(
        stringResource(R.string.batch_mode_root),
        stringResource(R.string.batch_mode_shell),
        stringResource(R.string.batch_mode_ask),
        stringResource(R.string.batch_mode_default),
        stringResource(R.string.batch_mode_deny),
        stringResource(R.string.batch_mode_hidden),
    )
    val batchModes = listOf(
        PermissionMode.ROOT,
        PermissionMode.SHELL,
        PermissionMode.ASK,
        null, // 默认 = 清除该 UID 的配置
        PermissionMode.DENY,
        PermissionMode.HIDDEN,
    )

    fun applyBatch(index: Int) {
        val mode = batchModes[index]
        selectedUids.toList().forEach { uid ->
            if (mode == null) Store.clearMode(uid) else Store.setMode(uid, mode)
        }
        exitBatch()
    }

    val lastCall = remember(logs) {
        logs.groupBy { it.uid }.mapValues { (_, list) -> list.maxOf { it.time } }
    }
    val visible = remember(apps, query, sortIndex, reversed, showSystem, onlyConfigured, configs, lastCall) {
        val filtered = apps.filter { app ->
            (showSystem || !app.isSystem) &&
                    (!onlyConfigured || configs.containsKey(app.uid)) &&
                    (query.isBlank() || app.label.contains(query, true) ||
                            app.packageName.contains(query, true) || app.uid.toString().contains(query))
        }
        val comparator = when (sortIndex) {
            1 -> compareBy<AppEntry> { it.uid }
            2 -> compareBy<AppEntry> { lastCall[it.uid] ?: 0L }.reversed()
            else -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.label }
        }
        filtered.sortedWith(if (reversed) comparator.reversed() else comparator)
    }
    val isAuthorized: (AppEntry) -> Boolean = { app ->
        val mode = configs[app.uid]?.mode
        mode == PermissionMode.ROOT || mode == PermissionMode.SHELL
    }
    val authorized = remember(visible, configs) { visible.filter(isAuthorized) }
    val unauthorized = remember(visible, configs) { visible.filterNot(isAuthorized) }

    Scaffold(
        topBar = {
            BlurredBar(backdrop) {
                TopAppBar(
                    color = barColor,
                    title = if (batchMode) {
                        stringResource(R.string.batch_selected, selectedUids.size)
                    } else {
                        stringResource(R.string.page_apps)
                    },
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        if (batchMode) {
                            IconButton(onClick = { exitBatch() }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.batch_exit),
                                    tint = colorScheme.onSurface,
                                )
                            }
                        }
                    },
                    actions = {
                        if (batchMode) {
                            Box {
                                Text(
                                    text = stringResource(R.string.batch_change_permission),
                                    color = colorScheme.primary,
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .clickable { showChangePermission.value = true },
                                )
                                SelectPopup(
                                    show = showChangePermission,
                                    items = batchItems,
                                    selectedIndex = -1,
                                    onSelect = { applyBatch(it) },
                                )
                            }
                        } else {
                            Box {
                                IconButton(onClick = { showSort.value = true }, holdDownState = showSort.value) {
                                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(R.string.sort), tint = colorScheme.onSurface)
                                }
                                SelectPopup(
                                    show = showSort,
                                    items = listOf(
                                        stringResource(R.string.sort_name),
                                        stringResource(R.string.sort_uid),
                                        stringResource(R.string.sort_recent),
                                    ),
                                    selectedIndex = sortIndex,
                                    extraItems = listOf(stringResource(R.string.sort_reverse) to { reversed = !reversed }),
                                    onSelect = { sortIndex = it },
                                )
                            }
                            Box {
                                IconButton(onClick = { showMore.value = true }, holdDownState = showMore.value) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = colorScheme.onSurface)
                                }
                                MorePopup(
                                    show = showMore,
                                    showSystem = showSystem,
                                    onlyConfigured = onlyConfigured,
                                    onSystem = { showSystem = !showSystem },
                                    onConfigured = { onlyConfigured = !onlyConfigured },
                                    onEnterBatch = { batchMode = true },
                                )
                            }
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
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    label = stringResource(R.string.search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            if (authorized.isNotEmpty()) {
                item(key = "section_authorized", contentType = "section") {
                    SectionLabel(stringResource(R.string.section_authorized))
                }
                items(authorized, key = { it.packageName }, contentType = { "app" }) { app ->
                    AppCard(
                        app = app,
                        mode = configs[app.uid]?.mode,
                        batchMode = batchMode,
                        checked = app.uid in selectedUids,
                        onClick = {
                            if (batchMode) toggle(app.uid) else nav.open(SubPage.AppDetail(app.uid))
                        },
                    )
                }
            }
            if (unauthorized.isNotEmpty()) {
                item(key = "section_unauthorized", contentType = "section") {
                    SectionLabel(stringResource(R.string.section_unauthorized))
                }
                items(unauthorized, key = { it.packageName }, contentType = { "app" }) { app ->
                    AppCard(
                        app = app,
                        mode = configs[app.uid]?.mode,
                        batchMode = batchMode,
                        checked = app.uid in selectedUids,
                        onClick = {
                            if (batchMode) toggle(app.uid) else nav.open(SubPage.AppDetail(app.uid))
                        },
                    )
                }
            }
            item { Spacer(Modifier.height(100.dp)) }
        }
    }
}

@Composable
private fun AppCard(
    app: AppEntry,
    mode: PermissionMode?,
    batchMode: Boolean,
    checked: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(app, 44.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = app.label,
                        fontSize = 15.sp,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    StatusPill("UID ${app.uid}")
                }
                Text(
                    text = app.packageName,
                    fontSize = 12.sp,
                    maxLines = 1,
                    color = colorScheme.onSurfaceVariantSummary,
                )
            }
            if (batchMode) {
                Icon(
                    imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (checked) colorScheme.primary else colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(26.dp),
                )
            } else {
                Text(
                    text = mode?.let { stringResource(it.labelRes) } ?: stringResource(R.string.default_label),
                    fontSize = 13.sp,
                    color = colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun MorePopup(
    show: androidx.compose.runtime.MutableState<Boolean>,
    showSystem: Boolean,
    onlyConfigured: Boolean,
    onSystem: () -> Unit,
    onConfigured: () -> Unit,
    onEnterBatch: () -> Unit,
) {
    OverlayListPopup(
        show = show.value,
        popupPositionProvider = rikka.suinext.ui.component.ListPopupDefaults.MenuPositionProvider,
        alignment = PopupPositionProvider.Align.TopEnd,
        onDismissRequest = { show.value = false },
        content = {
            ListPopupColumn {
                DropdownImpl(
                    text = stringResource(R.string.batch_authorize),
                    optionSize = 3,
                    isSelected = false,
                    index = 0,
                    onSelectedIndexChange = { onEnterBatch(); show.value = false },
                )
                DropdownImpl(
                    text = stringResource(R.string.show_system_apps),
                    optionSize = 3,
                    isSelected = showSystem,
                    index = 1,
                    onSelectedIndexChange = { onSystem(); show.value = false },
                )
                DropdownImpl(
                    text = stringResource(R.string.only_configured),
                    optionSize = 3,
                    isSelected = onlyConfigured,
                    index = 2,
                    onSelectedIndexChange = { onConfigured(); show.value = false },
                )
            }
        },
    )
}

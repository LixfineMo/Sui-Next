package rikka.suinext.ui.screen.module

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import rikka.suinext.R
import rikka.suinext.data.CallKind
import rikka.suinext.data.RootManager
import rikka.suinext.data.Store
import rikka.suinext.ui.NavState
import rikka.suinext.ui.theme.LocalEnableBlur
import rikka.suinext.ui.util.Actions
import rikka.suinext.ui.util.BlurredBar
import rikka.suinext.ui.util.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Share
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private const val STATUS_IDLE = 0
private const val STATUS_RUNNING = 1
private const val STATUS_SUCCESS = 2
private const val STATUS_FAILED = 3

@Composable
fun ModuleInstallScreen(nav: NavState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val backdrop = rememberBlurBackdrop(LocalEnableBlur.current)
    val barColor = if (backdrop != null) Color.Transparent else colorScheme.surface
    val rootConfig by Store.root.collectAsState()

    var status by remember { mutableIntStateOf(STATUS_IDLE) }
    var logText by remember { mutableStateOf("") }

    val exportModule = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = RootManager.moduleBytes(context)
        if (bytes == null || !RootManager.isCompiledModule(bytes)) {
            Actions.toast(context, context.getString(R.string.module_not_synced))
            return@rememberLauncherForActivityResult
        }
        val ok = try {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(bytes)
                stream.flush()
            } != null
        } catch (e: Throwable) {
            false
        }
        logText += if (ok) {
            "\n- ${context.getString(R.string.export_module)}: ${bytes.size} B\n"
        } else {
            "\n! ${context.getString(R.string.action_failed, context.getString(R.string.export_module))}\n"
        }
        Actions.toast(
            context,
            if (ok) context.getString(R.string.action_done, context.getString(R.string.export_module))
            else context.getString(R.string.module_export_failed),
        )
    }
    val saveLog = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = try {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(logText.toByteArray(Charsets.UTF_8))
                stream.flush()
            } != null
        } catch (e: Throwable) {
            false
        }
        Actions.toast(
            context,
            if (ok) context.getString(R.string.action_done, context.getString(R.string.export_install_log))
            else context.getString(R.string.action_failed, context.getString(R.string.export_install_log)),
        )
    }

    fun exportInstallLog() {
        if (logText.isEmpty()) return
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(Date())
        saveLog.launch("Sui-Next-install-$stamp.log")
    }

    fun startInstall() {
        if (status == STATUS_RUNNING) return
        status = STATUS_RUNNING
        logText = ""
        scope.launch(Dispatchers.IO) {
            val buffer = StringBuilder()
            fun emit(line: String) {
                buffer.append(line).append('\n')
                logText = buffer.toString()
            }
            val ok = RootManager.install(context, rootConfig) { emit(it) }
            Store.addLog(0, CallKind.COMMAND, "install Sui-Next module")
            status = if (ok) STATUS_SUCCESS else STATUS_FAILED
        }
    }

    LaunchedEffect(logText) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    val title = when (status) {
        STATUS_RUNNING -> stringResource(R.string.install_running)
        STATUS_SUCCESS -> stringResource(R.string.install_success)
        STATUS_FAILED -> stringResource(R.string.install_failed)
        else -> stringResource(R.string.module_install)
    }

    Scaffold(
        topBar = {
            BlurredBar(backdrop) {
                SmallTopAppBar(
                    title = title,
                    color = barColor,
                    navigationIcon = {
                        IconButton(onClick = { nav.back() }) {
                            Icon(MiuixIcons.Back, contentDescription = null, tint = colorScheme.onBackground)
                        }
                    },
                    actions = {
                        IconButton(onClick = { exportInstallLog() }) {
                            Icon(MiuixIcons.Share, contentDescription = stringResource(R.string.save_log), tint = colorScheme.onBackground)
                        }
                    },
                )
            }
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndHaptic()
                    .padding(
                        start = innerPadding.calculateStartPadding(layoutDirection) + 12.dp,
                        end = innerPadding.calculateEndPadding(layoutDirection) + 12.dp,
                    ),
            ) {
                Spacer(Modifier.height(innerPadding.calculateTopPadding() + 12.dp))

                Card(modifier = Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = stringResource(R.string.install_module),
                        onClick = { startInstall() },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    )
                    BasicComponent(
                        title = stringResource(R.string.export_module),
                        onClick = {
                            val bytes = RootManager.moduleBytes(context)
                            if (bytes == null || !RootManager.isCompiledModule(bytes)) {
                                Actions.toast(context, context.getString(R.string.module_not_synced))
                            } else {
                                exportModule.launch("Sui-Next-module.zip")
                            }
                        },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    )
                    BasicComponent(
                        title = stringResource(R.string.export_install_log),
                        onClick = { exportInstallLog() },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    )
                    BasicComponent(
                        title = stringResource(R.string.open_root_manager),
                        onClick = {
                            if (!RootManager.launchManager(context, rootConfig)) {
                                Actions.toast(context, context.getString(R.string.manager_not_found))
                            }
                        },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    )
                }

                Spacer(Modifier.height(12.dp))

                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = stringResource(R.string.manual_path),
                        checked = rootConfig.manualPath,
                        onCheckedChange = { Store.setRoot(rootConfig.copy(manualPath = it)) },
                    )
                    if (rootConfig.manualPath) {
                        TextField(
                            value = rootConfig.managerPackage,
                            onValueChange = { Store.setRoot(rootConfig.copy(managerPackage = it)) },
                            label = stringResource(R.string.manager_package),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        TextField(
                            value = rootConfig.installPath,
                            onValueChange = { Store.setRoot(rootConfig.copy(installPath = it)) },
                            label = stringResource(R.string.install_path),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        TextField(
                            value = rootConfig.installCommand,
                            onValueChange = { Store.setRoot(rootConfig.copy(installCommand = it)) },
                            label = stringResource(R.string.install_command),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        Text(
                            text = stringResource(R.string.install_command_hint),
                            fontSize = 11.sp,
                            color = colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = logText.ifEmpty { stringResource(R.string.install_idle) },
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }

                Spacer(
                    Modifier.height(
                        12.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding(),
                    ),
                )
            }
        }
    }
}

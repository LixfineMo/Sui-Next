package rikka.suinext.ui.screen.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.suinext.R
import rikka.suinext.data.AppEntry
import rikka.suinext.data.AppListProvider
import rikka.suinext.data.Store
import rikka.suinext.ui.NavState
import rikka.suinext.ui.SubPage
import rikka.suinext.ui.component.SectionLabel
import rikka.suinext.ui.component.SubPageFrame
import rikka.suinext.ui.util.Actions
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.window.WindowDialog
import java.io.File

@Composable
fun DebugScreen(nav: NavState) {
    val context = LocalContext.current
    val apps by produceState(initialValue = emptyList<AppEntry>()) {
        value = withContext(Dispatchers.IO) { AppListProvider.load(context) }
    }
    val showFirstWarning = remember { mutableStateOf(false) }
    val showSecondWarning = remember { mutableStateOf(false) }

    val exportConfig = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = try {
            context.contentResolver.openOutputStream(uri)?.use {
                it.write(Store.exportConfig().toByteArray())
            } != null
        } catch (e: Throwable) {
            false
        }
        Actions.toast(context, if (ok) uri.toString() else context.getString(R.string.action_failed, context.getString(R.string.export_config)))
    }
    val importConfig = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = try {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            raw != null && Store.importConfig(raw)
        } catch (e: Throwable) {
            false
        }
        Actions.toast(context, if (ok) uri.toString() else context.getString(R.string.action_failed, context.getString(R.string.import_config)))
    }

    ConfirmDialog(
        show = showFirstWarning.value,
        title = stringResource(R.string.reset_warning_title),
        content = stringResource(R.string.reset_warning_content),
        confirmText = stringResource(R.string.continue_label),
        onDismiss = { showFirstWarning.value = false },
        onConfirm = {
            showFirstWarning.value = false
            showSecondWarning.value = true
        },
    )
    ConfirmDialog(
        show = showSecondWarning.value,
        title = stringResource(R.string.reset_second_title),
        content = stringResource(R.string.reset_second_content),
        confirmText = stringResource(R.string.reset_confirm),
        onDismiss = { showSecondWarning.value = false },
        onConfirm = {
            showSecondWarning.value = false
            Store.resetAll()
        },
    )

    SubPageFrame(
        title = stringResource(R.string.debug),
        onBack = { nav.back() },
    ) {
        SectionLabel(stringResource(R.string.page_logs))
        Card(modifier = Modifier.fillMaxWidth()) {
            ArrowRow(stringResource(R.string.open_logs)) { nav.open(SubPage.Logs) }
            ArrowRow(stringResource(R.string.mock_records)) { Store.fillSampleLogs(apps) }
            ArrowRow(stringResource(R.string.clear_logs)) { Store.clearLogs() }
            ArrowRow(stringResource(R.string.collect_logs)) {
                val output = File(context.getExternalFilesDir(null), "sui_next_logcat.txt")
                output.writeText(
                    Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "500"))
                        .inputStream.bufferedReader().use { it.readText() },
                )
                Actions.toast(context, output.absolutePath)
            }
        }
        SectionLabel(stringResource(R.string.export_config))
        Card(modifier = Modifier.fillMaxWidth()) {
            ArrowRow(stringResource(R.string.export_config)) { exportConfig.launch("sui_next_config.json") }
            ArrowRow(stringResource(R.string.import_config)) { importConfig.launch(arrayOf("application/json", "*/*")) }
            ArrowRow(stringResource(R.string.reset_all)) { showFirstWarning.value = true }
        }
    }
}

@Composable
private fun ConfirmDialog(
    show: Boolean,
    title: String,
    content: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    WindowDialog(
        show = show,
        title = title,
        onDismissRequest = onDismiss,
        content = {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Text(text = content)
                Row(modifier = Modifier.padding(top = 12.dp)) {
                    TextButton(
                        text = stringResource(R.string.cancel),
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(20.dp))
                    TextButton(
                        text = confirmText,
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                }
            }
        },
    )
}

package rikka.suinext.ui.screen.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import rikka.suinext.R
import rikka.suinext.data.Store
import rikka.suinext.ui.NavState
import rikka.suinext.ui.SubPage
import rikka.suinext.ui.component.InfoLine
import rikka.suinext.ui.component.SectionLabel
import rikka.suinext.ui.component.SubPageFrame
import rikka.suinext.ui.util.Actions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import java.io.File

@Composable
fun AboutScreen(nav: NavState) {
    val context = LocalContext.current
    val service by Store.service.collectAsState()

    SubPageFrame(
        title = stringResource(R.string.about),
        onBack = { nav.back() },
    ) {
        SectionLabel(stringResource(R.string.app_name))
        Card(modifier = Modifier.fillMaxWidth()) {
            androidx.compose.foundation.layout.Column(modifier = Modifier.padding(16.dp)) {
                InfoLine(stringResource(R.string.version), context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0")
                InfoLine(stringResource(R.string.source_project), "Sui / Shizuku-API")
                InfoLine(stringResource(R.string.license), "GPL-3.0-or-later")
                InfoLine(
                    stringResource(R.string.update_channel),
                    stringResource(if (service.updateChannel == 1) R.string.channel_nightly else R.string.channel_stable),
                    bottomPadding = 0.dp,
                )
            }
        }
        SectionLabel(stringResource(R.string.section_debug))
        Card(modifier = Modifier.fillMaxWidth()) {
            ArrowRow(stringResource(R.string.debug)) { nav.open(SubPage.Debug) }
        }
        SectionLabel(stringResource(R.string.check_update))
        Card(modifier = Modifier.fillMaxWidth()) {
            OverlayDropdownPreference(
                title = stringResource(R.string.update_channel),
                items = listOf(stringResource(R.string.channel_stable), stringResource(R.string.channel_nightly)),
                selectedIndex = service.updateChannel,
                onSelectedIndexChange = { Store.setService(service.copy(updateChannel = it)) },
            )
            ArrowRow(stringResource(R.string.check_update)) { Actions.checkUpdate(context) }
            ArrowRow(stringResource(R.string.source_project)) {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/RikkaApps/Shizuku-API"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            ArrowRow(stringResource(R.string.license)) {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.gnu.org/licenses/gpl-3.0.html"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            ArrowRow(stringResource(R.string.collect_logs)) {
                val output = File(context.getExternalFilesDir(null), "sui_next_logcat.txt")
                output.writeText(Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "500")).inputStream.bufferedReader().use { it.readText() })
                Actions.toast(context, output.absolutePath)
            }
        }
    }
}

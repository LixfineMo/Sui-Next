package rikka.suinext.ui.screen.settings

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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import rikka.suinext.R
import rikka.suinext.ui.NavState
import rikka.suinext.ui.SubPage
import rikka.suinext.ui.component.SectionLabel
import rikka.suinext.ui.theme.LocalEnableBlur
import rikka.suinext.ui.util.BlurredBar
import rikka.suinext.ui.util.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun SettingsScreen(nav: NavState) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(LocalEnableBlur.current)
    val barColor = if (backdrop != null) Color.Transparent else colorScheme.surface

    Scaffold(
        topBar = {
            BlurredBar(backdrop) {
                TopAppBar(
                    color = barColor,
                    title = stringResource(R.string.page_settings),
                    scrollBehavior = scrollBehavior,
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
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(horizontal = 12.dp),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            item {
                SectionLabel(stringResource(R.string.section_appearance))
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowRow(stringResource(R.string.theme_settings)) { nav.open(SubPage.ThemeSettings) }
                }
            }
            item {
                SectionLabel(stringResource(R.string.section_service))
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowRow(stringResource(R.string.service_settings)) { nav.open(SubPage.ServiceSettings) }
                }
            }
            item {
                SectionLabel(stringResource(R.string.section_about))
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowRow(stringResource(R.string.about)) { nav.open(SubPage.About) }
                }
                Spacer(Modifier.height(100.dp))
            }
        }
    }
}

@Composable
internal fun ArrowRow(title: String, onClick: () -> Unit) {
    BasicComponent(
        title = title,
        onClick = onClick,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        endActions = {
            Icon(
                imageVector = MiuixIcons.Basic.ArrowRight,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariantSummary,
            )
        },
    )
}

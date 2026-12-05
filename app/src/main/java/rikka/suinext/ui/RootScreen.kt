package rikka.suinext.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import rikka.suinext.data.BridgeClient
import rikka.suinext.data.Store
import rikka.suinext.ui.component.BottomBar
import rikka.suinext.ui.screen.apps.AppDetailScreen
import rikka.suinext.ui.screen.apps.AppsScreen
import rikka.suinext.ui.screen.home.HomeScreen
import rikka.suinext.ui.screen.logs.LogsScreen
import rikka.suinext.ui.screen.module.ModuleInstallScreen
import rikka.suinext.ui.screen.settings.AboutScreen
import rikka.suinext.ui.screen.settings.DebugScreen
import rikka.suinext.ui.screen.settings.ServiceSettingsScreen
import rikka.suinext.ui.screen.settings.SettingsScreen
import rikka.suinext.ui.screen.settings.ThemeSettingsScreen
import rikka.suinext.ui.theme.LocalEnableBlur
import rikka.suinext.ui.util.rememberBlurBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

@Composable
fun RootScreen() {
    val nav = rememberNavState()
    val blurBackdrop = rememberBlurBackdrop(LocalEnableBlur.current)
    val surfaceColor = colorScheme.surface
    val backdrop = rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }

    val mock by Store.mockActivation.collectAsState()
    val bridgeActive by produceState(initialValue = false) {
        while (true) {
            value = withContext(Dispatchers.IO) { BridgeClient.isActive() }
            Store.setActivated(value)
            delay(3000)
        }
    }
    val active = mock ?: bridgeActive
    val pagerState = rememberPagerState(pageCount = { MainPage.entries.size })

    BackHandler(enabled = nav.stack.isNotEmpty()) { nav.back() }

    LaunchedEffect(active) {
        if (!active) {
            nav.select(0)
            pagerState.scrollToPage(0)
        }
    }
    LaunchedEffect(nav.selectedPage) {
        if (pagerState.currentPage != nav.selectedPage) {
            pagerState.animateScrollToPage(nav.selectedPage)
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        if (nav.selectedPage != pagerState.settledPage) nav.select(pagerState.settledPage)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop),
            beyondViewportPageCount = MainPage.entries.size,
            userScrollEnabled = active,
        ) { page ->
            when (page) {
                0 -> HomeScreen(nav, active)
                1 -> AppsScreen(nav)
                2 -> SettingsScreen(nav)
            }
        }

        if (active) {
            BottomBar(
                blurBackdrop = blurBackdrop,
                backdrop = backdrop,
                selectedIndex = { nav.selectedPage },
                onSelected = { nav.select(it) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    val top = nav.stack.lastOrNull()
    if (top != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(surfaceColor),
        ) {
            when (top) {
                is SubPage.AppDetail -> AppDetailScreen(top.uid, nav)
                is SubPage.AppLogs -> LogsScreen(nav, filterUid = top.uid)
                SubPage.Logs -> LogsScreen(nav, showBack = true)
                SubPage.ThemeSettings -> ThemeSettingsScreen(nav)
                SubPage.ServiceSettings -> ServiceSettingsScreen(nav)
                SubPage.About -> AboutScreen(nav)
                SubPage.Debug -> DebugScreen(nav)
                SubPage.ModuleInstall -> ModuleInstallScreen(nav)
            }
        }
    }
}

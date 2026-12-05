package rikka.suinext.ui

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cottage
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import rikka.suinext.R

enum class MainPage(@StringRes val label: Int, val icon: ImageVector) {
    HOME(R.string.page_home, Icons.Rounded.Cottage),
    APPS(R.string.page_apps, Icons.Rounded.Security),
    SETTINGS(R.string.page_settings, Icons.Rounded.Settings),
}

sealed interface SubPage {
    data class AppDetail(val uid: Int) : SubPage
    data class AppLogs(val uid: Int) : SubPage
    data object Logs : SubPage
    data object ThemeSettings : SubPage
    data object ServiceSettings : SubPage
    data object About : SubPage
    data object Debug : SubPage
    data object ModuleInstall : SubPage
}

class NavState {
    private val selectedPageState = mutableIntStateOf(0)
    var selectedPage: Int
        get() = selectedPageState.intValue
        set(value) { selectedPageState.intValue = value }

    val stack = mutableStateListOf<SubPage>()

    fun select(index: Int) {
        selectedPage = index
    }

    fun open(page: SubPage) {
        stack.add(page)
    }

    fun replace(page: SubPage) {
        if (stack.isNotEmpty()) stack[stack.lastIndex] = page else stack.add(page)
    }

    fun back(): Boolean = stack.removeLastOrNull() != null
}

@Composable
fun rememberNavState(): NavState = remember { NavState() }

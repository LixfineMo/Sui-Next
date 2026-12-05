package rikka.suinext.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import rikka.suinext.ui.MainPage
import rikka.suinext.ui.theme.LocalEnableFloatingBottomBar
import rikka.suinext.ui.theme.LocalEnableLiquidGlass
import rikka.suinext.ui.util.BlurredBar
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

@Composable
fun BottomBar(
    blurBackdrop: LayerBackdrop?,
    backdrop: Backdrop,
    selectedIndex: () -> Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val floating = LocalEnableFloatingBottomBar.current
    val liquidGlass = LocalEnableLiquidGlass.current
    val items = MainPage.entries.map { page ->
        NavigationItem(
            label = stringResource(page.label),
            icon = page.icon,
        )
    }

    if (!floating) {
        BlurredBar(blurBackdrop, modifier = modifier.fillMaxWidth()) {
            NavigationBar(
                color = if (blurBackdrop != null) Color.Transparent else colorScheme.surface,
                content = {
                    items.forEachIndexed { index, item ->
                        NavigationBarItem(
                            modifier = Modifier.weight(1f),
                            icon = item.icon,
                            label = item.label,
                            selected = selectedIndex() == index,
                            onClick = { onSelected(index) },
                            badge = null,
                        )
                    }
                },
            )
        }
    } else {
        FloatingBottomBar(
            modifier = modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(bottom = 12.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            selectedIndex = selectedIndex,
            onSelected = onSelected,
            backdrop = backdrop,
            tabsCount = items.size,
            isBlurEnabled = liquidGlass,
        ) {
            items.forEachIndexed { index, item ->
                FloatingBottomBarItem(
                    index = index,
                    modifier = Modifier.defaultMinSize(minWidth = 76.dp),
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                    )
                    Text(
                        text = item.label,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

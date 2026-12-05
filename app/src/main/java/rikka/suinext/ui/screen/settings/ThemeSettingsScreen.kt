package rikka.suinext.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import rikka.suinext.R
import rikka.suinext.data.Store
import rikka.suinext.ui.NavState
import rikka.suinext.ui.component.SectionLabel
import rikka.suinext.ui.component.SubPageFrame
import rikka.suinext.ui.theme.DEFAULT_KEY_COLOR
import rikka.suinext.ui.theme.KEY_COLORS
import rikka.suinext.ui.theme.PALETTE_STYLES
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

@Composable
fun ThemeSettingsScreen(nav: NavState) {
    val config by Store.theme.collectAsState()
    // 深浅色只管明暗，动态取色是独立开关；纯黑作为深浅色的第四个选项。
    val colorModes = listOf(
        stringResource(R.string.dark_system),
        stringResource(R.string.dark_light),
        stringResource(R.string.dark_dark),
        stringResource(R.string.dark_oled),
    )

    SubPageFrame(
        title = stringResource(R.string.theme_settings),
        onBack = { nav.back() },
    ) {
        SectionLabel(stringResource(R.string.section_appearance))
        Card(modifier = Modifier.fillMaxWidth()) {
            OverlayDropdownPreference(
                title = stringResource(R.string.dark_mode),
                items = colorModes,
                selectedIndex = config.colorMode.coerceIn(0, colorModes.lastIndex),
                onSelectedIndexChange = { Store.setTheme(config.copy(colorMode = it)) },
            )
            SwitchPreference(
                title = stringResource(R.string.dynamic_color),
                checked = config.dynamicColor,
                onCheckedChange = { Store.setTheme(config.copy(dynamicColor = it)) },
            )
            if (!config.dynamicColor) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(
                        text = stringResource(R.string.key_color),
                        color = colorScheme.onSurfaceVariantSummary,
                    )
                }
                ColorSwatchRow(
                    selected = config.keyColor,
                    onSelect = { Store.setTheme(config.copy(keyColor = it)) },
                )
                OverlayDropdownPreference(
                    title = stringResource(R.string.palette_style),
                    items = PALETTE_STYLES,
                    selectedIndex = config.paletteStyle,
                    onSelectedIndexChange = { Store.setTheme(config.copy(paletteStyle = it)) },
                )
            }
        }

        SectionLabel(stringResource(R.string.section_bottom_bar))
        Card(modifier = Modifier.fillMaxWidth()) {
            SwitchPreference(
                title = stringResource(R.string.ui_blur),
                checked = config.blur,
                onCheckedChange = { Store.setTheme(config.copy(blur = it)) },
            )
            SwitchPreference(
                title = stringResource(R.string.floating_bar),
                checked = config.floatingBar,
                onCheckedChange = { Store.setTheme(config.copy(floatingBar = it)) },
            )
            if (config.floatingBar) {
                SwitchPreference(
                    title = stringResource(R.string.liquid_glass),
                    checked = config.liquidGlass,
                    onCheckedChange = { Store.setTheme(config.copy(liquidGlass = it)) },
                )
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(selected: Int, onSelect: (Int) -> Unit) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(KEY_COLORS.size) { index ->
            val value = KEY_COLORS[index]
            val chosen = value == selected
            val fill = Color(if (value == 0) DEFAULT_KEY_COLOR else value)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(fill)
                    .then(
                        if (chosen) {
                            Modifier.border(2.dp, colorScheme.onSurface, CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelect(value) },
            )
        }
    }
}

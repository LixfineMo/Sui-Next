package rikka.suinext.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowInsetsControllerCompat
import rikka.suinext.data.Store
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

val LocalColorMode = staticCompositionLocalOf { 0 }
val LocalEnableBlur = staticCompositionLocalOf { true }
val LocalEnableFloatingBottomBar = staticCompositionLocalOf { false }
val LocalEnableLiquidGlass = staticCompositionLocalOf { false }

val PALETTE_STYLES = listOf("TonalSpot", "Neutral", "Vibrant", "Expressive", "Rainbow", "FruitSalad", "Monochrome", "Fidelity", "Content")
/** 色板首项表示「默认」，但它本身是固定色，不再跟随当前主题变化。 */
val DEFAULT_KEY_COLOR = 0xFF4285F4.toInt()
val KEY_COLORS = listOf(
    0,
    0xFFF44336.toInt(),
    0xFFFF9800.toInt(),
    0xFFFFEB3B.toInt(),
    0xFF4CAF50.toInt(),
    0xFF009688.toInt(),
    0xFF2196F3.toInt(),
    0xFF3F51B5.toInt(),
    0xFF9C27B0.toInt(),
    0xFFE91E63.toInt(),
    0xFF795548.toInt(),
    0xFF607D8B.toInt(),
)

@Composable
@ReadOnlyComposable
fun isInDarkTheme(): Boolean = when (LocalColorMode.current) {
    1 -> false
    2, 3 -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun SuiNextTheme(content: @Composable () -> Unit) {
    val config by Store.theme.collectAsState()
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    // 3 = 纯黑 (OLED)，属于深浅色选项而不是独立开关。
    val pureBlack = config.colorMode == 3
    val darkTheme = when (config.colorMode) {
        1 -> false
        2, 3 -> true
        else -> systemDark
    }
    // 动态取色只把系统壁纸主色当种子交给 miuix 的 Monet 生成器，整套 semantic token
    // 由 miuix 自己派生；不读手动色板、不套手动调色风格，也不手工覆盖 Colors 字段。
    // 关闭动态取色时同样走 Monet*，手动种子与调色风格才会一起生效。
    val dynamic = config.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val resolvedKeyColor: Color? = if (dynamic) {
        if (darkTheme) dynamicDarkColorScheme(context).primary else dynamicLightColorScheme(context).primary
    } else {
        Color(if (config.keyColor != 0) config.keyColor else DEFAULT_KEY_COLOR)
    }
    val mode = when {
        pureBlack -> ColorSchemeMode.MonetDark
        else -> when (config.colorMode) {
            0 -> ColorSchemeMode.MonetSystem
            1 -> ColorSchemeMode.MonetLight
            else -> ColorSchemeMode.MonetDark
        }
    }
    val palette = if (dynamic) {
        ThemePaletteStyle.TonalSpot
    } else {
        ThemePaletteStyle.entries.getOrElse(config.paletteStyle) { ThemePaletteStyle.TonalSpot }
    }

    MiuixTheme(
        controller = ThemeController(
            mode,
            keyColor = resolvedKeyColor,
            isDark = darkTheme,
            paletteStyle = palette,
            colorSpec = ThemeColorSpec.Spec2021,
        ),
    ) {
        val themed = MiuixTheme.colorScheme
        val scheme = if (pureBlack) {
            // 深色默认 background/surfaceContainer* 仍是 #242424，只改 surface 看不出效果，
            // 所有承载背景的色槽都要压到纯黑。
            themed.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceVariant = Color.Black,
                surfaceContainer = Color.Black,
                surfaceContainerHigh = Color.Black,
                surfaceContainerHighest = Color.Black,
                secondary = Color.Black,
                secondaryContainer = Color.Black,
                secondaryContainerVariant = Color.Black,
                tertiaryContainer = Color.Black,
                tertiaryContainerVariant = Color.Black,
            )
        } else {
            themed
        }
        MiuixTheme(colors = scheme) {
            LaunchedEffect(darkTheme, pureBlack) {
                val window = (context as? Activity)?.window ?: return@LaunchedEffect
                WindowInsetsControllerCompat(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            CompositionLocalProvider(
                LocalContentColor provides MiuixTheme.colorScheme.onBackground,
                LocalColorMode provides config.colorMode,
                LocalEnableBlur provides config.blur,
                LocalEnableFloatingBottomBar provides config.floatingBar,
                LocalEnableLiquidGlass provides config.liquidGlass,
            ) {
                content()
            }
        }
    }
}

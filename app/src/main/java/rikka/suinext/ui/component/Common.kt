package rikka.suinext.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import rikka.suinext.data.AppEntry
import rikka.suinext.data.AppListProvider
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

@Composable
fun SectionLabel(text: String) {
    SmallTitle(
        text = text,
        textColor = colorScheme.primary,
        insideMargin = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
    )
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color = colorScheme.primaryContainer,
    contentColor: Color = colorScheme.onPrimaryContainer,
) {
    Box(
        modifier = Modifier
            .background(containerColor, CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text = text, fontSize = 11.sp, color = contentColor)
    }
}

@Composable
fun AppIcon(entry: AppEntry, size: Dp = 44.dp) {
    val context = LocalContext.current
    val bitmap = remember(entry.packageName) { AppListProvider.icon(context, entry).asImageBitmap() }
    Image(
        bitmap = bitmap,
        contentDescription = null,
        modifier = Modifier.size(size),
    )
}

@Composable
fun InfoLine(label: String, value: String, bottomPadding: Dp = 14.dp) {
    Text(text = label, fontSize = 16.sp, color = colorScheme.onSurface)
    Text(
        text = value,
        fontSize = 13.sp,
        color = colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(top = 2.dp, bottom = bottomPadding),
    )
}

@Composable
fun SelectPopup(
    show: MutableState<Boolean>,
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    OverlayListPopup(
        show = show.value,
        popupPositionProvider = ListPopupDefaults.MenuPositionProvider,
        alignment = PopupPositionProvider.Align.TopEnd,
        onDismissRequest = { show.value = false },
        content = {
            ListPopupColumn {
                items.forEachIndexed { index, text ->
                    DropdownImpl(
                        text = text,
                        optionSize = items.size,
                        isSelected = index == selectedIndex,
                        index = index,
                        onSelectedIndexChange = {
                            onSelect(it)
                            show.value = false
                        },
                    )
                }
            }
        },
    )
}

@Composable
fun SelectPopup(
    show: MutableState<Boolean>,
    items: List<String>,
    selectedIndex: Int,
    extraItems: List<Pair<String, () -> Unit>>,
    onSelect: (Int) -> Unit,
) {
    OverlayListPopup(
        show = show.value,
        popupPositionProvider = ListPopupDefaults.MenuPositionProvider,
        alignment = PopupPositionProvider.Align.TopEnd,
        onDismissRequest = { show.value = false },
        content = {
            ListPopupColumn {
                val size = items.size + extraItems.size
                items.forEachIndexed { index, text ->
                    DropdownImpl(
                        text = text,
                        optionSize = size,
                        isSelected = index == selectedIndex,
                        index = index,
                        onSelectedIndexChange = {
                            onSelect(it)
                            show.value = false
                        },
                    )
                }
                extraItems.forEachIndexed { offset, (text, action) ->
                    if (offset == 0) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                    }
                    DropdownImpl(
                        text = text,
                        optionSize = size,
                        isSelected = false,
                        index = items.size + offset,
                        onSelectedIndexChange = {
                            action()
                            show.value = false
                        },
                    )
                }
            }
        },
    )
}

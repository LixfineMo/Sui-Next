package rikka.suinext.ui.screen.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.suinext.R
import rikka.suinext.data.DeviceInfo
import rikka.suinext.data.DeviceInfoProvider
import rikka.suinext.data.RootManager
import rikka.suinext.data.Store
import rikka.suinext.ui.NavState
import rikka.suinext.ui.SubPage
import rikka.suinext.ui.component.InfoLine
import rikka.suinext.ui.component.SelectPopup
import rikka.suinext.ui.theme.LocalEnableBlur
import rikka.suinext.ui.theme.isInDarkTheme
import rikka.suinext.ui.util.BlurredBar
import rikka.suinext.ui.util.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun HomeScreen(nav: NavState, active: Boolean) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(LocalEnableBlur.current)
    val barColor = if (backdrop != null) Color.Transparent else colorScheme.surface
    val mock by Store.mockActivation.collectAsState()
    val device by produceState(
        initialValue = DeviceInfo(
            moduleVersion = "",
            androidVersion = "",
            model = "",
            fingerprint = "",
            selinux = "",
            zygoteInject = false,
            backendUid = -1,
            serverState = "",
        ),
        active,
    ) {
        value = withContext(Dispatchers.IO) { DeviceInfoProvider.load(context) }
    }
    val manager by produceState(initialValue = "—") {
        value = withContext(Dispatchers.IO) { RootManager.detect(context).first }
    }

    Scaffold(
        topBar = {
            BlurredBar(backdrop) {
                TopAppBar(
                    color = barColor,
                    title = stringResource(R.string.app_name),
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
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StatusCard(active, device) { nav.open(SubPage.ModuleInstall) }
                    InfoCard(
                        device,
                        manager,
                        mock,
                        active,
                    )
                    Spacer(Modifier.height(100.dp))
                }
            }
        }
    }
}

@Composable
private fun StatusCard(active: Boolean, device: DeviceInfo, onClick: () -> Unit) {
    val green = Color(0xFF36D167)
    val yellow = Color(0xFFE8A317)
    val markColor = if (active) green else yellow
    val cardColor = when {
        !active -> if (isInDarkTheme()) Color(0xFF4A3512) else Color(0xFFFFF0C2)
        isInDarkTheme() -> Color(0xFF1A3825)
        else -> Color(0xFFDFFAE4)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(color = cardColor),
            onClick = onClick,
            pressFeedbackType = PressFeedbackType.Tilt,
        ) {
            Box(modifier = Modifier.clip(RoundedCornerShape(CARD_CORNER_RADIUS))) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset(40.dp, 34.dp),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    StatusMark(active, markColor, MARK_SIZE)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp, 14.dp),
                    contentAlignment = Alignment.TopStart,
                ) {
                    Column {
                        Text(
                            text = stringResource(if (active) R.string.active else R.string.inactive),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (active) {
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = stringResource(R.string.module_version_line, device.moduleVersion, device.apiVersion),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val MARK_SIZE: Dp = 140.dp
private val CARD_CORNER_RADIUS: Dp = 16.dp

@Composable
private fun StatusMark(active: Boolean, color: Color, markSize: Dp) {
    // 两态共用同一个尺寸与圆环几何；只有颜色和内部图形不同。
    if (active) {
        Icon(
            imageVector = Icons.Rounded.CheckCircleOutline,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(markSize),
        )
        return
    }

    // 与 CheckCircleOutline 同一 viewport 比例：24dp 里圆环 r=9、stroke=2。
    // 放大到 markSize 后与成功态图标完全重合，横杠与圆环共用一条 stroke。
    Canvas(modifier = Modifier.size(markSize)) {
        val width = size.minDimension * (2f / 24f)
        val radius = size.minDimension * (9f / 24f)
        drawCircle(
            color = color,
            radius = radius,
            center = center,
            style = Stroke(width),
        )
        drawLine(
            color,
            Offset(center.x - radius * 0.55f, center.y),
            Offset(center.x + radius * 0.55f, center.y),
            width,
            StrokeCap.Round,
        )
    }
}

@Composable
private fun InlineInfoRow(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, fontSize = 15.sp, color = colorScheme.onSurface)
        Spacer(Modifier.weight(1f))
        Text(text = value, fontSize = 14.sp, color = colorScheme.primary)
    }
}

@Composable
private fun InfoCard(
    device: DeviceInfo,
    manager: String,
    mock: Boolean?,
    active: Boolean,
) {
    val context = LocalContext.current
    val managerVersion = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    }
    val showMock = remember { mutableStateOf(false) }
    val mockItems = listOf(
        stringResource(R.string.mock_auto),
        stringResource(R.string.mock_on),
        stringResource(R.string.mock_off),
    )
    val mockIndex = when (mock) {
        null -> 0
        true -> 1
        false -> 2
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            InfoLine(
                stringResource(R.string.module_version),
                if (active) {
                    stringResource(R.string.module_version_value, device.moduleVersion, device.apiVersion)
                } else {
                    "-"
                },
            )
            InfoLine(stringResource(R.string.manager_version), managerVersion)
            InfoLine(stringResource(R.string.android_version), device.androidVersion)
            InfoLine(stringResource(R.string.device_model), device.model)
            InfoLine(stringResource(R.string.fingerprint), device.fingerprint)
            InfoLine(stringResource(R.string.selinux), device.selinux)
            InlineInfoRow(
                label = stringResource(R.string.zygote_inject),
                value = stringResource(if (device.zygoteInject) R.string.value_yes else R.string.value_no),
            )
            InlineInfoRow(
                label = stringResource(R.string.root_manager),
                value = manager,
            )
            Box {
                InlineInfoRow(
                    label = stringResource(R.string.mock_activation),
                    value = mockItems[mockIndex],
                    onClick = { showMock.value = true },
                )
                SelectPopup(
                    show = showMock,
                    items = mockItems,
                    selectedIndex = mockIndex,
                    onSelect = { index ->
                        Store.setMockActivation(
                            when (index) {
                                1 -> true
                                2 -> false
                                else -> null
                            },
                        )
                    },
                )
            }
            val backendText = when (device.backendUid) {
                0 -> "0 (root)"
                1000 -> "1000 (system)"
                2000 -> "2000 (shell)"
                in 1..Int.MAX_VALUE -> device.backendUid.toString()
                else -> "—"
            }
            InfoLine(stringResource(R.string.backend_uid), backendText)
            InfoLine(stringResource(R.string.server_state), device.serverState, bottomPadding = 0.dp)
        }
    }
}


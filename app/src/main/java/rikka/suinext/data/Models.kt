package rikka.suinext.data

import android.content.pm.PackageInfo
import androidx.annotation.StringRes
import rikka.suinext.R

enum class PermissionMode(@StringRes val labelRes: Int, val flags: Int) {
    ROOT(R.string.mode_root, 1 shl 1),
    SHELL(R.string.mode_shell, 1 shl 4),
    ASK(R.string.mode_ask, 0),
    DENY(R.string.mode_deny, 1 shl 2),
    HIDDEN(R.string.mode_hidden, 1 shl 3);

    companion object {
        fun of(flags: Int): PermissionMode = entries.firstOrNull {
            it.flags != 0 && flags and it.flags == it.flags
        } ?: ASK
    }
}

data class AppConfig(
    val uid: Int = 0,
    val mode: PermissionMode = PermissionMode.ASK,
    val allowUserService: Boolean = true,
    val handoffTarget: String = "",
    val logEnabled: Boolean = false,
    val note: String = "",
)

data class AppEntry(
    val uid: Int,
    val label: String,
    val packageName: String,
    val versionName: String,
    val installTime: Long,
    val targetSdk: Int,
    val isSystem: Boolean,
    val packageInfo: PackageInfo,
) {
    val userId: Int get() = uid / 100000
}

enum class CallKind { API, COMMAND }

data class CallRecord(
    val id: Long,
    val uid: Int,
    val time: Long,
    val kind: CallKind,
    val detail: String,
)

/** 模块与管理器的接口版本，未发布前锁定为 1。 */
const val MODULE_API_VERSION = 1

data class DeviceInfo(
    val moduleVersion: String,
    val androidVersion: String,
    val model: String,
    val fingerprint: String,
    val selinux: String,
    val zygoteInject: Boolean,
    val backendUid: Int,
    val serverState: String,
    val apiVersion: Int = MODULE_API_VERSION,
)

data class ThemeConfig(
    val colorMode: Int = 0,
    val keyColor: Int = 0,
    val paletteStyle: Int = 0,
    val dynamicColor: Boolean = false,
    val blur: Boolean = true,
    val floatingBar: Boolean = false,
    val liquidGlass: Boolean = false,
)

data class ServiceConfig(
    val defaultMode: PermissionMode = PermissionMode.ASK,
    val adbRoot: Int = 0,
    val ksuNoEscape: Boolean = false,
    val legacyCompat: Boolean = false,
    val userServiceTimeout: Int = 300,
    val permissionTimeout: Int = 300,
    val logLevel: Int = 1,
    val restartOnChange: Boolean = false,
    val updateChannel: Int = 0,
)

data class RootConfig(
    val manualPath: Boolean = false,
    val managerPackage: String = "",
    val installPath: String = "/data/adb/modules/sui_next",
    val installCommand: String = "",
)

val SERVICE_FLAG_LEGACY_COMPAT = 1 shl 2
val SERVICE_FLAG_KSU_NO_ESCAPE = 1 shl 3
val SERVICE_FLAG_ADB_ROOT_ONCE = 1 shl 4
val SERVICE_FLAG_ADB_ROOT_ALWAYS = 1 shl 5

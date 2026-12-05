package rikka.suinext.data

import android.content.Context
import android.os.Build
import java.io.File

object DeviceInfoProvider {

    fun load(context: Context): DeviceInfo {
        val version = BridgeClient.getServiceVersion()
        return DeviceInfo(
            moduleVersion = moduleVersion(context),
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            model = "${Build.MANUFACTURER} ${Build.MODEL}",
            fingerprint = Build.FINGERPRINT,
            selinux = selinuxState(),
            zygoteInject = BridgeClient.zygoteInjected(),
            backendUid = BridgeClient.getServerUid(),
            serverState = if (version != null) "运行中 (server v$version)" else "未启动",
        )
    }

    fun moduleVersion(context: Context): String {
        val candidates = listOf(
            "/data/adb/modules/sui_next/module.prop",
            "/data/adb/modules/zygisk-sui/module.prop",
        )
        for (path in candidates) {
            val prop = File(path)
            if (!prop.canRead()) continue
            val value = prop.readLines().firstOrNull { it.startsWith("version=") }
                ?.substringAfter("version=")
                ?.substringBefore(" (")
                ?.trim().orEmpty()
            if (value.isNotEmpty()) return value
        }
        return RootManager.moduleVersionFromAsset(context) ?: "-"
    }

    private fun selinuxState(): String {
        val enforce = File("/sys/fs/selinux/enforce")
        if (enforce.canRead()) {
            return if (enforce.readText().trim() == "1") "Enforcing" else "Permissive"
        }
        return getprop("ro.boot.selinux").ifEmpty { "未知" }
    }

    fun getprop(key: String): String = try {
        val process = Runtime.getRuntime().exec(arrayOf("getprop", key))
        process.inputStream.bufferedReader().use { it.readText().trim() }
    } catch (e: Throwable) {
        ""
    }
}

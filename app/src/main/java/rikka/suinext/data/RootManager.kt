package rikka.suinext.data

import android.content.Context
import rikka.suinext.R
import com.topjohnwu.superuser.CallbackList
import com.topjohnwu.superuser.Shell
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

object RootManager {

    private const val MODULE_ASSET = "sui-next-module.zip"
    const val DEFAULT_PATH = "/data/adb/modules/sui_next"

    private data class ManagerInfo(val name: String, val packageName: String)

    private val managers = listOf(
        ManagerInfo("KernelSU", "me.weishu.kernelsu"),
        ManagerInfo("APatch", "me.bmax.apatch"),
        ManagerInfo("Magisk", "com.topjohnwu.magisk"),
    )

    private val cliScript = """
        for p in /data/adb/ksud /data/adb/ksu/bin/ksud /data/adb/apd /data/adb/ap/bin/apd; do
          [ -x "${'$'}p" ] && echo "${'$'}p" && exit 0
        done
        for c in ksud apd magisk; do
          command -v "${'$'}c" >/dev/null 2>&1 && echo "${'$'}c" && exit 0
        done
        exit 1
    """.trimIndent()

    fun prepare() {
        try {
            Shell.getShell()
        } catch (e: Throwable) {
            // 授权结果由安装页再次确认
        }
    }

    fun rootAvailable(): Boolean = try {
        Shell.getShell().isRoot
    } catch (e: Throwable) {
        false
    }

    fun runRootScript(script: String): List<String> = try {
        val out = ArrayList<String>()
        val result = Shell.getShell().newJob().add(script).to(out, null).exec()
        if (result.isSuccess) out else emptyList()
    } catch (e: Throwable) {
        emptyList()
    }

    fun detect(context: Context): Pair<String, String> {
        val pm = context.packageManager
        for (info in managers) {
            try {
                pm.getPackageInfo(info.packageName, 0)
                return info.name to info.packageName
            } catch (e: Throwable) {
                // 继续检测下一个
            }
        }
        return detectByFile() to ""
    }

    private fun detectByFile(): String = when {
        File("/data/adb/apd").exists() || File("/data/adb/ap/bin/apd").exists() -> "APatch"
        File("/data/adb/ksud").exists() || File("/data/adb/ksu").exists() -> "KernelSU"
        File("/data/adb/magisk").exists() -> "Magisk"
        else -> "未检测到"
    }

    fun targetPath(config: RootConfig): String =
        if (config.manualPath && config.installPath.isNotBlank()) {
            config.installPath.trim().trimEnd('/')
        } else {
            DEFAULT_PATH
        }

    fun moduleBytes(context: Context): ByteArray? = try {
        context.assets.open(MODULE_ASSET).use { it.readBytes() }
    } catch (e: Throwable) {
        null
    }

    fun moduleVersionFromAsset(context: Context): String? = try {
        val bytes = moduleBytes(context) ?: return null
        var version: String? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && version == null) {
                if (entry.name == "module.prop") {
                    val text = zip.readBytes().toString(Charsets.UTF_8)
                    version = text.lineSequence()
                        .firstOrNull { it.startsWith("version=") }
                        ?.substringAfter("version=")?.trim()?.takeIf { it.isNotEmpty() }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        version
    } catch (e: Throwable) {
        null
    }

    private fun zipEntries(bytes: ByteArray): Map<String, Long> {
        val result = HashMap<String, Long>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            val buffer = ByteArray(8192)
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.orEmpty()
                if (!entry.isDirectory && name.isNotEmpty()) {
                    var size = 0L
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        size += read
                    }
                    result[name] = size
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return result
    }

    private fun zipNames(bytes: ByteArray): List<String> = zipEntries(bytes).keys.toList()

    /** 真实模块必须带完整的刷入文件；占位包、半截 zip 都不允许写入系统。 */
    fun isCompiledModule(bytes: ByteArray): Boolean {
        val entries = zipEntries(bytes)
        val rootFiles = listOf(
            "module.prop", "sui.dex", "sui.apk", "customize.sh",
            "verify.sh", "util_functions.sh", "service.sh",
        )
        if (rootFiles.any { (entries[it] ?: 0L) <= 0L }) return false
        val nativeLibs = listOf(
            "libsui.so", "libmain.so", "librish.so",
            "libadbd_wrapper.so", "libadbd_preload.so", "libadbd_inject.so",
            "libsepolicy_checker.so",
        )
        return nativeLibs.all { name ->
            entries.keys.any { it.startsWith("lib/") && it.endsWith("/$name") && (entries[it] ?: 0L) > 0L }
        }
    }

    fun moduleSummary(bytes: ByteArray): String {
        val names = zipNames(bytes)
        val abis = names.filter { it.startsWith("lib/") && it.endsWith(".so") }
            .mapNotNull { it.split('/').getOrNull(1) }
            .distinct().sorted()
        return "条目 ${names.size} / sui.dex=${names.contains("sui.dex")} / ABI=${abis.joinToString(",")}"
    }

    private fun buildCommand(config: RootConfig, zipPath: String, cli: String): String {
        val custom = config.installCommand.trim()
        if (custom.isNotEmpty()) {
            return custom.replace("\$ZIP", zipPath).replace("%ZIP%", zipPath)
        }
        val exe = cli.trim()
        return when {
            exe.contains("ksud") -> "$exe module install \"$zipPath\""
            exe.contains("apd") -> "$exe module install \"$zipPath\""
            exe == "magisk" || exe.endsWith("/magisk") -> "$exe --install-module \"$zipPath\""
            else -> "$exe module install \"$zipPath\""
        }
    }

    private fun exec(cmd: String, onStdout: (String) -> Unit, onStderr: (String) -> Unit): Shell.Result {
        val stdout = object : CallbackList<String?>() {
            override fun onAddElement(s: String?) {
                onStdout(s ?: "")
            }
        }
        val stderr = object : CallbackList<String?>() {
            override fun onAddElement(s: String?) {
                onStderr(s ?: "")
            }
        }
        val shell = Shell.Builder.create().build("su")
        return shell.use {
            it.newJob().add(cmd).to(stdout, stderr).exec()
        }
    }

    fun install(
        context: Context,
        config: RootConfig,
        onLog: (String) -> Unit,
    ): Boolean {
        onLog("Sui-Next 模块安装")
        onLog("──────────────────────────")

        val bytes = moduleBytes(context)
        if (bytes == null) {
            onLog("! ${context.getString(R.string.module_not_synced)}")
            onLog("! 请先在模块项目执行 ./gradlew syncModuleToManagerAssets")
            onLog("! 或 ./gradlew importModuleZip -PmoduleZip=<已编译的 zip>")
            return false
        }
        onLog("- 读取内置模块: ${bytes.size} B")
        onLog("- ${moduleSummary(bytes)}")
        if (!isCompiledModule(bytes)) {
            onLog("! 该 zip 不是已编译的 Sui 模块（缺少 sui.dex 或 zygisk so）")
            onLog("! 已停止，未向系统写入任何文件")
            return false
        }

        val zipFile = File(context.cacheDir, "sui-next-module.zip")
        try {
            zipFile.writeBytes(bytes)
        } catch (e: Throwable) {
            onLog("! 写出临时 zip 失败: ${e.message}")
            return false
        }
        onLog("- 临时文件: ${zipFile.absolutePath}")

        val shell = try {
            Shell.getShell()
        } catch (e: Throwable) {
            onLog("! 无法获取 Root Shell: ${e.message}")
            return false
        }
        if (!shell.isRoot) {
            onLog("! 未获得 Root 权限")
            return false
        }
        onLog("- root: ${shell.newJob().add("id").to(ArrayList<String>(), null).exec().out.firstOrNull() ?: "uid=0(root)"}")

        val (manager, _) = detect(context)
        onLog("- Root 管理器: $manager")
        onLog("- 目标目录: ${targetPath(config)}")

        val cli = shell.newJob().add(cliScript).to(ArrayList<String>(), null).exec()
            .out.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        if (cli.isEmpty()) {
            onLog("! 未探测到 Root 管理器 CLI")
            onLog("! 可在「手动指定管理器与路径」里填写安装命令，用 \$ZIP 代表模块路径")
            return false
        }
        onLog("- CLI: $cli")

        val command = buildCommand(config, zipFile.absolutePath, cli)
        onLog("- 安装命令: $command")
        onLog("- 开始刷入")
        onLog("──────────────────────────")

        val result = try {
            exec(command, onLog, { line -> onLog("! $line") })
        } catch (e: Throwable) {
            onLog("! 刷入异常: ${e.message}")
            return false
        }

        zipFile.delete()

        if (!result.isSuccess) {
            onLog("! 安装失败 (code=${result.code})")
            return false
        }
        onLog("──────────────────────────")
        val moduleProp = File(targetPath(config), "module.prop")
        val idResult = shell.newJob().add("ls -l '${moduleProp.absolutePath}' 2>/dev/null || true")
            .to(ArrayList<String>(), null).exec()
        if (idResult.out.isNotEmpty()) {
            onLog("- 校验: ${idResult.out.first()}")
        } else {
            onLog("- 校验: 未读到 module.prop")
        }
        onLog("- 完成，重启后生效")
        return true
    }

    fun launchManager(context: Context, config: RootConfig): Boolean {
        val pkg = if (config.manualPath && config.managerPackage.isNotBlank()) {
            config.managerPackage.trim()
        } else {
            detect(context).second
        }
        if (pkg.isEmpty()) return false
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } else {
                false
            }
        } catch (e: Throwable) {
            false
        }
    }
}

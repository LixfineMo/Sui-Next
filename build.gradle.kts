plugins {
    alias(libs.plugins.agp.app) apply false
    alias(libs.plugins.kotlin) apply false
    alias(libs.plugins.compose.compiler) apply false
}

// module/ 是独立 Gradle build（AGP 9.5.3），本工程是 AGP 9.3.2。
// 两者不能 includeBuild —— Gradle 禁止 composite build 内出现多个 AGP 版本。
// 因此用独立进程调用，两个 daemon 各自的 classpath 互不影响。
val moduleProject = rootProject.file("module")
val builtAsset = rootProject.file("app/src/main/assets/sui-next-module.zip")

fun localSdkDir(): String? {
    val props = rootProject.file("local.properties")
    val fromProps = if (props.isFile) {
        java.util.Properties().apply { props.inputStream().use { load(it) } }.getProperty("sdk.dir")
    } else {
        null
    }
    return sequenceOf(
        providers.gradleProperty("sdk.dir").orNull,
        System.getenv("ANDROID_HOME"),
        System.getenv("ANDROID_SDK_ROOT"),
        fromProps,
    ).firstOrNull { !it.isNullOrBlank() && java.io.File(it).isDirectory }
}

val syncSuiNextModule = tasks.register("syncSuiNextModule") {
    group = "sui-next"
    description = "Build ./module (standalone Gradle build) and copy its zip into app assets"
    doLast {
        if (!moduleProject.isDirectory) {
            throw GradleException("Attached module build not found: ${moduleProject.absolutePath}")
        }

        val isWindows = "win" in System.getProperty("os.name").lowercase()
        val wrapperName = if (isWindows) "gradlew.bat" else "gradlew"
        val wrapperFile = File(moduleProject, wrapperName)
        if (!isWindows && wrapperFile.exists()) wrapperFile.setExecutable(true)

        // 点 Run 时 AS 会按部署设备注入 -Pandroid.injected.build.abi，并可能以
        // ORG_GRADLE_PROJECT_* 环境变量存在。子构建继承环境后会被 AGP 限制成只编
        // 设备那一套 ABI，模块 zip 必须四套齐全，所以启动前显式剔除。
        val ideAbiEnvKeys = listOf(
            "ORG_GRADLE_PROJECT_android.injected.build.abi",
            "ORG_GRADLE_PROJECT_android.injected.abi",
            "ORG_GRADLE_PROJECT_android.injected.build.api",
            "android.injected.build.abi",
            "android.injected.abi",
            "ANDROID_ABI",
        )
        val args = listOf("syncModuleToManagerAssets", "--console=plain", "-Psui.fullAbis=true")
        // Windows 下 CreateProcess 不能直接执行 .bat；cmd /c call 兼容含空格的路径。
        val command = when {
            wrapperFile.exists() && isWindows ->
                listOf("cmd", "/c", "call", wrapperFile.absolutePath) + args
            wrapperFile.exists() -> listOf(wrapperFile.absolutePath) + args
            else -> listOf("gradle", "-p", moduleProject.absolutePath) + args
        }

        logger.lifecycle("[Sui-Next] ${command.joinToString(" ")}")
        val processBuilder = ProcessBuilder(command)
            .directory(moduleProject)
            .redirectErrorStream(true)
        localSdkDir()?.let { sdk ->
            processBuilder.environment()["ANDROID_HOME"] = sdk
            processBuilder.environment()["ANDROID_SDK_ROOT"] = sdk
        }
        val env = processBuilder.environment()
        val removedAbiEnv = ideAbiEnvKeys.filter { env.remove(it) != null }
        if (removedAbiEnv.isNotEmpty()) {
            logger.lifecycle("[Sui-Next] ignored IDE ABI injection in module build: " +
                removedAbiEnv.joinToString(", "))
        }
        val process = processBuilder.start()
        process.inputStream.bufferedReader().useLines { lines ->
            lines.forEach { line -> logger.lifecycle(line) }
        }
        val code = process.waitFor()
        if (code != 0) throw GradleException("Module build failed with exit code $code")

        // zipRelease 自身 finalizedBy copyModuleToManagerRelease，这里只做产物校验。
        if (!builtAsset.isFile || builtAsset.length() < 1024) {
            val zip = File(moduleProject, "out")
                .listFiles(java.io.FileFilter { f -> f.isFile && f.extension == "zip" })
                ?.maxByOrNull { it.lastModified() }
            if (zip != null) {
                builtAsset.parentFile.mkdirs()
                zip.inputStream().use { input -> builtAsset.outputStream().use { output -> input.copyTo(output) } }
                logger.lifecycle("[Sui-Next] fallback copy ${zip.name} -> ${builtAsset.absolutePath}")
            } else {
                logger.warn("[Sui-Next] no module zip found in ${File(moduleProject, "out").absolutePath}")
            }
        }
        if (builtAsset.isFile) {
            logger.lifecycle("[Sui-Next] asset ready: ${builtAsset.absolutePath} (${builtAsset.length()} B)")
        }
    }
}

// Android Studio 的 Run（:app:assembleDebug / installDebug）会经过 merge*Assets，
// 挂上依赖后点运行即「先编模块 → 再编 APK」。子 Gradle 自带增量检查，
// 无源码改动时 zipRelease 直接 UP-TO-DATE。纯 UI 调试用 -PskipModuleBuild=true 跳过。
subprojects {
    tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
        if (rootProject.findProperty("skipModuleBuild") != "true") {
            dependsOn(syncSuiNextModule)
        }
    }
}

tasks.register("verifySuiNextModuleAsset") {
    group = "sui-next"
    description = "Check whether app assets contain a compiled module zip"
    doLast {
        if (!builtAsset.isFile) {
            logger.lifecycle("[Sui-Next] NO module zip. Run ./gradlew syncSuiNextModule or import one manually.")
        } else {
            logger.lifecycle("[Sui-Next] ${builtAsset.absolutePath} (${builtAsset.length()} B)")
        }
    }
}

// 一键环境体检。构建仍失败时先跑它，把输出整段贴出来，避免反复猜 SDK / NDK / CMake。
tasks.register("suiNextDoctor") {
    group = "sui-next"
    description = "Print toolchain / repository / asset diagnostics"
    doLast {
        val sdk = localSdkDir()
        logger.lifecycle("=== Sui-Next doctor ===")
        logger.lifecycle("JDK           : ${System.getProperty("java.version")} (${System.getProperty("java.vendor")})")
        logger.lifecycle("Gradle        : ${gradle.gradleVersion}")
        logger.lifecycle("AGP           : manager 9.3.2 / module 9.5.3 (standalone builds, NOT composite)")
        logger.lifecycle("SDK           : ${sdk ?: "NOT FOUND (set ANDROID_HOME or local.properties sdk.dir)"}")
        if (sdk != null) {
            fun listDir(name: String): String {
                val dir = java.io.File(sdk, name)
                if (!dir.isDirectory) return "MISSING"
                val items = dir.listFiles(java.io.FileFilter { it.isDirectory })?.map { it.name }.orEmpty()
                return if (items.isEmpty()) "empty" else items.sorted().joinToString(", ")
            }
            logger.lifecycle("  platforms   : ${listDir("platforms")}")
            logger.lifecycle("  build-tools : ${listDir("build-tools")}")
            logger.lifecycle("  ndk         : ${listDir("ndk")}")
            logger.lifecycle("  cmake       : ${listDir("cmake")}")
            logger.lifecycle("  required    : platform 37 / build-tools 36.0.0 / NDK any / CMake >= 3.31")
        }
        logger.lifecycle("module/local.properties : ${if (java.io.File(moduleProject, "local.properties").isFile) "present" else "absent (settings will create it)"}")
        val jitpack = rootProject.file("settings.gradle.kts").readText().contains("https://jitpack.io")
        logger.lifecycle("JitPack repo  : ${if (jitpack) "configured" else "MISSING — libsu 6.0.0 cannot resolve"}")
        logger.lifecycle("Module asset  : ${if (builtAsset.isFile) "${builtAsset.length()} B" else "absent (built on first Run)"}")
        logger.lifecycle("Skip flags    : skipModuleBuild=${rootProject.findProperty("skipModuleBuild") ?: "unset"}")
        logger.lifecycle("=== end ===")
    }
}

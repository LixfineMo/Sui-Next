/*
 * This file is part of Sui.
 *
 * Sui is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Sui is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Sui.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Copyright (c) 2026 Sui Contributors
 */

import com.android.build.api.artifact.SingleArtifact
import org.apache.tools.ant.filters.FixCrLfFilter
import java.io.File
import java.security.MessageDigest
import rikka.sui.gradle.AdbModuleTask
import rikka.sui.gradle.ModuleInstallerMode

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.refine)
}

apply(from = "$rootDir/module.gradle.kts")

val gitCommitCount = extra["gitCommitCount"] as Int
val moduleVersion = extra["moduleVersion"] as String
val moduleId = extra["moduleId"] as String
val moduleVersionCode = extra["moduleVersionCode"] as Int
val moduleName = extra["moduleName"] as String
val moduleAuthor = extra["moduleAuthor"] as String
val moduleDescription = extra["moduleDescription"] as String
val moduleUpdateJson = extra["moduleUpdateJson"] as String
val uiProject = project(":ui")
val outDir = rootProject.file("out")
val magiskTemplateDir = rootProject.file("template/module")
val modulePropValues = mapOf(
    "id" to moduleId,
    "name" to moduleName,
    "author" to moduleAuthor,
    "description" to moduleDescription,
    "updateJson" to moduleUpdateJson
)

fun String.capitalized(): String = replaceFirstChar { char ->
    if (char.isLowerCase()) char.titlecase() else char.toString()
}

fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val bytesRead = input.read(buffer)
            if (bytesRead < 0) break
            digest.update(buffer, 0, bytesRead)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

android {
    namespace = "rikka.sui"
    sourceSets {
        getByName("main").java.directories.add(rootProject.file("module/src/shared/java").absolutePath)
    }
    defaultConfig {
        minSdk = 23
        versionCode = gitCommitCount
        versionName = moduleVersion
        // 刷入包按设备 ARCH 抽取 lib/<abi>，四套必须齐全；显式声明避免 NDK 默认集变化
        // （NDK r27+ 会额外带 riscv64）。util_functions.sh 的映射与这里一致：
        // arm64→arm64-v8a(+armeabi-v7a)、arm→armeabi-v7a、x64→x86_64(+x86)、x86→x86。
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }
        externalNativeBuild {
            cmake {
                // 只传 ID 内容，字符串字面量所需的引号由 CMakeLists.txt 统一加。
                arguments += listOf("-DZYGISK_MODULE_ID:STRING=$moduleId", "-DANDROID_STL=none")
            }
        }
    }
    buildFeatures {
        viewBinding = true
        prefab = true
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            // CMakeLists.txt 只要 3.31；默认不再强求 4.1+ 触发下载。
            // settings.gradle.kts 探测到 SDK 内已装版本时填入精确目录名，AGP 直接复用。
            version = (findProperty("sui.cmakeVersion") as? String)
                ?: System.getProperty("sui.cmakeVersion")
                ?: "3.31.0+"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
        }
    }
    lint {
        checkReleaseBuilds = false
    }
    dependenciesInfo {
        includeInApk = false
    }
}

dependencies {
    implementation(libs.refine.runtime)

    implementation(libs.libcxx)
    implementation(libs.nativehelper)
    implementation(libs.parcelablelist)

    implementation(libs.androidx.annotation)
    implementation(libs.androidx.core)

    implementation(project(":aidl"))
    implementation(project(":shared"))
    implementation(project(":api"))
    implementation(project(":rish"))
    implementation(project(":server-shared"))

    implementation(libs.hidden.compat)
    compileOnly(libs.hidden.stub)
}

androidComponents {
    onVariants(selector().all()) { variant ->
        val variantCapped = variant.name.capitalized()
        val variantLowered = variant.name.lowercase()
        val buildType = requireNotNull(variant.buildType) { "Variant ${variant.name} is missing buildType" }
        val buildTypeCapped = buildType.capitalized()
        val buildTypeLowered = buildType.lowercase()

        val zipName = "Sui-${moduleVersion}-${moduleVersionCode}-${buildTypeLowered}.zip"
        val magiskDir = file("$outDir/${buildTypeLowered}")
        val moduleApkDir = variant.artifacts.get(SingleArtifact.APK)
        val mergedDexDir = layout.buildDirectory.dir("intermediates/sui_dex/$variantLowered")
        // release 同样走 d8：直接从 variant APK 生成单一、标准 minApi-23 的 classes.dex。
        // app_process 启动时 classpath 只有 sui.dex 这一个文件，R8 的 minify*WithR8
        // 输出目录在多 dex 或 AGP 版本变动时可能只给到主 dex，Installer 依赖的类缺失
        // 会让 ART 加载阶段直接崩掉。从 APK 取全量 dex 可保证 Installer 与 server
        // 的所有类都在同一个 dex 里。
        val mergeSuiDexTask = tasks.register<Exec>("mergeSuiDex${variantCapped}") {
            inputs.dir(moduleApkDir)
            outputs.file(mergedDexDir.map { it.file("classes.dex") })

            doFirst {
                val apkFiles = moduleApkDir.get().asFile.walkTopDown()
                    .filter { it.isFile && it.extension == "apk" }
                    .toList()
                require(apkFiles.size == 1) {
                    "Expected one ${variant.name} APK, found: ${apkFiles.joinToString()}"
                }

                val outputDir = mergedDexDir.get().asFile
                delete(outputDir)
                check(outputDir.mkdirs()) { "Cannot create $outputDir" }

                val executableName = if (System.getProperty("os.name").startsWith("Windows")) {
                    "d8.bat"
                } else {
                    "d8"
                }
                val d8 = androidComponents.sdkComponents.sdkDirectory.get().asFile.resolve(
                    "build-tools/${android.buildToolsVersion}/$executableName"
                )
                check(d8.isFile) { "D8 does not exist: $d8" }

                val arguments = mutableListOf(
                    d8.absolutePath,
                    "--debug",
                    "--min-api", variant.minSdk.apiLevel.toString()
                )
                androidComponents.sdkComponents.bootClasspath.get().forEach { library ->
                    arguments += listOf("--lib", library.asFile.absolutePath)
                }
                arguments += listOf("--output", outputDir.absolutePath, apkFiles.single().absolutePath)
                commandLine(arguments)
            }
            doLast {
                val produced = mergedDexDir.get().asFile
                    .listFiles { f -> f.isFile && Regex("classes\\d*\\.dex").matches(f.name) }
                    .orEmpty()
                check(produced.size == 1) {
                    "d8 produced ${produced.size} dex files for ${variant.name}; " +
                        "app_process loads sui.dex as a single dex"
                }
            }
        }
        val dexDir = mergedDexDir
        val strippedLibsDir = layout.buildDirectory.dir(
            "intermediates/stripped_native_libs/${variantLowered}/strip${variantCapped}DebugSymbols/out/lib"
        )
        val uiApkDir = uiProject.layout.buildDirectory.dir("outputs/apk/$buildTypeLowered")

        tasks.register<Sync>("prepareMagiskFiles${variantCapped}") {
            dependsOn(mergeSuiDexTask)
            // Sync 会删除目标里已不在源中的文件；一旦被判 UP-TO-DATE，
            // 旧的 lib/<abi> 会永远留在 magiskDir 里被 zipRelease 打包。
            // from(strippedLibsDir) 已自动成为输入，这里只需禁止跳过。
            outputs.upToDateWhen { false }
            into(magiskDir)
            from(magiskTemplateDir) {
                exclude("module.prop", "action.sh", "zygisk_state.sh")
            }
            from(magiskTemplateDir) {
                include("module.prop")
                expand(
                    modulePropValues + mapOf(
                        "version" to moduleVersion,
                        "versionCode" to moduleVersionCode.toString()
                    )
                )
                filter<FixCrLfFilter>("eol" to FixCrLfFilter.CrLf.newInstance("lf"))
            }
            from(magiskTemplateDir) {
                include("action.sh", "zygisk_state.sh")
                filter<FixCrLfFilter>("eol" to FixCrLfFilter.CrLf.newInstance("lf"))
            }
            from(dexDir) {
                include("classes.dex")
                rename { "sui.dex" }
            }
            from(strippedLibsDir) {
                into("lib")
            }
            from(uiApkDir) {
                include("*.apk")
                rename { "sui.apk" }
            }
            doLast {
                val suiDex = file("$magiskDir/sui.dex")
                check(suiDex.isFile && suiDex.length() > 0) {
                    "sui.dex was not produced for ${variant.name}"
                }
                val magic = suiDex.inputStream().use { input -> ByteArray(4).also { input.read(it) } }
                check(String(magic, Charsets.ISO_8859_1) == "dex\n") {
                    "sui.dex is not a valid dex file (magic=${String(magic, Charsets.ISO_8859_1)})"
                }
                val dexBytes = suiDex.readBytes()
                check(String(dexBytes, Charsets.ISO_8859_1).contains("rikka/sui/installer/Installer")) {
                    "sui.dex does not contain rikka.sui.installer.Installer; " +
                        "app_process will fail during customize.sh"
                }

                val requiredFiles = listOf(
                    "module.prop", "sui.apk", "customize.sh", "verify.sh",
                    "util_functions.sh", "service.sh", "uninstall.sh", "action.sh",
                    "sepolicy.rule", "rish", "post-install.example.sh",
                    "META-INF/com/google/android/update-binary",
                )
                requiredFiles.forEach { name ->
                    val target = file("$magiskDir/$name")
                    check(target.isFile && target.length() > 0) {
                        "Missing or empty module file: $name (module zip would fail to flash)"
                    }
                }

                val nativeLibs = listOf(
                    "libsui.so", "libmain.so", "librish.so",
                    "libadbd_wrapper.so", "libadbd_preload.so", "libadbd_inject.so",
                    "libsepolicy_checker.so",
                )
                val abis = listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
                abis.forEach { abi ->
                    nativeLibs.forEach { name ->
                        val target = file("$magiskDir/lib/$abi/$name")
                        check(target.isFile && target.length() > 0) {
                            "Missing native library lib/$abi/$name (customize.sh would abort)"
                        }
                    }
                }
                logger.lifecycle("[Sui-Next] native ABIs: ${abis.joinToString(", ")}")

                fileTree(magiskDir)
                    .files
                    .asSequence()
                    .filterNot { it.name == ".gitattributes" }
                    .forEach { file ->
                        file("${file.path}.sha256").writeText(sha256(file))
                    }
            }
        }

        val zipTask = tasks.register<Zip>("zip${variantCapped}") {
            dependsOn("prepareMagiskFiles${variantCapped}")
            from(magiskDir)
            archiveFileName.set(zipName)
            destinationDirectory.set(outDir)
        }

        // 编译完模块后，把产物直接写进父级 manager 工程 app 的 assets，
        // 这样 manager 打出来的 APK 自带真正可刷入的 Sui-Next 模块。
        val managerRoot = rootProject.file("..")
        val managerAsset = rootProject.file("../app/src/main/assets/sui-next-module.zip")
        val copyToManager = tasks.register("copyModuleToManager${variantCapped}") {
            group = "sui-next"
            description = "Copy built module zip into ../app/src/main/assets"
            dependsOn(zipTask)
            inputs.file(zipTask.flatMap { it.archiveFile })
            outputs.file(managerAsset)
            // 上次构建中断可能留下 0B 或旧的单 ABI 包；只有与源 zip 完全一致才允许跳过。
            outputs.upToDateWhen {
                val built = zipTask.get().archiveFile.get().asFile
                managerAsset.isFile && built.isFile &&
                    managerAsset.length() == built.length() &&
                    managerAsset.inputStream().use { a ->
                        built.inputStream().use { b -> a.readBytes().contentEquals(b.readBytes()) }
                    }
            }
            doLast {
                if (!managerRoot.isDirectory) {
                    logger.lifecycle("[Sui-Next] manager project not found at $managerRoot, skip asset copy")
                    return@doLast
                }
                val built = zipTask.get().archiveFile.get().asFile
                if (!built.isFile) {
                    logger.lifecycle("[Sui-Next] module zip not found: $built")
                    return@doLast
                }
                managerAsset.parentFile.mkdirs()
                built.inputStream().use { input ->
                    managerAsset.outputStream().use { output -> input.copyTo(output) }
                }
                logger.lifecycle("[Sui-Next] module zip -> ${managerAsset.absolutePath} (${built.length()} B)")
            }
        }
        zipTask.configure { finalizedBy(copyToManager) }

        fun registerAdbTask(
            name: String,
            installerMode: ModuleInstallerMode? = null,
            shouldReboot: Boolean = false
        ) {
            tasks.register<AdbModuleTask>(name) {
                dependsOn(zipTask)
                moduleZip.set(zipTask.flatMap { it.archiveFile })
                installerMode?.let { installer.set(it) }
                reboot.set(shouldReboot)
                device.convention(providers.gradleProperty("device"))
            }
        }

        registerAdbTask("push${variantCapped}")
        registerAdbTask("flash${variantCapped}", ModuleInstallerMode.AUTO)
        registerAdbTask("flashWithMagisk${variantCapped}", ModuleInstallerMode.MAGISK)
        registerAdbTask("flashWithKsud${variantCapped}", ModuleInstallerMode.KERNEL_SU)
        registerAdbTask("flashAndReboot${variantCapped}", ModuleInstallerMode.AUTO, shouldReboot = true)
        registerAdbTask(
            "flashWithMagiskAndReboot${variantCapped}",
            ModuleInstallerMode.MAGISK,
            shouldReboot = true
        )
        registerAdbTask(
            "flashWithKsudAndReboot${variantCapped}",
            ModuleInstallerMode.KERNEL_SU,
            shouldReboot = true
        )
    }
}

afterEvaluate {
    listOf("Debug", "Release").forEach { buildType ->
        tasks.named("pre${buildType}Build").configure {
            dependsOn(":ui:assemble${buildType}")
        }

        tasks.named("prepareMagiskFiles${buildType}").configure {
            dependsOn("assemble${buildType}")
        }

        tasks.named("assemble${buildType}").configure {
            finalizedBy("zip${buildType}")
        }
    }
}

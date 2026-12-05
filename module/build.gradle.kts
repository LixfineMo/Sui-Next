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
import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension

buildscript {
    configurations.classpath {
        resolutionStrategy {
            force("org.bitbucket.b_c:jose4j:0.9.7")
            force("org.jdom:jdom2:2.0.6.1")
            force("org.apache.commons:commons-lang3:3.22.0")
            force("org.bouncycastle:bcpkix-jdk18on:1.87")
            force("org.bouncycastle:bcprov-jdk18on:1.87")
            force("org.bouncycastle:bcutil-jdk18on:1.87")
        }
    }
}

plugins {
    idea
    alias(libs.plugins.spotless)
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.refine) apply false
}

val forcedDependencies = listOf(
    "org.bitbucket.b_c:jose4j:0.9.7",            // Fix CVE-2024-29371
    "org.jdom:jdom2:2.0.6.1",                    // Fix CVE-2021-33813
    "org.apache.commons:commons-lang3:3.22.0",  // Fix CVE-2025-48924
    "org.bouncycastle:bcpkix-jdk18on:1.87",     // Fix GHSA-8xfc-gm6g-vgpv via AGP classpath
    "org.bouncycastle:bcprov-jdk18on:1.87",
    "org.bouncycastle:bcutil-jdk18on:1.87"
)

fun propertyString(name: String): String = providers.gradleProperty(name).get()
fun propertyInt(name: String): Int = propertyString(name).toInt()

fun ApplicationExtension.configureAndroidAppDefaults() {
    compileSdk = androidCompileSdk
    buildToolsVersion = androidBuildToolsVersion
    ndkVersion = androidNdkVersion

    defaultConfig {
        minSdk = 23
        targetSdk = androidTargetSdk
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        aidl = true
    }
}

fun LibraryExtension.configureAndroidLibraryDefaults() {
    compileSdk = androidCompileSdk
    buildToolsVersion = androidBuildToolsVersion
    ndkVersion = androidNdkVersion

    defaultConfig {
        minSdk = 23
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        aidl = true
    }
}

allprojects {
    configurations.configureEach {
        resolutionStrategy {
            forcedDependencies.forEach { force(it) }
        }
    }
}

val androidCompileSdk = propertyInt("android.compileSdk")
val androidTargetSdk = propertyInt("android.targetSdk")
val androidBuildToolsVersion = propertyString("android.buildToolsVersion")
// 优先级：命令行 -P > settings 探测到的本机 NDK > gradle.properties 钉死版本。
val androidNdkVersion = (findProperty("sui.localNdkVersion") as? String)
    ?: System.getProperty("sui.localNdkVersion")
    ?: propertyString("android.ndkVersion")

idea {
    module {
        excludeDirs = excludeDirs + file("out")
        resourceDirs = resourceDirs + file("template") + file("scripts")
    }
}

subprojects {
    plugins.withId("com.android.application") {
        extensions.configure<ApplicationExtension>("android") {
            configureAndroidAppDefaults()
        }
    }

    plugins.withId("com.android.library") {
        extensions.configure<LibraryExtension>("android") {
            configureAndroidLibraryDefaults()
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.compilerArgs.add("-Xlint:deprecation")
    }
}

spotless {
    lineEndings = com.diffplug.spotless.LineEnding.UNIX

    java {
        target("**/src/*/java/**/*.java")
        targetExclude("**/build/**")
        palantirJavaFormat()
        importOrder()
        removeUnusedImports()
        formatAnnotations()
    }

    kotlin {
        target("**/src/*/kotlin/**/*.kt", "**/src/*/java/**/*.kt")
        targetExclude("**/build/**")
        ktlint().editorConfigOverride(mapOf(
            "ktlint_standard_max-line-length" to "disabled"
        ))
    }
    format("cpp") {
        target("**/src/main/cpp/**/*.c", "**/src/main/cpp/**/*.cpp", "**/src/main/cpp/**/*.h", "**/src/main/cpp/**/*.hpp")
        targetExclude("**/build/**")

        var sdkDir = System.getenv("ANDROID_HOME")
            ?: System.getenv("ANDROID_SDK_ROOT")
            ?: (findProperty("sdk.dir") as? String)

        if (sdkDir.isNullOrEmpty()) {
            val commonPaths = listOf("/opt/android-sdk", "/usr/local/lib/android/sdk")
            sdkDir = commonPaths.firstOrNull { file(it).exists() } ?: ""
        }

        val osName = System.getProperty("os.name").lowercase()
        val platform = when {
            "linux" in osName -> "linux-x86_64"
            "mac" in osName -> "darwin-x86_64"
            else -> "windows-x86_64"
        }

        var clangPath = "$sdkDir/ndk/$androidNdkVersion/toolchains/llvm/prebuilt/$platform/bin/clang-format"
        if ("windows" in osName) clangPath += ".exe"

        if (file(clangPath).exists()) {
            clangFormat("21.0.0").style("file").pathToExe(clangPath)
        } else {
            println("Spotless Warning: Clang-format not found at $clangPath")
            clangFormat().style("file")
        }
    }
}

tasks.register("format") {
    dependsOn("spotlessApply")
    group = "formatting"
    description = "Formats the code using Spotless"
}

// ===== Sui-Next: build the module zip and feed it into the parent manager project =====
// This build lives at <repo>/module, so the manager root is "..".
// One command: ./gradlew syncModuleToManagerAssets
// Fallback for a zip built elsewhere: ./gradlew importModuleZip -PmoduleZip=/path/to/Sui-xxx.zip

val managerAssetsDir = rootProject.file("../app/src/main/assets")
val managerModuleAsset = File(managerAssetsDir, "sui-next-module.zip")

val moduleAbis = listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
val moduleNativeLibs = listOf(
    "libsui.so", "libmain.so", "librish.so",
    "libadbd_wrapper.so", "libadbd_preload.so", "libadbd_inject.so",
    "libsepolicy_checker.so",
)

/** 返回每个 ABI 下已打进 zip 的 so 及字节数；缺项直接失败，避免单 ABI 包流进管理器。 */
fun inspectModuleZip(zip: File): Map<String, Map<String, Long>> {
    check(zip.isFile) { "Module zip not found: ${zip.absolutePath}" }
    val found = mutableMapOf<String, MutableMap<String, Long>>()
    java.util.zip.ZipFile(zip).use { zf ->
        moduleAbis.forEach { abi -> found[abi] = mutableMapOf() }
        val entries = zf.entries()
        while (entries.hasMoreElements()) {
            val e = entries.nextElement()
            val parts = e.name.split('/')
            if (parts.size == 3 && parts[0] == "lib" && parts[1] in moduleAbis &&
                parts[2] in moduleNativeLibs && !e.isDirectory
            ) {
                found.getValue(parts[1])[parts[2]] = e.size
            }
        }
    }
    val missing = mutableListOf<String>()
    moduleAbis.forEach { abi ->
        moduleNativeLibs.forEach { name ->
            val size = found.getValue(abi)[name]
            if (size == null || size <= 0) missing += "lib/$abi/$name"
        }
    }
    check(missing.isEmpty()) {
        "Module zip is missing native libraries: ${missing.joinToString(", ")}. " +
            "Run ./gradlew cleanNativeAbis syncModuleToManagerAssets to force a full ABI rebuild."
    }
    return found
}

fun printAbiReport(label: String, zip: File) {
    val found = inspectModuleZip(zip)
    logger.lifecycle("[Sui-Next] $label: ${zip.name} (${zip.length()} B)")
    moduleAbis.forEach { abi ->
        val libs = found.getValue(abi)
        logger.lifecycle("  $abi: ${libs.size}/${moduleNativeLibs.size} so, " +
            "libsui=${libs["libsui.so"] ?: 0} B, total=${libs.values.sum()} B")
    }
}

tasks.register("verifyNativeAbis") {
    group = "sui-next"
    description = "Print the native ABI/so inventory of the built module zip and the manager asset."
    doLast {
        val zips = fileTree(rootProject.file("out")) { include("*.zip") }.files
        val latest = zips.maxByOrNull { it.lastModified() }
            ?: throw GradleException("No module zip in out/. Run :module:zipRelease first.")
        printAbiReport("out", latest)
        if (managerModuleAsset.isFile) printAbiReport("assets", managerModuleAsset)
    }
}

tasks.register("cleanNativeAbis") {
    group = "sui-next"
    description = "Delete CMake/native intermediates and stale zips so all four ABIs are rebuilt."
    doLast {
        val targets = listOf(
            rootProject.file("module/.cxx"),
            rootProject.file("module/build/intermediates/stripped_native_libs"),
            rootProject.file("module/build/intermediates/merged_native_libs"),
            rootProject.file("module/build/intermediates/cxx"),
            rootProject.file("api/rish/.cxx"),
            rootProject.file("api/rish/build/intermediates/stripped_native_libs"),
            rootProject.file("api/rish/build/intermediates/merged_native_libs"),
            rootProject.file("api/rish/build/intermediates/cxx"),
        )
        targets.filter { it.exists() }.forEach { dir ->
            delete(dir)
            logger.lifecycle("[Sui-Next] removed ${dir.absolutePath}")
        }
        fileTree(rootProject.file("out")) { include("*.zip") }.files.forEach { delete(it) }
        if (managerModuleAsset.isFile) delete(managerModuleAsset)
        logger.lifecycle("[Sui-Next] stale module zips removed")
    }
}

tasks.register("rebuildAllAbis") {
    group = "sui-next"
    description = "Force a clean full-ABI native rebuild and refresh the manager asset."
    dependsOn("cleanNativeAbis", "syncModuleToManagerAssets")
}

tasks.register("syncModuleToManagerAssets") {
    group = "sui-next"
    description = "Build the release Sui-Next module zip and copy it into ../app/src/main/assets."
    dependsOn(":module:zipRelease")
    mustRunAfter("cleanNativeAbis")
    doLast {
        val zips = fileTree(rootProject.file("out")) {
            include("*.zip")
        }.files
        val latest = zips.maxByOrNull { it.lastModified() }
            ?: throw GradleException("No release module zip found in out/. Run :module:assembleRelease first.")
        printAbiReport("out", latest)
        managerAssetsDir.mkdirs()
        latest.copyTo(managerModuleAsset, overwrite = true)
        logger.lifecycle("Sui-Next: ${latest.name} -> ${managerModuleAsset.absolutePath} (${latest.length()} bytes)")
    }
}

tasks.register("importModuleZip") {
    group = "sui-next"
    description = "Import a pre-built module zip into ../app/src/main/assets: -PmoduleZip=/path/to/zip"
    doLast {
        val path = providers.gradleProperty("moduleZip").orNull
            ?: throw GradleException("Usage: ./gradlew importModuleZip -PmoduleZip=/path/to/Sui-xxx-release.zip")
        val src = rootProject.file(path)
        check(src.isFile) { "Module zip not found: ${src.absolutePath}" }
        managerAssetsDir.mkdirs()
        src.copyTo(managerModuleAsset, overwrite = true)
        logger.lifecycle("Sui-Next: imported ${src.absolutePath} -> ${managerModuleAsset.absolutePath}")
    }
}

tasks.register("verifyModuleAsset") {
    group = "sui-next"
    description = "Check whether the manager has a compiled module zip in its assets."
    doLast {
        if (!managerModuleAsset.isFile) {
            logger.lifecycle("Sui-Next: NO module zip in manager assets. Run syncModuleToManagerAssets or importModuleZip.")
        } else {
            logger.lifecycle("Sui-Next: ${managerModuleAsset.absolutePath} (${managerModuleAsset.length()} bytes)")
        }
    }
}

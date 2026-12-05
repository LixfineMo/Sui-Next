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

import org.apache.tools.ant.DirectoryScanner

pluginManagement {
    repositories {
        maven(url = "https://jitpack.io")
        gradlePluginPortal()
        google()
        mavenCentral()
        mavenLocal()
        maven(url = "https://maven.aliyun.com/repository/gradle-plugin")
        maven(url = "https://maven.aliyun.com/repository/google")
        maven(url = "https://maven.aliyun.com/repository/public")
    }
}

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
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        mavenLocal()
        maven(url = "https://maven.aliyun.com/repository/gradle-plugin")
        maven(url = "https://maven.aliyun.com/repository/google")
        maven(url = "https://maven.aliyun.com/repository/public")
    }
}

include(":module", ":ui")

DirectoryScanner.removeDefaultExclude("**/.gitattributes")

// Shizuku-API 已作为本工程内的 api/ 目录随仓库提交，不再依赖 git submodule，
// 也不再需要必须提交的 local.properties。需要覆盖时用 -Papi.dir=<path>。
val apiRoot = providers.gradleProperty("api.dir").orElse("api").get()

listOf("aidl", "rish", "shared", "api", "provider", "server-shared").forEach { moduleName ->
    include(":$moduleName")
    project(":$moduleName").projectDir = file("$apiRoot/$moduleName")
}

// ===== 复用 Android Studio 已安装的 SDK / NDK / CMake =====
// AGP 会按 gradle.properties 里钉死的版本下载缺失组件。父工程（manager/）的
// local.properties 子构建读不到，这里把 sdk.dir 同步过来，再探测本机已装版本，
// 通过 Gradle property 覆盖工具链版本，让 native 构建直接用现成组件。
fun readSdkDir(file: java.io.File): String? = if (!file.isFile) null else runCatching {
    java.util.Properties().apply { file.inputStream().use { load(it) } }.getProperty("sdk.dir")
}.getOrNull()

fun versionParts(value: String): List<Int> =
    value.split('.', '-', '+').mapNotNull { it.toIntOrNull() }

fun compareVersions(a: String, b: String): Int {
    val left = versionParts(a)
    val right = versionParts(b)
    for (i in 0 until maxOf(left.size, right.size)) {
        val diff = left.getOrElse(i) { 0 } - right.getOrElse(i) { 0 }
        if (diff != 0) return diff
    }
    return 0
}

fun cmakeAtLeast331(value: String): Boolean {
    val parts = versionParts(value)
    return parts.getOrElse(0) { 0 } > 3 ||
        (parts.getOrElse(0) { 0 } == 3 && parts.getOrElse(1) { 0 } >= 31)
}

// 只读 Map 仅用于判断命令行是否显式 -P 覆盖；探测结果用 System property 传给
// 同一次构建里的各 build.gradle.kts，避免改动 StartParameter。daemon 复用会残留，
// 所以每次评估先清掉。
System.clearProperty("sui.localNdkVersion")
System.clearProperty("sui.cmakeVersion")

// Android Studio 点 Run 会按部署设备注入 -Pandroid.injected.build.abi=<abis>，
// AGP 据此只构建该设备的 native。模块 zip 必须含四套，所以子构建里剥掉 -P 形式；
// 父级 syncSuiNextModule 已清掉继承的环境变量。若有人直接在 module/ 目录被 IDE
// 注入，再用最高优先级的 -P 四套全集覆盖 ORG_GRADLE_PROJECT_* 兜底。
val fullAbiList = "armeabi-v7a,arm64-v8a,x86,x86_64"
val ideAbiProps = listOf("android.injected.build.abi", "android.injected.abi")
val ideOtherProps = listOf("android.injected.build.api")
val cleanedProps = gradle.startParameter.projectProperties.toMutableMap()
val droppedInjectedProps = (ideAbiProps + ideOtherProps).filter { cleanedProps.remove(it) != null }
val envAbiProps = listOf(
    "ORG_GRADLE_PROJECT_android.injected.build.abi",
    "ORG_GRADLE_PROJECT_android.injected.abi",
).filter { !System.getenv(it).isNullOrBlank() }
if (envAbiProps.isNotEmpty()) {
    ideAbiProps.forEach { cleanedProps[it] = fullAbiList }
}
if (cleanedProps != gradle.startParameter.projectProperties) {
    gradle.startParameter.projectProperties = cleanedProps
}
if (droppedInjectedProps.isNotEmpty()) {
    println("[Sui-Next] ignored IDE-injected ABI props: " + droppedInjectedProps.joinToString(", "))
}
if (envAbiProps.isNotEmpty()) {
    println("[Sui-Next] IDE ABI env injection overridden to $fullAbiList: " +
        envAbiProps.joinToString(", "))
}
val startProps = gradle.startParameter.projectProperties
val localSdkDir: String? = sequenceOf(
    providers.gradleProperty("sdk.dir").orNull,
    System.getenv("ANDROID_HOME"),
    System.getenv("ANDROID_SDK_ROOT"),
    readSdkDir(file("local.properties")),
    readSdkDir(file("../local.properties")),
).firstOrNull { candidate ->
    if (candidate.isNullOrBlank()) return@firstOrNull false
    java.io.File(candidate).isDirectory
}

if (localSdkDir != null) {
    val sdk = localSdkDir
    val normalized = sdk.replace('\\', '/')
    val localProps = file("local.properties")
    if (readSdkDir(localProps)?.replace('\\', '/') != normalized) {
        localProps.writeText("sdk.dir=$normalized\n")
    }

    fun installed(name: String): List<String> =
        java.io.File(sdk, name).listFiles(java.io.FileFilter { entry -> entry.isDirectory })
            ?.map { it.name } ?: emptyList()

    val versionComparator = Comparator<String> { a, b -> compareVersions(a, b) }
    val ndkList = installed("ndk")
    val pinnedNdk = providers.gradleProperty("android.ndkVersion").orNull
    val localNdk = when {
        startProps.containsKey("android.ndkVersion") -> null
        ndkList.isEmpty() -> null
        pinnedNdk != null && pinnedNdk in ndkList -> pinnedNdk
        else -> ndkList.maxWithOrNull(versionComparator)
    }

    // CMakeLists.txt 声明 cmake_minimum_required(VERSION 3.31)。
    val localCmake = when {
        startProps.containsKey("sui.cmakeVersion") -> null
        else -> installed("cmake")
            .filter { cmakeAtLeast331(it) }
            .maxWithOrNull(versionComparator)
    }

    localNdk?.let { System.setProperty("sui.localNdkVersion", it) }
    localCmake?.let { System.setProperty("sui.cmakeVersion", it) }
    println(
        "[Sui-Next] SDK=$normalized | NDK=${localNdk ?: "pinned/download"} | " +
            "CMake=${localCmake ?: "pinned/download"}"
    )
}

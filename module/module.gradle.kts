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

// 本工程内的 api/ 随仓库提交，默认直接本地解析；需要覆盖用 -Papi.dir=<path>。
val apiRoot = (findProperty("api.dir") as? String)?.takeIf { it.isNotBlank() } ?: "$rootDir/api"

apply(from = "$apiRoot/manifest.gradle.kts")

// module/ 是独立 Gradle build，rootDir = manager/module；版本脚本与 version.properties
// 在上一级 manager/（或仓库根）。按候选路径解析，不能写死 $rootDir/version.gradle.kts。
val suiNextVersionScript = listOf(
    rootProject.file("version.gradle.kts"),
    rootProject.file("../version.gradle.kts"),
    rootProject.file("../../version.gradle.kts"),
).firstOrNull { it.isFile }
    ?: throw GradleException("version.gradle.kts not found for module build (looked in module/, manager/, repo root)")

apply(from = suiNextVersionScript.absolutePath)

fun runGitCommand(vararg args: String): String? =
    runCatching {
        val process = ProcessBuilder(*args)
            .directory(rootDir)
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText().trim() }
        check(process.waitFor() == 0) { output }
        output
    }.getOrNull()

val gitCommitId = runGitCommand("git", "rev-parse", "--short", "HEAD") ?: "unknown"
val gitCommitCount = runGitCommand("git", "rev-list", "--count", "HEAD")?.toIntOrNull() ?: 1

val apiVersionMajor = extra["api_version_major"].toString()

val moduleLibraryName = "sui"
val moduleId = "sui_next"
val moduleName = "Sui-Next"
val moduleAuthor = "Sui-Next Contributors"
val moduleDescription = "Sui-Next Zygisk module. Managed by the Sui-Next manager app."
// 版本统一由根目录 version.properties 控制（不含 v 前缀，例如 1.10.100-Beta）。
val moduleVersionFull = extra["moduleVersionFull"] as String
val moduleVersionCodeFromProps = extra["moduleVersionCode"] as Int
// TODO: 填入仓库地址后启用更新检查（管理器 About 页与 module.prop 共用）
val moduleUpdateJson = ""
val moduleLocaleFilters = "en,zh,zh-rCN,zh-rTW"

extra["gitCommitId"] = gitCommitId
extra["gitCommitCount"] = gitCommitCount
extra["moduleLibraryName"] = moduleLibraryName
extra["moduleId"] = moduleId
extra["moduleName"] = moduleName
extra["moduleAuthor"] = moduleAuthor
extra["moduleDescription"] = moduleDescription
extra["moduleVersion"] = moduleVersionFull
extra["moduleVersionCode"] = moduleVersionCodeFromProps
extra["moduleUpdateJson"] = moduleUpdateJson
extra["moduleLocaleFilters"] = moduleLocaleFilters

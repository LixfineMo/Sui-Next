/*
 * 从项目根目录 version.properties 读取软件与模块版本，供所有模块共用。
 * 用法：apply(from = "$rootDir/version.gradle.kts") 后读取 extra["appVersion"] 等。
 */
val suiNextVersionFile = listOf(
    rootProject.file("version.properties"),
    rootProject.file("../version.properties"),
    rootProject.file("../../version.properties"),
).firstOrNull { it.isFile }
    ?: throw GradleException("version.properties not found (looked in project root, parent, repo root)")

val suiNextVersionProps = java.util.Properties().apply {
    suiNextVersionFile.inputStream().use { load(it) }
}

fun suiNextRequiredVersion(key: String): String =
    (suiNextVersionProps.getProperty(key)
        ?: throw GradleException("Missing $key in version.properties")).trim()

extra["appVersion"] = suiNextRequiredVersion("app.version")
extra["appVersionCode"] = suiNextRequiredVersion("app.versionCode").toInt()
extra["moduleVersionFull"] = suiNextRequiredVersion("module.version")
extra["moduleVersionCode"] = suiNextRequiredVersion("module.versionCode").toInt()

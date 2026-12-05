pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven(url = "https://maven.aliyun.com/repository/gradle-plugin")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven(url = "https://maven.aliyun.com/repository/public")
        maven(url = "https://maven.aliyun.com/repository/google")
        google()
        // libsu 6.0.0 的 core/io/service 只发布在 JitPack。加 group 过滤后其他依赖不会绕行，
        // 因此不必放最后：避免国内网络下先挨个试探 google / central / 阿里云再超时。
        maven(url = "https://jitpack.io") {
            content { includeGroup("com.github.topjohnwu.libsu") }
        }
        mavenCentral()
    }
}

rootProject.name = "Sui-Next"
include(":app")

// 点 Run 时 AS 会按部署设备注入 -Pandroid.injected.build.abi，AGP 据此只把该 ABI 的
// native lib 打进 app APK（例如 libandroidx.graphics.path.so 只剩 x86）。管理器要通用。
// 两种来源要分别处理：
//   -P 形式进 startParameter.projectProperties，直接 remove；
//   ORG_GRADLE_PROJECT_* 环境变量不进 startParameter，remove 抓不到，
//   所以用最高优先级的 -P 写入四套全集覆盖它，AGP 取交集后仍是四套。
val fullAbiList = "armeabi-v7a,arm64-v8a,x86,x86_64"
val ideAbiProps = listOf("android.injected.build.abi", "android.injected.abi")
val cleanedProps = gradle.startParameter.projectProperties.toMutableMap()
val droppedAbiProps = ideAbiProps.filter { cleanedProps.remove(it) != null }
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
if (droppedAbiProps.isNotEmpty()) {
    println("[Sui-Next] IDE ABI -P injection ignored for universal APK: " +
        droppedAbiProps.joinToString(", "))
}
if (envAbiProps.isNotEmpty()) {
    println("[Sui-Next] IDE ABI env injection overridden to $fullAbiList: " +
        envAbiProps.joinToString(", "))
}

// module/ 保持独立 Gradle build，不能 includeBuild：manager 用 AGP 9.3.2，
// module（Sui 原工程）用 AGP 9.5.3，Gradle 在同一个 composite build 内禁止两个 AGP 版本
// （Using multiple versions of the Android Gradle Plugin [9.3.2, 9.5.3] across Gradle builds
// is not allowed）。两个工程各有独立 daemon / classpath，版本互不影响。
//
// 点 Run 的链路由根 build.gradle.kts 用 ProcessBuilder 调
// module/gradlew[.bat] syncModuleToManagerAssets 完成，由 merge*Assets 触发。
//
// IDE 里 module/settings.gradle.kts 的几十条红线，是「未链接的 Gradle 工程被当普通
// Kotlin 脚本解析」造成的假错，不影响构建。消法：右键 module/settings.gradle.kts →
// Link Gradle Project（注册为第二个独立工程，不是 composite build，不触发 AGP 检查），
// 或在 File → Settings → Build Tools → Gradle 里添加 manager/module。改完 Sync 一次。


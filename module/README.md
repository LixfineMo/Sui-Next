# Sui-Next 模块工程（附加 Gradle build）

这个目录是**独立的 Gradle build**，物理上位于仓库根 `manager/` 之下，但不在 manager 的
`settings.gradle.kts` 里 `include()`。自带 `settings.gradle.kts`、`gradlew`、`gradle/`、`buildSrc/`
和 version catalog，AGP 9.5.3 / NDK / CMake 与主工程（AGP 9.3.2）完全隔离。

上级目录就是仓库根，所以：

- manager assets = `../app/src/main/assets/`
- 从仓库根编译 = `../gradlew syncSuiNextModule`
- 从本目录编译 = `./gradlew syncModuleToManagerAssets`

基于 Sui（Zygisk 版）源码，module id 改为 `sui_next`，名称 `Sui-Next`，
版本号沿用 `module.gradle.kts` 的 `v13.5.4.3` 体系（apiVersionMajor 来自 `api/manifest.gradle.kts`）。

## 与上游的差异

1. `api/` 目录已本地化：Shizuku-API 的 `aidl / api / shared / provider / server-shared / rish`
   直接作为 Gradle subproject include。`settings.gradle.kts` 与 `module.gradle.kts` 默认解析 `api/`
   （可用 `-Papi.dir=<path>` 覆盖），**不再需要 `local.properties`，也不再依赖 git submodule**。
2. `gradle/libs.versions.toml` 补了 `hiddenapibypass`（demo 模块引用）。
3. 根 `build.gradle.kts` 追加 `syncModuleToManagerAssets` / `importModuleZip` / `verifyModuleAsset`。
4. `module/build.gradle.kts` 里 `zipRelease` 追加 `finalizedBy(copyModuleToManagerRelease)`，
   编译即写 `../app/src/main/assets/sui-next-module.zip`。
5. `module/src/main/java/rikka/sui/server/` 新增：
   - `SuiNextExtras.java`：扩展配置、全局服务配置、调用日志落盘（`/data/adb/sui/sui_next/`），
     binder 热路径用 write-through 内存缓存。
   - `ServerConstants.java`：新增 10014~10020 事务码与 `describeTransaction(int)`。
   - `SuiService.java`：`onTransact()` 前置处理扩展事务；`addUserService` 受 `allowUserService` 拦截；
     委托权限回调延时读 `permissionTimeout`；`setNextServiceConfig` 同步默认权限到 ConfigManager。

## 构建

环境：JDK 21、Gradle 9.9.2、AGP 9.5.3、compileSdk 37、NDK 30.0.16248370、CMake 3.31+。

```bash
# 推荐：从仓库根（manager/）调用
cd ..
./gradlew syncSuiNextModule

# 或者在本目录独立跑
./gradlew :module:assembleRelease       # out/Sui-v13.5.4.3_<commit>-release.zip
./gradlew syncModuleToManagerAssets     # 编译 + 复制到 ../app/src/main/assets/
./gradlew verifyModuleAsset
./gradlew importModuleZip -PmoduleZip=/abs/path/Sui-xxx-release.zip   # 外部编译的 zip
```

产物内容（`out/<buildType>/` 由 `prepareMagiskFilesRelease` 同步后打包）：

```
module.prop           customize.sh        verify.sh
util_functions.sh     service.sh          uninstall.sh
action.sh             sepolicy.rule       rish
sui.dex               sui.apk             post-install.example.sh
lib/<abi>/libsui.so   lib/<abi>/libmain.so  lib/<abi>/librish.so
lib/<abi>/libadbd_wrapper.so / libadbd_preload.so / libadbd_inject.so / libsepolicy_checker.so
META-INF/com/google/android/update-binary
```

`customize.sh` 按 `$ARCH` 抽取 `libsui.so` 到 `zygisk/<abi>.so`，把 `libmain.so` 改名为 `bin/sui`，
写 `zn_modules.txt`，并调用 `Sui Installer` 解析 SystemUI / Settings 包名。

## 扩展事务（Sui-Next）

| Code | 请求 | 响应 |
| --- | --- | --- |
| 10014 setAppExtra | `int uid, String json` | writeNoException |
| 10015 getAppExtra | `int uid` | String json |
| 10016 getCallLogs | — | String（`time|uid|api\n`） |
| 10017 clearCallLogs | `int uid` | writeNoException |
| 10018 clearAllExtras | — | writeNoException |
| 10019 setNextServiceConfig | `String json` | writeNoException；同时 `configManager.setDefaultPermissionFlags(...)` |
| 10020 getNextServiceConfig | — | String json |

所有扩展事务都走 `enforceManagerPermission`，非管理器 uid 抛 SecurityException。

`service_config.json` 键：
`defaultMode`（SuiConfig.FLAG_* 位）、`adbRoot`、`ksuNoEscape`、`legacyCompat`、
`userServiceTimeout`（秒）、`permissionTimeout`（秒）、`logLevel`（0/1/2）、
`restartOnChange`、`updateChannel`。

`uid_<uid>.json` 键：
`allowUserService`、`handoffTarget`、`logEnabled`、`note`。

## 已知边界

- `userServiceTimeout` 已持久化并提供 getter，`UserServiceManager` 目前没有空闲回收定时器。
- `handoffTarget` 只做配置双向同步与日志标记，未实现跨进程 Binder 转发。
- `restartOnChange` / `updateChannel` / `adbRoot` / `ksuNoEscape` / `legacyCompat` 由管理器侧消费或走原有 10013 全局设置事务。
- 原 Sui 的 `system (uid 1000)` 选项仍不存在于管理器 UI，`SuiConfig` 只有 ALLOWED / ALLOWED_SHELL / DENIED / HIDDEN。

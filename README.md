# Sui-Next 管理器（仓库根）

这个目录就是 git 仓库根。Zygisk 模块工程作为**附加 Gradle build** 放在同级的 `module/`，
随本仓库一起提交；它不是 `:module` subproject，不会参与本工程的 Gradle 配置。

## 环境

- AGP 9.3.2 / Kotlin 2.4.10 / Gradle 9.9.2 / JDK 21
- compileSdk 37 / minSdk 26
- miuix 0.9.3 + Compose BOM 2026.08.00 + libsu 6.0.0 + HiddenApiBypass 6.1
- 液态玻璃底栏取自 KernelSU 3.3.0：`FloatingBottomBar`、`liquid/*`、`DampedDragAnimation`、`InteractiveHighlight`
- 依赖仓库：`google()` / `mavenCentral()` / 阿里云镜像 / `https://jitpack.io`。
  libsu `6.0.0` 的三个 artifact（`core` / `io` / `service`）只发布在 JitPack，
  别把它当 Maven Central 依赖；JitPack 放最后，前面仓库命中的依赖不会绕行。
  首次解析超时用 `./gradlew --refresh-dependencies assembleDebug`。

```bash
./gradlew syncSuiNextModule      # 单独编译模块并同步到 assets
./gradlew verifySuiNextModuleAsset
./gradlew assembleDebug          # 已自动挂依赖：先编模块，再编 APK
./gradlew assembleDebug -PskipModuleBuild=true   # 纯 UI 调试，跳过模块编译
```

**点击 Android Studio 的 Run 就是完整链路**：`merge*Assets` 依赖 `syncSuiNextModule`，
后者用独立进程调 `module/gradlew[.bat] syncModuleToManagerAssets`（Windows 走 `cmd /c call`），
`:app:assembleDebug` 会先产出模块 zip，打包时 assets 里已经是真产物。
模块构建自带增量检查，源码没动时 `zipRelease` 直接 UP-TO-DATE。

**点 Run 与 ABI 注入**：AS 会按部署设备注入 `-Pandroid.injected.build.abi`（或
`ORG_GRADLE_PROJECT_*` 环境变量），AGP 据此只把该设备 ABI 的 native lib 打进 app APK——
所以以前点 Run 会看到 app 的 `lib/` 里 `libandroidx.graphics.path.so` 只有 x86。
两种来源分开处理：`-P` 形式进 `startParameter.projectProperties`，直接 remove；
`ORG_GRADLE_PROJECT_*` 不进 startParameter，remove 抓不到，改用最高优先级的 `-P`
写入四套全集覆盖（`armeabi-v7a,arm64-v8a,x86,x86_64`），AGP 取交集后仍是四套。
主、子两个 `settings.gradle.kts` 都这么做，`syncSuiNextModule` 另在启动子构建前
清理继承的环境变量。点 Run 产出的 app APK 与 assets 模块 zip 都是四套全量。
注意 app 的 `lib/` 只放 androidx 等自身 native lib，**模块 so 从不在 app 的 `lib/` 里**，
它们在 `assets/sui-next-module.zip` 内的 `lib/<abi>/`，别拿两者对比判断全 ABI 是否生效。

覆盖补丁后若 APK 仍是单 ABI，多半是旧产物没覆盖：`gradlew --stop` 后重新点 Run。
核对产物用 `cd module && gradlew verifyNativeAbis`（打印 zip 内四套各 7 个 so），
app APK 用 `unzip -l app/build/outputs/apk/debug/app-debug.apk | findstr "lib/"`
应能列出四个 ABI 目录。

模块侧 `zipRelease` 也会 `finalizedBy(copyModuleToManagerRelease)`，与
`syncModuleToManagerAssets` 都写 `app/src/main/assets/sui-next-module.zip`，幂等。

**为什么不用 composite build**：manager 的 AGP 是 `9.3.2`，module（Sui 原工程）是 `9.5.3`。
Gradle 禁止同一个 composite build 内出现两个 AGP 版本，一挂 `includeBuild("module")` 就会报
`Using multiple versions of the Android Gradle Plugin [9.3.2, 9.5.3] across Gradle builds
is not allowed`。两个工程作为独立 Gradle build 各有自己的 daemon / classpath，不受此限制。
想合并必须先把两边 AGP 对齐到同一版本（改 catalog 一行即可，但未经验证，不建议现在动）。

**改过任何 `settings.gradle.kts` 后必须 `File → Sync Project with Gradle Files`**，
否则 IDE 仍按旧模型解析。

### 复用 Android Studio 已装的工具链

模块工程在 `module/`，读不到父目录的 `local.properties`。`module/settings.gradle.kts` 会：

1. 从 `-Psdk.dir` / `ANDROID_HOME` / `ANDROID_SDK_ROOT` / `module/local.properties` /
   `../local.properties` 解析 SDK 路径，并同步写一份 `module/local.properties`（本机文件，已忽略）；
2. 扫描 `<sdk>/ndk/<version>`，优先用 gradle.properties 钉的 `30.0.16248370`，
   否则取已装的最高版本，写入 `sui.localNdkVersion` 覆盖 `android.ndkVersion`；
3. 扫描 `<sdk>/cmake/<version>`，取 ≥ 3.31 的最高版本（`CMakeLists.txt` 的
   `cmake_minimum_required(VERSION 3.31)`），写入 `sui.cmakeVersion` 作为 AGP 的精确版本。

因此本机装好 NDK + CMake 后不会再触发自动下载。显式指定优先于自动探测：

```bash
cd module
gradlew syncModuleToManagerAssets -Pandroid.ndkVersion=<ver> -Psui.cmakeVersion=<ver>
```

若本机没有 ≥ 3.31 的 CMake，用 SDK Manager 装一个，或让 AGP 下载 `3.31.0+`。
`buildSrc:jar: No valid plugin descriptors were found in META-INF/gradle-plugins` 是 Gradle
对不含插件描述符的 buildSrc 的提示，不影响构建，忽略即可。

## 全 ABI 产物

刷入包固定含 `armeabi-v7a / arm64-v8a / x86 / x86_64` 四套，每套 7 个 so。
`customize.sh` 按设备 `$ARCH` 只把对应的一到两套抽进 `zygisk/` 与 `bin/`，
装好后模块目录里只有本设备架构的 so 属正常现象；zip 本身必须四套齐全，
否则换架构设备刷入会直接失败。

```bash
cd module
gradlew verifyNativeAbis     # 打印 out/ 与 assets/ 里每个 ABI 的 so 清单
gradlew rebuildAllAbis       # 清 CMake/native 缓存，强制四套全量重编并刷新 assets
```

`syncModuleToManagerAssets` 复制前会校验 4×7 全齐，缺一项直接失败并提示
`cleanNativeAbis`。只改过 Java/Kotlin 时无需清缓存，正常 `syncSuiNextModule` 即可。

模块未同步时管理器仍可编译；安装页会拦截并提示，不写系统分区。
`app/src/main/assets/sui-next-module.zip` 是产物，已在 `.gitignore` 排除。

### IDE 里 `module/settings.gradle.kts` 的一片红线

那些 `Unresolved reference 'apache'`、`No parameter with name 'url' found`
（`maven(url = ...)`）、`Unresolved reference 'RepositoriesMode'`、
`'infix' modifier is required on 'fun version'`、`Unresolved reference 'resolutionStrategy' / 'force'`
全是 **Settings DSL 接收者缺失**造成的假错：IDE 把未链接的 Gradle 工程里的
`settings.gradle.kts` 当普通 Kotlin 脚本检查。命令行构建与点 Run 完全不受影响，
**别照着红线改脚本**，会把 Gradle DSL 改坏。

消法只有一条，且是一次性操作：

> 右键 `module/settings.gradle.kts` → **Link Gradle Project**
> （或 `File → Settings → Build Tools → Gradle` → 添加 `manager/module`）

这会把 `module/` 注册成**第二个独立的 Gradle 工程**，IDE 给它正确的 Kotlin DSL
classpath，红线随一次 Sync 消失。注意它和 `includeBuild` 不是一回事：
Link Gradle Project 是两个独立 build（各用各的 AGP，不会触发版本冲突），
`includeBuild` 是合成一个 composite build（会撞上面那个 AGP 报错）。
Android Studio 有时会自动弹出 "Gradle project found in this directory" 提示，点链接即可。

### 构建仍失败时先跑体检

```bash
gradlew.bat suiNextDoctor
```

会打印 JDK / Gradle / 复合构建状态 / SDK 路径 / platforms / build-tools / ndk / cmake /
`module/local.properties` / JitPack 仓库 / assets 产物 / 跳过开关。把整段输出贴出来即可定位，
不用再猜。

`buildSrc:jar: No valid plugin descriptors were found in META-INF/gradle-plugins` 是 Gradle
对不含插件描述符的 buildSrc 的提示，不影响构建，忽略即可。

依赖仓库里 `https://jitpack.io` 带 `includeGroup("com.github.topjohnwu.libsu")` 过滤并置于
`google()` 之后：libsu 6.0.0 的 `core`/`io`/`service` 只发布在 JitPack，Google Maven、
Maven Central、阿里云镜像的那几个 POM 地址本来就不存在，不用去查。

## 目录

```
app/src/main/java/rikka/suinext/
├── MainActivity.kt / App.kt
├── data/        模型、Store、BridgeClient、RootManager、AppListProvider、DeviceInfoProvider
└── ui/
    ├── RootScreen.kt / Navigation.kt
    ├── component/   底栏、液态玻璃、通用卡片、二级页框架
    ├── screen/      home / apps / logs / settings / module
    ├── theme/       miuix 主题与开关
    └── util/        Actions、BlurredBar
module/             ← 附加模块工程，详见 module/README.md
```

## 页面与接线

| 位置 | 内容 |
| --- | --- |
| 主页 | 生效卡（点击进模块安装页）、设备信息卡（Zygote注入 是/否、Root管理器、模拟注入状态、服务端版本）、快捷操作 |
| 授权 | 应用卡片、搜索、排序、系统应用过滤、批量默认权限；进入时按 uid 批量 `getFlagsForUid` |
| 应用详情 | 图标/名称/灰色包名、授权状态弹出菜单、允许 UserService、Binder 实时移交（弹出菜单选目标应用）、记录该应用调用、备注、启动应用、强制停止、复制包名、查看/清除记录 |
| 调用记录 | 按应用分组、接口/命令筛选、清空、导出；进入时合并服务端 `getCallLogs` 并按 `time/uid/detail` 去重 |
| 设置 | 外观 / 服务 / 关于 / 调试 + 七个二级页 |
| 模块安装 | 安装、导出模块、打开 Root 管理器、手动指定管理器包名/安装路径/安装命令、KSU Flash 风格日志 |

所有点击动作走 `ui/util/Actions.kt`：IO 线程执行 binder 事务 → 写本地调用记录 → 主线程 Toast 结果。
`showManagement`、`reloadShellConfig`、`forceStop`、`checkUpdate`、导入/导出配置、抓 logcat 都有真实反馈。

## 安全默认值

| 键 | 默认 | 理由 |
| --- | --- | --- |
| `allowUserService` | true | 基础能力 |
| `handoffTarget` | "" | 移交目标必须显式指定 |
| `logEnabled` | false | 日志留存 |
| `restartOnChange` | false | 会 force-stop 应用 |
| `defaultMode` | ASK(0) | 最小授权 |
| `adbRoot` / `ksuNoEscape` / `legacyCompat` | 0 / false / false | 提权与兼容入口 |
| `dynamicColor` | false | 视觉 |
| `blur` / `floatingBar` / `floatingBlur` | true | 视觉 |
| `manualPath` | false | 默认自动探测 Root 管理器 CLI |
| `logLevel` | 1（常规） | 0 静默 / 2 全量 |
| `permissionTimeout` / `userServiceTimeout` | 300 s | 与服务端原 5 min 一致 |
| `updateChannel` | 0（稳定版） | — |
| `mockActivation` | null（自动） | 读真实 `getVersion()` |

SharedPreferences `sui_next` 的键：
`color_mode / key_color / palette_style / dynamic_color / blur / floating_bar / floating_blur`、
`default_mode / adb_root / ksu_no_escape / legacy_compat / user_service_timeout / permission_timeout / log_level / restart_on_change / update_channel`、
`manual_path / manager_package / install_path / install_command`、
`app_configs / logs / mock_activation`。

配置导出/导入是完整 JSON（含调用记录与 Root 配置），走 SAF；导入后把每个应用配置重新下发服务端。
清除全部数据为两级确认弹窗，并调用 `clearAllExtras(10018)` 清模块侧 `/data/adb/sui/sui_next/`。

## 模块安装流程

1. `App.onCreate` 通过 libsu 预热 Root Shell，并回读服务端配置与调用日志。
2. 点生效卡 / 设置 → 模块安装 进入安装页。
3. `RootManager.install()`：读取 assets zip → 校验 `sui.dex` + `lib/<abi>/libsui.so` → 写 cacheDir →
   `Shell.getShell()` → 探测 `ksud / apd / magisk` CLI → 拼装 `module install <zip>`（或手动命令，
   `$ZIP` / `%ZIP%` 占位）→ `CallbackList` 实时回显 stdout/stderr → 校验 `module.prop`。
4. 参考 KSU `FlashScreenMiuix`：`SmallTopAppBar` 按状态切标题、等宽日志、自动滚到底、保存日志。
5. 「导出 Sui-Next 模块」用 SAF 导出同一个 zip，供 Root 管理器手动刷入。

## 桥接

`data/BridgeClient.kt` 通过 `activity` service 的 Sui bridge transaction 取 `IShizukuService`。

| 事务 | 用途 |
| --- | --- |
| 2 / 105 / 106 | getVersion / getFlagsForUid / updateFlagsForUid（标准 Shizuku-API） |
| 7 | newProcess → `am force-stop` |
| 10002 / 10003 / 10011 | showManagement / openApk 校验 / reloadShellConfig |
| 10006 / 10007 / 10008 / 10009 / 10013 | 批量默认权限、全局设置读写、token、update flags |
| 10014 / 10015 | set/getAppExtra |
| 10016 / 10017 / 10018 | get/clearCallLogs / clearAllExtras |
| 10019 / 10020 | set/getNextServiceConfig |

`Store.setService()` 同时下发原有 10013 位标志与 10019 JSON；
`App` 启动时 `syncServiceFromServer()` 只写本地、不回写服务端，避免同步回环。

## 边界

- 应用列表来自本地 `PackageManager`，未解析 `getApplications(10001)` 的 `ParcelableListSlice<AppInfo>`。
- `Binder 实时移交` 的目标已随 app extra 双向持久化到服务端，跨进程 Binder 转发本身未实现。
- `userServiceTimeout` 在服务端已持久化，但 UserServiceManager 暂无空闲回收定时器。
- 调用记录只覆盖经 `onTransact` 的事务，模块内部直接访问 ConfigManager 的操作不产生记录。

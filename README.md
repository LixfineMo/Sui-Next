# Sui-Next
>本项目基于[Sui](https://github.com/RikkaApps/Sui)进行二次开发，并附带管理器，并包含基本架构

！警告 ！当前正在开发，无法保证不会出现刷入模块导致卡开机，请备份数据，遇到问题立即提交反馈！

<details>

<summary>为什么“su”对应用开发不友好</summary>

“su”是一个以 root 身份运行的“shell”，它离 Android 本身太远了。

要解释这一点，我们需要谈谈系统 API 是如何工作的。例如，我们可以用 PackageManager#getInstalledApplications 来获取应用列表。这实际上是应用进程与系统服务进程之间的一次进程间通信（IPC）过程，只不过 Android 框架替我们完成了内部工作。Android 使用 Binder 来完成这类 IPC。Binder 允许服务端获知客户端的 uid 和 pid，这样系统服务就能检查该应用是否有权限执行该操作。

回到“su”，Android 系统提供了一些命令。在同一个例子中，要用“su”获取应用列表，我们只能使用 pm list。这太痛苦了。

基于文本，这意味着没有 Java 中 PackageInfo 那样的结构化数据。你必须自己解析输出的文本。
它慢得多，因为运行一条命令意味着至少会启动一个新进程。而且 pm list 内部使用的正是 PackageManager#getInstalledApplications。
可能性受限于命令能做什么。这些命令只覆盖了少量 Android API。

尽管可以通过 app_process 以 root 身份使用 Java API（有 libsu 和 librootjava 这样的库），但在应用进程与 root 进程之间传递 binder 是很痛苦的。如果你想让 root 进程作为守护进程运行，当应用进程重启时，它没有廉价的方式获取 root 进程的 binder。

事实上，对于 Magisk 和其他 root 方案来说，让“su”正常工作并不像一些人想的那么容易（让“su”本身工作，以及“su”与管理器应用之间的通信，背后都有大量不愉快的工作）。

</details>

---

### 关于本软件

本软件保留上游 Sui 的四部分架构——**Root 进程、SystemServer 注入、SystemUI 注入、Settings 注入**，并额外附带一个可安装的管理器 `Sui-Next`（包名 `rikka.suinext`）。上游 Sui 刻意「不安装管理器、不往 PATH 添加文件」，权限与模块状态只能靠快捷方式和弹窗；Sui-Next 把这些能力收进一个界面：查看模块是否生效、按应用授权、批量变更权限、配置服务参数、切换主题，并在模块界面检测到已安装管理器时进入管理器。

和上游一样，**Sui-Next 不是完整的 root 方案**：它需要 Magisk / KernelSU / APatch 提供 uid 0 与「可以做任何事」的 SELinux 上下文，也需要 Zygisk 把代码注入 system_server、SystemUI 与 Settings。Magisk 需手动开启 Zygisk；**KSU 默认不带 Zygisk**，必须自行安装 ZygiskNext / ReZygisk 等实现，否则模块刷入后不会生效，只有确认注入才会生成本地化的生效文案。

管理器与模块通过 `activity` service 上的 Sui bridge 通信，在标准 Shizuku-API（2 / 7 / 105 / 106 等）之外扩展了私有事务 10001~10027。

---

### 安装

**普通用户**

1. 安装 Release 附件 `Sui-Next vx.x.xx-release.apk`。
2. 打开管理器：点击首页**生效卡片**安装内置模块，或导出模块后自行安装（或下载附件内的.zip文件进行安装），写入前会校验 zip 内的 `sui.dex`、`sui.apk`、`module.prop`、`customize.sh` 以及四套 ABI 共 28 个 so，缺一即拒绝对系统分区写入。
3. **重启设备**：`customize.sh` 按设备架构把 `libsui.so` 抽成 `zygisk/<abi>.so`，`service.sh` 拉起 root server 与状态脚本。
4. 回到管理器：生效卡片显示模块版本与 API 即为成功。若显示 `需要更新管理器`，说明后端 API 大于管理器支持的版本，一般因为刷入高版本模块导致，需要重刷与本 APK 配套的模块或更新管理器。

顺序反过来也行：先刷模块、再装 APK；模块界面检测到管理器后会弹窗建议跳转回来。
模块 zip 同时存在于 `module/out/Sui-*.zip` 与管理器的 assets 里，两者是同一份产物。

<details>

<summary>从源码编译</summary>

```bat
cd /d <仓库>\manager
gradlew.bat --stop
gradlew.bat syncSuiNextModule
cd module
gradlew.bat verifyNativeAbis
cd ..
gradlew.bat assembleDebug
```

- `syncSuiNextModule` 先编模块并同步到 `app/src/main/assets/sui-next-module.zip`，`assembleDebug` 已挂在 `merge*Assets` 上，一条命令即可「先编模块、再编 APK」。
- 环境：JDK 21、SDK Platform 37、Build-Tools 36.0.0、NDK 30.x（自动探测复用本机已装版本）、CMake ≥ 3.31、Gradle 9.9.2。
- AS 点 Run 会按部署设备注入 ABI，产出的是单 ABI 部署包；**发布包一律用命令行**。`verifyNativeAbis` 应打印 `armeabi-v7a / arm64-v8a / x86 / x86_64` 各 7 个 so。
- 改过模块侧源码（`SuiService`、`sui.apk` 资源、脚本等）后必须重新 `syncModuleToManagerAssets` → 刷入 → 重启，只编 APK 不会更新手机里已注入的 dex。

</details>

---

### 使用方式

**进入管理器**：

>桌面图标（可隐藏）、系统设置 → 系统 → Sui-Next、KSU Action 按钮、拨号键 `*#*#784784#*#*`。
> 
>设置页「隐藏桌面图标」默认关闭，开启时会弹窗提醒备用入口；其中系统设置入口依赖 Settings 注入，KSU 未开 Zygisk 时不会出现
> 
>而拨号键由管理器自身静态接收、不依赖模块，是隐藏图标后最稳的一条。
> 
>若图标已隐藏又打不开，用 `adb shell am start -n rikka.suinext/.MainActivity` 进去关掉开关。

**首页**：生效卡片显示「版本-API」与状态；未生效时不显示模块版本、隐藏底栏并禁止修改权限。信息卡分两行——模块版本（未生效 `-`）与管理器版本（跟随 `version.properties` 的 `app.version`），另有后端 UID、Zygote 注入状态等信息。

**授权**：应用请求权限时由 SystemUI 弹出确认框，四个动作：

| 动作 | 行为 |
| --- | --- |
| 拉黑 | 持久拒绝，不再询问 |
| 拒绝 | 仅本次拒绝，不写持久配置 |
| 选择始终方式 | 滑出 `Root（UID 0）` / `Shell（UID 2000）`，Shell 被强调 |
| 仅允许本次操作（选择） | 同样二选一，但只放行当前 pid |

授权页分成「已授权」「未授权」两个板块，授权过的排在最前；右上角「批量应用授权」进入多选模式，可把勾选的应用批量设为**始终（Root）/ 始终（Shell）/ 询问 / 默认 / 拒绝且不再询问 / 隐藏**。应用详情里还能开关 UserService、指定 **Binder 移交**目标（指定后目标直接接管 Binder，不再走自身权限判断）、查看调用记录。

**设置**：服务板块提供生效状态覆盖（自动 / 强制已生效 / 强制未生效，用于调试）、默认权限、超时、日志级别、权限变更后重启应用、更新通道、隐藏桌面图标；主题板块提供动态取色、关闭后的手动色板与调色风格、深浅色（含纯黑 OLED）、悬浮底栏与液态玻璃（只有开启悬浮底栏才出现，两项默认关闭以省性能）；关于页提供检查更新、调试菜单、调用日志导出与 logcat 收集。

---

### 不同特性

以下为与上游 [RikkaApps/Sui](https://github.com/RikkaApps/Sui) 的主要差异；未列出的部分（不改 PATH、不提供 `su`、`rish` 需手动放置、依赖 Magisk + Zygisk 等）与上游一致。

| | Sui（上游） | Sui-Next |
| --- | --- | --- |
| 管理器 | 不安装管理器 | 附带 `rikka.suinext`，可隐藏桌面图标 |
| 入口 | 桌面快捷方式 | 桌面图标 / 系统设置 → 系统 → Sui-Next / KSU WebUI·Action / 拨号键 `*#*#784784#*#*` |
| 权限模型 | 允许 / 拒绝 / 一次性 | 增加 Shell（UID 2000）身份、拉黑、隐藏、批量六档变更 |
| Binder 移交 | 仅 root↔shell 两个 server 内部迁移 | 可指定目标应用，目标直接接管 Binder，不再判定自身权限 |
| 状态展示 | 无统一状态页 | 生效卡片 + 模块/管理器版本与 API + 后端身份探测 + Zygote 注入检测 |
| 后端不匹配(高于） | — | 提示「无法管理：API 后端不匹配」并禁用权限修改 |
| 模块简介 | 构建期固定描述 | 按系统语言本地化（简中 / 繁中 / 日 / 英） |
| 服务配置 | 全局设置 | 持久化到模块侧，跨 root / shell 双进程按文件 mtime 同步；含 UserService、超时、日志级别、重启开关 |
| 生效状态覆盖 | — | 服务页可强制已生效 / 未生效，真的切断或放行 binder 调用，不只是改界面 |
| 模块安装 | 下载 zip 后手动刷 | 首页生效卡片一键安装 |
| 主题 | 跟随系统 | 可设置 |
| 私有事务 | 10001~10013 | 追加 10014~10027：app extra、调用记录、权限快照、权限写入、移交刷新、服务端 UID、Zygote 状态、后端身份 |

# 模块资源目录

`sui-next-module.zip` 由仓库内的附加模块工程 `module/` 编译生成，不要手工放占位包。

从仓库根（本 `manager/` 目录）执行：

```
./gradlew syncSuiNextModule
```

它会调用 `module/gradlew syncModuleToManagerAssets`：编译 release 模块 zip
（`module/out/Sui-*release.zip`），再复制成
`app/src/main/assets/sui-next-module.zip`。

等价地，也可以直接进模块工程：

```
cd module
./gradlew syncModuleToManagerAssets
./gradlew importModuleZip -PmoduleZip=/绝对路径/Sui-xxx-release.zip
./gradlew verifyModuleAsset
```

检查当前资源：

```
./gradlew verifySuiNextModuleAsset
```

没有该文件时管理器仍可编译，安装页会明确提示尚未同步已编译模块，
并校验 zip 内含 `sui.dex` 与 `lib/<abi>/libsui.so`，不会往系统里写入不完整的内容。

> 该 zip 是编译产物，已在仓库根 `.gitignore` 排除，不要提交二进制。

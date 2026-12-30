# Peanuts Native 简体中文汉化（0.2.3-zh.4）

本仓库是 [igawa6/peanuts-native](https://github.com/igawa6/peanuts-native) `v0.2.3-1`（commit `cd676cc6d68d`）的简体中文汉化源码。
许可证沿用上游 **GPL-3.0**（见根目录 `LICENSE` / `NOTICE`，著作权归上游作者所有）。

> 本仓库不包含 APK、构建环境、游戏数据、固件或密钥。安装包需自行按下方说明构建。

## 内容

- 仓库根目录：完整的 0.2.3-1 源码树（约 9,235 个文件），不含构建产物；其中 **398 个文件**带汉化改动
  （`app/src/**` 与 `peanuts-docs/reference/advanced_settings.tsv`）。
- `zh-CN/patch/peanuts-native-zh-CN.patch`：相对 `v0.2.3-1` 的完整差异补丁（3,104,167 B）。
- `zh-CN/tools/`：

| 文件 | 说明 |
|---|---|
| `dict_final.tsv` | 汉化词典（10,034 条，`原文<TAB>译文`） |
| `patch_java.py` | 按词典替换 Java 字符串字面量（11,399 处 / 435 文件） |
| `patch_xml.py` | `strings.xml` 16 条、`AndroidManifest.xml` 14 个 Activity 标题 |
| `localize_advanced.py` | 高级设置 `advanced_settings.tsv` 面向玩家的 54 行（friendly / advanced） |
| `localize_fixups.py` | 语序、拼接句、主题资源名、HTTP 请求头、索引越界等修正 |
| `localize_audit.py` | 审计 APK：列出 dex 中仍未翻译的候选字符串 |
| `replay_localization.py` | 依次重放以上 4 个改写脚本 |
| `apply_dict.py` / `merge_dict.py` / `check_batches.py` / `make_todo.py` / `scan2.py` | 维护词典与翻译批次 |
| `batches/` | 0.2.3 新增文案的逐批译文（`t00`–`t06`） |

- 版本标识：`0.2.3-zh.4`（versionCode `200304`），应用名「花生壳」，包名不变 `dev.nxnative.android.peanuts`，
  arm64-v8a，minSdk 31，targetSdk 35。

## 汉化范围与关键修复

- Java 字面量 11,399 处 / 435 文件、词典 10,034 条、`strings.xml` 16 条、Manifest 14 个标题、
  高级设置 54 处；应用名未固定为英文（`-PnxLabel=花生壳` 传入）。
- **`LogDigest` / `Errors` 崩溃（0.2.0-zh.2）**：`java.vendor` 返回值 `"The Android Project"` 不能翻译；
  已从词典移除，并回退 `[tag]` 日志前缀、`Pattern.compile` 正则、类名比较等 185 条技术串。
- **主题色全部失效（0.2.0-zh.6）**：`Themes.style()` 需要把资源名（如 `Light`、`PeanutsColors` 风格键）
  原样传给 `getIdentifier`，被翻译后所有主题落空 → fixups 固定回英文资源名，`"浅色"` → `"Light"`。
- **`Library` 构建标签崩溃（0.2.3-zh.2）**：`setSpan(…, 9, s.length(), …)` 的起点 9 是英文 `"Building "` 的长度，
  中文「构建中 」只有 4 个字符 → 改用 `buildPref.length()` 动态计算；并且上游把颜色资源 `bn_banana` 改名为
  `pn_primary` 后正则曾失配，已改为匹配任意 `R.color.\w+`。
- **HTTP 头名**：词典曾把 `Accept` / `Range` 译成「接受」「范围」，会影响更新下载 → fixups 在
  `setRequestProperty` 调用处还原为英文（DriverFetch、ReleaseImages、Updater、Catalog、NextendoApi、
  DriverActivity、HttpWeb）。
- **`UnsatisfiedLinkError: PackNative.init0`（0.2.3-zh.3）**：0.2.3 包名迁到 `dev.peanuts.app`，旧的 stage
  `libnxpack.so` 仍导出 `Java_dev_nxnative_android_PackNative_*`，Gradle 不校验该库 → 必须用当前源码重新编译
  `libnxpack.so`、`dm_pack_cli`、`nxpack_worker`、`_nxaes`、`_nxyaz0` 后重新打包。
- 其他：拼接句式改为中文语序（`已开启 3/10 金手指`、`已游玩 17 分钟`、`上次 …`、`已添加固件，来自 …`、` MB 来自 …`），
  游戏页「模组与作弊」等。

## 重放 / 升级到新上游

汉化源文件已包含在本仓库中，直接构建即可。若改了词典或升级上游，可重放：

```bash
python zh-CN/tools/replay_localization.py
```

从新上游合并时先还原对应文件再重放：

```bash
git checkout <upstream-tag> -- app/src peanuts-docs/reference/advanced_settings.tsv
python zh-CN/tools/replay_localization.py
```

也可以直接给纯净的上游源码打补丁：

```bash
git apply zh-CN/patch/peanuts-native-zh-CN.patch
```

注意：`localize_fixups.py` 依赖上游具体代码片段（正则匹配），上游改动后若匹配失败不会写回，升级后需检查
运行日志里的 fixups 计数并真机回归测试。

## 构建

依赖：JDK 21、Android SDK platform 36 / build-tools 36.0.0 / CMake 3.22.1 / NDK 28.2.13676358、Python 3.14
（Gradle 构建阶段会调用 python3；Windows 上可把 Python 目录放进 PATH）。完整步骤见上游 `app/README.md`。

1. 原生打包 stage：按上游 `packer/android/build.sh` 与 `engine/peanuts/pack_worker/build.sh`
   （以及 `engine/peanuts/` 下其它原生组件、xlate、SPIRV-Tools 等）从**当前版本源码**构建 stage。
   注意 0.2.3 包名变化后旧的 `libnxpack.so` 符号不匹配，务必重建 `libnxpack.so`、`dm_pack_cli`、
   `nxpack_worker`、`_nxaes`、`_nxyaz0`。
2. 构建 APK（在 `app/` 目录）：

```bash
./gradlew --no-daemon --console=plain apk \
  -PnxPackStage=<stage 目录>/stage \
  -PnxApp=peanuts -PnxKits=bundled \
  -PnxVersion=0.2.3-zh.4 -PnxVersionCode=200304 -PnxLabel=花生壳
```

产物在 `app/out/nxnative-android-peanuts.apk`（未签名/调试签名按上游默认配置）。`-PnxKits=remote`
生成约 38 MB 的精简版（首次构建某游戏时联网下载构建套件）；`bundled` 约 135 MB，完全离线。

## 免责声明

本项目仅供学习与研究使用，请自备合法取得的游戏、固件与密钥；仓库不包含也不分发任何任天堂游戏数据。
请遵守当地法律，勿用于商业或侵权用途。若上游作者有异议，请联系删除。

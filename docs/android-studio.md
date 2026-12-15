# Android Studio Run 排查与操作说明

本说明针对“Android Studio 点 Run 后模拟器无法打开 OvOLife”的已复现问题。结论来自 2026-12-15 的 Android Studio 日志和同机手动复测；证据见 `docs/adb-evidence/round3-android-studio-run-failure.txt`、`round3-run-manual.txt`、`round3-installDebug.log`。

## 已确认的根因

不是应用启动崩溃，也不是包名/签名/ABI/minSdk 不匹配：

- 日志中已有 `com.ovolife` 是 **非 debuggable** 的旧 `dist` test APK，Android Studio 出现 `run-as: package not debuggable: com.ovolife`。
- 安装期间模拟器 `emulator-5554` 变为 `offline`；重启后 Android Studio 的 optimistic/delta 安装失败（InstallerChannel、DUM/DUMP_FAILED、`su` 不可用），回退标准安装后最终报 `SHELL_UNRESPONSIVE ... timed out`。
- 手动检查：设备在线、API 37、x86_64、`/data` 可用 7.7G；当前 debug APK `debuggable=true`，`minSdk=31`、`targetSdk=37`、无 native lib；`adb install -r -t` 成功，`:app:installDebug` 成功，`am start -W` 成功，logcat 无 FATAL。详见 `round3-run-manual.txt`。

因此修复重点是 **部署目标/旧包/AVD 状态**，本轮没有修改应用包名、没有删除功能，也没有改用户全局 IDE 设置。

## 每次 Run 前的检查

1. 在 Android Studio 打开正确工程：`D:\project\sztu-life\OvOLife`（不要打开根历史工程）。
2. 只保留一个目标设备，避免多设备未选 serial：

   ```powershell
   adb devices -l
   ```

   期望：`emulator-5554 device ... sdk_gphone64_x86_64 ...`
3. 确认模拟器已完全启动，不要点 Run 后立刻重复点：

   ```powershell
   adb shell getprop sys.boot_completed
   ```

   期望输出 `1`。同时确认 API 至少为 minSdk 31：

   ```powershell
   adb shell getprop ro.build.version.sdk
   ```

4. 确认 `/data` 有足够空间（本项目 debug APK 约 25 MB）：

   ```powershell
   adb shell df -h /data
   ```

5. 若模拟器里曾装过旧的 `dist/OvOLife-0.11.5-test.apk`（它是 **非 debuggable** 的），先卸载旧包，避免 Android Studio 的 run-as/optimistic 部署受到干扰：

   ```powershell
   adb uninstall com.ovolife
   ```

   注意：这会清除模拟器中的 App 数据。若需要保留真实账号会话，先确认不需要再卸载。

6. 先手动安装当前 debug APK 并启动，确认不是代码/APK 问题：

   ```powershell
   adb install -r -t "D:\project\sztu-life\OvOLife\app\build\outputs\apk\debug\OvOLife_v0.11.5_203-debug.apk"
   adb shell am start -W -n com.ovolife/com.ovolife.app.ui.MainActivity
   adb shell run-as com.ovolife id
   ```

   最后一条应成功返回 uid；若返回 `package not debuggable`，说明当前安装的是旧的非 debug 包，需要卸载后重新安装当前 debug APK。

## Android Studio Run 配置

- 模块：`app`（工程内名称 `OvOLife.app`），变体：`debug`，启动 Activity：`com.ovolife.app.ui.MainActivity`。
- 目标设备：只选一个运行中的 `Medium_Phone_API_37.0`（当前 serial `emulator-5554`）；不要同时选物理设备/多个模拟器。
- 在 Run Configuration → General（不同 Android Studio 版本文案略有差异）中，若提供 **“Always install with package manager”**（或等价的“禁用 optimize/incremental deployment”）选项，建议开启后再 Run。它对应关闭 optimistic/delta 安装、直接走 package manager，可绕过日志中出现的 InstallerChannel/DUMP_FAILED 路径。
- 若 Run 输出中出现 `SHELL_UNRESPONSIVE`、`device offline`、InstallerChannel 读取失败：不要连续重试；先确认模拟器进程在线，按下面“卡住时”的顺序恢复。

## 卡住时的恢复顺序（不删除 AVD）

1. 检查设备状态：

   ```powershell
   adb devices -l
   adb shell getprop sys.boot_completed
   ```

2. 在 Android Studio 的 Device Manager 中对目标模拟器执行 **Cold Boot Now**。不要先 Wipe Data；Wipe Data 会清空 AVD 数据。
3. 若设备无响应，关闭该模拟器窗口后，从命令行用 cold boot 启动同一个 AVD（若 AVD 正在运行请先正常退出）：

   ```powershell
   "C:\Users\TigGrak\AppData\Local\Android\Sdk\emulator\emulator.exe" -avd Medium_Phone_API_37.0 -no-snapshot-load
   ```

   等 `adb shell getprop sys.boot_completed` 为 `1` 后再 Run。
4. 如果 AVD 镜像本身仍不稳定，可在 Device Manager 新建 API 31+（推荐 API 37）x86_64 AVD；这是新建，不要删除现有 AVD，也不需要改物理设备。
5. 作为 IDE Run 的等价验证，直接运行：

   ```powershell
   & "D:\project\sztu-life\.tools\gradle-9.7.1\bin\gradle.bat" :app:installDebug --offline
   adb shell am start -W -n com.ovolife/com.ovolife.app.ui.MainActivity
   ```

   本机已验证该路径成功（`round3-installDebug.log`、`round3-run-manual.txt`）。

## 常见安装错误对照

| 错误 | 处理 |
| --- | --- |
| `INSTALL_FAILED_INSUFFICIENT_STORAGE` | 清理模拟器空间或增大数据分区；确认 `df -h /data`；不要用物理设备替代 |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | 旧包签名不同；先 `adb uninstall com.ovolife` 再安装 debug（会清数据） |
| `INSTALL_FAILED_NO_MATCHING_ABIS` | 本 APK 无 native lib，通常不是本包问题；检查所选模拟器是否 x86_64 且 AVD 正常 |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | 确认安装的是当前 versionCode 203 的 debug APK |
| `INSTALL_PARSE_FAILED` | 确认 APK 完整、使用 `assembleDebug` 产物，不要安装 unsigned release |
| `device offline` / `SHELL_UNRESPONSIVE` | 按上方 cold boot 流程恢复；检查 Android Studio 是否在 optimistic install；不要连续点 Run |
| `run-as: package not debuggable` | 当前装的不是 debug APK；卸载旧的非 debug test 包，安装当前 debug APK |

## 已验证的结果

- `docs/adb-evidence/round3-run-manual.txt`：`run-as` 成功、debug APK `debuggable=true`、`am start -W` 成功、topResumedActivity 为 `MainActivity`、logcat 扫描无 FATAL。
- `docs/adb-evidence/round3-installDebug.log`：`:app:installDebug` 成功安装到 `Medium_Phone_API_37.0`。
- 当前 debug 包保留主线 `com.ovolife`，没有修改包名或删除任何功能；正式发布仍使用 D3 的外部签名配置，release 仍为 unsigned。

> 注意：`docs/adb-evidence/round3-android-studio-run-failure.txt` 是脱敏摘录；原始 Android Studio 日志不提交（可能含环境信息/ADB 公钥）。

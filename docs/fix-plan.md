# OvOLife 修复计划

> 活动目标：G1–G6。主线：`OvOLife/`（唯一发布线）；`ksu-app/` 与根工程标记为历史/归档。  
> 本文只记录计划与验收标准；逐条状态见 `docs/hard-checklist.md`，验证命令见 `docs/verification.md`。
>
> **第二轮（T1–T8，2026-12-14）**：上一轮 G1–G6 已交付（commit `c70da14`）。本轮按用户最终决策执行 D1–D10，旧计划中的默认取舍（如 D4 曾计划移除电池优化权限、D7 暂保留 Home/Permission）已被用户决策取代。逐任务提交 hash 见 `docs/progress.md`，验证见 `docs/verification.md`。
>
> - T1 删除 Home/Permission 与死路由/死测试；T2 权限清理与电池优化入口；T3 精确闹钟引导/降级/权限变化重排；T4 删除泄露 Cookie 与仓库卫生；T5 唯一主线与文档；T6 真实账号手工验收；T7 下一学期校历保持 blocked 并校验手动学期入口；T8 全量回归与门禁。
> - D1/D2 resolved；D3 deferred（release unsigned）；D4/D5/D6/D7/D8 resolved；D9 blocked（下一学期校历未发布）；D10 在 T6 真实账号验收中处理。

## G0 基线与门禁

- 基线：全量单测 `50 tests, 4 failed`（仅 `PublishedTranslationsTest` 的 zh-rTW/zh-rHK 失败）。
- 门禁命令（在 `OvOLife/` 下执行，使用本地 Gradle 9.7.1 + Android Studio JBR 25 + `--offline`）：
  - `:app:testDebugUnitTest`
  - `:app:lintDebug`
  - `:app:assembleDebug`
- 说明：`assembleRelease` 需要正式签名；无正式证书时仅验证 debug/unsigned 构建，并在 `decisions.md` 记录，不伪造正式签名。

## G1 数据安全与核心正确性

**子任务**
1. 考试数据在后台同步、手动导入、自动刷新、超时路径中保留。
2. 修复手动网页导入解析器（按真实教务单元格格式解析）。
3. 修复校园码刷新不更新（`produceState` 状态）。
4. 退出校园卡登录时清理会话、Cookie、自动刷新、内存凭证。
5. 后台同步后前台 UI 同步刷新；`TimetableStore` 单例化/监听存储变化。
6. 修复 `revision` 恒为 1。

**涉及文件**：`timetable/data/TimetableStore.kt`、`timetable/importer/*`、`sync/TimetableSyncWorker.kt`、`campuscard/*`、`settings/FeatureSettingsSection.kt`。

**依赖**：G4 的会话/HTTP 数据层（同步抓取迁移）。

**验收标准**：新增单测覆盖考试合并、解析、revision、存储监听；校园码/退出登录通过编译、lint、构建与手工步骤记录；全量单测、lint、assembleDebug 通过。

**测试命令**：`gradle :app:testDebugUnitTest --tests '*Timetable*'`，再跑全量门禁。

**风险与回滚**：解析器/合并逻辑改动回滚到旧 parser 会重新引入数据丢失，回滚时需同时恢复数据备份路径；所有改动按文件小步提交，可用 git revert。

## G2 核心可用性

**子任务**
1. 提醒跨日调度（AlarmManager 精确提醒 + 每日补排 + 开机重排），并在 Worker 复核课程有效性。
2. 修复设置页登录入口第二次点击失效（事件 trigger 语义）。
3. 通知权限：两套 UI 均在授权后才写入开启，并处理拒绝。
4. 清除课表：取消提醒、清除/隔离自动同步，避免静默回灌。

**涉及文件**：`notification/*`、`sync/TimetableSyncScheduler.kt`、`settings/FeatureSettingsSection.kt`、`ui/MainActivity.kt`、`timetable/ui/TimetablePage.kt`、`campuscard/CampusCardPage.kt`、`AndroidManifest.xml`。

**依赖**：G1 的存储副作用统一。

**验收标准**：新增纯逻辑测试（未来 N 天提醒时间、跨日、单双周、已过时间跳过）；全量门禁通过。

**测试命令**：`gradle :app:testDebugUnitTest --tests '*Reminder*'` + 全量门禁。

**风险与回滚**：AlarmManager 权限在部分 ROM 上受限，需有降级路径（无精确权限时使用非精确闹钟并在 UI 提示）；回滚到 WorkManager 实现时保留旧文件 git 历史。

## G3 更新与下载安全

**子任务**
1. 删除 debug 自动下载旧 APK。
2. 下载 APK 完整性校验（长度、SHA-256、包名、versionCode、签名证书）。
3. 安装通过通知 PendingIntent → 可见 Activity，禁止 Service 后台 startActivity。
4. 修复重复下载/并发写、截断、后台线程 Toast、安装权限循环、死 Receiver。
5. 更新检查：成功后再置 done、版本预发布比较、并发/频道竞态。

**涉及文件**：`ui/util/Downloader.kt`、`UpdateDownloader.kt`、`UpdateDownloadService.kt`、`ui/MainActivity.kt`、`AndroidManifest.xml`、新增 `UpdateInstallActivity.kt`、`ApkVerifier.kt`。

**依赖**：无。

**验收标准**：新增版本比较/摘要解析/APK 校验纯逻辑测试；全量门禁通过；debug 构建无自动下载。

**测试命令**：`gradle :app:testDebugUnitTest --tests '*Update*' --tests '*Version*'` + 全量门禁。

**风险与回滚**：若 GitHub asset 不提供 digest，需签名校验兜底；回滚安装 Activity 会导致安装流程不可用，保留旧通知策略作为开关。

## G4 WebView 分层重构

**子任务**
1. 新增/改造可见 WebView 登录页（JWXT SSO、校园卡验证码/2FA）。
2. Cookie 按服务隔离并加密持久化。
3. 后台课表/考试抓取改 OkHttp + 会话 Cookie，移除隐藏 WebView 后台抓取（`HeadlessTimetableFetcher`）。
4. 校园卡刷新改 HTTP；解析失败降级到可见 WebView/手动导入。
5. 处理取消/销毁/`onRenderProcessGone`/初始化失败；禁止全局 `removeAllCookies`/`deleteAllData`。

**涉及文件**：新增 `session/*`、`net/*`、`login/WebLoginActivity.kt`；修改 `timetable/importer/WebImportActivity.kt`、`timetable/ui/*`、`campuscard/*`、`sync/*`、`AndroidManifest.xml`、`ui/MainActivity.kt`；删除/停用 `AutoImportRunner.kt`、`TimetableLoginDialog.kt`、`HeadlessTimetableFetcher.kt`、`CampusCardSession.kt` 的隐藏 WebView 逻辑。

**依赖**：单测可覆盖 OkHttp 客户端解析与 Cookie 序列化；真实学校服务需真机验收（记录为手工验收/blocks）。

**验收标准**：无隐藏 WebView 定时任务；Cookie 按域隔离；WebView 生命周期处理编译通过；单测覆盖 URL 白名单、Cookie 解析、HTML 提取；全量门禁通过。

**测试命令**：`gradle :app:testDebugUnitTest --tests '*Web*' --tests '*Cookie*' --tests '*Http*'` + 全量门禁。

**风险与回滚**：学校页面结构改版会导致 HTTP 解析失败，降级到可见 `WebImportActivity`；会话机制迁移期间旧账号密码不再用于后台登录，需在 UI 提示重新登录。

## G5 工程与合规

**子任务**
1. 唯一主线：OvOLife；ksu-app 标记归档并改独立 applicationId/namespace 以避免覆盖（见 decisions.md）。
2. 补根 LICENSE、OvOLife/ksu-app `THIRD_PARTY_NOTICES.md`。
3. 签名流程说明与 Gradle release 配置（无正式证书时不使用 debug 签名）。
4. 更新核心 README、ksu-app README、ovolife-pages README、dist/SHA256SUMS。

**涉及文件**：`README.md`、`OvOLife/README.md`、`ksu-app/README.md`、`ovolife-pages/README.md`、`THIRD_PARTY_NOTICES.md`、`LICENSE`、`OvOLife/app/build.gradle.kts`、`ksu-app/app/build.gradle.kts`、`dist/SHA256SUMS.txt`、新增 `docs/signing.md`、`.github/workflows/ci.yml`（OvOLife）。

**依赖**：用户决策（主线/签名/权限）；默认方案见 decisions.md，不阻塞其他任务。

**验收标准**：文档与构建文件一致；`assembleDebug` 通过；无 debug 签名 release 产物；SHA256SUMS 与现存 APK 一致；LICENSE/声明存在。

**测试命令**：`powershell Get-FileHash` 校验 dist；`gradle :app:assembleDebug`。

**风险与回滚**：修改 ksu-app applicationId 会使旧 ksu-app 无法覆盖安装（预期）；生产签名缺失属于 blocked 决策，不影响 debug 验证。

## G6 优化与清理

**子任务**
1. 存储单例化（`TimetableStore`/`FeaturePreferencesStore`），统一副作用。
2. 统一导入解析与 Diff（周次/教师/考试）。
3. 本地化：移除硬编码中文，补齐 zh-TW/zh-HK 资源并通过翻译测试。
4. 清理死代码/未用资源/未用依赖；测试补齐（解析器、`TimetableDiff`、提醒、版本比较、会话 Cookie、HTML 提取）。
5. CI 工作流；UI 性能（单一时钟 ticker、课程预分组、减少重复过滤）。

**涉及文件**：`settings/FeatureSettingsSection.kt`、`timetable/ui/*`、`ui/*`、`res/values*/*.xml`、`app/build.gradle.kts`、`gradle/libs.versions.toml`、`app/src/test/**`、`.github/workflows/ci.yml`。

**依赖**：G1–G4 的接口稳定。

**验收标准**：全量 `testDebugUnitTest` 通过；lint 失败数为 0（或为未改动范围基线）；`assembleDebug` 通过；CI 文件可读；本地化测试通过。

**测试命令**：`gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`（分项记录）。

**风险与回滚**：UI 性能改动可能影响课表视觉；保留旧布局函数历史，按文件回滚，手工截图验收。

## ADB/模拟器验证计划

- 设备：`emulator-5554`，Android 15/API 37，x86_64，型号 `sdk_gphone64_x86_64`；只操作 `emulator-*`，禁止物理设备。
- 通用命令（每条证据记录时间、serial、API、APK version/commit、命令、关键输出）：
  - 安装：`adb install -r app/build/outputs/apk/debug/<apk>`
  - 清数据：`adb shell pm clear com.ovolife`
  - 启动：`adb shell am start -W -n com.ovolife/com.ovolife.app.ui.MainActivity`
  - 权限：`adb shell pm grant/revoke com.ovolife android.permission.POST_NOTIFICATIONS`
  - 后台/杀进程：`adb shell input keyevent HOME`、`adb shell am kill com.ovolife`、`adb shell am force-stop com.ovolife`
  - Doze：`adb shell dumpsys deviceidle force-idle` / `unforce`
  - 闹钟/任务：`adb shell dumpsys alarm`、`adb shell dumpsys jobscheduler`
  - 通知：`adb shell dumpsys notification`
  - Widget：`adb shell dumpsys appwidget`
  - 旋转/锁屏：`adb shell settings put system user_rotation 1`; `adb shell input keyevent 26/82`
  - 日志/截图：`adb logcat -d -v threadtime`；`adb exec-out screencap -p > docs/adb-evidence/<ID>.png`
  - UI：`adb shell uiautomator dump`、`adb shell input tap/swipe/text`
  - 仪器测试：`gradle :app:connectedDebugAndroidTest`

**G1**：安装 debug、清数据、导入/造数据路径（或直接验证本地持久化逻辑须用可构造数据）→ 保存考试/课表 → 杀进程重开 → 核对课表与考试仍在；校园码刷新（需真实登录账号，标记 blocked 需账号，但 UI 状态修复用单测/模拟器空态验证）；退出登录 → 重启/再登录 → 核对本地会话被清；后台同步后回 UI 核对刷新（可用假数据/调试入口，无学校账号时标记 blocked 并说明）；revision 通过导入两次观察周次切换。
**G2**：设置入口连续点击两次（uiautomator 定位）→ 第二次仍弹登录/切换；通知权限拒绝后开关状态、通知不弹；`dumpsys alarm` 验证未来 14 天闹钟；清课后 `dumpsys alarm` 无 class reminder；后台/Doze 后模拟闹钟验证。
**G3**：安装 debug 无自动下载（logcat/dumpsys 检查）；更新下载安全无法连真实 GitHub APK 时用测试 URL/本地服务验证完整性校验分支（脚本或 toast/log），正式安装流程需真实网络/证书，标记 blocked 的部分说明；验证无后台 startActivity。
**G4**：清数据启动 → 点登录 → 可见 WebView 页面显示（截图）；返回/旋转/杀进程不再泄漏隐藏 WebView（logcat）；模拟器可访问真实教务/校园卡仅到登录页，真实登录/验证码/2FA 标记 blocked；检查无 `removeAllCookies`/`deleteAllData` 调用（grep）+ 会话存储文件；`onRenderProcessGone` 通过代码检查/模拟崩溃不可强制，标记 partial。
**G5**：`aapt2 dump badging` 检查 applicationId/version；`assembleDebug`；文件存在性（LICENSE/THIRD_PARTY_NOTICES/signing.md/CI）；dist 哈希校验（PowerShell）；ksu-app applicationId 构建配置检查。
**G6**：本地化切换模拟器语言（`adb shell settings put system ...` 或 App 内）截图；`PublishedTranslationsTest` 通过；性能用 `dumpsys gfxinfo`/logcat 抽查；`connectedDebugAndroidTest` 通过；死代码 grep。
- 每条验证输出保存到 `docs/adb-evidence/<ID>-*.txt|png`，汇总写入 `docs/verification.md` 与 `docs/hard-checklist.md` 的 ADB证据列。

## 总回滚策略

- 所有改动在 OvOLife git 仓库内按文件/批次提交；出问题优先按文件 `git checkout -- <file>` 回滚。
- 会话登录重构与 HTTP 抓取拆分提交，便于单独回退到 WebView 备份路径（保留 `WebImportActivity`）。
- 不删除用户已有课表/账号数据；`SecureAccountStore` 旧数据保留读取，迁移后仅新流程使用会话 Cookie。

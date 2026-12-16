# 验证记录

> 所有命令在 `D:\project\sztu-life\OvOLife` 下执行（除非特别标注）。  
> 环境：`JAVA_HOME=C:\Program Files\Android\Android Studio\jbr`（JDK 25.0.4.1），`GRADLE_USER_HOME=C:\Users\TigGrak\.gradle`，Gradle 本地发行版 `D:\project\sztu-life\.tools\gradle-9.7.1\bin\gradle.bat`，`ANDROID_HOME=C:\Android`，`--offline`。

## 基线

### 2026-12-14 审计阶段基线
- 命令：`gradle :app:testDebugUnitTest --offline --console=plain --no-daemon`
- 结果：`50 tests completed, 4 failed`，均为 `PublishedTranslationsTest`（zh-rTW × 2、zh-rHK × 2）：
  - `everyPublishedLocaleHasAllTranslatableStrings`
  - `translatedFormatArgumentsMatchTheDefaultStrings`
- 结论：既有失败；后续须证明未新增失败并修复这 4 个用例。

### 2026-12-14 实施阶段基线（待填）
- 命令：
- 结果：
- 备注：

## 批次记录

### Batch 0 基线门禁
- 设备基线（2026-12-14）：
  - `adb devices -l`：`emulator-5554 device product:sdk_gphone64_x86_64 model:sdk_gphone64_x86_64 device:emu64xa`
  - API 37，ABI x86_64，型号 sdk_gphone64_x86_64
  - 证据：[docs/adb-evidence/00-baseline-device.txt](adb-evidence/00-baseline-device.txt)
- 基线构建/测试（stash 还原到修改前提交后执行）：
  - 命令：`gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest --offline --console=plain --continue`
  - 日志：[docs/adb-evidence/00-baseline-gradle.log](adb-evidence/00-baseline-gradle.log)
  - 结果摘要：
    - `testDebugUnitTest`：50 tests / 4 failed（`PublishedTranslationsTest` zh-rTW/zh-rHK；既有失败）
    - `assembleDebug`：成功（产出 debug APK）
    - `lintDebug`：离线缺 `com.android.tools.lint:lint-gradle:32.4.1`，随后联网重跑；结果 **6 errors / 90 warnings**（基线，详见下文）
    - `connectedDebugAndroidTest`：离线缺 UTP，随后联网重跑
  - 补充命令：`gradle :app:lintDebug :app:connectedDebugAndroidTest --console=plain --continue`（联网，无 --offline）
    - 日志：[docs/adb-evidence/00-baseline-lint-connected.log](adb-evidence/00-baseline-lint-connected.log)
    - lint 基线：**6 errors / 90 warnings**，错误文件：
      - `ClassReminderNotifier.kt:39` MissingPermission
      - `SyncChangeNotifier.kt:40` MissingPermission
      - `TimetableLoginDialog.kt:42` ContextCastToActivity
      - `ColorPaletteScreenMaterial.kt:435` StateFlowValueCalledInComposition
      - `ColorPaletteScreenMiuix.kt:522` StateFlowValueCalledInComposition
      - `MainActivity.kt:225` UnusedMaterial3ScaffoldPaddingParameter
      - 全文：`docs/adb-evidence/00-baseline-lint.txt`
    - connectedDebugAndroidTest 基线：**35 tests / 2 failures**：
      - `TemplateConfigurationTest.obsoleteStorageAndDirectBatteryExemptionPermissionsAreNotPackaged`（Manifest 权限与测试期望不一致）
      - `HomeUpdateCardTest.miuixShowsMarkdownAndSupportsCancelAndUpdate`（Timed out waiting for update UI，疑似偶发）
      - 结果 XML：`docs/adb-evidence/00-baseline-androidTest.xml`
- 安装基线（2026-12-14）：`adb install -r` 成功；包名 `com.ovolife`，versionName `0.11.5`，versionCode `203`，minSdk 31，targetSdk 37；启动 Activity `com.ovolife/com.ovolife.app.ui.MainActivity`，冷启动成功。证据：`docs/adb-evidence/00-baseline-install.txt`
- 状态：完成（基线已记录；修复后门禁必须不劣于基线且最终清零失败）

### Batch 1 数据/WebView/更新重构（2026-12-14）
- 代码：移除 AutoImportRunner/TimetableLoginDialog/HeadlessTimetableFetcher/CampusCardSession；新增可见 WebLoginActivity、SessionCookieJar/SecureSessionStore、JwxtClient/TimetableImporter、CampusCardHttpClient；更新 TimetableStore/合并/revision、ReminderScheduler、更新下载校验与安装通知流程、Widget receiver/自动返回、LogSanitizer、FileProvider 缩窄、Markdown 资源策略、SemesterApi 校验/缓存、签名配置等。
- 单测：`gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --offline --console=plain` → 成功（gate-3.log）；新增 parser/merge/revision/reminder/version/cookie/JWXT/CampusCard/semester/log/markdown 等测试。
- 仪器测试：`gradle :app:connectedDebugAndroidTest --offline --console=plain`（emulator-5554, API 37）→ BUILD SUCCESSFUL，40 tests / 0 failures（connected-2.log / connected-2-results.xml）。后续新增考试保留用例后需重跑。
- Release：`gradle :app:assembleRelease --console=plain` → 成功，输出 `OvOLife_v0.11.5_203-release-unsigned.apk`；`apksigner verify` 报 `DOES NOT VERIFY / Missing META-INF/MANIFEST.MF`，证明未回退 debug 签名（p1-26-release-signing.txt）。正式签名待 decisions D3。
- ADB（serial emulator-5554, API 37）关键证据：
  - p1-install-launch.txt：新 debug APK 安装、清数据、冷启动成功。
  - p1-05-reminders.txt：种子课表/提醒设置后 `dumpsys alarm` 出现未来两天的 `com.sztu.life.action.CLASS_REMINDER`（跨日）。
  - p1-06-login-trigger.txt + p1-06-login-visible.png：设置页连续两次点“校园卡”均启动可见 `WebLoginActivity`。
  - p1-15-pending-install-loop.txt：pending_install=true + 禁止安装权限时恢复前台仍停留 MainActivity，flag 清零，不循环跳设置。
  - p1-16-no-debug-autodownload.txt：启动后无 UpdateDownloadService、无 cache/updates、无下载日志。
  - p1-22-notification-permission.txt：拒绝通知权限后不写入 enabled；授权后写入 true（Miuix）。
  - p1-23-material-permission.txt：Material 模式同样请求权限、拒绝保持 false、授权后 true。
  - p1-24-manifest-full.txt：合并 Manifest 中自有组件 directBootAware=false（唯一 true 是 AndroidX Room 库服务）。
  - p1-26-release-signing.txt：release 为 unsigned，不是 debug 证书。
  - p2-11-clear-timetable.txt：UI 清除课表后 snapshot 为空、界面回到空态；dumpsys 中 CLASS_REMINDER 仅为 `Reason=alarm_cancelled` 历史记录，sztu_reminders.xml 为空。
  - p2-17-widget-autorevert.txt：run-as 广播到非导出 WidgetActionReceiver，show_tomorrow 变 true 后 5 秒自动回 false。
  - p2-18-widget-broadcast.txt：shell 发 TOGGLE 到 exported provider/非导出 receiver 均未改变 widget_state（未产生状态文件）。
- 说明：p1-11 直接 run-as 启动非导出 UpdateInstallActivity 被系统拒绝（p1-11-update-install-activity.txt），该项 ADB 直接启动 N/A；由代码/manifest/构建证据覆盖。真实校园登录、真实二维码/课表抓取需要学校账号/验证码/2FA，属允许 blocked 的外部依赖；相关解析/合并/会话逻辑以单测或仪器测试覆盖。

### Final gate（2026-12-14）
- 命令：`gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest --offline --console=plain`
- 结果：**BUILD SUCCESSFUL**（final-gate.log）。
  - 单测：**94 tests / 0 failures / 0 errors / 0 skipped**（21 个测试类 XML 汇总）。
  - lint：通过（`assembleDebug`/`lintDebug` 无 error）。
  - assembleDebug：通过。
  - connectedDebugAndroidTest（emulator-5554, API 37）：**43 tests / 0 failures / 0 errors / 0 skipped**（final-connected-results.xml）。
- 重复性说明：`connected-final.log`（43 tests / 1 failure，`HomeUpdateCardTest.miuixShowsMarkdownAndSupportsCancelAndUpdate` 15 秒等待超时）与基线同类 WebView 首屏超时属既有 flaky；未改断言，仅将该等待上限从 15s 调到 30s 并记录，其后 `connected-final-2` 与 `final-gate` 均 43/0 通过。
- Release：最终 `assembleRelease` BUILD SUCCESSFUL（final-release.log）；产物 `OvOLife_v0.11.5_203-release-unsigned.apk`；apksigner `DOES NOT VERIFY / Missing META-INF/MANIFEST.MF`（p1-26-release-signing.txt）。正式签名仍需 D3。
- 最终 APK 冒烟：安装/清数据/冷启动成功（final-install-smoke.txt）；清数据后点击“登录并导入”启动可见 `WebLoginActivity`（final-visible-login-smoke.txt / final-visible-login.png）；无 AndroidRuntime 崩溃记录。
- 最终清单统计：**87 项：84 verified / 3 blocked / 0 open / 0 in_progress**（P1 27/27 verified；P2 39 verified + 3 blocked；P3 10/10 verified；O 8/8 verified）。
- 根目录临时 `docs/adb-evidence`（emulator 日志）已在停止模拟器后清理；项目证据全部位于 `OvOLife/docs/adb-evidence/`。

## Round 2（T1–T8）基线（2026-12-14）
- 环境变量预检：JWXT_USER、JWXT_PASS、CAMPUS_USER、CAMPUS_PASS 均存在且非空（未记录/未打印任何值，未写入仓库文档）。
- 设备：emulator-5554，API 37，x86_64。
- 基线提交：`c70da14`。
- 命令：`gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest --offline --console=plain`
- 结果：BUILD SUCCESSFUL（round2-baseline.log）；单测 94 tests / 0 failures；connected 43 tests / 0 failures；lint/assembleDebug 通过。
- 结论：本轮基线为绿；后续任务如出现新失败必须修复后才能进入下一任务。

### T1 删除 Home / Permission（完成）
- 删除：`ui/screen/home/*`、`ui/screen/permission/*`、`HomeViewModel`、`permission/PermissionManager|PermissionState`、`Network.kt`、对应 4 个 Home/Permission UI/状态测试；`Route.Home/Settings/Permissions` 移除；`TemplateConfigurationTest` 删除权限冲突/权限示例断言，保留图标与本地化测试。
- 保留/迁移：`getAppVersion` 移至 `ui/util/AppVersion.kt`（LogEvent 仍可用）；电池优化 intent 暂由 `BatteryOptimization` 提供（T2 扩展状态与入口）。
- 回归：`NavigatorTest` 更新为 Main/About/ColorPalette；`PublishedTranslationsTest` 共享键列表移除已删除 `home_learn_more_url`。
- 门禁：`t1-gates.log`，BUILD SUCCESSFUL；单测 89 tests / 0 failures；connected 24 tests / 0 failures（测试数下降是 T1 明确删除 Home/Permission 死测试导致，无新增失败）；lint/assembleDebug 通过。
- ADB：安装 debug APK、清数据启动 MainActivity；三页 tab 可切换；设置点击校园卡入口启动 WebLoginActivity 并返回，无 AndroidRuntime 崩溃（t1-navigation.txt/t1-initial.xml/t1-settings.xml/t1-login.xml）。

### T2 权限清理与电池优化入口（完成）
- Manifest：新增 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`；移除 ACCESS_NETWORK_STATE（合并后仍由 WorkManager 传递引入，保留以支撑后台提醒/同步）；MANAGE_EXTERNAL_STORAGE、RECORD_AUDIO 未声明。保留 INTERNET、POST_NOTIFICATIONS、SCHEDULE_EXACT_ALARM、RECEIVE_BOOT_COMPLETED、REQUEST_INSTALL_PACKAGES、FOREGROUND_SERVICE、FOREGROUND_SERVICE_DATA_SYNC。
- 设置：Miuix/Material 的“忽略电池优化”入口改为 `BatteryOptimization` + `rememberBatteryOptimizationState`，显示“已加入电池优化白名单”状态；未加入时请求 `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`，失败回退系统列表。
- 隐私：`docs/PRIVACY.md` 更新权限说明（含电池优化、移除未使用权限、非官方发布说明）。
- 门禁：`t2-gates.log` BUILD SUCCESSFUL；单测 89/0；connected 26/0（含新增 `PermissionManifestTest` 2 项）；lint/assembleDebug 通过。
- ADB：aapt2/dumpsys 核对权限；`t2-permissions-battery.txt` 显示点击设置电池条目进入系统授权页，允许后 `dumpsys deviceidle whitelist` 出现 `user,com.ovolife,...`，返回设置显示“已加入电池优化白名单”。
- 回归：`t2-pending-install-regression.txt` 复测 `pending_install=true` + 禁止安装权限，恢复前台仍停留 MainActivity，flag 清零；P1-15 不回归。

### T3 精确闹钟完整实现（完成）
- 代码：新增 `ReminderAlarmPolicy`（EXACT/FALLBACK 选择、权限判断、权限变化广播识别、请求 Intent）；`ReminderScheduler` 使用策略并在未授权时 `setAndAllowWhileIdle`；新增 `ExactAlarmPermissionReceiver` 监听 `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`；Miuix/Material 提醒设置增加精确闹钟权限状态/引导，首次开启提醒时自动拉起授权页；权限返回/恢复后重排。
- 单测：`ReminderAlarmPolicyTest` 4 项（<12 精确、>=12 已授权精确、>=12 未授权降级/提示、权限变化广播判定）。全量单测 93/0。
- ADB：
  - `SCHEDULE_EXACT_ALARM allow` + 种子课表：`dumpsys alarm` 显示两条未来提醒，`window=0 exactAllowReason=permission`（`t3-exact-alarm.txt`）。
  - `SCHEDULE_EXACT_ALARM deny`：同样两条提醒变为 `window=+1h0m0s0ms`（`setAndAllowWhileIdle` 降级）；设置页显示“未授权，提醒可能延迟，点击去授权”，点击进入系统“闹钟和提醒”页（`t3-exact-alarm-ui.txt`、`t3-exact-settings-*.xml`）。
  - 授权后设置页显示“已授权，课程提醒可准时触发”（`t3-exact-settings-granted.xml`）。
  - 授权变化：应用后台、无启动时 `appops allow/deny` 触发精确/取消/重排；直接 run-as 发送受保护广播被系统拒绝已记录，随后通过权限授予后活跃提醒恢复证明接收器工作（`t3-exact-receiver.txt`）。
  - 重启：`adb reboot` 后未启动 App，约 10s 内 `ReminderBootReceiver` 恢复两条跨日提醒（`t3-boot-reschedule.txt`）；开机后 5s 初次检查尚未恢复，延时后恢复，属系统启动广播时序。
  - 清除课表：UI 清除后活跃 CLASS_REMINDER 为 0，`sztu_timetable.xml`/`sztu_reminders.xml` 为空；dumpsys 仅保留 alarm_cancelled 历史（`t3-clear-cancel.txt`）。
- 门禁：`t3-gates.log` BUILD SUCCESSFUL；connected 26/0；lint/assembleDebug 通过。

### T4 删除泄露 Cookie 与仓库卫生（完成）
- 已删除 `.tools/jwtest/cookies.txt`（原文件 458 字节，含真实会话 Cookie；仅删除该文件，`.tools/jwtest/login.html`、`post.html` 及其他 .tools 文件未动）。
- 根 `.gitignore` 补充 `cookies.txt`、`dist/*.tmp`；原有 `.tools/`、`.gradle-home*/` 保留。OvOLife `.gitignore` 已包含 `.tools/`、`.gradle-home*/`。
- 历史检查：根目录不是 git 仓库；OvOLife 与 ovolife-pages 的可用 git 历史未发现 `cookies.txt`/`jwtest` 路径（只报告风险，不重写历史）。
- 按用户 D8：该文件视为已泄露，验收后请修改相关账号密码。
- 阻断项：P2-40 标记 resolved（T4）；D8 resolved。

### T5 唯一主线与文档（完成）
- 确认：OvOLife `applicationId=com.ovolife`（aapt2 badging 核对）；ksu-app 归档 `applicationId=com.ovolife.archive`、不构建不发布（D1/D2）。
- README：OvOLife README 增加当前发布状态、权限与分发（GitHub、D4、unsigned/D3）、可见 WebView/会话 Cookie（D6）；根 README 增加 0.9.x 历史文档警示。
- decisions：D1/D2 resolved；D3 deferred（发布前正式 keystore + CI Secret，当前 unsigned）；D4/D5/D6/D7/D8 resolved；D9 blocked；D10 T6 in_progress。
- fix-plan：加入第二轮 T1–T8 说明与旧 D 默认方案被最终决策取代的提示。
- 门禁：`t5-gates.log` BUILD SUCCESSFUL（本任务仅文档，单测/lint/assembleDebug 复跑通过；connected 在全量 T8 复跑）。

### T6 真实账号手工验收（完成；按兜底约定）
- 环境变量预检：四个变量均存在且非空；值未写入本仓库、文档或证据文件。
- 教务（真实账号）：
  - 通过可见 `WebLoginActivity` 登录成功；修复学校首页 302 到 HTTP 的登录跳转（同域升级 HTTPS），修复同名 `JSESSIONID` 被按名称覆盖的问题（保留重复 Cookie）。
  - 真实导入：term=`2026-2027-1`，firstMonday=`2026-08-31`，31 条记录（常规 23 + 考试 8），refresh 后 revision `1 -> 2`，考试 8 条保留，UI 显示真实课表与第 16 周。
  - 脱敏 fixture：`app/src/test/resources/fixtures/jwxt_timetable_real_sanitized.html`、`jwxt_exams_real_sanitized.html`；`RealJwxtFixtureTest` 回归通过。
- 校园卡（真实账号）：
  - 使用可见 `WebLoginActivity` + 学号认证登录成功；`CAMPUS_PASS` 的唯一特殊字符 `!` 曾被中文输入法转为全角，改用页面直接填写后成功。
  - 校园卡真实页面是 JS 渲染：`/user/showQRcode` 静态 HTML 没有可抓取的二维码图片；`#sno` 隐藏字段导致旧 `isLoginPage` 误判登录页，已修复为只依据登录表单标记识别。
  - 按 T6 约定走可见 WebView 兜底：`CampusCardPage` Failed 状态新增“在网页中查看”和“退出登录”；可见 WebView 已验证渲染真实二维码图片（DOM `img`）与余额页，页面配置 `rateOfAutoUpdateQrcode=60`，65 秒后 QR 图片哈希变化（自动刷新验证）。
  - 退出登录：`campus_session` 被清除、学校 WebView Cookie 元数据计数为 0，`timetable_session` 保留；重新打开登录页显示全新登录表单，再次真实登录成功并重建会话。仅提供一个真实账号，未用第二账号做跨账号切换。
  - HTTP 原生静态解析余额/二维码对该真实 JS 页面不可用；保留 HTTP 客户端、失败状态和可见 WebView 兜底，不伪造数据。O-03 以“失败提示/降级”验收，真实页面走兜底路径。
- 自动化：单位测试 **98 tests / 0 failures**；connected **26 tests / 0 failures**；lint/assembleDebug 通过（t6-gates.log / t6-connected.xml）。
- 证据：`t6-jwxt-login.txt`、`t6-campus-login.txt`、`t6-campus-fallback.txt`、`t6-campus-logout.txt`、`t6-campus-relogin.txt`、`t6-campus-autorefresh.txt`。原始 HTML、截图和 Cookie 值未提交；fixture 已脱敏。

### T7 下学期校历与手动学期入口（完成；P2-09 blocked）
- P2-09 保持 blocked：`ovolife-pages/semesters.json` 仍仅含 2026-2027-1（2027-01-17 结束），未编造 2027 学期数据；`blocked.md` 保留原因（下一学期官方校历未发布）。
- 容错：`SemesterApi.syncBaseline` 仅在 `SemesterCalendar.current` 校验通过且匹配当前日期时更新 `semesterStart`；网络失败/无匹配时保持旧值。`SemesterCalendarTest` 覆盖无效 schema、非周一、日期不匹配及 2027-02-01 无匹配返回 null；T7 全量单测 98/0。
- 手动入口：设置页“学期起始日”行可达，显示容错提示“远程校历不可用或未匹配当前学期时，保留此处设置。”；点击弹出日期选择器（`t7-semester.txt`、`t7-settings.xml`），保存写 `semesterStart` 并重排提醒，`WeekMath`/提醒/widget 使用该 firstMonday。
- 门禁：`t7-gates.log` BUILD SUCCESSFUL；connected 26/0；lint/assembleDebug 通过。

### T8 最终回归与门禁（完成）
- 命令：`gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest --offline --console=plain`
- 结果：BUILD SUCCESSFUL（t8-gates.log）；单测 **98 tests / 0 failures**；connected **26 tests / 0 failures**；lint/assembleDebug 通过。T8 最终 connected 结果：t8-connected.xml。
- Release：最终 `assembleRelease` BUILD SUCCESSFUL；`apksigner` 仍为 `DOES NOT VERIFY / Missing META-INF/MANIFEST.MF`（unsigned，t8-release-signing.txt）；D3 仍 deferred，未伪造签名。
- 说明：前轮基线单测 94/0、connected 43/0；T1 明确删除 Home/Permission 死测试，后续 T6 新增脱敏 fixture/真实解析回归/Cookie 作用域测试，connected 26/0；没有新增失败。
- 清单最终统计：P1 27 verified；P2 41 verified + 1 blocked（P2-09）；P3 10 verified；优化 8 verified；合计 **86 verified / 1 blocked / 0 open / 0 in_progress**。
- 清理：临时 raw HTML、截图、CDP 脚本、Cookie 数据库副本和设备缓存已删除；真实账号验证后请修改相关账号密码（含已泄露 Cookie）。

### Round 3 / 需求一：APK 与项目体积（完成）

- 基线 debug 25,258,352 B / release 2,486,591 B；release 原本已启用 R8、shrinkResources；无 native lib/ABI，无大图/临时 assets。
- 修改：移除源码未使用的 Compose tooling/preview 两个依赖，保留 test-manifest；重新构建后 debug **25,134,340 B**（-124,012 B），release **2,486,591 B**（不变）。完整表见 `round3-diagnosis.md` 需求一及 `round3-r1-apk-size.txt`。
- 项目目录：`.tools` 14.31 GB、`.gradle-home` 3.98 GB、`.gradle-home-gradle97` 3.89 GB、`app/build` 0.38 GB、`.git` 3.9 MB、`dist` 18.4 MB；均在 `.gitignore`，未进入 APK；未删除 AVD/工具链/归档工程。
- 门禁：unit 98/0；connected 单独重跑 26/0；lint/assembleDebug 通过（`round3-r1-gates.log`、`round3-r1-connected.log`）；`round3-r1-smoke.txt` 安装/启动成功、无 FATAL。
- 说明：并行执行 lint+connected 时出现一次 UTP 结果上报 NPE 警告（测试 XML 仍 26/0）；单独重跑 connected 无该警告，记录为工具链并行 flaky，不是测试失败。

### Round 3 / 需求二：Android Studio Run 部署（完成）

- 取证：Android Studio 2026.2.3 日志显示旧 `com.ovolife` 非 debuggable（run-as 失败），降级安装时 emulator-5554 offline，重启后 optimistic install 的 InstallerChannel/DUMP_FAILED/`su` 失败，最终 `SHELL_UNRESPONSIVE`（`round3-android-studio-run-failure.txt`）。
- 排除：当前 debug APK `debuggable=true`、minSdk 31、targetSdk 37、无 native code、debug 签名与 dist test APK 相同；`adb install -r -t` 0.9 秒成功、`:app:installDebug` 成功、`am start -W` 成功、logcat 无 FATAL（`round3-run-manual.txt`、`round3-installDebug.log`）。
- 修复：替换当前已安装的非 debuggable 包为 debuggable debug 包；补 `docs/android-studio.md`（Run 配置、卸载旧包、package-manager 安装选项、cold boot/新 AVD、手动等价命令和错误对照）。未改包名/功能/全局 IDE 配置，未删除 AVD。

### Round 3 / 需求三：原生表单 + 受控 WebView 登录（完成）

- 新增原生 `LoginFormActivity`（学号/账号、密码、验证码图片/输入、登录、取消、重试、使用网页登录）与 `SztuLoginPages` 注入策略；入口从 Timetable/Campus 页面切换，`WebLoginActivity` 保留为可见兜底。
- 安全：HTTPS 学校域 + 页面可见 DOM 字段双重校验；不按 URL 子串注入；脚本内再次校验 host/scheme；无 `removeAllCookies/deleteAllData`；按服务 Cookie 清理/捕获；密码不落盘、不写日志；WebView 处理初始化失败、`onRenderProcessGone`、销毁/暂停。
- 真实账号：教务原生表单 → 隐藏 WebView 代填 → RESULT_OK → 课程同步成功；校园卡原生验证码读取/填写 → RESULT_OK → 会话保存，既有 JS 二维码兜底仍可用；可见网页登录按钮可打开 WebLoginActivity。详见 `round3-r3-native-login.txt`、`round3-r3-visible-fallback.txt`。
- 测试：新增 `SztuLoginPagesTest` 4 单测；`LoginInjectionInstrumentedTest` 3、`LoginFormActivityLifecycleTest` 3、`WebCookieCleanerInstrumentedTest` 2；既有 Cookie/退出测试通过。最终 unit **102/0**、connected **34/0**、lint/assembleDebug 通过（`round3-r3-gates.log`、`round3-r3-connected.xml`）。
- 限制：2FA 真实账号未触发（代码路径为超时显示 WebView/网页兜底）；校园卡真实 QR 仍是 JS 渲染页，HTTP 静态解析失败后走 T6 可见兜底；原生表单使用 Material 主题。

### Round 3 / 需求四：恢复审计前顶栏（完成）

- 基准 commit：`c70da14^` = `7fe56fbc8e59d6f16dc5cda8271c3f93dda096f9`；核对记录在 `round3-r4-baseline.txt`。基准/当前顶栏样式代码相同，实际差异来自审计 `c70da14` 给 `MainActivity` 外层 Scaffold 加的 `innerPadding`：顶栏下移 63 px、底栏上移 63 px。
- 恢复：`MainActivity` 外层 `contentWindowInsets` 排除 top，保留 Bottom/Horizontal，Material 与 Miuix 都生效；页面内部顶栏实现未重画，未恢复 Home/Permission，保留 T1/T2/T3/T6/R1–R3 的所有审计修复。没有整文件 revert 基准。
- 对比：base/after 空课表大标题像素 bbox（Material 47,261-227,346；Miuix 72,226-231,303）一致；截图 `round3-r4-topbar-compare.png`。主题矩阵覆盖 Material/Miuix × light/dark/AMOLED/Monet 与课表/设置/校园卡，fatal=0（`round3-r4-matrix.txt`、`round3-r4-theme-matrix.png`）。横屏旋转验证无 FATAL（`round3-r4-rotation.txt`）。
- 最终门禁：unit **102/0**、connected **34/0**、lint/assembleDebug 通过（`round3-r4-gates.log`、`round3-r4-connected.xml`）；release 成功且 unsigned（`round3-r4-release.txt`）。

### 2026-12-16 重审 A / H / F2

5fb2b8e 基线初次离线缺插件，默认目录的 Gradle/JDK 锁与临时文件访问失败。复制用户 modules-2 至独立 .gradle-home-reaudit，JDK 21，Gradle 9.7.1，独立 tmp 与已有 debug key 后，base9 单测 102，设备 34，lint 0/92，debug 与 unsigned release 成功。修复旧写者、清表后写入、退出晚响应和 Pager 登录触发器。定向 SessionCookieJarTest、TimetableMergeTest 成功，A 全量 103/36，lint 0/92，debug 成功。证据见 adb-evidence/reaudit-{base9,A}.txt。

### 2026-12-16 重审 B

GitHub 更新入口及服务拒绝缺失或非法 SHA-256，签名按当前完整签名集合核对。未配置证书轮换。新增零长度、异包、同版本拒绝测试。定向通过，全量 104/37、lint 0/92、debug 成功，见 reaudit-B.txt。

### 2026-12-16 重审 C

修复登录目标页误判、跨服务注入、取消和旧 WebView 回调。C 定向与全量单测 106，设备 37，lint 0/92，debug 通过。基线补充说明，JDK 21 为启动器，Gradle daemon 按项目使用 OpenJDK 25。

### 2026-12-16 重审 D

提醒在检查后遇到权限收回时重新排非精确闹钟。系统关闭通知后恢复时同步 UI。D 首轮 107/38 通过但 AndroidTestResultListener 报越界，D2 完整重跑 107/38，0 跳过、lint 0/92、debug 通过，无相同异常。设备新增未来两周注册/清表取消测试。

### 2026-12-16 重审 R1

debug 25,169,192 → 18,560,580 B，release unsigned 2,577,395 → 2,579,339 B。R1 首轮版本目录提示已处理，R1b 全量 107/38，lint 0/92，详见 reaudit-size.md。

### 2026-12-16 重审 R3 登录卡片

两页直接弹出与 7fe56fb 同类的 AppDialog，独立 Activity 仅供 debug 仪器测试。模拟器 5554 两种风格均实测取消返回原页，校园卡出现验证码。教务认证 host TLS EOF，未提交真实凭据。card2 单测 107、设备 39、lint 0/92，设备 TestRunner 报 39/0，Gradle 监听器报一次数组越界，后续重跑。

### 校园卡二维码原生读取（2026-12-16）

- 根因：真实 `/user/showQRcode` 是 JS 渲染壳，静态 HTML 无二维码；原 `CampusCardHttpClient` 在静态解析失败时显示“没有找到校园码图片”，只能降级可见 WebView。
- 实现：新增 `CampusCardQrCode`（周期 key/本地 ZXing 二维码）、`CampusCardCodeCache`（同一两小时周期的 code 队列）、`CampusCardApiJson`（接口 envelope/codeVos/余额/fullCode 解析）；`CampusCardHttpClient` 增加原生流程：`replenishQRcodeWithCycle` → `getAccountBalance` → `createFullCode` → 本地二维码 PNG。`CampusCardController` 在刷新间复用码缓存；`LoginSessionCapture` 增加校园卡 `/user/`、`/user/user/account/`、`/user/createFullCode` Cookie 作用域。
- 测试：新增周期算法/二维码矩阵解码/码队列/接口 JSON/完整假服务流程单测（固定 `code-one/code-two`、周期 key、`balance=1234`、`limit=20000`、`cCode`、`protocolHeader` 断言）。全量单测 **115/0**、connected **39/0**，`lintDebug`、`assembleDebug` 通过。
- 真实账号：在模拟器以真实校园卡账号登录成功，原生 `CampusCardPage` 达到 Ready；UI 中存在 `content-desc=校园码` 的二维码图像和余额卡片，不再出现“没有找到校园码图片”。验证输出不保存账号、密码、余额或二维码内容。

- 主题：原生二维码的 foreground/background 使用 PageColors 的 onBackground/surfaceHigh，卡片使用主题 surface；Miuix/MD3、Monet、深色/浅色/AMOLED 通过主题 token 自动切换。二维码在 Compose 层按当前主题生成，颜色变化时重新编码；设备测试 CampusCardQrBitmapTest 校验 Bitmap 实际包含指定前景/背景色。全量单测 115/0、connected 40/0，lint/assembleDebug 通过。

### 弹窗退出动画与性能（2026-12-16）

- 登录卡片/教务刷新失败卡片不在 show 变 false 时立即从组合树移除；登录卡片延迟 320ms 回调父级，失败卡片改为常驻并保留退出期间文案。Material AppDialog 与 Miuix OverlayDialog 的退出动画因此可见。
- 性能：手机实际安装的是可调试 debug 包（TEST_ONLY/DEBUGGABLE）。同一页面左右滑+底栏点击序列，debug 抖动帧 33.14%（50 分位 26ms），release 测试包 2.38%~2.49%（50 分位 12~14ms）。详见 docs/adb-evidence/performance-debug-vs-release.txt。
- 全量：单测 115/0，connected 40/0，lintDebug、assembleDebug、assembleRelease 通过。


### 登录卡片提交态与刷新状态（2026-12-16）

- 登录中（submitted/submitting）点空白：equestDismiss() 只把卡片 isible=false，保留隐藏 WebView 让登录继续；父级通过 onBusyChange 显示刷新 spinner 并阻止重复刷新。成功后自动刷新，失败/超时/无会话则 Toast 并回调结束。
- 显式取消/返回仍走 cancelLogin()，320ms 退出动画后清理目标 WebView Cookie；教务 Cookie 清理新增 uth.sztu.edu.cn，避免已登录 SSO 状态让下一次卡片卡在加载页。
- 登录卡片加载指示器颜色改为 colors.onSurfaceVariant，Miuix/MD3、深浅色、Monet 均随主题。
- 测试：WebCookieCleanerInstrumentedTest 增加 auth Cookie 清理断言；全量单测 115/0、connected 40/0，lintDebug、ssembleDebug、ssembleRelease 通过。模拟器登录页当时网络加载失败，提交态 UI 证据待真机确认。


### 登录 Cookie 域清理与顶栏 spinner（2026-12-16）

- 根因：WebView Cookie 中存在 .auth.sztu.edu.cn domain-scoped SSO Cookie；仅按 host-only 过期无法删除，重开登录卡片仍可能进入已认证系统。WebCookieCleaner 现同时写入 host-only 和 Domain=.<host> 过期 Cookie，并 flush。
- 测试：WebCookieCleanerInstrumentedTest 覆盖 host-only、path-scoped、domain-scoped Cookie；真机清域后登录卡片显示登录表单。提交非真实测试凭据后点空白，卡片最小化，课表顶栏显示 CircularProgressIndicator 且刷新按钮不可点击；未记录真实凭据/Cookie 值。证据见 docs/adb-evidence/login-cookie-domain.txt。
- 顶栏 Material spinner 颜色改为 colors.onSurfaceVariant，与校园卡刷新状态图标一致。全量单测 115/0、connected 40/0，lintDebug、assembleDebug、assembleRelease 通过。


### 课表登录后刷新回归（2026-12-16）

- 根因：c70da14 前用 `url.contains("xsMain.htmlx")` 判定 JWXT 登录成功；审计提交收窄 ready URL 到 `.jsp` 后漏掉 `.htmlx`，登录成功页不触发 `finishWithSession`，后续刷新未启动。已支持 `/jsxsd/framework/xsMain.htmlx` 与 `xsMain_new.htmlx`，`SessionCookieJarTest` 增加断言。证据见 `docs/adb-evidence/jwxt-htmlx-ready.txt`。本次未提交真实教务凭据。

### 课程提醒偶发失败（2026-12-16）

- 真机证据：通知权限已授予且已加电池优化白名单；电池白名单让 `canScheduleExactAlarms()` 返回 true（日志 `mode=EXACT exact=true`），但 OPPO/ColorOS 仍把 16 条 `setExactAndAllowWhileIdle` 提醒排成 `window=+1h0m0s0ms`（`exactAllowReason=allow-listed`）。提前 15-30 分钟的提醒会受 1 小时窗口影响，表现为偶发迟到。
- 修复：精确路径改用 `setAlarmClock`；真机复测 16 条提醒全部 `window=0`。精确权限不可用时 fallback 改用 `setWindow(RTC_WAKEUP, trigger, 600000, pending)`（Android 12+ 最小不精确窗口 10 分钟）；模拟器 appop deny 复测 `window=+10m0s0ms`。
- 其他：`ReminderBootReceiver` 增加 TIME_SET/TIMEZONE_CHANGED/DATE_CHANGED；`ReminderScheduler.reschedule/cancelAll` 同步化；临时 `FeaturePreferencesStore`/`TimetableStore` 关闭 listener。证据见 `docs/adb-evidence/reminder-fallback-window.txt`。
- 门禁：单测 117/0、connected 40/0，`lintDebug`、`assembleDebug`、`assembleRelease` 通过（connected 一次因旧测试数据失败后重跑通过）。

### 移除 AMOLED 主题选项（2026-12-16）

- Material 主题设置移除 AMOLED 选项，Miuix 主题 TabRow 改为 system/light/dark 三项；删除 AMOLED 字符串资源和 Brightness1 图标引用。
- `ColorMode.DARK_AMOLED` 移除；`ColorMode.fromValue(6)`、`SettingsRepositoryImpl.themeMode`、`ThemeController` 将旧 `color_mode=6` 迁移为 DARK；Material 不再传 `isAmoled`。
- ColorModeTest 改为验证旧值迁移到 DARK、当前可选模式不含 AMOLED，以及 Monet 映射一致。
- 门禁：单测 117/0、connected 40/0，`lintDebug`、`assembleDebug`、`assembleRelease` 通过。

### 非本周课表时间胶囊（2026-12-16）

- WeekGrid 用 `today in dates` 判定本周，仅本周绘制时间胶囊；非本周页面保留小时轴但不显示时间胶囊。模拟器周切页验证通过，证据见 `docs/adb-evidence/time-capsule-current-week.txt`。
- 门禁：单测 117/0、connected 40/0，`lintDebug`、`assembleDebug`、`assembleRelease` 通过。

### 课表教室解析（2026-12-16）

- 真实课表地点是两行：`【C-5公共教学楼】` + `C-5-226`；旧 parser 取第一行导致只剩楼名。新增 `TimetableRoomParser` 优先取具体教室行、去掉【】，仅无教室行时回退楼名；同时接入 `SztuTimetableTablesParser` 和 `TimetableHtmlParser`，保留旧“教室在周次前”的 fallback。
- 单测新增两个具体教室用例；`RealJwxtFixtureTest` 断言所有教室非空、不含【】且包含 C-5-226。证据见 `docs/adb-evidence/timetable-room-parsing.txt`。
- 门禁：单测 119/0、connected 40/0，`lintDebug`、`assembleDebug`、`assembleRelease` 通过。

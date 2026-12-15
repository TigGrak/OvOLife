# Round 3 诊断草案（先诊断，后修改）

更新时间：2026-12-15 13:15

> 本文件先记录基线、每个需求的根因和最小方案，再执行修改。修改完成后在对应章节补结果与证据。

## 0. 基线（修改前）

- HEAD：`f21518b72cc4eecae41b2ccc3939f350b3ca14f0`（T8 后，工作区干净）。
- 环境：Windows；`emulator-5554`，API 37，x86_64；`/data` 10G，已用 1.7G，可用 7.8G。
- 环境变量：`JWXT_USER`、`JWXT_PASS`、`CAMPUS_USER`、`CAMPUS_PASS` 均存在且非空；值未写入文档。
- 命令：`gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest --offline --console=plain`
- 结果：BUILD SUCCESSFUL；unit **98 tests / 0 failures**；connected **26 tests / 0 failures**；lint/assembleDebug 通过。
- 基线证据：`docs/adb-evidence/round3-baseline.txt`、`round3-baseline.log`、`round3-baseline-connected.xml`、`round3-emulator.log`。
- 基线 release 构建成功，unsigned（D3 仍 deferred）；`round3-baseline-release.log`。

## 需求一：APK/项目体积过大

### 1.1 修改前 APK 实测

| 指标 | debug | release (unsigned) |
| --- | ---: | ---: |
| 文件大小 | 25,258,352 B（24.09 MiB） | 2,486,591 B（2.37 MiB） |
| 解压后总大小 | 80,856,518 B | 5,169,676 B |
| entries | 187 | 44 |
| `classes*.dex` | 20 个 / 80,363,120 B | 1 个 / 4,842,004 B |
| `lib/` | 无 | 无 |
| `assets/` | 184,853 B | 196,428 B |
| `res/` | 41,955 B | 18,752 B |

- 没有 native lib，也没有 ABI 目录，因此 `abiFilters`/按 ABI 拆分不会减小该 APK。
- debug 最大条目：`classes.dex` 42,707,560 B、`classes19.dex` 17,469,520 B、`classes20.dex` 17,184,724 B；其余为普通应用/库 dex。
- debug 前 20 大条目全部是 dex/资源，没有大图、临时 assets 或重复大文件；release 前 20 大条目为 `classes.dex`、`PublicSuffixDatabase.list`（132,737 B）、`resources.arsc`（74,060 B）及少量 webview 资产。
- `app/build.gradle.kts` 的 release 已启用 `isMinifyEnabled=true`、`isShrinkResources=true`，并配置 `proguard-android-optimize.txt`；`packaging.dex.useLegacyPackaging=true`；release 已排除 `lib/*/libandroidx.graphics.path.so`（实际 APK 无 lib 目录）。release 2.37 MiB 是已缩容结果。
- 依赖检查（源码 grep）：`androidx.webkit` 被 `GithubMarkdown.kt` 使用；`hiddenapibypass` 被 `TemplateApplication.kt` 使用；`navigationevent`、`miuix.blur`、`material-icons-extended` 均有使用。**`@Preview` 0 处、`androidx.compose.ui.tooling` 0 处**，因此 `implementation(ui-tooling-preview)` 和 `debugImplementation(ui-tooling)` 是未使用依赖（`ui-test-manifest` 仍被 Compose UI 测试使用，保留）。
- 依赖体积证据：本地 Gradle 缓存中 `material-icons-extended-release.aar` 的 `classes.jar` 解压约 85.5 MB；debug 未启用 R8，所以会携带整套图标；release 由 R8/shrink 去掉未使用部分。当前源码仍使用 113 行 Material 图标 import，不能在不改变图标/代码的前提下直接删除该依赖。
- 结论：debug 体积主要来自未混淆的 Compose/图标 dex；release 已有 R8/shrink，无 ABI/大图/临时 assets 可删。**本轮只做有证据的未使用依赖清理（ui-tooling/ui-tooling-preview），不删功能、不换图标库、不在 debug 上强行启用 R8（会改变调试/测试语义）。**

### 1.2 修改前项目目录实测

| 路径 | 大小 | 说明 |
| --- | ---: | --- |
| `.tools` | 14,312,295,768 B | 含 `.tools/avd` 7.14 GB、`ksu-kit-gradle-home` 3.37 GB、android-sdk/jdk/gradle 等本地工具链 |
| `.gradle-home` | 3,975,042,412 B | 被 `.gitignore` 忽略的旧 Gradle 缓存 |
| `.gradle-home-gradle97` | 3,889,605,924 B | Android Studio 当前使用的 Gradle 缓存；日志中出现其 `caches` 路径 |
| `OvOLife/app/build` | 376,896,780 B | 构建输出 |
| `OvOLife/.git` | 3,945,270 B | 仓库 |
| `dist` | 18,400,598 B | 发布产物（非 APK 输入） |
| `ksu-app` / `androidApp` | 389,066,938 B / 297,498,814 B | 归档/历史工程 |

- 根 `.gitignore` 与 `OvOLife/.gitignore` 已覆盖 `build/`、`.tools/`、`.gradle-home*`、`.kotlin/`、`.idea/` 等；APK 内容检查不含 `.git`、`dist`、`build`、`.tools`、`.gradle-home*` 路径。
- 目录体积主要是本机缓存/AVD/归档工程，不是 APK 输入；本轮不擅自删除用户 AVD、工具链或归档工程（PVM 删除不可逆且会破坏其它离线流程）。若用户同意，可在验收后按文档单独清理 `.gradle-home*` 等缓存；这不影响源码提交。

## 需求二：Android Studio Run 后模拟器无法打开应用

### 2.1 取证

- Android Studio 日志（`C:\Users\TigGrak\AppData\Local\Google\AndroidStudio2026.2.3\log\idea.log`，2026-12-15 00:11–00:18，摘录见 `docs/adb-evidence/round3-android-studio-run-failure.txt`）显示：
  - 00:11:11 启动在 `Medium_Phone_API_37.0 [emulator-5554]`，部署 `com.ovolife`；连续出现 `run-as: package not debuggable: com.ovolife`。
  - 00:12:50 安装失败：`device offline`，部署器在执行 `abb_exec:package install-create ... -S 25258358` 时失去设备；随后模拟器进程被重启。
  - 00:13:12 重新启动后执行 Full deploy，optimistic install 的 InstallerChannel 读失败、`su: inaccessible or not found`、`DUM... DUMP_FAILED`，回退到标准安装；00:18:32 最终报 `SHELL_UNRESPONSIVE The device timed out while trying to install the application`。
- 当前 Round 3 环境手动复测（同一 debug APK）：`adb devices -l` 在线，API 37，x86_64，`/data` 可用 7.8G；`adb install -r -t ...` **Success，0.9 秒**；`am start -W -n com.ovolife/com.ovolife.app.ui.MainActivity` **Status: ok**，topResumedActivity 为 MainActivity；logcat 无 FATAL/ClassNotFound/UnsatisfiedLinkError/Resources$NotFound/ANR；`gradle :app:installDebug` **BUILD SUCCESSFUL / Installed on 1 device**。
- APK 检查：package `com.ovolife`，minSdk 31，targetSdk 37，launchable activity `com.ovolife.app.ui.MainActivity`，native-code 无；debug 签名证书与 `dist/OvOLife-0.11.5-test.apk` 相同；`dist/*test.apk` 不是 debuggable（`debuggable` 属性缺失），当前 debug APK `debuggable=true`。
- `.idea` Run 配置：模块 `OvOLife.app`、`MODE=default_activity`、`TARGET_SELECTION_MODE=DEVICE_AND_SNAPSHOT_COMBO_BOX`；选中目标路径为当前运行 AVD 的 `C:\Android\.android\avd\Medium_Phone.avd`；模块名与 Gradle 项目匹配。未发现选错模块/变体、minSdk 低于模拟器、ABI 不匹配或 APK 签名冲突的代码级证据。
- 结论：**不是应用启动崩溃、ABI/minSdk/签名冲突或 Gradle 未生成 APK**。已复现的是 Android Studio 部署层在旧的非 debuggable `com.ovolife` 存在时进入 optimistic/incremental 部署，随后模拟器在安装期间 offline/无响应；手动 package-manager 安装与启动成功。主要触发因素在 IDE 部署方式和模拟器状态，应用代码无崩溃。
- 最小修复：不改包名、不删功能。补充 `docs/android-studio.md`：确保使用 OvOLife 工程、只选一个 emulator、先卸载旧的非 debuggable `com.ovolife` 测试包、使用冷启动并等待 `sys.boot_completed=1`、在 Run 配置中优先使用 package manager 安装（若 IDE 提供该选项）、必要时用 `gradle :app:installDebug` 或 `adb install -r -t` 手动安装后 `am start`。同时提供 cold boot / 新建 AVD 步骤，不删除用户现有 AVD。执行前用现有日志和手动 installDebug 保存证据；不改用户全局 IDE 配置。
- 复现证据：`round3-android-studio-run-failure.txt`（脱敏摘录）；修复验收证据：`round3-run-manual.txt`。

## 需求三：WebView 恢复“UI 输入 + App 代为填网页”

### 3.1 现状与历史

- 当前 `WebLoginActivity` 只有可见 WebView，用户必须直接操作网页；没有原生账号/密码/验证码表单。
- 历史 `TimetableLoginDialog`（旧 commit）有原生账号/密码表单，但旧 `AutoImportRunner` 用 1x1 隐藏 WebView、按 URL 子串路由、超时硬编码、结束清理全局 `removeAllCookies/deleteAllData`，这些都不能原样恢复。
- 已确认的登录页面结构（模拟器 DOM，不含凭据）：
  - 教务：`https://auth.sztu.edu.cn/idp/authcenter/ActionAuthChain`，可见字段 `#j_username`、`#j_password`，可见登录按钮 `#loginButton`；初始无可见验证码，`j_checkcode` 隐藏。多个同名隐藏表单需选可见元素。
  - 校园卡：`https://sjdxykt.sztu.edu.cn/sso//login`，可见字段 `#sno`、`#pwd`、`#code`；认证方式下拉 `data-value="icSigner"`（刷卡认证）与 `data-value="rftSigner"`（学号认证）；登录按钮 `#loginbtn`；验证码图片 `#captchaCodeImg`；页面同源 `fetch` 与 canvas 读取验证码均可用（canvas 同步返回 data URL，不落盘）。
- 目标设计：
  - 新增独立的原生 `LoginFormActivity`（Compose 表单：账号、密码、验证码图片/输入、提交、取消、网页登录兜底）；账号可从现有 `SecureAccountStore.username` 预填，密码不保存、不预填、不写 Bundle。
  - Activity 创建后按服务清理对应 WebView Cookie（`WebCookieCleaner.clear(kind)`），在受控 WebView 中加载登录页；页面就绪且 HTTPS/学校域名白名单/DOM 登录表单标记同时满足时才允许后续注入，不按 URL 子串决定注入。
  - 校园卡页面就绪时通过同源 canvas 读取验证码图片（data URL）到内存显示；教务初始无验证码时不显示；验证码/2FA/页面改版以可见 WebView 或 `WebLoginActivity` 兜底。
  - 提交时：校验当前 URL 为 HTTPS 学校域 + 页面存在可见字段；用 JSON 转义的 JS 注入账号/密码/验证码，触发 input/change，点击可见登录按钮；成功后只按现有 `SessionKind` 捕获学校域 Cookie，保存到 `SecureSessionStore`，后续数据仍走既有 `SessionCookieJar` + OkHttp。
  - 2FA/验证失败：在限定时间内未到达成功页则显示受控 WebView（必要时再给 `WebLoginActivity` 手动兜底）；取消/旋转/杀进程清空内存凭据并销毁 WebView，不写日志、不写磁盘。
  - 生命周期：处理 WebView 创建失败、`onRenderProcessGone`、`onDestroy`、取消；保留每服务 Cookie 隔离，不使用 `removeAllCookies/deleteAllData`。
- 计划测试：新增纯单测覆盖注入脚本转义/可见字段策略、host/scheme 白名单；仪器测试覆盖本地 HTML 的成功填充/点击时机、Cookie 隔离与现有退出清理回归；取消/旋转/onRenderProcessGone 通过 Activity/WebView 生命周期测试或可验证状态测试。真实账号路径用环境变量在模拟器输入表单后验证，截图/日志不记录密码、验证码、CUCookie 与会话值。
- 步骤顺序：需求一代码 → 需求二文档/验证 → 需求三实现与真实路径验证 → 需求四。

## 需求四：恢复以前的顶栏设计

### 4.1 历史定位

对当前顶栏相关文件执行 `git log -p`、`git log -S`、`git log -G'TopAppBar|LargeFlexibleTopAppBar|BlurredBar|largeTitle'`，候选如下（均可用 `git show <hash> -- <file>` 复查）：

- `a130265`（Initial OvOLife source）：当前页面顶栏的主体结构已经存在——Miuix 用 `BlurredBar` + `TopAppBar`（课表/首页有 `largeTitle`），Material 用 `LargeFlexibleTopAppBar`。Home/Permission 也使用同一风格，且 T1 已删除。
- `21711b7`（Campus top bar blur, scrollable centered QR…）：校园卡 Miuix 顶栏删除了 `largeTitle`；这是可唯一识别的校园卡顶栏样式变化。
- `4cbf451`（Campus immersive scroll padding, blur toggle for MD3…）：给校园卡 Material 顶栏加了 blur。
- `02d67ba`（Campus spacing/top bar fixes…）：把校园卡 Material 顶栏改回 `LargeFlexibleTopAppBar`。
- `b67b4e3`（Revert MD3 campus blur; keep Miuix blur bar）：再次撤销 Material 校园卡 blur，保留 Miuix blur。
- `6bfcf96`（Kit-style icon buttons; hide campus actions unless ready）：校园卡顶栏右侧操作图标风格改为 Kit 风格。
- `c70da14`（上一轮 audit fix）：T1/T2/T6/T7 未改顶栏的视觉结构；T1 只删除 Home/Permission 页面及对应权限逻辑，T6 只增加校园卡失败页兜底操作，T7 只加学期提示。

### 4.2 结论与待确认

- 当前 HEAD 的课表/设置顶栏与初始版本结构基本一致；可观察到的主要历史差异集中在校园卡顶栏（`largeTitle`、Material blur、LargeFlexible）、顶栏操作图标风格，以及被 T1 删除的 Home/Permission 顶栏。仓库中没有用户先前指定版本/截图，无法唯一确定“以前”指哪一个 commit。
- **待用户确认**（不猜、不先改顶栏）：请指定以下之一，或给出目标截图/版本：
  1. `a130265` 初始版本（特别是校园卡 Miuix 的 `largeTitle`）；
  2. `21711b7^`（校园卡 Miuix 仍有 `largeTitle` 的版本）；
  3. `4cbf451`/`b67b4e3^` 的校园卡 Material blur 版本；
  4. `02d67ba` 前的校园卡 Material 顶栏实现；
  5. 另一个 commit 或截图。
- 确认后只恢复顶栏相关代码/资源/字符串，不恢复 Home/Permission 页面；补 UI 测试或截图对照，并在 Miuix/Material、深浅色下验证。

## 5. 执行顺序与门禁

1. 需求一：清理未使用 Compose tooling/preview 依赖，重新构建 debug/release 记录前后体积；全量相关测试后提交。
2. 需求二：记录脱敏 IDE 日志、补充 `docs/android-studio.md` 与手动 installDebug/start/logcat 证据；提交。
3. 需求三：实现原生表单 + 受控 WebView 注入、安全边界与测试，模拟器真实账号验收；提交。
4. 需求四：得到用户对旧顶栏目标的确认后再修改；提交。
5. 四个需求完成后统一重跑全量单测、lint、assembleDebug、connected、assembleRelease，更新 verification/progress/hard-checklist/round3-diagnosis；记录各任务 commit 和 `git diff --stat`。

### 1.3 执行结果（需求一，待最终提交）

- 已删除未使用依赖：`implementation(ui-tooling-preview)`、`debugImplementation(ui-tooling)` 及版本目录中对应两项；保留 `debugImplementation(ui-test-manifest)`（Compose UI 测试需要）。源码无 `@Preview`、无 `androidx.compose.ui.tooling` 引用。
- 体积对比（同一代码基线，仅删除上述依赖后重新构建）：
  - debug：25,258,352 B → **25,134,340 B**（-124,012 B，-0.49%）；entries 187 → 184；20 个 dex、无 `lib/`。
  - release：2,486,591 B → **2,486,591 B**（不变；R8/shrink 已去除未使用部分）。
- APK 检查：无 `lib/`、无大图/临时 assets；无 `.tools`、`.gradle-home`、`dist` 条目；`/build/` 仅命中 AGP 标准 `META-INF/com/android/build/gradle/app-metadata.properties`。
- 不适用项：`abiFilters`/ABI split（无 native lib）；release R8/minify/shrink 已启用（`app/build.gradle.kts`）；图片压缩/WebP（前三类大条目无图片，资源仅约 42 KB）。
- debug 仍大是因为 113 行 Material 图标使用 `material-icons-extended` 且 debug 未启用 R8（该库 classes 解压约 85.5 MB）；替换图标库会改动大量 UI 资源，不在最小修改范围，未做。
- 项目目录：`.tools`（含 AVD）、`.gradle-home*`、`build`、归档工程为本地缓存/工具链/历史工程，均被 `.gitignore` 覆盖且不进入 APK；本轮未删除用户 AVD、工具链或归档工程。若后续需要回收磁盘，可在关闭 Android Studio 后清理 `.gradle-home*`（可重新下载），不要删除 `.tools/avd` 或归档源码。
- 门禁：`round3-r1-gates.log` BUILD SUCCESSFUL；单独重跑 `round3-r1-connected.log` 26/0；`round3-r1-smoke.txt` 安装/启动成功、topResumedActivity=MainActivity、无 FATAL。R1 单测 98/0。
- 证据：`round3-r1-apk-size.txt`、`round3-r1-gates.log`、`round3-r1-connected.log`、`round3-r1-smoke.txt`、`round3-r1-build.log`。

### 2.2 执行结果（需求二）

- 已补充 `docs/android-studio.md`：明确工程路径、单设备选择、boot_completed/API/空间检查、旧非 debuggable 测试包卸载、package-manager 安装选项、cold boot（不删 AVD）、手动 `installDebug`/`adb install`/`am start` 等价验收和常见安装错误对照。
- 已保留脱敏 IDE 日志证据 `docs/adb-evidence/round3-android-studio-run-failure.txt`；不提交原始 `idea.log`（含 ADB 公钥等环境信息）。
- 当前模拟器上的 `com.ovolife` 已替换为当前 debug APK（`debuggable=true`，`run-as` 成功），并已 `am start -W` 到 MainActivity；`:app:installDebug` 成功，logcat 无 FATAL（`round3-run-manual.txt`、`round3-installDebug.log`）。
- 未修改应用包名、minSdk、ABI 或签名；未编辑用户已打开的 `.idea/workspace.xml`（Android Studio 会覆盖本地运行配置，改动应通过 Run 配置界面或本文档步骤完成）。`ALWAYS_INSTALL_WITH_PM` 是可选绕过 optimistic install 的 IDE 设置，文档中已说明，未声称已点击 GUI 验证。
- 根因类别：旧非 debuggable 包 + Android Studio optimistic/incremental 部署 + 模拟器安装期间 offline/无响应；不是应用 FATAL、ABI、minSdk 或签名冲突。修复范围限于部署环境与文档，手动等价验收通过。

### 3.2 执行结果（需求三）

- 新增 `LoginFormActivity`（Compose 原生表单）与 `SztuLoginPages`（按服务生成 DOM 检测/注入脚本）。表单入口已从 TimetablePager/CampusCardPage 切到新 Activity；`WebLoginActivity` 保留为“使用网页登录”/验证码/2FA/页面改版兜底及校园卡只读网页查看。
- 实现方式：
  - 原生表单字段：学号/账号、密码、按页面需要显示的验证码输入与验证码图片；提交/取消/重试/使用网页登录。
  - Activity 启动时只清当前服务 Cookie（`WebCookieCleaner.clear(kind)`），在受控 WebView 中加载登录页；只有当前 URL 为 HTTPS 学校域且页面存在可见登录字段后才自动填入并点击。
  - 校园卡验证码由同源 `<canvas>.toDataURL()` 从已加载页面读取到内存并显示在原生表单；不把验证码或账号密码写日志/磁盘。教务初始页面无可见验证码，直接填账号密码；如后续页面出现验证码/2FA，则在超时后显示受控 WebView，或由用户使用 WebLoginActivity 兜底。
  - 注入脚本使用本地 JSON 字符串转义，且在脚本里再次检查 `https` + `sztu.edu.cn` 域名；不使用 URL 子串决定注入。发现密码/验证码只在登录表单更新。
  - 成功页按既有 URL/DOM 判定（校园卡同时确认 `loginForm` 不存在）后通过 `LoginSessionCapture` 捕获当前服务 Cookie，存入 `SecureSessionStore`；后续仍走 `SessionCookieJar`+OkHttp。登录表单销毁/取消/渲染进程退出时清理 WebView 与内存字段。
  - 原生表单采用 Material 主题（复用 AppTextField）；不改包名、不改主流程数据层。
- 真实账号验收（最终构建）：
  - 教务：原生表单填账号/密码 → 隐藏 WebView 注入/提交 → 返回 RESULT_OK → MainActivity，`timetable_session=true`，真实课程显示，教务 HTTP 同步成功。
  - 校园卡：原生表单显示并填写验证码 → 注入/提交 → MainActivity，`campus_session=true`，既有 JS 渲染 QR 页失败兜底提示仍按 T6 展示；点击“使用网页登录”可打开 WebLoginActivity 兜底。
  - 最终真实登录后扫描：`sztu_accounts.xml` 为空/不存在（未保存密码）；App 源码无凭据日志。ADB `input text` 造成 adbd 命令缓冲区中的操作员日志已清理，未提交原始 logcat。
- 测试与门禁：新增 `SztuLoginPagesTest`（4 单测）、`LoginInjectionInstrumentedTest`（3）、`LoginFormActivityLifecycleTest`（3：真实 renderer crash、返回取消、配置变更重建 WebView）、`WebCookieCleanerInstrumentedTest`（2：服务 Cookie 隔离）；既有 `CampusCardLogoutTest`/`SecureSessionStoreTest` 继续覆盖退出/会话隔离。全量 unit **102/0**、connected **34/0**、lint/assembleDebug 通过（`round3-r3-gates.log`、`round3-r3-connected.xml`）。
- 限制：真实账号这次未触发 2FA，2FA 只验证了页面/代码路径（超时显示 WebView + 网页兜底）；教务登录页面初始无验证码，若出现可见验证码则走网页兜底，没有强行读取；原生表单固定 Material 主题（不影响主 App 的 UI 模式）。
- 证据：`round3-r3-native-login.txt`、`round3-r3-visible-fallback.txt`、`round3-r3-injection-test.log`、`round3-r3-lifecycle-test.log`、`round3-r3-cookie-lifecycle-tests.log`、`round3-r3-gates.log`、`round3-r3-connected.xml`。

### 4.3 补充定位（TimetableScreen 实际顶栏）

进一步对 `TimetableScreen.kt` 执行历史检查（此前列表只列了顶层页面，实际准备好课表后的顶栏在这里）：

- `51e89a3`（Overlay timetable headers with blur backdrop）/ `c5fddfb`（Fix overlay header hit area and scroll offset）：把课表 header 改成覆盖在内容上的 overlay，Miuix 使用 blur；这是当前“内容滚到顶栏下面”的形态来源。
- `59bd2cf`（Use Material3 TopAppBar for MD3 timetable header）：Material 模式的准备好课表 header 从共用自定义 header 改为 Material3 `TopAppBar`；当前 `MaterialTimetableHeader` 即该路径。
- `c67ad45`（One-shot timeline centering and mode-aware blur colors）：改变 blur 颜色/时间轴居中。
- `6bfcf96`（Kit-style icon buttons; hide campus actions unless ready）：顶栏图标按钮改成 Kit 风格。
- `21711b7`/`02d67ba`/`4cbf451`/`b67b4e3`：校园卡顶栏的 largeTitle、Material blur、恢复等局部变化。
- 当前 HEAD 的顶层页面（空课表、设置、校园卡）使用 `BlurredBar`+Miuix `TopAppBar` / Material `LargeFlexibleTopAppBar`；准备好课表的 Material header 则用 `TopAppBar`。空/非空和两种 UI 模式之间存在不一致，但没有用户先前指定的截图/版本，仍无法唯一确定“以前”。

建议确认以下候选之一：

1. **A. 课表 header 恢复为 overlay/blur 之前**：针对 `51e89a3`/`c5fddfb`/`c67ad45` 还原顶栏为普通流式 header（保留后续 bug 修复）。
2. **B. Material 课表 header 恢复为 `59bd2cf` 之前**：两个 UI 模式共用自定义 header，不使用 Material3 TopAppBar。
3. **C. 顶栏操作图标恢复为 `6bfcf96` 之前**（Material icon 风格）。
4. **D. 校园卡顶栏恢复为 `21711b7` 之前的大标题/或 `02d67ba` 前的 Material blur**。
5. **E. 另一个 commit 或截图**。

需要用户确认目标候选/提供截图后再修改顶栏；不凭猜测重画。

### 4.4 用户确认后的基准与执行结果（需求四）

- 用户确认目标为审计修复开始前的设计，而非某个中间样式。`git rev-parse c70da14^` = **7fe56fbc8e59d6f16dc5cda8271c3f93dda096f9**；`git log --oneline c70da14^ -5` 为 `7fe56fb` 及其之前的普通功能 commit；`c70da14` 是审计修复主提交。基准与当前 HEAD 的详细核对见 `round3-r4-baseline.txt`。
- 基准与当前 HEAD 在顶栏上的实际视觉差异（经 1080x2400 基线与修复后截图/UI bounds 对照）：
  - 基准 Material 空课表大标题 bbox `(47,261)-(227,346)`，修复后 `(47,261)-(227,346)`；Miuix 基准 `(72,226)-(231,303)`，修复后相同。
  - 差异来自审计 `c70da14` 在 `MainActivity.kt` 外层 `Scaffold` 给 `navDisplay()` 增加 `innerPadding`：页面顶栏整体下移 63 px，底部导航上移 63 px。页面自身的 TopAppBar/header 样式并未被 c70da14 重画。
  - 基准和当前在 `TimetablePage.kt`、`TimetableScreen.kt`、`SettingsMaterial.kt`、`SettingsMiuix.kt`、`CampusCardPage.kt`、`WebImportActivity.kt` 的顶栏差异是标题/描述本地化与 action 接线；`CampusTopActions` 仍是同一 `KitTopBarIconButton` 样式。`Theme.kt` 的 AMOLED/Monet 修复、`BlurredBar` 等未改回。
- Material(MD3) 顶栏文件：`app/src/main/java/com/sztu/life/timetable/ui/TimetablePage.kt`（EmptyTimetablePage 的 `LargeFlexibleTopAppBar`）、`timetable/ui/TimetableScreen.kt`（MaterialTimetableHeader 的 Material3 `TopAppBar`）、`ovolife/app/ui/screen/settings/SettingsMaterial.kt`（`TopBar`/`LargeFlexibleTopAppBar`）、`campuscard/CampusCardPage.kt`（CampusCardMaterial 的 `LargeFlexibleTopAppBar` + Material `CampusTopActions`）、`timetable/importer/WebImportActivity.kt`（Material3 `TopAppBar`），以及共享的 `ui/KitTopBarIconButton.kt`。
- Miuix 顶栏文件：`TimetablePage.kt`（MiuixScaffold + BlurredBar + Miuix `TopAppBar`/`largeTitle`）、`TimetableScreen.kt`（Miuix `TimetableHeader` + `BlurredBar`）、`SettingsMiuix.kt`（BlurredBar + Miuix `TopAppBar`）、`CampusCardPage.kt`（CampusCardMiuix + BlurredBar + Miuix `TopAppBar`/`CampusTopActions`），以及共享 `BlurredBar`/`rememberBlurBackdrop`/`KitTopBarIconButton`。
- 审计与 AI 重设计的边界：审计 `c70da14` 没有重画 Material/Miuix 顶栏的内部样式；唯一造成基准→当前顶栏视觉差异的是外层 Scaffold 的 inset padding。T1–T8、R1–R3 也未改顶栏样式。基准之前的 top bar 重构 commit（`51e89a3`/`c5fddfb`/`59bd2cf`/`c67ad45`/`6bfcf96`，以及校园卡 `21711b7`/`02d67ba`/`4cbf451`/`b67b4e3`）都已包含在基准内，未在本轮撤销；没有恢复 Home/Permission 页面，T1 删除结果保留。
- 最小恢复：仅修改 `MainActivity.kt` 外层 `Scaffold` 的 `contentWindowInsets`，从完整 systemBars 改为 `Bottom + Horizontal`，使顶栏不再被外层重复施加状态栏 top inset；仍使用 `innerPadding`，保留审计的底部/水平部署行为与 lint 兼容。没有整文件 revert 基准，也没有改动数据/安全/权限/导入逻辑。
- 验证：
  - 基准/修复后截图对比与 Material/Miuix 主题矩阵：`round3-r4-topbar-compare.png`、`round3-r4-theme-matrix.png`。
  - 矩阵（`round3-r4-matrix.txt`）：Material/Miuix × light/dark/AMOLED/Monet，覆盖课表/设置/校园卡顶栏；标题存在且位置按 UI 模式一致；所有组合 fatal=0。Material 顶栏标题 bounds `[43,231][...,367]`，Miuix `[68,200][...,321]`。
  - 旋转：Material dark 与 Miuix dark 横屏顶栏仍存在、无 FATAL/Resources$NotFound（`round3-r4-rotation.txt`）。
  - 全量门禁：unit 102/0，connected 34/0，lint/assembleDebug 通过（`round3-r4-gates.log`）；release 构建成功且 unsigned（`round3-r4-release.txt`）。
- 备份/回滚：R4 仅 1 个源文件修改，完整 diff 见对应 commit。底部/水平审计 padding 保留；如果未来要求连底栏也回到基准，需要另行确认，不属于本次“只恢复顶栏”范围。

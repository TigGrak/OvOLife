# 修复进度

更新时间：2026-12-14（Round 2 / T1–T8 收尾）

## 当前结论

T1–T8 全部完成并分别提交；硬性清单为 **86 verified / 1 blocked / 0 open / 0 in_progress**。唯一 blocked 为 P2-09（下一学期校历未发布，D9）。上一轮 G1–G6 的交付基线为 commit `c70da14`。

## 任务与提交

| 任务 | commit | 结果 |
| --- | --- | --- |
| 基线 | `c70da14` | Round 2 开始前全量门禁：单测 94/0、connected 43/0、lint/assembleDebug 通过 |
| T1 删除 Home/Permission | `e371927` | 删除死页面/死路由/模板权限逻辑与对应测试；三页导航与可见登录仍可达；单测 89/0、connected 24/0 |
| T2 权限清理与电池优化入口 | `0bf06be` | 保留安装/电池优化/通知/精确闹钟/开机/FGS 权限；删除未用权限；电池优化状态入口；P1-15 复测；connected 26/0 |
| T3 精确闹钟 | `43327bd` | 权限引导/状态、权限变化接收器、未授权降级；单测 93/0；ADB allow/deny、重排、开机、清课表验证 |
| T4 删除泄露 Cookie | `313644b` | 删除 `.tools/jwtest/cookies.txt`；检查可用 git 历史未发现该文件；提醒改密码 |
| T5 唯一主线与文档 | `750bc89` | D1/D2 resolved；D3 deferred；README/decisions/fix-plan 更新；aapt2 核对 `com.ovolife` |
| T6 真实账号验收 | `ac9e884` | 教务真实登录/导入/刷新/考试保留/脱敏 fixture；校园卡真实登录、可见 WebView 兜底、退出/重登/60s 自动刷新验证；单测 98/0、connected 26/0 |
| T7 下学期校历 | `6a60976` | P2-09 保持 blocked；手动学期入口可达并显示容错提示；不伪造 2027 数据；connected 26/0 |
| T8 最终回归 | 本次收尾提交（最终 hash 见交付报告） | 最终全量门禁通过；文档/证据/清理完成 |

## 最终门禁

- 命令：`gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest --offline --console=plain`
- 结果：BUILD SUCCESSFUL（`t8-gates.log`）
  - 单测：**98 tests / 0 failures**
  - connected：**26 tests / 0 failures**
  - lint / assembleDebug：通过
- 最终 release：`assembleRelease` 成功；产物为 unsigned（`t8-release-signing.txt`），`apksigner` 报 `DOES NOT VERIFY / Missing META-INF/MANIFEST.MF`；D3 仍 deferred，未伪造正式签名。
- 测试数变化说明：T1 按 D7 明确删除 Home/Permission 死测试，T6 新增真实脱敏 fixture、Cookie 作用域等回归；connected 数量下降不是跳过测试，没有新增失败。

## 真实账号验收摘要

- 教务：通过可见 `WebLoginActivity` 登录成功；修复学校 HTTP 跳转（同域升级 HTTPS）和同名 `JSESSIONID` 被覆盖；真实导入 31 条记录（常规 23 + 考试 8），刷新后 revision 1→2，考试 8 条保留；fixture 已脱敏。
- 校园卡：学号认证真实登录成功并保存加密会话；真实页面为 JS 渲染，静态 HTTP 无二维码；按 T6 约定降级到可见 WebView，已显示真实 QR 图片/余额页并验证 60 秒自动刷新（QR 图片哈希 65 秒后变化）；退出清理会话与学校 WebView Cookie，保留教务会话；重新登录显示新表单并重建会话；仅一个真实账号，未验证不同账号切换。
- 证据均脱敏：没有密码、验证码、Cookie 值、学号/姓名进入仓库、文档、证据或提交信息。真实账号验收后请修改相关账号密码。

## 其他状态

- D1/D2 resolved；D3 deferred（发布前正式 keystore + CI Secret）；D4–D8、D10 resolved；D9/P2-09 blocked。
- 临时 raw HTML、截图、CDP 脚本、Cookie 数据库副本和设备缓存已删除；模拟器验收后停止。
- 仍需用户处理：D3 正式签名（发布前）；P2-09 下一学期官方校历；修改真实账号密码。

## Round 3 任务进度（完成）

| 任务 | commit | 状态 |
| --- | --- | --- |
| 0. 基线与诊断 | `f21518b` 后基线 | 基线通过（98/0、26/0）；`docs/round3-diagnosis.md` 已完成 |
| R1 APK/项目体积 | `4dfcd1d` | 已完成体积诊断、移除未使用 Compose tooling/preview、门禁通过（debug 25,134,340 B） |
| R2 Android Studio Run | `0ebc804` | IDE 日志取证、部署修复文档、手动 installDebug/am start/logcat 验证通过 |
| R3 原生表单+WebView 代填 | `144c407` | 原生表单/受控 WebView/注入与安全测试；真实教务/校园卡登录通过；unit 102/0、connected 34/0 |
| R4 恢复旧顶栏 | 本提交（最终 hash 见交付报告） | 基准 `7fe56fb` 确认；Material/Miuix 顶栏位置恢复；主题矩阵/旋转/全量门禁通过 |

- R2 Android Studio Run：已补脱敏 IDE 日志证据与 `docs/android-studio.md`；当前 debug 包已验证可被 package manager 安装、`run-as` 成功、am start 成功、logcat 无 FATAL；commit 已记录。

- R3 原生表单 + WebView 代填：新增 LoginFormActivity/SztuLoginPages/LoginSessionCapture；真实教务/校园卡登录成功，Cookie 保持按服务隔离，成功捕获后现有 HTTP 同步/兜底不回归；新增 4 单测 + 8 仪器测试，unit 102/0、connected 34/0。commit 已记录。

- R4 顶栏恢复：基准 `7fe56fb`（c70da14^）确认；审计外层 Scaffold 的 top inset 使顶栏下移 63px，恢复为 Bottom+Horizontal 后 Material/Miuix 顶栏位置与基准一致；主题矩阵/旋转无 FATAL；全量 unit 102/0、connected 34/0、release unsigned。commit 已记录。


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

### 2026-12-16 校园码原生读取

真实校园卡页面是 JS 渲染的 HTML 壳，静态 HTML 没有二维码（`RealCampusFixtureTest` 明确断言 `qrSource == null`）；旧隐藏 WebView 抓取已由审计移除，因此原生页面原先固定显示“没有找到校园码图片”并转网页兜底。本次按页面 JS 等价流程实现：`replenishQRcodeWithCycle` 获取当前周期的码队列、`getAccountBalance` 获取真实余额、`createFullCode` 生成完整码串，再用 ZXing 在本地生成二维码 PNG；周期 key/码队列缓存/接口解析均有单测。Cookie 抓取补充 `/user/`、`/user/user/account/`、`/user/createFullCode` 作用域。真实账号登录后校园卡页达到 Ready，二维码控件与余额卡片均显示，不再报错；未记录凭据或二维码内容。全量 115 单测/39 仪器测试通过，lint/assembleDebug 通过。新增依赖 `com.google.zxing:core:3.5.4`。

二维码颜色现由主题 token 驱动：前景取 onBackground，背景取 surfaceHigh，外卡片仍用主题 surface；Miuix、MD3、Monet、深色/浅色/AMOLED 切换时都会自动重绘，不再硬编码白底黑码。二维码生成从 HTTP 层移到 UI 层，按当前主题颜色编码。新增设备测试校验前景/背景色确实应用到 Bitmap。

### 2026-12-16 刷新弹窗退出动画与性能诊断

刷新时弹出的登录/失败卡片由条件组合持有：点击空白后父级立即把 AppDialog 从组合树移除，导致 Material/Miuix 的退出动画来不及播放。登录卡片改为先 show=false，保留 320ms 让退出动画完成后再回调父级；教务刷新失败卡片改为常驻组合、只切换 show，并在退出期间保留文案。AppDialog 现有 Material fade/scale 与 Miuix OverlayDialog 动画因此能正常播放。

性能：用户手机当时运行的是 DEBUGGABLE/TEST_ONLY 调试包（无 R8）。同一导航序列实测 debug 抖动帧 33.14%、50 分位 26ms；同代码 release 测试包降至 2.38%~2.49%、50 分位 12~14ms。手机当时内存余量约 280MB、swap 使用约 8.7GB，也会加重系统级卡顿。结论：主要瓶颈是 debug 构建，应使用 release 包做性能验证。


### 2026-12-16 登录卡片提交态与刷新状态

登录卡片提交后会通知父页面 loginBusy：教务顶栏刷新按钮在登录进行中显示主题色 spinner 并拒绝再次触发，校园卡顶栏同样生效。用户点空白处时，如果正在提交则把卡片最小化而不是销毁 WebView，登录继续；成功后父页面自动刷新，失败则 Toast 并复位。显式取消/返回仍会中止、清理 WebView Cookie 并复位。教务 Cookie 清理补充 uth.sztu.edu.cn，避免取消登录后下一次卡片直接进入已认证系统而一直等待登录表单。卡片加载 spinner 改用主题的 onSurfaceVariant，不再使用默认紫色 primary。


### 2026-12-16 登录卡片 Cookie 域清理与刷新 spinner 真机确认

真机排查到 WebView 里存在 .auth.sztu.edu.cn domain-scoped SSO Cookie，之前的清理只过期 host-only Cookie，无法删除它们，导致登录卡片重开时仍自动进入已认证系统。WebCookieCleaner 现在对每个目标主机同时过期 host-only 与 Domain=.<host> Cookie，并保留原有站点隔离；真机清域后登录卡片恢复正常显示登录表单。提交测试凭据后点空白处，卡片最小化，顶栏显示主题 spinner 且不能再次点击；Material 顶栏 spinner 颜色也对齐为 onSurfaceVariant。


### 2026-12-16 课表登录后未刷新

定位到登录后跳转页仍是 `xsMain.htmlx`：c70da14 前的 AutoImportRunner/HeadlessTimetableFetcher 都按 `xsMain.htmlx` 判定登录成功；后续审计把 `SztuUrls.isJwxtReadyUrl` 收窄为精确 `.jsp` 路径，遗漏 `.htmlx`，导致 LoginCard/WebLoginActivity 不触发 finishWithSession，自然也不会调用课表刷新。已将 `xsMain.htmlx` 和 `xsMain_new.htmlx` 加入 ready 路径并补单测。

### 2026-12-16 课程提醒偶发失败

真机检查发现提醒已开启、通知权限已授予且已加入电池优化白名单；电池白名单使 `canScheduleExactAlarms()` 返回 true，但 OPPO/ColorOS 仍把 `setExactAndAllowWhileIdle` 排成 1 小时窗口（`dumpsys alarm`: `window=+1h0m0s0ms`、`exactAllowReason=allow-listed`），提前 15-30 分钟的提醒可能落到很晚。改用 `setAlarmClock` 后真机全部 16 条提醒变为 `window=0`。另外无精确权限时 fallback 改为 `setWindow(..., 600000, ...)`（10 分钟窗口）；并增加系统时间/时区/日期变化重排、调度串行化以及临时 Store listener 关闭。

### 2026-12-16 移除 AMOLED 主题选项

Material 和 Miuix 的主题设置都移除了 AMOLED 选项，`ColorMode` 不再保留可选 AMOLED 枚举；旧版本存下的 `color_mode=6` 在仓库、主题读取和 ColorMode.fromValue 中统一迁移为 DARK，避免旧用户停在一个已不存在的选项。Material 不再向 MaterialKolor 传 isAmoled，Miuix TabRow 只保留 system/light/dark 三个基础项（Monet 仍由切换开关映射到对应 Monet 模式）。

### 2026-12-16 非本周课表时间胶囊

WeekGrid 原先无条件绘制左侧 HH:mm 时间胶囊，非本周页面 todayIndex=-1 只隐藏了当前日时间横线，胶囊仍显示。现在按 `today in dates` 判断当前周，仅当前周绘制时间胶囊；当前日时间线仍只画在当天列。模拟器验证 Week 1 有时间胶囊，切到 Week 2 后胶囊消失。

### 2026-12-16 课表具体教室丢失

教务课表单元格的地点实际分为两行：`【C-5公共教学楼】` 和 `C-5-226`。SztuTimetableTablesParser/TimetableHtmlParser 之前取周次行后第一行，导致课表只剩带【】的楼名。新增 TimetableRoomParser：优先取第二行具体教室，并统一去掉【】；没有第二行时回退到第一行并去括号。旧“教室在周次前”的布局保留 fallback。RealJwxtFixtureTest 增加无【】和具体教室断言。

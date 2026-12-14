# 必须由用户决策/确认的事项

> 这些事项不阻塞其他任务；以下为执行时的默认方案，待用户确认后可调整。影响代码的默认方案均在记录中注明，便于回滚。

| ID | 决策项 | 背景 | 默认执行方案（本次采用） | 状态 |
| --- | --- | --- | --- | --- |
| D1 | 唯一发布主线 | 工作区有根工程、ksu-app、OvOLife 三套实现；ksu-app 与 OvOLife applicationId 相同 | 以 `OvOLife/` 为唯一主线；`ksu-app/` 标记归档，不再新增功能；根工程标记 0.9.x 历史线 | resolved：用户确认 OvOLife 为唯一发布主线，根工程 0.9.x 与 ksu-app 归档（T5） |
| D2 | applicationId 冲突解决 | ksu-app 与 OvOLife 均为 `com.ovolife`，会导致覆盖安装/降级失败 | 本次将 ksu-app 的 `applicationId` 改为 `com.ovolife.archive` 并在 README 标明归档；不改 OvOLife | resolved：OvOLife 保持 com.ovolife；ksu-app 归档为 com.ovolife.archive，不构建不发布（T5） |
| D3 | 正式签名证书与发布流水线 | dist 的 release APK 均为 Android Debug 证书，不能上架 | 不在仓库保存正式 keystore；新增 `docs/signing.md` 与 Gradle 可选 signingConfig（缺证书时 release 不再使用 debug 签名，只产物 unsigned 并失败/提示）；正式证书由用户在本地/CI Secret 注入 | deferred：发布前需正式 keystore + CI Secret；当前 release 为 unsigned（T5） |
| D4 | 商店合规权限取舍 | OvOLife 声明 `REQUEST_INSTALL_PACKAGES`（自更新）与 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`；ksu-app 残留存储/麦克风/悬浮窗 | 保留自更新所需的 `REQUEST_INSTALL_PACKAGES` 并在文档说明；移除未使用的电池优化白名单权限（改为用户手动设置，不做静默白名单请求）；ksu-app 归档不改其权限但 README 提示 | resolved：D4 用户决定走 GitHub 分发，保留安装/电池优化权限，删除未使用权限（T2） |
| D5 | 精确提醒权限 | 课程提醒要准时需要 AlarmManager 精确闹钟；Android 12+ 需 `SCHEDULE_EXACT_ALARM` 特殊权限/或非精确降级 | 新增 `SCHEDULE_EXACT_ALARM`，无权限时降级 `setAndAllowWhileIdle` 并在设置提示；若用户不希望新增权限，可改回 WorkManager 方案 | resolved：用户确认 Android 12+ 保留 SCHEDULE_EXACT_ALARM，并实现引导/降级（T3） |
| D6 | 密码存储与后台自动登录 | 当前用 Keystore 加密保存密码并自动登录；新架构仅保存会话 Cookie，过期后要求重新登录（2FA/验证码场景无法后台自动登录） | 默认不再为教务/校园卡保存密码；保存加密的会话 Cookie；会话失效时发通知引导重新登录；旧密码数据在迁移后清除或不再读取 | resolved：仅保存会话 Cookie，不默认保存密码（T5） |
| D7 | Home / 权限页去留 | 审计发现 `HomePager`、`PermissionScreen` 无生产入口，相关 UI 测试只测不可达代码；删除会改变测试范围 | 暂保留代码和测试，标记为 blocked 待产品决定；当前生产三页为主界面 | resolved：用户决定删除 Home/Permission、死代码、测试与模板权限逻辑（T1） |
| D8 | `.tools` 中的真实会话 Cookie 与缓存清理 | `.tools/jwtest/cookies.txt` 含 `JSESSIONID`，清理属于不可逆操作 | 未删除；保留原样并在 P2-40 记录 blocked，等待用户确认后再清理 | resolved：用户确认删除 cookies.txt 并视为已泄露（T4）；验收后修改密码 |
| D9 | 学期日历下一学期数据 | `semesters.json` 仅含 2026-2027-1；2027-01-17 后无法命中；下一学期官方日期未提供 | 客户端已实现 schema/日期/周一校验、ETag 缓存与本地回退；不编造下一学期日期，标记 P2-09 blocked | blocked：下一学期校历未发布；不伪造学期数据（P2-09） |
| D10 | 真实学校账号/2FA 与真正校园卡页面结构 | 模拟器无法登录真实教务/校园卡；可见 WebView 已实现，HTTP 解析按当前页面结构实现 | P1-02/03/04/17/18、P2-14/15/16 等真实登录相关验证以单测/模拟器可见登录页为证据，真实抓取需用户提供测试账号后手工验收 | resolved（T6）：真实教务/校园卡登录验收完成；校园卡 QR 为 JS 渲染，按用户约定走可见 WebView 兜底；未用第二个账号测试切换账号 |

## 未决事项影响

- D3 未确认前：release 构建验证只能对 debug/unsigned 产物进行，`assembleRelease` 可能失败或产出 unsigned，属预期。
- D6 导致“不打开 App 自动续登”能力减弱：这是为满足“不默认保存明文密码做后台自动登录”和安全边界的有意取舍。
- D2 若用户选择保留双壳，需要重新设计两个 applicationId/签名与发布渠道。







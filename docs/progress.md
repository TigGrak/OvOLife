# 修复进度

更新时间：2026-12-14（收尾阶段）

## 当前项
- 全部代码修复、本地化、单测、lint、assembleDebug、connectedDebugAndroidTest 与 ADB 关键验收已完成。
- 硬性清单：84 verified / 3 blocked / 0 open / 0 in_progress（详见 `hard-checklist.md`）。

## 已完成
- 基线：模拟器 emulator-5554（API 37，x86_64），测试/构建/仪器测试/安装记录在 `docs/adb-evidence/00-baseline-*`。
- G1：考试合并保留、手动导入解析修复、revision 递增、TimetableStore 监听/备份、校园卡二维码刷新、退出登录清理。
- G2：AlarmManager 跨日/精确提醒 + 每日补排 + 开机重排；设置入口二次触发修复；通知权限（Miuix+Material）；清除课表取消提醒/清会话。
- G3：删除 debug 自动下载；下载长度/SHA-256/APK 签名验证；安装 Activity/通知 PendingIntent；下载互斥/截断/后台线程 Toast 修复；安装权限循环修复；更新检查状态/预发布比较/并发修复。
- G4：可见 `WebLoginActivity`（SSO/验证码/2FA）；`SessionCookieJar` + `SecureSessionStore` 按服务隔离；`JwxtClient`/`TimetableImporter` 与 `CampusCardHttpClient` 走 OkHttp；删除全部隐藏 WebView 抓取；WebView init/onRenderProcessGone/销毁处理；移除全局 `removeAllCookies/deleteAllData`。
- G5：OvOLife 为唯一主线；ksu-app 归档并改 `com.ovolife.archive`；根 LICENSE、OvOLife/ksu-app 第三方声明、签名文档、隐私文档、CI、README/dist 清单已更新；release 不再回退 debug 签名（输出 unsigned）。
- G6：本地化 120 个字符串键（en/zh-CN/zh-TW/zh-HK），移除硬编码中文；死代码/未用依赖（glance/apksign）清理；UI 单时钟 ticker + 课程预分组；单元/仪器测试扩充。
- 单测：最终 94 tests / 0 failures。lint：通过。assembleDebug：通过。connectedDebugAndroidTest：43 tests / 0 failures。release：组装成功，输出 unsigned（final-gate.log / final-connected-results.xml / final-release.log）。
- 最终冒烟：最终 debug APK 安装、清数据、冷启动与可见登录页启动成功（final-install-smoke.txt / final-visible-login-smoke.txt / final-visible-login.png）；无崩溃日志。
- 临时根目录 `docs/adb-evidence` 已清理；模拟器已停止。

## 未完成
- 无 open/in_progress 清单项。

## Blocked
- P2-09：下一学期官方校历数据缺失（D9）。
- P2-27：Home/Permission 页面去留属产品决策（D7）。
- P2-40：`.tools/jwtest/cookies.txt` 含真实会话 Cookie，删除需用户确认（D8）。

## 下一步
- 交付完成；后续仅按 D3/D7/D8/D9/D10 等用户决策处理 blocked 项。

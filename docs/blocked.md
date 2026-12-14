# Blocked 记录

> 只有满足用户定义边界的条目才可 blocked。每条必须包含：缺什么、已做什么安全降级、需要用户提供什么、复现步骤、证据路径。

（初始为空；执行过程中新增。）

| ID | 级别 | 阻塞原因 | 缺什么/需要用户提供 | 已做降级 | 复现/验证步骤 | 证据路径 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| P2-09 | P2 | `semesters.json` 只有 2026-2027-1，2027-01-17 后无匹配学期；下一学期官方日期未知 | 学校官方下一学期校历（firstMonday/startDate/endDate/weeks） | 客户端增加 schemaVersion/日期/周一/周数一致性校验、ETag 缓存；无匹配时保持本地 semesterStart 并回退 | `:app:testDebugUnitTest --tests '*SemesterCalendarTest'` 通过；未编造下一年数据 | `app/src/test/java/com/sztu/life/timetable/sync/SemesterCalendarTest.kt`；`docs/adb-evidence/p1-05-reminders.txt` | blocked |
| P2-27 | P2 | Home/Permission 页面无生产入口，是否删除或接回属于产品决策 | 用户决定保留（隐藏）/接回/删除；删除将调整对应 UI 测试 | 暂保留代码与测试，接入已验收的三页结构；相关 UI 不是当前生产入口 | 在模拟器从主界面无法进入 Home/Permission；见 `docs/adb-evidence/current-ui.xml` 仅有课表/校园卡/设置三页 | `docs/adb-evidence/current-ui.xml`、`docs/decisions.md` D7 | resolved (T1) |
| P2-40 | P2 | `.tools/jwtest/cookies.txt` 含真实 JSESSIONID，删除属不可逆操作 | T4 已删除 `.tools/jwtest/cookies.txt`；文件含真实 JSESSIONID，按已泄露处理 | 已删除；提醒用户在删除后修改相关账号密码（若尚未修改） | 未删除其他 .tools 文件；只在可用 git 仓库检查历史，未发现 cookies.txt/jwtest | 文件系统检查：cookies.txt 不存在；git log -S/--name-only 检查 | resolved (T4; treated as leaked) |

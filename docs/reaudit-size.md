# R1 体积分解 · 2026-12-16

相同 SDK 37、Gradle 9.7.1、AGP 9.4.1。before 为 5fb2b8e，r1 含 A–D 修复。单位 B。

|构建|基线|裁剪后|压缩 DEX 前 → 后|未压缩 DEX 前 → 后|
|---|---:|---:|---:|---:|
|debug|25,169,192|18,560,580|24,894,126 → 18,285,727|80,110,644 → 49,196,692|
|unsigned release|2,577,395|2,579,339|2,403,221 → 2,405,271|5,011,520 → 5,013,236|

debug 缩小 26.26%。release 原本有 R8 和资源收缩，净增 1,944 B。两者均无 lib，按 ABI 拆分没有收益。debug 的 resources.arsc、assets、res 压缩后分别占 100008、65082、21461 B。release 对应 77768、68443、8577 B。

[明细](adb-evidence/reaudit-size.txt) 的分区列依次为条目数、ZIP 压缩字节、解压字节，来自 Python zipfile。每组随后列出 apkanalyzer dex packages --defined-only 的包大小前十（跳过宽泛父包，消除嵌套重复），并单列图标和 ZIP 条目前十。包估值不能直接与 ZIP 相加。release 已混淆，按 APK 条目判断实际占用，包名不能反推原依赖。apkanalyzer apk file-size 核对文件长度。

基线 debug 前十为 Material Icons、Miuix、Material3、Foundation、Compose UI、kotlinx、Kotlin、Compose Runtime、com.ovolife.app、AndroidX Core。图标 DEX 估值从 13,689,653 降到 303,066。保留 core，扩展包改为编译同版官方源码中引用的 44 个向量。首次同步需下载 sources，新增扩展图标需同步更新 app/build.gradle.kts 列表。后续优先审计 Miuix icon 的实际引用，再按 release mapping 评估功能成本。保留双 UI 和 OkHttp 公共后缀数据。

## 磁盘与索引

按文件逻辑长度抽样，父目录总计约 24.58 GiB，主线约 392 MiB（含 app/build 369 MiB），父 build 146,212 B，dist 17.55 MiB。.tools 13.54 GiB，其中模拟器 6.86 GiB，另有 C 盘 Studio AVD 11.59 GiB，路径不同。父 .gradle-home、.gradle-home-gradle97 分别 3.70、4.24 GiB。本轮临时 .gradle-home-reaudit 测时 1.96 GiB，之后还会随编译增长。构建与 AVD 在写入，非同一时点快照。

Studio 实际根为 OvOLife，Project 面板显示 app/build 排除色。父目录的工具链、缓存、dist 和 AVD 均在内容根外。若另开父工程，在 Project 中将这些目录 Mark Directory as → Excluded，gitignore 仅控制版本管理。停机备份后用 Device Manager 在用户 AVD 目录新建并验证替代实例，避免手改路径。可按需执行 :app:clean 清理可重建输出。停用缓存前核实离线依赖，保留原 AVD、工具链和分发包。

# OvOLife 独立重审 · 2026-12-16

起点 5fb2b8e。A–H 对应委托分组，R 为本轮专项。文件省略 .kt。部分/open 表示证据尚不完整，不继承此前轮次结果。verified 需本轮测试和适用验收同时成立。
证据简写 X 指 docs/adb-evidence/reaudit-X.txt。基线 base9，单测 102、设备 34、lint 0 错误 92 警告。
|ID|来源|级别|问题|触发方式|涉及文件|当前代码实际状态|根因|修复方案|测试|adb/Android Studio 验收|证据|状态|
|---|---|---|---|---|---|---|---|---|---|---|---|---|
|A1|A|P1|校园码刷新|换第二张图|CampusCardPage,CampusCardController|部分|待核|待核|待跑|待验|—|open|
|A2|A|P1|导入列错位|跨行表头|TimetableHtmlParser|部分|待核|待核|待跑|待验|—|open|
|A3|A|P1|同格漏课|同格两课|SztuTimetableTablesParser|部分|待核|待核|待跑|待验|—|open|
|A4|A|P1|快照覆盖|空解析|WebImportActivity,TimetableMerge|部分|JS 回调迟到|校验存活、当前页和非空结果|解析测试|生命周期测试，待导入中返回|C|fixed|
|A5|A|P1|考试擦除|日常刷新|TimetableImporter|部分|旧快照可能漏考试|同一保存入口读最新值合并|TimetableMergeTest|设备保存保留考试，缺三入口实网|A|fixed|
|A6|A|P1|考试擦除|后台同步|TimetableSyncWorker|部分|旧快照可能漏考试|同一保存入口读最新值合并|TimetableMergeTest|设备保存保留考试，缺三入口实网|A|fixed|
|A7|A|P1|考试擦除|手动导入|WebImportActivity|部分|旧快照可能漏考试|同一保存入口读最新值合并|TimetableMergeTest|设备保存保留考试，缺三入口实网|A|fixed|
|A8|A|P1|提醒只排今天|次日有课|ReminderPlanner|verified|日界及清表后残留|14 天滚动计划与清表撤销|ReminderPlannerTest|futureRemindersAreRegisteredAndCleared 两个未来提醒及清除|D2|verified|
|A9|A|P1|跨日不重排|午夜或重启|ClassReminderReceiver|部分|待核|待核|待跑|待验|—|open|
|A10|A|P1|Doze 与精确权限|撤销或授予|ReminderScheduler,ReminderAlarmPolicy|部分|检查到调度之间可能收回权限、通知设置失真|SecurityException 降级，恢复时核通知|ReminderAlarmPolicyTest|设备注册清除，缺 Doze 实测和系统撤权|D2|fixed|
|A11|A|P1|设置入口失效|二次进入两服务|SettingsScreen,MainActivity|部分|Pager 回收时初值吞事件|CAS 消费请求|全量|待双入口点击|A|fixed|
|A12|A|P1|前台快照过期|后台写入|TimetableScreen|verified|跨实例监听异步，旧值参与合并|串行读取持久快照并递增|TimetableMergeTest|TimetableStoreInstrumentedTest 双实例及旧写者|A|verified|
|A13|A|P1|revision 固定|连续保存|TimetableStore|verified|跨实例监听异步，旧值参与合并|串行读取持久快照并递增|TimetableMergeTest|TimetableStoreInstrumentedTest 双实例及旧写者|A|verified|
|A14|A|P1|退出残留|退出后重进|CampusCardController,SecureAccountStore|部分|旧响应重写及吞取消|按服务比较快照，限制协议端口，传播取消|SessionCookieJarTest|CampusCardLogoutTest，待真实会话|A|fixed|
|B1|B|P1|摘要|错误 SHA-256|ApkVerifier|部分|摘要缺失放行、签名取交集、零长度放行|双入口要求摘要、签名集合全等、非空且长度匹配|UpdateDownloadValidationTest|ApkVerifierTest，未测异签新版本与传输中断|B|fixed|
|B2|B|P1|签名|异签包|ApkVerifier|部分|摘要缺失放行、签名取交集、零长度放行|双入口要求摘要、签名集合全等、非空且长度匹配|UpdateDownloadValidationTest|ApkVerifierTest，未测异签新版本与传输中断|B|fixed|
|B3|B|P1|包名|其他包|ApkVerifier|verified|需拒异包与旧版|保留包名及版本校验|ApkVerifierHashTest|sameVersionAndOtherPackageAreRejected|B|verified|
|B4|B|P1|版本|降级包|ApkVerifier|verified|需拒异包与旧版|保留包名及版本校验|ApkVerifierHashTest|sameVersionAndOtherPackageAreRejected|B|verified|
|B5|B|P1|后台启动安装|下载完成|UpdateDownloadService|部分|待核|待核|待跑|待验|—|open|
|B6|B|P1|Toast 线程|下载异常|UpdateDownloadService|部分|待核|待核|待跑|待验|—|open|
|B7|B|P1|通知点击|完成下载|UpdateDownloadService|部分|待核|待核|待跑|待验|—|open|
|B8|B|P1|长度|截断响应|UpdateDownloader|部分|摘要缺失放行、签名取交集、零长度放行|双入口要求摘要、签名集合全等、非空且长度匹配|UpdateDownloadValidationTest|ApkVerifierTest，未测异签新版本与传输中断|B|fixed|
|B9|B|P1|并发写|重复下载|UpdateDownloadService|部分|待核|待核|待跑|待验|—|open|
|B10|B|P1|死接收器|检查注册|AndroidManifest.xml|部分|待核|待核|待跑|待验|—|open|
|B11|B|P1|debug 旧包|启动检查|MainActivity|部分|待核|待核|待跑|待验|—|open|
|B12|B|P1|安装设置循环|拒绝返回|UpdateInstallActivity|部分|待核|待核|待跑|待验|—|open|
|C1|C|P1|注入边界|伪域或重定向|SztuLoginPages,LoginCard|verified|成功地址子串与注入范围过宽|双层服务源白名单与路径匹配|SztuLoginPagesTest、SessionCookieJarTest|LoginInjectionInstrumentedTest|C|verified|
|C2|C|P1|清理范围|双服务退出一个|WebCookieCleaner|verified|全局清理风险|服务定向清理|SessionCookieJarTest|WebCookieCleanerInstrumentedTest 双向|C|verified|
|C3|C|P1|延迟回调保存|中途取消导入|WebImportActivity|部分|JS 回调迟到|校验存活、当前页和非空结果|解析测试|生命周期测试，待导入中返回|C|fixed|
|C4|C|P1|登录弹窗取消|返回|LoginCard|部分|JS 回调迟到|校验存活、当前页和非空结果|解析测试|生命周期测试，待导入中返回|C|fixed|
|C5|C|P1|初始化与取消泄漏|初始化异常或旋转|LoginCard|部分|待核|待核|待跑|待验|—|open|
|C6|C|P1|渲染崩溃|renderer gone|WebLoginActivity,WebImportActivity|部分|待核|待核|待跑|待验|—|open|
|D1|D|P1|通知假开启|API33+ 拒绝|SettingsMaterial,SettingsMiuix|部分|检查到调度之间可能收回权限、通知设置失真|SecurityException 降级，恢复时核通知|ReminderAlarmPolicyTest|设备注册清除，缺 Doze 实测和系统撤权|D2|fixed|
|D2|D|P1|直接启动冲突|锁屏重启|AndroidManifest.xml,TemplateApplication|部分|待核|待核|待跑|待验|—|open|
|D3|D|P1|包与版本冲突|核对归档|build.gradle.kts|verified|历史模板与签名风险|单 app，归档 ID 单独，release 无密钥不签|TemplateConfigurationTest|apksigner 未签、模拟器主包安装|base9、D2|verified|
|D4|D|P1|命名空间残留|合并清单|app/build.gradle.kts|verified|历史模板与签名风险|单 app，归档 ID 单独，release 无密钥不签|TemplateConfigurationTest|apksigner 未签、模拟器主包安装|base9、D2|verified|
|D5|D|P1|release 调试签名|无密钥构建|app/build.gradle.kts|verified|历史模板与签名风险|单 app，归档 ID 单独，release 无密钥不签|TemplateConfigurationTest|apksigner 未签、模拟器主包安装|base9、D2|verified|
|D6|D|P1|授权文件|检查分发|LICENSE,THIRD_PARTY_NOTICES.md|部分|待核|待核|待跑|待验|—|open|
|H1|H|P1|考试保留与合并|多次更新|TimetableMerge|部分|旧快照可能漏考试|同一保存入口读最新值合并|TimetableMergeTest|设备保存保留考试，缺三入口实网|A|fixed|
|H2|H|P1|revision 与并发|多写者|TimetableStore|verified|跨实例监听异步，旧值参与合并|串行读取持久快照并递增|TimetableMergeTest|TimetableStoreInstrumentedTest 双实例及旧写者|A|verified|
|H3|H|P1|Cookie 隔离|同域服务|SessionCookieJar|部分|旧响应重写及吞取消|按服务比较快照，限制协议端口，传播取消|SessionCookieJarTest|CampusCardLogoutTest，待真实会话|A|fixed|
|H4|H|P1|可见兜底|挑战或改版|WebLoginActivity|部分|待核|待核|待跑|待验|—|open|
|H5|H|P1|闹钟降级与重排|权限变化|ReminderScheduler|部分|检查到调度之间可能收回权限、通知设置失真|SecurityException 降级，恢复时核通知|ReminderAlarmPolicyTest|设备注册清除，缺 Doze 实测和系统撤权|D2|fixed|
|H6|H|P1|权限清理|合并清单|AndroidManifest.xml|部分|待核|待核|待跑|待验|—|open|
|H7|H|P1|教务真实回归|登录同步注销|JwxtClient|部分|认证站连接断开|保持 HTTPS，允许重试|模拟 DOM 提交通过|auth TLS EOF，本次未完成登录|cards-ui|blocked|
|H8|H|P1|校园卡真实回归|登录刷新注销|CampusCardHttpClient|部分|待核|待核|待跑|待验|—|open|
|H9|H|P1|fixture 脱敏|扫描资源|app/src/test|部分|待核|待核|待跑|待验|—|open|
|H10|H|P1|CI|工作流检查|.github|部分|待核|待核|待跑|待验|—|open|
|H11|H|P1|文档与许可|对照构建|README.md,LICENSE|部分|待核|待核|待跑|待验|—|open|
|R1|R|P2|体积|分析两变体与目录|app/build.gradle.kts|verified|全量扩展图标进入 debug DEX|按需构建 44 个向量|107 单测，lint 0/92|38 设备，Studio 同步成功|R1b、reaudit-size.md|verified|
|R2|R|P1|Studio Run|IDE 冷启动及重跑|.idea,docs/android-studio.md|部分|待核|待核|待跑|待验|—|open|
|R3|R|P1|原生代填|双服务验证码与提交|LoginCard|部分|整页 Activity 与网页识别耦合|页面内 AppDialog，受控代填，可读验证码与重试|SztuLoginPagesTest|双风格双入口 MainActivity 返回，未实账|card2、cards-ui|fixed|
|R4|R|P1|两套顶栏|对照 7fe56fb 与主题矩阵|MainActivity,TimetablePage,SettingsMaterial,SettingsMiuix,CampusCardPage,WebImportActivity,KitTopBarIconButton|部分|待核|待核|待跑|待验|—|open|
|E1|E|P2|起算日|按周反推|WeekMath|部分|待核|待核|待跑|待验|—|open|
|E2|E|P2|旧值覆盖|切换学期|SemesterCalendar|部分|待核|待核|待跑|待验|—|open|
|E3|E|P2|手动入口|设置日期|FeatureSettingsSection|部分|待核|待核|待跑|待验|—|open|
|E4|E|P2|单双周|单片机原理|WeekSpecParser|部分|待核|待核|待跑|待验|—|open|
|E5|E|P2|多段节次|不连续区间|TimetableHtmlParser|部分|待核|待核|待跑|待验|—|open|
|E6|E|P2|Diff 教师周次|仅改一项|TimetableDiff|部分|待核|待核|待跑|待验|—|open|
|E7|E|P2|后台比较|同名课程变化|TimetableSyncWorker|部分|待核|待核|待跑|待验|—|open|
|E8|E|P2|主线程请求|刷新学期|SemesterApi|部分|待核|待核|待跑|待验|—|open|
|E9|E|P2|契约与日期|坏 schema|SemesterCalendar|部分|待核|待核|待跑|待验|—|open|
|E10|E|P2|缓存|断网|SemesterApi|部分|待核|待核|待跑|待验|—|open|
|E11|E|P2|校历缺失|下一学期|SemesterApi|部分|待核|待核|待跑|待验|—|open|
|E12|E|P2|损坏 JSON|坏快照|TimetableStore|部分|待核|待核|待跑|待验|—|open|
|F1|F|P2|清表提醒|清表后触发|ReminderScheduler|verified|日界及清表后残留|14 天滚动计划与清表撤销|ReminderPlannerTest|futureRemindersAreRegisteredAndCleared 两个未来提醒及清除|D2|verified|
|F2|F|P2|同步拉回|清表时同步|TimetableSyncWorker|verified|同步晚到|清表令请求代次失效|TimetableMergeTest|delayedRefreshCannotUndoClearOrAnotherImport|A|verified|
|F3|F|P2|日期冻结|跨周午夜|TimetablePage|部分|待核|待核|待跑|待验|—|open|
|F4|F|P2|后台刷新|退后台|CampusCardController|部分|待核|待核|待跑|待验|—|open|
|F5|F|P2|旋转停更|旋转恢复|CampusCardPage|部分|待核|待核|待跑|待验|—|open|
|F6|F|P2|固定等待|慢登录|LoginCard|部分|整页 Activity 与网页识别耦合|页面内 AppDialog，受控代填，可读验证码与重试|SztuLoginPagesTest|双风格双入口 MainActivity 返回，未实账|card2、cards-ui|fixed|
|F7|F|P2|失败清表单|提交失败|LoginCard|部分|整页 Activity 与网页识别耦合|页面内 AppDialog，受控代填，可读验证码与重试|SztuLoginPagesTest|双风格双入口 MainActivity 返回，未实账|card2、cards-ui|fixed|
|F8|F|P2|Widget 返回|进程重启|TodayTimetableWidgetProvider|部分|待核|待核|待跑|待验|—|open|
|F9|F|P2|TOGGLE 导出|外部广播|WidgetActionReceiver|部分|待核|待核|待跑|待验|—|open|
|F10|F|P2|通知入口|点击提醒|ClassReminderNotifier|部分|待核|待核|待跑|待验|—|open|
|F11|F|P2|变更截断|多项变化|SyncChangeNotifier|部分|待核|待核|待跑|待验|—|open|
|F12|F|P2|断网重试|恢复网络|MainActivity|部分|待核|待核|待跑|待验|—|open|
|F13|F|P2|预发布排序|版本比较|VersionComparator|部分|待核|待核|待跑|待验|—|open|
|F14|F|P2|频道并发|切换频道|SettingsViewModel|部分|待核|待核|待跑|待验|—|open|
|F15|F|P2|AMOLED 误判|颜色切换|ColorPaletteScreenMiuix|部分|待核|待核|待跑|待验|—|open|
|F16|F|P2|深色同名|查看标签|ColorPaletteScreenMaterial|部分|待核|待核|待跑|待验|—|open|
|F17|F|P2|Miuix 状态|变更配置|SettingsMiuix|部分|待核|待核|待跑|待验|—|open|
|F18|F|P2|Material 提醒|启用或修改|SettingsMaterial|部分|待核|待核|待跑|待验|—|open|
|F19|F|P2|硬编码|非中文环境|strings.xml|部分|待核|待核|待跑|待验|—|open|
|F20|F|P2|繁体资源|香港台湾|PublishedTranslationsTest|部分|待核|待核|待跑|待验|—|open|
|G1|G|P2|Home 死页|路由与测试|Routes|部分|待核|待核|待跑|待验|—|open|
|G2|G|P2|Permission 模板|清单与测试|TemplateApplication|部分|待核|待核|待跑|待验|—|open|
|G3|G|P2|Markdown|外链与脚本|GithubMarkdown|部分|待核|待核|待跑|待验|—|open|
|G4|G|P2|文件共享范围|检查路径|AndroidManifest.xml|部分|待核|待核|待跑|待验|—|open|
|G5|G|P2|日志隐私|检查诊断输出|LogSanitizer|部分|待核|待核|待跑|待验|—|open|
|G6|G|P2|账号与学期弹窗|点击入口|FeatureSettingsSection|部分|待核|待核|待跑|待验|—|open|
|G7|G|P2|密钥解密竞态|并发访问|SecureAccountStore|部分|待核|待核|待跑|待验|—|open|
|G8|G|P2|无效下载接收器|搜索引用|UpdateDownloadService|部分|待核|待核|待跑|待验|—|open|
|G9|G|P2|无效考试请求|搜索 fetch|SztuExamImporter|部分|待核|待核|待跑|待验|—|open|
|G10|G|P2|Widget 死代码|方法引用|WidgetData|部分|待核|待核|待跑|待验|—|open|
|G11|G|P2|连接释放|异常分支|HttpConnection|部分|待核|待核|待跑|待验|—|open|
|G12|G|P2|混淆规则|release 构建|proguard-rules.pro|部分|待核|待核|待跑|待验|—|open|
|G13|G|P2|未使用依赖|依赖与引用|gradle/libs.versions.toml|部分|待核|待核|待跑|待验|—|open|

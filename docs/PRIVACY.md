# 隐私说明（草案）

OvOLife 是非官方校园工具，与深圳技术大学无隶属或授权关系。本说明描述 OvOLife 当前版本的数据处理方式；正式发布前由发布者复核。

## 处理的数据

- **课表、考试、校园卡余额与二维码**：仅保存在本机，用于界面展示、提醒与小部件。
- **登录会话 Cookie**：在用户于可见 WebView 完成登录后提取，使用 Android Keystore + AES-GCM 加密后保存在本机 SharedPreferences；教务与校园卡分别存储，互不复用。
- **密码**：当前版本不保存新的账号密码；旧版本遗留的加密账号数据仅用于兼容读取，可在“清除课表”或卸载时删除。
- **更新检查**：启用时向 GitHub Releases API 发送请求（包含应用版本相关的标准请求头），用于判断是否有新版本；不上传课表或个人内容。
- **诊断日志**：仅在用户主动点击发送日志时生成并分享；日志只读取本应用进程的 logcat，并对 Cookie/token/password/URL 查询串做脱敏。

## 网络访问

- 教务系统：`jwxt.sztu.edu.cn`（以及学校统一认证域名）用于登录、课表与考试抓取。
- 校园卡平台：`sjdxykt.sztu.edu.cn` 用于登录与余额/校园码抓取。
- 学期日历：`https://ovolife.pages.dev/semesters.json`。
- 更新与依赖资源：GitHub（`api.github.com`、`github.com`、`githubusercontent.com` 等）。

## 权限

- `INTERNET`：访问上述校园与更新接口。
- `POST_NOTIFICATIONS`：课程提醒与课表变更通知。
- `REQUEST_INSTALL_PACKAGES`：应用内更新时打开系统安装器（用户主动触发）。
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`：仅在用户从设置页主动点击“忽略电池优化”时请求系统白名单，用于后台刷新与提醒。
- `SCHEDULE_EXACT_ALARM` / `RECEIVE_BOOT_COMPLETED`：课程提醒准时触发与重启后恢复。
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC`：应用内更新下载进度通知。
- 不申请 `MANAGE_EXTERNAL_STORAGE`、`RECORD_AUDIO`、`ACCESS_NETWORK_STATE` 等未使用权限。

## 删除数据

- 设置 → 清除课表：删除本地课表、考试、已保存的教务会话与提醒。
- 退出校园卡登录：删除校园卡会话并清理对应域的 WebView Cookie。
- 清除应用数据或卸载：删除全部本地数据。

## 第三方

- KernelSU-Style-UI-Kit / KernelSU（GPL-3.0）与 Miuix（Apache-2.0）等组件的声明见 `THIRD_PARTY_NOTICES.md`。

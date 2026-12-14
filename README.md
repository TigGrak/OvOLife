<p align="center">
  <img src="ovolife.svg" width="140" alt="OvOLife logo" />
</p>

<h1 align="center">OvOLife</h1>

<p align="center">
  鸡蛋生活
</p>

<p align="center">
  <a href="https://github.com/TigGrak/OvOLife/releases">下载</a> ·
  <a href="#功能">功能</a> ·
  <a href="#构建">构建</a> ·
  <a href="#隐私">隐私</a>
</p>

OvOLife 提供课表、校园卡、课程提醒与桌面小组件，支持 Miuix 与 Material 3 Expressive 两套界面风格。

当前仅为预览版；发布主线为 `OvOLife/`，根工程与 `ksu-app/` 为历史/归档线。本版本使用可见 WebView 登录 + OkHttp 会话数据层，旧版隐藏 WebView 后台登录已移除。

## 功能

- 课表：15 节次、周次切换、今日高亮与实时时间线、教务系统导入
- 校园卡：学号/密码/验证码登录、余额与校园码、自动刷新
- 提醒：上课提醒、后台同步、桌面小组件
- 主题：Miuix / Material 3 切换、Monet 取色、模糊与悬浮底栏
- 更新：可关闭的启动检查更新，直接读取本仓库 Releases
- 日志：设置页可生成并发送诊断日志，仅在本机处理

## 构建

环境要求：JDK 21+（当前使用 Java 25 / Android Studio JBR，Gradle toolchain 21）；Android SDK 37、Gradle Wrapper。

```bash
# Windows
gradlew.bat :app:assembleDebug

# macOS / Linux
./gradlew :app:assembleDebug
```

首次构建前请在本地创建 `local.properties`（不要提交）：

```properties
sdk.dir=/path/to/Android/Sdk
```

发布包输出：`app/build/outputs/apk/release/OvOLife_v<version>_<code>-release.apk`。正式发布必须在本地 `signing.properties` 或 CI 环境变量提供 keystore（详见 `docs/signing.md`），否则 release 产物为 unsigned，不会回退到 debug 签名。

## 目录结构

```
app/
  src/main/java/com/ovolife/app/   UI Kit 主题、通用组件、设置页
  src/main/java/com/sztu/life/     课表、校园卡、提醒、同步、小组件
  src/main/res/                    资源与图标
gradle/                            Wrapper 与版本目录
```

## 隐私

应用不上传任何个人数据。登录由可见 WebView 完成，登录后的会话 Cookie 使用 Android Keystore + AES-GCM 加密后保存在本机，教务与校园卡按服务隔离；新版本不再保存账号密码。课表与校园卡数据仅在本机处理。仓库不包含账号、密钥或签名文件。诊断日志只包含本进程 logcat 并做 Cookie/token/URL 查询串脱敏。详见 `docs/PRIVACY.md` 与 `docs/signing.md`。

## 许可证

GPL-3.0，详见 [LICENSE](LICENSE)。

---

AI真好用（

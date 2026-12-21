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
  <a href="#隐私">隐私</a> ·
  <a href="TERMS.md">使用条款</a> ·
  <a href="OPEN_SOURCE.md">开源说明</a>
</p>

OvOLife 提供课表、自定义日程、校园卡、课程与日程提醒以及桌面小组件，支持 Miuix 与 Material 3 Expressive 两套界面风格。

## 功能

- 课表：15 节次、周次切换、自定义日程与课次调整、今日高亮与实时时间线、教务系统导入
- 校园卡：可见 WebView 登录（学号/密码/验证码/2FA）、余额与校园码、HTTP 刷新、退出登录清理会话
- 提醒：课程与自定义日程提醒（精确闹钟、备份调度、实时更新）、后台同步、开机重排、桌面小组件
- 主题：Miuix / Material 3 切换、Monet 取色、模糊与悬浮底栏
- 更新：可关闭的启动检查更新，直接读取本仓库 Releases，应用内下载校验与安装权限引导
- 日志：设置页可生成并发送诊断日志，仅在本机处理

## 构建

环境要求：JDK 21+（当前使用 Java 25 / Android Studio JBR，Gradle toolchain 21）；Android SDK 37.2、Gradle Wrapper。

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

发布包输出：`app/build/outputs/apk/release/OvOLife_v<version>_<code>-release.apk`。

## 目录结构

```
app/
  src/main/java/com/ovolife/app/   UI Kit 主题、通用组件、设置页
  src/main/java/com/sztu/life/     课表、校园卡、提醒、同步、小组件
  src/main/res/                    资源与图标
gradle/                            Wrapper 与版本目录
```

## 隐私

开发者不通过本软件收集用户的校园业务数据。设备直接访问学校相关系统，版本检查和校历查询会访问第三方服务。通过登录卡片或网页登录完成认证，登录后的会话 Cookie 使用 Android Keystore + AES-GCM 加密后保存在本机，教务与校园卡按服务隔离。通过教务登录卡片登录并成功读取课表后，教务账号和密码自动以 Android Keystore + AES-GCM 加密保存在本机，用于下次教务登录自动填写，可在设置中忘记；校园卡不保存密码。课表、日程与校园卡数据仅在本机处理。诊断日志只包含本进程 logcat 并做 Cookie/token/URL 查询串脱敏。详见 [docs/PRIVACY.md](docs/PRIVACY.md)。

## 免责声明

本软件为第三方非官方工具，与深圳技术大学及学校任何部门无隶属、授权或合作关系。本软件按“现状”提供，不附带任何明示或默示担保。使用本软件产生的任何直接或间接后果，包括但不限于数据丢失、账号或登录异常、课表/考试/校园卡信息错误或延迟、课程提醒未按时送达及其他现实损失，由使用者自行承担；开发者不承担任何责任。请在使用前自行核实信息并遵守学校相关规定。

## 许可证

GPL-3.0，详见 [LICENSE](LICENSE)。

---

AI真好用（

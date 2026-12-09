<p align="center">
  <img src="ovolife.svg" width="140" alt="OvOLife logo" />
</p>

<h1 align="center">OvOLife</h1>

<p align="center">
  面向深圳技术大学的校园生活应用
</p>

<p align="center">
  <a href="https://github.com/TigGrak/OvOLife/releases"><img src="https://img.shields.io/github/v/release/TigGrak/OvOLife?label=Release&logo=github" alt="Release" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue.svg" alt="License" /></a>
  <img src="https://img.shields.io/badge/Platform-Android%2031%2B-green.svg" alt="Platform" />
  <img src="https://img.shields.io/badge/Kotlin-2.4-purple.svg" alt="Kotlin" />
</p>

<p align="center">
  <a href="https://github.com/TigGrak/OvOLife/releases">下载</a> ·
  <a href="#功能">功能</a> ·
  <a href="#构建">构建</a> ·
  <a href="#隐私">隐私</a>
</p>

OvOLife 提供课表、校园卡、课程提醒与桌面小组件，支持 Miuix 与 Material 3 Expressive 两套界面风格，并在启动时通过 GitHub Releases 检查更新。

## 功能

- 课表：15 节次、周次切换、今日高亮与实时时间线、教务系统导入
- 校园卡：学号/密码/验证码登录、余额与校园码、自动刷新
- 提醒：上课提醒、后台同步、桌面小组件
- 主题：Miuix / Material 3 切换、Monet 取色、模糊与悬浮底栏
- 更新：可关闭的启动检查更新，直接读取本仓库 Releases
- 日志：设置页可生成并发送诊断日志，仅在本机处理

## 构建

环境要求：JDK 17+、Android SDK 37、Gradle Wrapper。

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

发布包输出：`app/build/outputs/apk/release/OvOLife_v<version>_<code>-release.apk`

## 目录结构

```
app/
  src/main/java/com/ovolife/app/   UI Kit 主题、通用组件、设置页
  src/main/java/com/sztu/life/     课表、校园卡、提醒、同步、小组件
  src/main/res/                    资源与图标
gradle/                            Wrapper 与版本目录
```

## 检查更新

设置页提供「检查更新」开关，默认开启。开启时启动会请求：

```
https://api.github.com/repos/TigGrak/OvOLife/releases/latest
```

当 Release 中的 APK 版本号高于当前安装版本时，会提示下载。

## 隐私

应用不上传任何个人数据。学号、密码仅保存在本机 SharedPreferences；课表与校园卡数据仅在本机处理。仓库不包含账号、密钥或签名文件。

## 许可证

GPL-3.0，详见 [LICENSE](LICENSE)。

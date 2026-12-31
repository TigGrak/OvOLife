# OvOLife 开源说明

## 项目与许可证

OvOLife（鸡蛋生活）由 TigGrak 维护，是独立于深圳技术大学的免费开源项目。感谢原作者、贡献者及开源社区。

项目源代码 https://github.com/TigGrak/OvOLife

项目采用 GNU General Public License v3.0（GPL-3.0）。您可依据许可证使用、研究、修改及再分发本软件。分发修改版或安装包时，请遵守适用的版权声明、许可文本、修改说明及相应源代码提供义务。具体权利和义务以仓库 LICENSE 全文为准。

本软件按现状提供，担保及责任限制见 GPL 第 15 至 17 节，并受适用法律约束。学校系统、商标、用户数据及第三方服务不因本项目开源而开放授权。

## KernelSU-Style-UI-Kit

许可为 GPL-3.0。应用框架、主题、设置、导航、模糊效果及部分界面组件源自该项目。OvOLife 调整了包名和应用结构，改写了设置、登录、更新、同步及校园服务相关功能。

https://github.com/chenaizhang/KernelSU-Style-UI-Kit

## KernelSU

许可为 GPL-3.0。执行计划搜索栏及转场移植自 KernelSU Manager（a3958a6a）。配色页面、悬浮导航栏和部分模糊与玻璃效果参考或改编自 KernelSU，并结合本项目的界面框架进行了调整。

https://github.com/tiann/KernelSU

## Miuix

许可为 Apache-2.0。用于 Miuix 界面、图标、导航、偏好设置、模糊与玻璃效果。

https://github.com/compose-miuix-ui/miuix

## AndroidX 与 Material Design

AndroidX、Jetpack Compose 及 Material 3 主要采用 Apache-2.0，用于界面、状态管理、生命周期、网页及系统能力适配。

https://github.com/androidx/androidx

Google Material Icons 与 Material Symbols 采用 Apache-2.0。实时通知的 Egg 图标由原始矢量图转换为 Android 单色通知图标。

https://github.com/google/material-design-icons

## Kotlin 与扩展库

Kotlin、kotlinx.coroutines、kotlinx.serialization 及 kotlinx.datetime 采用 Apache-2.0，用于应用开发、异步任务、序列化及日期时间处理。

https://github.com/JetBrains/kotlin

https://github.com/Kotlin/kotlinx.coroutines

https://github.com/Kotlin/kotlinx.serialization

https://github.com/Kotlin/kotlinx-datetime

## MaterialKolor

主题配色使用 MaterialKolor，采用 MIT 许可。其上游 Material Color Utilities 采用 Apache-2.0。

https://github.com/jordond/MaterialKolor

https://github.com/material-foundation/material-color-utilities

## OkHttp 与 Okio

采用 Apache-2.0，用于网络请求及数据读写。

https://github.com/square/okhttp

https://github.com/square/okio

## jsoup

采用 MIT 许可，用于解析网页和提取课程、考试及校园卡相关信息。

https://github.com/jhy/jsoup

## ZXing

采用 Apache-2.0，用于二维码处理。

https://github.com/zxing/zxing

## commonmark-java 与 autolink-java

commonmark-java 及 Markdown 扩展采用 BSD-2-Clause，autolink-java 采用 MIT，用于展示版本更新说明及识别链接。

https://github.com/commonmark/commonmark-java

https://github.com/robinst/autolink-java

## AndroidHiddenApiBypass

采用 Apache-2.0，用于适配 Android 系统返回手势等行为。

https://github.com/LSPosed/AndroidHiddenApiBypass

## 声明与致谢

各开源组件的版权归相应作者及贡献者所有。以上为主要依赖和使用说明，具体依赖及版本见项目 gradle/libs.versions.toml 与 app/build.gradle.kts，其他声明见 THIRD_PARTY_NOTICES.md。第三方组件遵循各自的许可证。

项目维护者不代表以上项目，以上项目也不对 OvOLife 的校园服务及数据处理承担运营职责。

# Third-party notices

OvOLife is licensed under GNU GPL-3.0 (see `LICENSE`). It is derived from the KernelSU Style UI Kit and uses several third-party libraries:

## KernelSU-Style-UI-Kit
- Source: https://github.com/chenaizhang/KernelSU-Style-UI-Kit
- License: GNU General Public License v3.0
- Usage: UI shell, theme, navigation, settings, liquid-glass and bottom-bar components under `app/src/main/java/com/ovolife/app/`.
- Changes: repackaged from the template namespace to `com.ovolife.app`; settings, sync, update, login and campus-card behavior added or rewritten for OvOLife.

## KernelSU
- Source: https://github.com/tiann/KernelSU
- License: GNU General Public License v3.0
- Usage: color palette screen, floating bottom bar, blur and liquid-glass ideas/components.
- Changes: adapted to the OvOLife UI Kit and theme repository.

## Miuix / Miuix Blur
- Source: https://github.com/compose-miuix-ui/miuix
- License: Apache License 2.0
- Usage: `top.yukonga.miuix.kmp` components, including UI, icons, navigation, preferences and blur.

## Kotlin, Compose, AndroidX, OkHttp, Okio, kotlinx.serialization, kotlinx.coroutines, kotlinx.datetime, ZXing and AndroidHiddenApiBypass
- License: Apache License 2.0.
- Additional components under MIT include jsoup, MaterialKolor and autolink-java. Upstream Material Color Utilities uses Apache License 2.0.
- commonmark-java and its extensions use BSD-2-Clause.
- See [开源说明](OPEN_SOURCE.md) for component sources and uses.
- Usage: runtime libraries declared in `gradle/libs.versions.toml`.

## Google Material Symbols
- Source: https://github.com/google/material-design-icons
- License: Apache License 2.0
- Usage: The outlined Egg icon is used in Live Updates as `app/src/main/res/drawable/egg_24.xml`.
- Changes: Converted from SVG to an Android vector drawable with a white notification mask.

These notices are provided in addition to the GPL-3.0 license; the GPL-3.0 terms govern the application as a whole where required by the upstream components.

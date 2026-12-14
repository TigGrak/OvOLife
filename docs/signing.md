# 发布签名流程

## 现状

- debug 构建由 Android Gradle Plugin 自动使用本机 debug keystore，仅用于本地调试与模拟器验收。
- release 构建只在提供正式签名时签名；未提供时输出 **unsigned** APK，不再回退到 debug 证书。
- 不在仓库内保存正式 keystore 或密码。

## 配置

在 `OvOLife/signing.properties`（已 gitignore）中提供，或通过环境变量注入同名变量：

```properties
KEYSTORE_FILE=../path/to/release.jks
KEYSTORE_PASSWORD=...
KEY_ALIAS=...
KEY_PASSWORD=...
```

然后：

```bash
./gradlew :app:assembleRelease
```

没有配置时执行 release 构建只会得到未签名产物，不会得到 debug 签名包。

## 验证

```bash
$ANDROID_HOME/build-tools/37.0.0/apksigner verify --print-certs app/build/outputs/apk/release/<apk>
```

应看到正式证书（CN/组织与用户提供的 key 一致），不能是 `CN=Android Debug`。

## 发布检查清单

1. 使用独立正式 keystore，备份并限制访问权限；不要把 keystore、密码或 `signing.properties` 提交到仓库。
2. 在 CI 或本地通过 Secret/环境变量注入签名变量。
3. 运行 `testDebugUnitTest`、`lintDebug`、`assembleDebug`、`connectedDebugAndroidTest`。
4. 运行 `assembleRelease` 并用 apksigner 验证证书指纹。
5. 生成 APK 的 SHA-256，更新发布说明与 `dist/SHA256SUMS.txt`。
6. 核对隐私政策、第三方声明、权限使用说明与应用商店合规材料。

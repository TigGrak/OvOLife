@file:Suppress("UnstableApiUsage")

import java.util.Properties
import java.security.KeyStore
import java.security.MessageDigest

plugins {
    alias(libs.plugins.agp.app)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    id("kotlin-parcelize")
}

val androidCompileSdkVersion = rootProject.extra["androidCompileSdkVersion"] as Int
val androidCompileSdkVersionMinor = rootProject.extra["androidCompileSdkVersionMinor"] as Int
val androidBuildToolsVersion = rootProject.extra["androidBuildToolsVersion"] as String
val androidMinSdkVersion = rootProject.extra["androidMinSdkVersion"] as Int
val androidTargetSdkVersion = rootProject.extra["androidTargetSdkVersion"] as Int
val androidSourceCompatibility = rootProject.extra["androidSourceCompatibility"] as JavaVersion
val androidTargetCompatibility = rootProject.extra["androidTargetCompatibility"] as JavaVersion
val managerVersionCode = rootProject.extra["managerVersionCode"] as Int
val managerVersionName = rootProject.extra["managerVersionName"] as String

// Release builds are signed only from a local signing.properties or CI environment variables.
// Without a key the release APK stays unsigned; the debug keystore is never used for release.
val signingProperties = Properties().apply {
    rootProject.file("signing.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
    getProperty("SIGNING_PROPERTIES_FILE")?.let { path ->
        rootProject.file(path).inputStream().use { load(it) }
    }
}
fun signingValue(key: String): String? =
    (System.getenv(key) ?: signingProperties.getProperty(key))?.takeIf { it.isNotBlank() }
val releaseStoreFile = signingValue("KEYSTORE_FILE")
val releaseStorePassword = signingValue("KEYSTORE_PASSWORD")
val releaseKeyAlias = signingValue("KEY_ALIAS")
val releaseKeyPassword = signingValue("KEY_PASSWORD")
val hasReleaseSigning = !providers.gradleProperty("externalReleaseSigning").isPresent && listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { !it.isNullOrBlank() }

android {
    namespace = "com.ovolife.app"
    val isPrBuild = project.findProperty("IS_PR_BUILD")?.toString()?.toBoolean() ?: false

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            vcsInfo.include = false
            if (isPrBuild) applicationIdSuffix = ".dev"
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else null
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    packaging {
        dex {
            useLegacyPackaging = true
        }
        jniLibs {
            useLegacyPackaging = true
            excludes += "lib/*/libandroidx.graphics.path.so"
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    androidResources {
        generateLocaleConfig = true
        // Keep unfinished translations in source without advertising or shipping them.
        localeFilters += listOf("en", "zh-rCN", "zh-rTW", "zh-rHK")
    }
    compileSdk {
        version =
            release(androidCompileSdkVersion) {
                minorApiLevel = androidCompileSdkVersionMinor
            }
    }
    buildToolsVersion = androidBuildToolsVersion

    defaultConfig {
        applicationId = "com.ovolife"
        minSdk = androidMinSdkVersion
        targetSdk = androidTargetSdkVersion
        versionCode = managerVersionCode
        versionName = managerVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("boolean", "IS_PR_BUILD", isPrBuild.toString())
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }

    testOptions {
        unitTests.all {
            it.systemProperty("app.resourcesDir", file("src/main/res").absolutePath)
            it.systemProperty("app.localeFilters", androidResources.localeFilters.joinToString(","))
            it.inputs.files(fileTree("src/main/res") { include("values*/strings.xml") })
                .withPropertyName("translationFiles")
        }
    }

    compileOptions {
        sourceCompatibility = androidSourceCompatibility
        targetCompatibility = androidTargetCompatibility
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) {
        it.packaging.resources.excludes.addAll(listOf("META-INF/**", "kotlin/**", "**.bin"))
    }
}

// Recompress before external signing only. Never rewrite a signed artifact.
if (!hasReleaseSigning) {
    val zipalign = androidComponents.sdkComponents.sdkDirectory.map { sdk ->
        val tool = if (System.getProperty("os.name").startsWith("Windows")) "zipalign.exe" else "zipalign"
        sdk.file("build-tools/$androidBuildToolsVersion/$tool")
    }
    val name = "OvOLife_v${managerVersionName}_${managerVersionCode}-release-unsigned.apk"
    val source = layout.buildDirectory.file("outputs/apk/release/$name")
    val compact = layout.buildDirectory.file("outputs/apk/compact/$name")
    tasks.register<Exec>("compactReleaseApk") {
        group = "build"
        description = "Create a losslessly recompressed unsigned release for external signing."
        dependsOn("assembleRelease")
        inputs.files(source, zipalign)
        outputs.file(compact)
        commandLine(zipalign.get().asFile, "-f", "-z", "4", source.get().asFile, compact.get().asFile)
    }
    if (providers.gradleProperty("externalReleaseSigning").isPresent) {
        val signer = androidComponents.sdkComponents.sdkDirectory.map {
            it.file("build-tools/$androidBuildToolsVersion/lib/apksigner.jar")
        }
        val signed = layout.buildDirectory.file("outputs/apk/compact/${name.removeSuffix("-unsigned.apk")}.apk")
        tasks.register<JavaExec>("signCompactRelease") {
            group = "build"
            description = "Sign the compact APK with the permanent preview and stable release key."
            dependsOn("compactReleaseApk")
            val store = rootProject.file(requireNotNull(releaseStoreFile))
            val alias = requireNotNull(releaseKeyAlias)
            val password = requireNotNull(releaseStorePassword)
            classpath(signer)
            mainClass.set("com.android.apksigner.ApkSignerTool")
            environment("OVO_STORE_PASS", password)
            environment("OVO_KEY_PASS", requireNotNull(releaseKeyPassword))
            args("sign", "--ks", store.absolutePath, "--ks-key-alias", alias,
                "--ks-pass", "env:OVO_STORE_PASS", "--key-pass", "env:OVO_KEY_PASS",
                "--out", signed.get().asFile, compact.get().asFile)
            doFirst {
                val cert = KeyStore.getInstance(store, password.toCharArray()).getCertificate(alias)
                val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
                check(digest.joinToString("") { "%02x".format(it) } ==
                    "3e61f46b5b3027c9726a9601a4221040fcc43b4603b1377a8fdcc77329e40e7f") {
                    "Unexpected OvOLife release certificate"
                }
            }
        }
    }
}

// The Compose UI test artifact pulls an older concurrent-futures version that conflicts with
// the AndroidX Test runner used by the debug androidTest classpath.
configurations.configureEach {
    resolutionStrategy.force(
        "androidx.concurrent:concurrent-futures:1.2.0",
        "androidx.concurrent:concurrent-futures-ktx:1.2.0",
    )
}

base {
    archivesName.set(
        "OvOLife_v${managerVersionName}_${managerVersionCode}"
    )
}

// Compile only the extended vectors used by the app. The official sources keep the
// same paths, RTL metadata and vector data as the binary artifact in the Compose BOM.
val iconSources = configurations.create("iconSources") {
    isCanBeConsumed = false
    isTransitive = false
}
val selectedIcons = tasks.register<Sync>("extractMaterialIcons") {
    from(iconSources.elements.map { sources -> zipTree(sources.single().asFile) })
    into(layout.buildDirectory.dir("generated/materialIcons"))
    includeEmptyDirs = false
    listOf(
        "automirrored/filled/MenuOpen.kt",
        "automirrored/rounded/MenuOpen.kt",
        "filled/BatterySaver.kt",
        "filled/Brightness1.kt",
        "filled/Brightness3.kt",
        "filled/Brightness4.kt",
        "filled/Brightness7.kt",
        "filled/BugReport.kt",
        "filled/CalendarMonth.kt",
        "filled/ContactPage.kt",
        "filled/CreditCard.kt",
        "filled/Palette.kt",
        "filled/Save.kt",
        "filled/Update.kt",
        "outlined/CalendarMonth.kt",
        "outlined/CreditCard.kt",
        "rounded/AspectRatio.kt",
        "rounded/Autorenew.kt",
        "rounded/BatterySaver.kt",
        "rounded/BlurOn.kt",
        "rounded/BugReport.kt",
        "rounded/CalendarMonth.kt",
        "rounded/CallToAction.kt",
        "rounded/Colorize.kt",
        "rounded/ContactPage.kt",
        "rounded/CreditCard.kt",
        "rounded/Dashboard.kt",
        "rounded/DesignServices.kt",
        "rounded/Download.kt",
        "rounded/FileDownload.kt",
        "rounded/Logout.kt",
        "rounded/MyLocation.kt",
        "rounded/NotificationsActive.kt",
        "rounded/Palette.kt",
        "rounded/Save.kt",
        "rounded/School.kt",
        "rounded/Style.kt",
        "rounded/Swipe.kt",
        "rounded/Update.kt",
        "rounded/ViewCarousel.kt",
        "rounded/Visibility.kt",
        "rounded/VisibilityOff.kt",
        "rounded/Wallpaper.kt",
        "rounded/WaterDrop.kt",
    ).forEach { include("commonMain/androidx/compose/material/icons/$it") }
}
// Ship the exact documents reviewed on GitHub. No WebView or network access is needed.
val legalAssets = layout.buildDirectory.dir("generated/legalAssets")
val copyLegalDocuments = tasks.register<Sync>("copyLegalDocuments") {
    from(rootProject.projectDir) { include("TERMS.md", "OPEN_SOURCE.md", "LICENSE") }
    into(legalAssets)
}
android.sourceSets.getByName("main").assets.srcDir(legalAssets.get().asFile)
tasks.named("preBuild") { dependsOn(copyLegalDocuments) }

android.sourceSets.getByName("main").kotlin.directories.add("build/generated/materialIcons")
tasks.named("preBuild") { dependsOn(selectedIcons) }

dependencies {
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material.icons.core)
    iconSources("androidx.compose.material:material-icons-extended-android:${libs.versions.material.icons.get()}:sources@jar")
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)

    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.androidx.navigationevent.compose)

    implementation(libs.kotlinx.coroutines.core)

    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    implementation(libs.commonmark.ext.autolink)
    implementation(libs.commonmark.ext.task.list.items)

    implementation(libs.androidx.webkit)

    implementation(libs.hiddenapibypass)

    implementation(libs.miuix.ui)
    implementation(libs.miuix.icons.symbol)
    implementation(libs.miuix.nav)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.glass)

    implementation(platform(libs.okhttp.bom))
    implementation(libs.okhttp)

    implementation(libs.material.kolor.material3)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.datetime)
    implementation(libs.jsoup)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlinx.serialization.json)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }
}










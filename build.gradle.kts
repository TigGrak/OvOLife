import java.time.LocalDate
import java.time.temporal.IsoFields

plugins {
    alias(libs.plugins.agp.app) apply false
    alias(libs.plugins.kotlin) apply false
    alias(libs.plugins.compose.compiler) apply false
}

extra["androidMinSdkVersion"] = 31
extra["androidTargetSdkVersion"] = 37
extra["androidCompileSdkVersion"] = 37
extra["androidCompileSdkVersionMinor"] = 2
extra["androidBuildToolsVersion"] = "37.0.0"
extra["androidSourceCompatibility"] = JavaVersion.VERSION_21
extra["androidTargetCompatibility"] = JavaVersion.VERSION_21
val releaseDate = providers.gradleProperty("weeklyReleaseDate").orNull
val releaseChannel = providers.gradleProperty("weeklyReleaseChannel").orNull
val stableCount = providers.gradleProperty("weeklyStableCount").orNull
val previewCount = providers.gradleProperty("weeklyPreviewCount").orNull
val transitionVersionCode = 20270003

// Counts include the release being built and restart at zero each ISO week.
val (managerVersionName, managerVersionCode) = if (
    listOf(releaseDate, releaseChannel, stableCount, previewCount).all { it == null }
) {
    "0.13.2" to transitionVersionCode
} else {
    val date = LocalDate.parse(requireNotNull(releaseDate) { "Set weeklyReleaseDate (YYYY-MM-DD)." })
    val channel = requireNotNull(releaseChannel) { "Set weeklyReleaseChannel (stable or pre)." }
    require(channel in setOf("stable", "pre")) { "weeklyReleaseChannel must be stable or pre." }
    val stable = requireNotNull(stableCount?.toIntOrNull()) { "Set weeklyStableCount." }
    val preview = requireNotNull(previewCount?.toIntOrNull()) { "Set weeklyPreviewCount." }
    require(stable in 0..26 && preview in 0..26) { "Weekly counts must be between 0 and 26." }
    val edition = if (channel == "pre") preview else stable
    require(edition > 0) { "The selected channel's count must include the release being built." }
    val year = date.get(IsoFields.WEEK_BASED_YEAR)
    require(year in 2000..2099) { "Weekly names support ISO week-years 2000–2099." }
    val week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
    val name = "${(year % 100).toString().padStart(2, '0')}w${week.toString().padStart(2, '0')}${'a' + (edition - 1)}"
    val code = year * 10_000 + week * 100 + stable + preview
    require(code > transitionVersionCode) { "Weekly releases must upgrade the transition build." }
    (if (channel == "pre") "$name-pre" else name) to code
}
extra["managerVersionCode"] = managerVersionCode
extra["managerVersionName"] = managerVersionName












































































































































































































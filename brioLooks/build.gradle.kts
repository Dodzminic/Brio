/*
 * Brio's own looks for Android and the iPhone: Lyrical, Atmosphere, the machines and their meters. common/ is shared with
 * Windows and compiled into the desktop module too; what differs is in src/androidMain and src/iosMain. The apps use only
 * the few public names in the package com.music.bitchord.looks.
 *
 * common/ is given to each system's own source set, not to commonMain: it draws with org.jetbrains.skia, which Windows
 * and the iPhone have and which Android gets under the same names from src/androidMain. commonMain could not see those.
 */
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val desktopResources = rootProject.file("desktopApp/src/main/resources")
val pictures = layout.buildDirectory.dir("pictures")
val fonts = layout.buildDirectory.dir("fonts")

// One copy of each picture and font, the PC's. The console and its equalizer are not on Android.
val takePictures by tasks.registering(Sync::class) {
    from(desktopResources) { include("signature/**"); exclude("signature/analogeq/**", "signature/console/**") }
    into(pictures)
}
val takeFonts by tasks.registering(Sync::class) {
    from(desktopResources.resolve("lyricfonts"))
    from(rootProject.file("desktopApp/src/main/composeResources/font"))
    from(rootProject.file("desktopApp/licenses")) { include("Inter-OFL.txt") }
    into(fonts.map { it.dir("fonts") })
}

kotlin {
    androidTarget { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    // Only when asked for, so nothing of Apple's is fetched or built with the Android and Windows apps.
    val apple = providers.gradleProperty("brio.ios").orNull == "true"
    if (apple) { iosArm64(); iosSimulatorArm64() }
    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain.dependencies {
            implementation(project(":sharedUi"))
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
        }
        androidMain {
            kotlin.srcDirs("common", "touch")
            dependencies {
                implementation("androidx.activity:activity-compose:1.9.3")
                implementation("androidx.core:core-ktx:1.15.0")
            }
        }
        androidUnitTest.dependencies { implementation("junit:junit:4.13.2") }
        if (apple) iosMain {
            kotlin.srcDirs("common", "touch")
            // Atmosphere and the lyric stage come with a later step; the machines do not need them.
            kotlin.exclude("com/music/bitchord/desktop/atmosphere/**", "com/music/bitchord/desktop/*Parametric*", "com/music/bitchord/desktop/FactoryPresets.kt", "com/music/bitchord/desktop/DesktopCrossfeed.kt", "com/music/bitchord/desktop/DesktopLyricsLooks.kt", "com/music/bitchord/desktop/refined/**", "com/music/bitchord/desktop/DesktopLook.kt", "com/music/bitchord/desktop/DesktopLyricsSettings.kt", "com/music/bitchord/desktop/PipelineParts.kt")
        }
    }
}

android {
    namespace = "com.music.bitchord.looks"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets["main"].resources.srcDir(pictures)
    sourceSets["main"].assets.srcDir(fonts)
}

tasks.named("preBuild") { dependsOn(takePictures, takeFonts) }

// The tests read these too, so a change there has to run them again.
tasks.withType<Test>().configureEach { inputs.files(rootProject.fileTree("design"), rootProject.fileTree("app/src/main/res") { include("values*/strings.xml") }) }

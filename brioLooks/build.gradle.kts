/*
 * Brio's own looks for Android: Lyrical, Atmosphere, the machines and their meters. common/ is shared with Windows and
 * compiled into the desktop module too; what differs on Android is in src/. The app uses only the few public names in
 * the package com.music.bitchord.looks.
 */
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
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

android {
    namespace = "com.music.bitchord.looks"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets["main"].resources.srcDir(pictures)
    sourceSets["main"].assets.srcDir(fonts)
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    sourceSets["main"].kotlin.srcDir("common")
}

tasks.named("preBuild") { dependsOn(takePictures, takeFonts) }

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(project(":sharedUi"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
}

// The tests read these too, so a change there has to run them again.
tasks.withType<Test>().configureEach { inputs.files(rootProject.fileTree("design"), rootProject.fileTree("app/src/main/res") { include("values*/strings.xml") }) }

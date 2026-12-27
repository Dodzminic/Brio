/*
 * A small app of its own to find out whether Brio's looks run well on Android, and to try the layouts for phones and
 * tablets. It is not Brio for Android: it plays no sound, asks for no permission and shows test songs only.
 *
 * shortcut: Brio's own files are taken from the desktop module as they are when this is built, so what is measured is the
 * real engine. When the trial is a yes they move to a shared module and this copying goes.
 */
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val desktop = rootProject.file("desktopApp/src/main/kotlin/com/music/bitchord/desktop")
val fromDesktop = layout.buildDirectory.dir("fromDesktop")

val takeFromDesktop by tasks.registering {
    val files = listOf(
        "atmosphere/LyricMotion.kt", "atmosphere/LyricStage.kt", "atmosphere/AtmosphereScene.kt", "atmosphere/AtmosphereSound.kt", "atmosphere/AtmospherePresets.kt",
        "DesktopTapeSimulation.kt", "DesktopCassetteArtwork.kt", "DesktopCassetteDeck.kt", "DesktopCassetteExchange.kt", "DesktopCassetteSkins.kt", "DesktopAnalogSkins.kt", "DesktopReelExchange.kt", "DesktopMechanicalTransition.kt",
    ).map { desktop.resolve(it) }
    val light = desktop.resolve("atmosphere/AtmosphereLight.kt")
    val fonts = rootProject.files("desktopApp/src/main/resources/lyricfonts", "desktopApp/src/main/composeResources/font")
    val out = fromDesktop
    inputs.files(files, light, fonts)
    outputs.dir(out)
    doLast {
        val root = out.get().asFile
        root.deleteRecursively()
        val code = root.resolve("code").apply { mkdirs() }
        files.forEach { it.copyTo(code.resolve(it.name)) }
        // The lights are written in a language that Android 13 reads too. Only their text is taken.
        val quotes = "\"\"\""
        val texts = Regex("private const val (\\w+) = $quotes(.*?)$quotes", RegexOption.DOT_MATCHES_ALL).findAll(light.readText()).toList()
        check(texts.size >= 9) { "AtmosphereLight.kt no longer holds its lights as text" }
        code.resolve("LightTexts.kt").writeText(
            "package com.music.bitchord.desktop.atmosphere\n\ninternal object LightTexts {\n" +
                texts.joinToString("\n") { "    const val ${it.groupValues[1]} = $quotes${it.groupValues[2]}$quotes" } + "\n}\n",
        )
        val assets = root.resolve("assets/fonts").apply { mkdirs() }
        fonts.asFileTree.filter { it.extension == "ttf" }.forEach { it.copyTo(assets.resolve(it.name)) }
    }
}

android {
    namespace = "com.music.bitchord.lab"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.brio.mobilelab"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "trial 1"
    }
    buildTypes {
        // Compose in a debug build is far slower than what a listener gets, so speed is only measured in this one.
        release { signingConfig = signingConfigs.getByName("debug") }
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets["main"].assets.srcDir(fromDesktop.map { it.dir("assets") })
    lint { checkReleaseBuilds = false }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    sourceSets["main"].kotlin.srcDir(fromDesktop.map { it.dir("code") })
}

tasks.named("preBuild") { dependsOn(takeFromDesktop) }

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(project(":sharedUi"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}

/*
 * What the iPhone and iPad app does under its SwiftUI screens (folder iosApp): reading the owner's own music files, playing
 * them, tone, the lock screen, and the cassette deck. Only part of the build with -Pbrio.ios=true.
 */
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "BrioKit"
            isStatic = true
            binaryOption("bundleId", "io.github.dodzminic.brio.kit")
        }
    }
    sourceSets.iosMain.dependencies {
        implementation(project(":brioLooks"))
        implementation(project(":sharedUi"))
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    }
}

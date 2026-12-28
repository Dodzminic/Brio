/*
 * The iPhone and iPad app: its pages and player, the owner's own music files, the sound, the lock screen. Folder iosApp only holds
 * it for Apple. Only part of the build with -Pbrio.ios=true.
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

// Pictures and words of the shared screens, laid where Compose looks for them in the app: compose-resources/composeResources/<package>.
val takeResources by tasks.registering(Sync::class) {
    dependsOn(":sharedUi:prepareComposeResourcesTaskForCommonMain")
    from(rootProject.file("sharedUi/build/generated/compose/resourceGenerator/preparedResources/commonMain/composeResources")) { into("composeResources/com.music.bitchord.sharedui.resources") }
    into(layout.buildDirectory.dir("compose-resources"))
}

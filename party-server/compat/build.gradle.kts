// Only versions already on the owner's PC are used, so nothing is downloaded.
buildscript { configurations.classpath { resolutionStrategy.force("com.google.errorprone:error_prone_annotations:2.30.0") } }

plugins {
    kotlin("jvm") version "2.3.20"
    kotlin("plugin.serialization") version "2.3.20"
}

// The release whose client is tested. Its files are taken from Git as they were published, never edited.
val release = providers.gradleProperty("release").getOrElse("v1.32.6")
val repo = rootDir.resolve("../..")

val published = tasks.register("published") {
    val out = layout.buildDirectory.dir("published")
    inputs.property("release", release)
    outputs.dir(out)
    doLast {
        val party = "com/music/bitchord/data/listentogether"
        listOf(
            "app/src/main/java/$party" to listOf("ListenTogether", "JamInviteLink", "PartyPseudonyms", "PartySecretStore"),
            "shared/src/commonMain/kotlin/$party" to listOf("PartyModels", "ServerClock", "JamInvite"),
            "shared/src/jvmSharedMain/kotlin/com/music/bitchord/data" to listOf("CleartextGuard"),
        ).forEach { (folder, names) ->
            names.forEach { name ->
                val process = ProcessBuilder("git", "show", "$release:$folder/$name.kt").directory(repo).redirectError(ProcessBuilder.Redirect.INHERIT).start()
                val text = process.inputStream.readBytes()
                val there = process.waitFor() == 0
                // Added in 1.32; Brio's own Android client is older. -Prelease=brio-mobile tests that one.
                check(there || name == "CleartextGuard") { "$name.kt is not in $release" }
                out.get().file("$name.kt").asFile.run { if (there) writeBytes(text) else delete() }
            }
        }
    }
}

kotlin.sourceSets["main"].kotlin.apply {
    srcDir("src")
    srcDir(published)
    // Brio's own client, as it is in this checkout.
    srcDir(repo.resolve("desktopApp/src/main/kotlin/com/music/bitchord/desktop"))
    // And the iPhone's.
    srcDir(repo.resolve("shared/src/commonMain/kotlin/com/music/bitchord/data/listentogether"))
    include("*.kt")
    exclude { it.file.name.startsWith("Desktop") && it.file.name !in setOf("DesktopListenTogether.kt", "DesktopPartyInvite.kt") }
    exclude { it.file.parentFile.name == "listentogether" && it.file.name !in setOf("PartyLine.kt", "PartyQueueReading.kt") }
    exclude { it.file.parentFile.name == "desktop" && !it.file.name.startsWith("Desktop") }
}

dependencies {
    implementation("io.ktor:ktor-client-okhttp:3.6.0")
    implementation("io.ktor:ktor-client-cio:3.0.3")
    implementation("io.ktor:ktor-client-websockets:3.6.0")
    implementation("io.ktor:ktor-client-content-negotiation:3.6.0")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.6.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
}

configurations.all { resolutionStrategy.force("org.jetbrains.kotlin:kotlin-stdlib:2.4.21") }

kotlin.compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
java.targetCompatibility = JavaVersion.VERSION_17

tasks.register("classpath") {
    val files = sourceSets["main"].runtimeClasspath
    val out = layout.buildDirectory.file("classpath.txt")
    dependsOn("classes")
    inputs.files(files)
    outputs.file(out)
    doLast { out.get().asFile.writeText(files.asPath) }
}

plugins { kotlin("jvm") version "2.2.10" }
repositories { mavenCentral() }
dependencies { implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0") }
val repository = rootProject.projectDir.resolve("../../..")
kotlin {
    compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 }
    sourceSets.main {
        kotlin.setSrcDirs(listOf(file("src/main/kotlin"),
            repository.resolve("app/src/main/java"), repository.resolve("app/src/transferNative/kotlin"),
            repository.resolve("native/transfer/kotlin")))
        kotlin.include("**/NativeOwnerHostSmoke.kt", "**/TransferNativeChannel.kt", "**/TransferPreflight.kt",
            "**/StrictJsonText.kt", "**/WatchTransferNativeApi.kt", "**/NativeCore.kt", "**/TransferTlsPump.kt",
            "**/TransferSocketReactor.kt")
    }
}
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
tasks.jar {
    manifest { attributes["Main-Class"] = "org.desktop2fa.desktop.watch.transfer.NativeOwnerHostSmokeKt" }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) })
}

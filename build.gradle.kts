import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.3.20"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "io.github.wursta"
version = "0.1.0"

// Prefer generic configuration; retain the original PhpStorm options as aliases.
val idePath = providers.gradleProperty("idePath")
    .orElse(providers.environmentVariable("IDE_PATH"))
    .orElse(providers.gradleProperty("phpStormPath"))
    .orElse(providers.environmentVariable("PHPSTORM_PATH"))
    .orNull ?: error("Set -PidePath=/path/to/IDE or IDE_PATH to an installed IntelliJ Platform 261 or newer IDE")
val ideHome = file(idePath).let { if (it.extension == "app") it.resolve("Contents") else it }
val productInfo = listOf(ideHome.resolve("product-info.json"), ideHome.resolve("Resources/product-info.json"))
    .firstOrNull { it.isFile }?.readText() ?: error("IDE installation not found: $idePath")
val platformBranch = Regex("\"buildNumber\"\\s*:\\s*\"(\\d+)\\.")
    .find(productInfo)?.groupValues?.get(1)?.toIntOrNull()
    ?: error("Cannot read the IntelliJ Platform build number from: $idePath")
require(platformBranch >= 261) {
    "Code Remarks requires a local IntelliJ Platform 261 or newer IDE installation: $idePath"
}

repositories {
    mavenCentral()
    intellijPlatform { localPlatformArtifacts() }
}

dependencies {
    intellijPlatform {
        local(idePath)
        bundledModule("intellij.platform.vcs.impl")
    }
    testImplementation("junit:junit:4.13.2")
}

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_21 } }
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions.jvmTarget = JvmTarget.JVM_21
}
java {
    toolchain.languageVersion = JavaLanguageVersion.of(JavaVersion.current().majorVersion)
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

intellijPlatform {
    buildSearchableOptions = false
    instrumentCode = false
    publishing {
        token = providers.environmentVariable("PUBLISH_TOKEN")
    }
    signing {
        privateKeyFile = layout.projectDirectory.file(
            providers.environmentVariable("PLUGIN_SIGNING_KEY_FILE").orElse(".signing/private.pem")
        )
        certificateChainFile = layout.projectDirectory.file(
            providers.environmentVariable("PLUGIN_SIGNING_CERTIFICATE_FILE").orElse(".signing/chain.crt")
        )
        password = providers.environmentVariable("PLUGIN_SIGNING_PASSWORD")
    }
    pluginVerification {
        // Reuse the installed build IDE; CI pins it to PhpStorm 2026.1.
        ides { local(idePath) }
        freeArgs.add("-offline")
        // Keep the default handling of missing layout JARs without repetitive warnings.
        freeArgs.addAll("-missing-layout-classpath-file", "skip-silently")
    }
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "261"
            untilBuild = provider { null }
        }
    }
}

tasks.processResources {
    from("LICENSE") { into("META-INF") }
}

tasks.verifyPluginSignature {
    inputArchiveFile = tasks.signPlugin.flatMap { it.signedArchiveFile }
}

tasks.publishPlugin {
    // Publishing must upload the reviewed artifact without rebuilding or signing it.
    setDependsOn(emptyList<Any>())
    val preparedArchive = providers.environmentVariable("PLUGIN_ZIP")
    archiveFiles.setFrom(preparedArchive.map { file(it) })
    doFirst {
        require(!preparedArchive.orNull.isNullOrBlank()) {
            "Specify the prepared signed ZIP with PLUGIN_ZIP=/path/to/plugin.zip."
        }
        require(archiveFiles.singleFile.isFile) {
            "Plugin ZIP not found: ${archiveFiles.singleFile}"
        }
    }
}

tasks.test {
    // Unit tests exercise pure logic and serialization; no IDE process is started.
    systemProperty("java.awt.headless", "true")
    testLogging { events("failed", "skipped"); showStandardStreams = true }
}

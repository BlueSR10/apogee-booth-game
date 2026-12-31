import java.security.MessageDigest

plugins {
    kotlin("multiplatform") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
    id("org.jetbrains.kotlinx.kover") version "0.9.11"
}

group = "dev.apogee"
version = "1.0.0"

kotlin {
    jvm()
    js {
        browser()
        nodejs()
        binaries.executable()
        compilerOptions { target.set("es2015") }
    }
    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
            implementation("io.github.g0dkar:qrcode-kotlin:4.5.0")
        }
        jsMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-browser:0.6.1")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

val jvmCompilation = kotlin.jvm().compilations["main"]

tasks.register<JavaExec>("botSweep") {
    group = "verification"
    description = "Plays rounds with bots of several skill levels and prints score statistics."
    classpath(jvmCompilation.output.allOutputs, jvmCompilation.runtimeDependencyFiles)
    mainClass.set("apogee.tools.SweepKt")
    args = listOf((project.findProperty("rounds") ?: "3").toString()) + listOfNotNull(project.findProperty("levels")?.toString())
    dependsOn("jvmMainClasses")
}

tasks.register<JavaExec>("runMain") {
    group = "application"
    description = "Runs an arbitrary JVM main class: -Pmain=apogee.tools.DebugKt -Pargs=\"a b\"."
    classpath(jvmCompilation.output.allOutputs, jvmCompilation.runtimeDependencyFiles)
    mainClass.set((project.findProperty("main") ?: "apogee.tools.SweepKt").toString())
    args = (project.findProperty("args") ?: "").toString().split(" ").filter { it.isNotEmpty() }
    dependsOn("jvmMainClasses")
}

// The service worker's cache name carries a hash of the built script, so a redeployed build replaces what a kiosk cached earlier.
tasks.matching { it.name == "jsBrowserDistribution" }.configureEach {
    doLast {
        val dir = (this as org.gradle.api.tasks.Sync).destinationDir
        val sw = File(dir, "sw.js")
        val script = File(dir, "apogee.js")
        if (sw.exists() && script.exists()) {
            val hash = MessageDigest.getInstance("SHA-256").digest(script.readBytes()).joinToString("") { "%02x".format(it) }.take(12)
            sw.writeText(sw.readText().replace(Regex("'apogee-[^']*'"), "'apogee-$hash'"))
        }
    }
}

// Ship the notices with the site, because the bundle contains third-party code.
tasks.withType<ProcessResources>().configureEach {
    if (name == "jsProcessResources") {
        from(rootDir) { include("NOTICE"); include("LICENSE") }
        from(File(rootDir, "THIRD_PARTY_LICENSES")) { into("licenses") }
    }
}

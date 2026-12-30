plugins {
    kotlin("multiplatform") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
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
        }
        jsMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-browser:0.6.1")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

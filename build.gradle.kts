// CraftGO-FrameworkAPI: the classes a module (server plugin) compiles against. CraftGO-Framework carries the
// same classes at runtime, so modules take this jar compileOnly and never put it into their own jar.
plugins {
    kotlin("jvm") version "2.1.0"
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}

kotlin {
    jvmToolchain(21)
    compilerOptions { moduleName.set("CraftGO-FrameworkAPI") }
}

// Release tag v15.0.0 builds with -PapiVersion=15.0.0 (.github/workflows/release.yml).
version = (findProperty("apiVersion") as String?) ?: "dev"

java { withSourcesJar() }

tasks.jar {
    archiveFileName.set("CraftGO-FrameworkAPI.jar")
    from("LICENSE")
}

tasks.named<Jar>("sourcesJar") { archiveFileName.set("CraftGO-FrameworkAPI-sources.jar") }

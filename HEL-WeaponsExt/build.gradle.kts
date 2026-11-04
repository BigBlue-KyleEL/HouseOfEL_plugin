// HEL-WeaponsExt: Geyser extension half of HEL-Weapons (Bedrock-only drawing: slash/smear custom entities, Kyle's
// third-person clips, pack particles). HEL-Weapons decides everything; this only renders it for Bedrock viewers.
// Compiles against the LIVE Geyser jar (2.12.1-b1276; the dev server runs the identical jar, sha1 4cea2e92) because it
// uses Geyser internals (GeyserSession#sendUpstreamPacket) that are not public API. Override with -PgeyserJar=<path>.
// Bukkit classes come from the Paper server at runtime (the extension registers a Bukkit listener).

plugins {
    java
}

group = "com.houseofel"
version = "0.1.0-SNAPSHOT"

repositories {
    mavenCentral()
    maven {
        name = "papermc"
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
}

val geyserJar = (findProperty("geyserJar") as String?)
    ?: "D:/Projects/House of EL/Live Backups/deploy-bundle/geyser-2026-10-29/new/Geyser-Spigot.jar"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(25)   // paper-api 26.1 is Java 25 bytecode; the server runs JDK 25
}

dependencies {
    compileOnly(files(geyserJar))
    compileOnly("io.papermc.paper:paper-api:26.1.2.build.+")

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

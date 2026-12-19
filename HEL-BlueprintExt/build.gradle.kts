// HEL-BlueprintExt: Geyser extension half of the blueprint bridge (HEL-Blueprint is the Paper half).
// Compiles directly against the LIVE Geyser jar (2.12.1-b1276 since 2026-10-29; same jar on dev) so every
// API used is the one that actually runs there. Override with -PgeyserJar=<path> if the jar moves.
// (analysis/holoprint/live-geyser/ still holds b1247: that copy is the pack converter's mapping table.)
// Gson is not in the Geyser jar; at runtime it comes from the Paper server.

plugins {
    java
}

group = "com.houseofel"
version = "0.1.0-SNAPSHOT"

repositories {
    mavenCentral()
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
    options.release.set(21)
    options.compilerArgs.add("-Xlint:deprecation")
}

dependencies {
    compileOnly(files(geyserJar))
    compileOnly("com.google.code.gson:gson:2.11.0")

    testImplementation("com.google.code.gson:gson:2.11.0")
    testImplementation(files(geyserJar))   // DeviceRuleTest uses Geyser's BedrockPlatform
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "2g"   // real packs hold multi-MB JSON files
    // Opt-in check against a real pack: -PrealPack=<path to a *.blueprint.mcpack> (PackRewriterTest.realPackRewritesCleanly).
    systemProperty("hel.realPack", (findProperty("realPack") as String?) ?: "")
    testLogging { showStandardStreams = (findProperty("realPack") != null) }
}

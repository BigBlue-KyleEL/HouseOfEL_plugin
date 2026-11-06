// HEL-Travel: the Waystone Travel Cinematic (GTA-style sky swoop on every pkWaystones teleport).
// No compile-time dependency on HEL-Core: /hel travel is registered by reflection when the installed HEL-Core has
// the sub-command registry (live runs an older HEL-Core without it), and /heltravel always works. The Geyser camera API is compiled against the API classes of the
// LIVE Geyser jar (2.12.1-b1276, same jar as HEL-BlueprintExt uses), so every camera call is one that exists on the
// server. Only the API packages are copied out of the 52 MB jar; nothing from it is bundled into HEL-Travel.
// Override the jar with -PgeyserJar=<path> if it moves. Geyser itself is a soft dependency at runtime.

val geyserJar = (findProperty("geyserJar") as String?)
    ?: "D:/Projects/House of EL/Live Backups/deploy-bundle/geyser-2026-10-29/new/Geyser-Spigot.jar"

val geyserApiJar = tasks.register<Jar>("geyserApiJar") {
    description = "Copies the Geyser API classes out of the live Geyser jar (compile-only)"
    archiveFileName.set("geyser-api-live.jar")
    destinationDirectory.set(layout.buildDirectory.dir("geyser-api"))
    inputs.file(geyserJar)
    from(zipTree(geyserJar)) {
        include("org/geysermc/geyser/api/**", "org/geysermc/api/**", "org/geysermc/cumulus/**",
            "org/geysermc/event/**", "org/cloudburstmc/math/**")
    }
}

dependencies {
    compileOnly(files(geyserApiJar))

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

// Tests read the real config.yml through Bukkit's YamlConfiguration, so they see the same API as the plugin.
configurations.testImplementation {
    extendsFrom(configurations.compileOnly.get())
}

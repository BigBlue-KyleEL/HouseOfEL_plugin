// HEL-Travel: Paper-side bridge for the Grand Teleport (GTP) client mod on pkWaystones teleports.
// No compile-time dependencies beyond the shared Paper API: HEL-Core's /hel registry and Floodgate/Geyser's
// "is this a Bedrock player?" are both reached by reflection, so the jar loads with or without them.

dependencies {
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

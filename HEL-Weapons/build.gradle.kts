// HEL-Weapons: the weapon engine + miriyoku's Eclipse Scythe. Needs HEL-Core (owns /hel) and the Floodgate API
// (Java vs Bedrock) at compile time; both are provided by the server at runtime.
repositories {
    maven {
        name = "opencollab-snapshots"
        url = uri("https://repo.opencollab.dev/maven-snapshots/")
    }
    maven {
        name = "opencollab-releases"
        url = uri("https://repo.opencollab.dev/maven-releases/")
    }
}

dependencies {
    compileOnly("org.geysermc.floodgate:api:2.2.5-SNAPSHOT")
    compileOnly(project(":HEL-Core"))

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

// Tests load the real config.yml through Bukkit's YamlConfiguration, so they see the same API as the plugin.
configurations.testImplementation {
    extendsFrom(configurations.compileOnly.get())
}

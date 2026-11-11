// HEL-Quests: data-driven quest engine (quests are YAML files in plugins/HEL-Quests/quests/).
// Needs Citizens (quest-giver NPC clicks), the Floodgate API (Bedrock forms) and HEL-Core
// (owns /hel and the Java/Bedrock UI-path check); all are provided by the server at runtime.
repositories {
    maven {
        name = "citizens"
        url = uri("https://maven.citizensnpcs.co/repo")
    }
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
    compileOnly("net.citizensnpcs:citizens-main:2.0.43-SNAPSHOT") {
        exclude(group = "*", module = "*")
    }
    compileOnly("org.geysermc.floodgate:api:2.2.5-SNAPSHOT")
    compileOnly(project(":HEL-Core"))

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

// Tests parse quest files through Bukkit's YamlConfiguration, same API as the plugin.
configurations.testImplementation {
    extendsFrom(configurations.compileOnly.get())
}

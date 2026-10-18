// HEL-Blueprint: "Java controls, Bedrock follows" for HoloPrint blueprint tiles.
// Watches SyncmaticaPaper's placements.json, keeps one invisible text_display carrier at the
// active tile and writes active.json for the HEL-BlueprintExt Geyser extension (separate build
// in ../HEL-BlueprintExt). Kept as its own module so it can be removed cleanly.
//
// Floodgate API (compileOnly, same pin as HEL-Core/HEL-Builder) tells Bedrock players apart.
// Gson comes with the Paper API.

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
}

// Parsing/selection tests need Gson from the Paper API on the test classpath.
configurations.testImplementation {
    extendsFrom(configurations.compileOnly.get())
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

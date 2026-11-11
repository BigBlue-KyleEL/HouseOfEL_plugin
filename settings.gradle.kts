pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/")
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "HouseOfEL"

include("HEL-Core", "HEL-Builder", "HEL-Encounters", "HEL-LLM", "HEL-Blueprint", "HEL-Weapons", "HEL-Travel", "HEL-Quests")
include("common", "fabric")

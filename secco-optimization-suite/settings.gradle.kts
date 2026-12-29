pluginManagement {
    repositories {
        maven {
            name = "Fabric"
            url = uri("https://maven.fabricmc.net/")
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "secco-optimization-suite"

include(":common")
include(":versions:v1_20_1")
include(":versions:v1_21_1")
include(":versions:v1_21_11")

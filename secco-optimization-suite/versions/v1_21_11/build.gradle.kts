plugins {
    id("fabric-loom")
    `java-library`
}

group = "com.secco.suite"
version = "0.1.0"

val minecraftVersion = project.property("minecraft_version") as String
val javaVersion = project.property("java_version") as String

base {
    archivesName.set("secco-suite-mc$minecraftVersion")
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings("net.fabricmc:yarn:${project.property("yarn_mappings")}:v2")
    modImplementation("net.fabricmc:fabric-loader:${project.property("loader_version")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${project.property("fabric_api_version")}")

    testImplementation("junit:junit:4.13.2")
}

sourceSets {
    main {
        java.srcDir("${rootProject.projectDir}/common/src/main/java")
    }
}

java {
    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(javaVersion.toInt())
    options.encoding = "UTF-8"
}

tasks.processResources {
    val modVersion = project.version.toString()
    inputs.property("version", modVersion)
    filesMatching("fabric.mod.json") {
        expand(mapOf("version" to modVersion))
    }
}

tasks.test {
    useJUnit()
}

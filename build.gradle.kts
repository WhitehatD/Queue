plugins {
    id("io.github.goooler.shadow") version "8.1.8"
    java
}

group = "me.whitehatd.aquila.queue"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
    mavenLocal()
    maven("https://projectlombok.org/edge-releases")
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.codemc.io/repository/maven-releases/")
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    maven("https://maven.enginehub.org/repo/")
    maven("https://jitpack.io")
    maven("https://repo.aikar.co/content/groups/aikar/")
    maven("https://repo.codemc.org/repository/maven-public/") {
        name = "codemc"
    }
    maven("https://repo.infernalsuite.com/repository/maven-snapshots/")
}

dependencies {
    // Lombok dependencies
    compileOnly("org.projectlombok:lombok:edge-SNAPSHOT")
    annotationProcessor("org.projectlombok:lombok:edge-SNAPSHOT")
    compileOnly("net.luckperms:api:5.4")

    // Paper API for Minecraft
    compileOnly("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")

    // Aikar Command Framework
    implementation("co.aikar:acf-paper:0.5.1-SNAPSHOT")

    implementation(fileTree("../libs"))

    implementation("redis.clients:jedis:5.2.0")

    compileOnly("com.github.decentsoftware-eu:decentholograms:2.9.6")

    // NBT API for tagging hotbar items
    compileOnly("de.tr7zw:item-nbt-api-plugin:2.15.1")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.compileJava {
    options.encoding = "UTF-8"
}

tasks.shadowJar {
    relocate("gg.supervisor", "me.whitehatd.supervisor")
    relocate("de.tr7zw.changeme.nbtapi", "me.whitehatd.nbtapi")
    //destinationDirectory.set(file("C:\\Users\\alexc\\Desktop\\spigot 1.21\\plugins"))
    archiveFileName.set("Aquila-Queue-${project.version}.jar")

}

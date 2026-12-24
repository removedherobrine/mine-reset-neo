plugins {
    java
}

group = "io.github.removedherobrine"

// Oldest API we support. Override to check source compatibility with another one:
//   gradlew compileJava -PspigotApi=26.4.1-R0.1-SNAPSHOT
val spigotApi = providers.gradleProperty("spigotApi").getOrElse("1.21.1-R0.1-SNAPSHOT")

repositories {
    mavenCentral()
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://maven.enginehub.org/repo/")
}

dependencies {
    compileOnly("org.spigotmc:spigot-api:$spigotApi")
    compileOnly("com.sk89q.worldedit:worldedit-bukkit:7.3.9") { isTransitive = false }
    compileOnly("com.sk89q.worldedit:worldedit-core:7.3.9") { isTransitive = false }

    testImplementation("io.papermc.paper:paper-api:26.3.build.278-stable")
    testImplementation("org.mockbukkit.mockbukkit:mockbukkit-v26.3:4.134.1")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

tasks.compileJava {
    // Java 21 bytecode runs on 1.21 servers as well as 26.x (Java 25) ones.
    options.release = 21
    // A warning fails the build, so that none pile up.
    options.compilerArgs.addAll(listOf("-Xlint:all,-deprecation,-removal,-classfile,-processing", "-Werror"))
}

tasks.processResources {
    val props = mapOf("version" to version)
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") { expand(props) }
}

tasks.jar {
    from(files("LICENSE", "NOTICE")) { into("META-INF") }
}

// No file times and a fixed file order in the jar, so that the same sources and the same JDK give the same bytes.
tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.test {
    useJUnitPlatform()
    // MockBukkit's server is static, so test classes run in parallel processes, not threads.
    maxParallelForks = 2
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
}

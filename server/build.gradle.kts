plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
    application
}

group = "com.example.serena"
version = "0.1.0"

application {
    mainClass.set("com.example.serena.server.ApplicationKt")
}

dependencies {
    implementation(platform("io.ktor:ktor-bom:3.6.2"))
    implementation("io.ktor:ktor-server-core")
    implementation("io.ktor:ktor-server-netty")
    implementation("io.ktor:ktor-server-content-negotiation")
    implementation("io.ktor:ktor-serialization-kotlinx-json")
    implementation("io.ktor:ktor-server-call-logging")
    implementation("ch.qos.logback:logback-classic:1.5.18")
    // Cliente oficial de Claude (Anthropic)
    implementation("com.anthropic:anthropic-java:3.16.0")

    testImplementation("io.ktor:ktor-server-test-host")
    testImplementation(kotlin("test"))
}

plugins {
    id("org.jetbrains.kotlin.jvm") version "2.1.10"
    id("com.gradleup.shadow") version "8.3.6"
}

version = "1.0.0-SNAPSHOT"
group = "io.smileinspector.keycloak"

repositories {
    mavenCentral()
}

val keycloakVersion = project.properties["keycloakVersion"]
val kotestVersion = project.properties["kotestVersion"]
val mockkVersion = project.properties["mockkVersion"]
val awsSdkVersion = project.properties["awsSdkVersion"]
val resteasyVersion = project.properties["resteasyVersion"]

dependencies {
    compileOnly("org.keycloak:keycloak-server-spi:$keycloakVersion")
    compileOnly("org.keycloak:keycloak-server-spi-private:$keycloakVersion")
    compileOnly("org.keycloak:keycloak-services:$keycloakVersion")
    compileOnly("org.keycloak:keycloak-model-storage:$keycloakVersion")
    compileOnly("org.keycloak:keycloak-model-storage-private:$keycloakVersion")

    implementation(kotlin("stdlib"))

    // Keycloak already carries netty and apache-client, and the shaded copies clash; url-connection-client
    // is the JDK-only client the SES client falls back to.
    implementation("software.amazon.awssdk:sesv2:$awsSdkVersion") {
        exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
        exclude(group = "software.amazon.awssdk", module = "apache-client")
        exclude(group = "software.amazon.awssdk", module = "apache5-client")
    }
    implementation("software.amazon.awssdk:url-connection-client:$awsSdkVersion")

    testImplementation("org.keycloak:keycloak-server-spi:$keycloakVersion")
    testImplementation("org.keycloak:keycloak-server-spi-private:$keycloakVersion")
    testImplementation("org.keycloak:keycloak-services:$keycloakVersion")
    testImplementation("org.keycloak:keycloak-model-storage:$keycloakVersion")
    testImplementation("org.keycloak:keycloak-model-storage-private:$keycloakVersion")
    testImplementation("io.kotest:kotest-runner-junit5:$kotestVersion")
    testImplementation("io.kotest:kotest-assertions-core:$kotestVersion")
    testImplementation("io.mockk:mockk:$mockkVersion")
    testImplementation("org.jboss.resteasy:resteasy-core:$resteasyVersion")
}

kotlin {
    jvmToolchain(21)
}

tasks.jar {
    archiveClassifier.set("plain")
}

tasks.shadowJar {
    archiveClassifier.set("")
    mergeServiceFiles()
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}

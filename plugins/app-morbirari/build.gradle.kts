import io.spring.gradle.dependencymanagement.dsl.DependencyManagementExtension
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
    `java-library`
    id("io.spring.dependency-management") version "1.1.7"
}

group = "io.blocktics.apps"
version = "1.0.0-SNAPSHOT"

val blockticsSdkVersion = "1.0.0-SNAPSHOT"
val springBootVersion = "3.5.16"
val javaTargetVersion = 25

repositories {
    // Publicar desde BlockTics con: .\gradlew.bat :sdk:blocktics-sdk:publishToMavenLocal
    mavenLocal()
    mavenCentral()
}

java {
    sourceCompatibility = JavaVersion.toVersion(javaTargetVersion)
    targetCompatibility = JavaVersion.toVersion(javaTargetVersion)
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaTargetVersion))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(javaTargetVersion)
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

extensions.configure<DependencyManagementExtension> {
    imports {
        mavenBom("org.springframework.boot:spring-boot-dependencies:$springBootVersion")
    }
}

dependencies {
    // Contratos del SDK y runtime provistos por blocktics/core vía LOADER_PATH=/app/extensions
    compileOnly("io.blocktics:blocktics-sdk:$blockticsSdkVersion")
    compileOnly("org.springframework.boot:spring-boot-starter-web")
    compileOnly("org.springframework.boot:spring-boot-starter-thymeleaf")
    compileOnly("org.springframework.boot:spring-boot-starter-security")
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa")
    compileOnly("org.jsoup:jsoup:1.18.3")
    compileOnly("com.fasterxml.jackson.core:jackson-databind")

    testImplementation("io.blocktics:blocktics-sdk:$blockticsSdkVersion")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-web")
    testImplementation("org.springframework.boot:spring-boot-starter-thymeleaf")
    testImplementation("org.springframework.boot:spring-boot-starter-security")
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa")
    testImplementation("org.jsoup:jsoup:1.18.3")
    testImplementation("com.fasterxml.jackson.core:jackson-databind")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    testLogging {
        events(TestLogEvent.FAILED, TestLogEvent.SKIPPED)
        exceptionFormat = TestExceptionFormat.SHORT
        showStandardStreams = false
    }
}

tasks.named<Jar>("jar") {
    archiveBaseName.set("app-morbirari")
    archiveVersion.set(project.version.toString())
    destinationDirectory.set(layout.projectDirectory.dir("../../deploy/extensions"))
    manifest {
        attributes(
            "BlockTics-Plugin-Class" to "io.blocktics.apps.morbirari.MorbiRariApp",
            "BlockTics-Plugin-Id" to "morbirari",
            "BlockTics-Plugin-Version" to project.version
        )
    }
}

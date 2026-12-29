import io.spring.gradle.dependencymanagement.dsl.DependencyManagementExtension
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
    id("io.spring.dependency-management") version "1.1.7" apply false
}

val blockticsSdkVersion = "2.0.0-SNAPSHOT"
val springBootVersion = "4.2.1"
val javaTargetVersion = 25

allprojects {
    group = "io.blocktics.apps.morbirari"
    version = "2.0.0"

    repositories {
        mavenLocal()
        mavenCentral()
    }
}

subprojects {
    apply(plugin = "java-library")
    apply(plugin = "io.spring.dependency-management")

    extensions.configure<JavaPluginExtension> {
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
        options.compilerArgs.add("-Xlint:deprecation,removal")
    }

    extensions.configure<DependencyManagementExtension> {
        imports {
            mavenBom("org.springframework.boot:spring-boot-dependencies:$springBootVersion")
        }
    }

    dependencies {
        "compileOnly"("io.blocktics:blocktics-sdk:$blockticsSdkVersion")
        "testImplementation"("io.blocktics:blocktics-sdk:$blockticsSdkVersion")
        "testImplementation"("org.springframework.boot:spring-boot-starter-test")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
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
        manifest {
            attributes(
                "Plugin-Id" to project.name,
                "Plugin-Version" to project.version.toString(),
                "Spring-Boot-Version" to springBootVersion
            )
            val pf4jDeps = project.findProperty("pluginDependencies")?.toString()
            if (!pf4jDeps.isNullOrBlank()) {
                attributes("Plugin-Dependencies" to pf4jDeps)
            }
        }
    }
}

tasks.register<Copy>("deployPlugins") {
    dependsOn(subprojects.map { it.tasks.named("jar") })
    from(subprojects.map { it.layout.buildDirectory.dir("libs") }) {
        include("*.jar")
        exclude("*-plain.jar")
    }
    into(layout.projectDirectory.dir("../../deploy/plugins/enabled"))
}

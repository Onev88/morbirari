ext["pluginDependencies"] = "morbirari-api@>=2.0.0"

dependencies {
    compileOnly(project(":morbirari-api"))
    compileOnly("org.springframework.boot:spring-boot-starter-jdbc")
    compileOnly("org.jsoup:jsoup:1.18.3")
    compileOnly("tools.jackson.core:jackson-databind")

    testImplementation(project(":morbirari-api"))
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc")
    testImplementation("org.jsoup:jsoup:1.18.3")
    testImplementation("tools.jackson.core:jackson-databind")
}

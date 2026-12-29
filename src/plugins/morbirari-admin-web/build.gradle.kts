ext["pluginDependencies"] = "morbirari-api@>=2.0.0, morbirari-service@>=2.0.0"

dependencies {
    compileOnly(project(":morbirari-api"))
    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
    compileOnly("org.springframework.boot:spring-boot-starter-thymeleaf")
    compileOnly("org.springframework.boot:spring-boot-starter-security")
}

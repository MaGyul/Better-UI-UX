plugins {
    `java-library`
}

repositories { mavenCentral() }

// 선택 모듈(AGPL-3.0, 이 폴더의 LICENSE): 팩 GLSL 셰이더 검사·변환. 본 모드(Apache-2.0)에는 넣지 않는다(docs/shader-plan.md S5).
version = "0.1.0"

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}

dependencies {
    compileOnly(project(":core"))   // ShaderChecker 인터페이스(Apache-2.0). 본 모드가 이미 갖고 있으므로 묶지 않는다
    testImplementation(project(":core"))
    implementation("io.github.douira:glsl-transformer:2.0.2") {
        exclude(group = "org.antlr", module = "antlr4")   // ANTLR 도구(icu4j 13MB 포함)는 실행에 필요 없다: 런타임(antlr4-runtime)만 쓴다
    }
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

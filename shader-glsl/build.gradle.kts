plugins {
    `java-library`
}

repositories { mavenCentral() }

// 선택 모듈(AGPL-3.0, 이 폴더의 LICENSE): 팩 GLSL 셰이더 검사·변환. 본 모드(Apache-2.0)에는 넣지 않는다(docs/shader-plan.md S5).
version = providers.gradleProperty("shader_version").get()   // 본 모드와 따로(gradle.properties)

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

// ---- 배포용 묶음 ----
// 선택 모듈을 "모드 jar 하나"로 묶는다: glsl-transformer·ANTLR 런타임 + 우리 클래스 + 예제 팩(uiux/shader_demo) + 모드 메타(Fabric/NeoForge) + LICENSE.
// 사용: ./gradlew :shader-glsl:bundleJar → build/libs/shader-glsl-<버전>-bundle.jar 를 mods 폴더에 넣는다(Better UI/UX 와 함께, 서버에도).
val externalJars = configurations.runtimeClasspath.map { cp ->
    cp.incoming.artifactView {
        componentFilter { id -> id is org.gradle.api.artifacts.component.ModuleComponentIdentifier }
    }.files.filter { it.name.endsWith(".jar") }
}

tasks.register<Jar>("bundleJar") {
    archiveClassifier = "bundle"
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(sourceSets.main.get().output)
    from(layout.projectDirectory.file("LICENSE")) { into("META-INF") }   // AGPL-3.0 전문
    from(layout.projectDirectory.file("NOTICE")) { into("META-INF") }    // 이 애드온만 AGPL 인 이유와 묶은 라이브러리
    from(layout.projectDirectory.dir("bundle-meta")) {
        filesMatching(listOf("fabric.mod.json", "META-INF/neoforge.mods.toml")) { expand("version" to project.version.toString()) }
    }
    from(externalJars.map { jars -> jars.map { zipTree(it) } }) {
        exclude("META-INF/MANIFEST.MF", "module-info.class", "META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "META-INF/versions/**")
    }
}

import java.util.Collections
import java.util.zip.ZipFile

plugins {
    `java-library`
    id("com.gradleup.shadow") version "9.6.1"   // shaded-jaad 와 같은 판(F11g, D39)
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
// 선택 모듈을 "모드 jar 하나"로 묶는다: glsl-transformer·ANTLR 런타임(+glsl-transformer 안의 commons-collections4 일부) + 우리 클래스
// + 예제 팩(uiux/shader_demo) + 모드 메타(Fabric/NeoForge) + LICENSE.
// 묶은 라이브러리는 우리 패키지(dev.magyul.betteruiux.shader.lib) 아래로 옮긴다(F11g, D39): 다른 모드가 같은 라이브러리를 가지면
// NeoForge 는 "같은 패키지 두 모듈"로 시작하지 못하고, Fabric 은 다른 판끼리 충돌한다.
// 사용: ./gradlew :shader-glsl:bundleJar → build/libs/shader-glsl-<버전>-bundle.jar 를 mods 폴더에 넣는다(Better UI/UX 와 함께, 서버에도).
val relocations = mapOf(
    "io.github.douira.glsl_transformer" to "dev.magyul.betteruiux.shader.lib.glsl_transformer",
    "org.antlr.v4.runtime" to "dev.magyul.betteruiux.shader.lib.antlr",
    "org.apache.commons.collections4" to "dev.magyul.betteruiux.shader.lib.collections4",
)

tasks.shadowJar {
    archiveClassifier = "bundle"
    configurations = listOf(project.configurations.runtimeClasspath.get())   // core 는 compileOnly 라 들어가지 않는다
    relocations.forEach { (from, to) -> relocate(from, to) }
    from(layout.projectDirectory.file("LICENSE")) { into("META-INF") }   // AGPL-3.0 전문
    from(layout.projectDirectory.file("NOTICE")) { into("META-INF") }    // 이 애드온만 AGPL 인 이유와 묶은 라이브러리
    from(layout.projectDirectory.dir("bundle-meta")) {
        filesMatching(listOf("fabric.mod.json", "META-INF/neoforge.mods.toml")) { expand("version" to project.version.toString()) }
    }
    exclude("module-info.class", "META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "META-INF/versions/**", "META-INF/maven/**")
    // 묶음의 클래스는 우리 패키지 아래에만 있어야 한다(옮기지 못한 라이브러리가 새로 생기면 여기서 멈춘다)
    doLast {
        val stray = mutableListOf<String>()
        val zip = ZipFile(archiveFile.get().asFile)
        try {
            for (e in Collections.list(zip.entries())) {
                val n = e.name
                if (n.endsWith(".class") && !n.startsWith("dev/magyul/betteruiux/shader/") && stray.size < 5) stray.add(n)
            }
        } finally {
            zip.close()
        }
        if (stray.isNotEmpty()) throw GradleException("shader-glsl 묶음에 옮기지 않은 클래스가 있다(다른 모드와 패키지가 겹칠 수 있다): $stray")
    }
}

tasks.register("bundleJar") {
    group = "build"
    description = "셰이더 애드온 배포 jar(라이브러리를 우리 패키지로 옮긴 것)"
    dependsOn(tasks.shadowJar)
}

// 옮긴 묶음 jar 로 같은 단위 시험을 돌린다(옮기면서 문자열 상수·리플렉션이 깨지지 않았는지). check 에 걸려 있다
val bundleTest = tasks.register<Test>("bundleTest") {
    description = "묶음 jar(옮긴 라이브러리)로 단위 시험"
    group = "verification"
    useJUnitPlatform()
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = files(tasks.shadowJar) + sourceSets.test.get().output +
            (configurations.testRuntimeClasspath.get() - sourceSets.main.get().output - configurations.runtimeClasspath.get())   // 원래 클래스·라이브러리는 빼고 core·JUnit 만
    doFirst {
        val leaked = classpath.files.filter { f -> f.name.startsWith("glsl-transformer") || f.name.startsWith("antlr4-runtime") }
        if (leaked.isNotEmpty()) throw GradleException("bundleTest 에 옮기지 않은 원래 라이브러리가 섞였다: $leaked")
    }
}
tasks.check { dependsOn(bundleTest) }

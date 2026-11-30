import java.util.Collections
import java.util.zip.ZipFile

plugins {
    `java-library`
}

repositories { mavenCentral() }

// 애드온은 본 모드와 따로 버전을 쓴다(gradle.properties 의 script_version): 묶음 jar 이름과 fabric.mod.json·neoforge.mods.toml 의 버전
version = providers.gradleProperty("script_version").get()

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}

val graalVersion = "25.5.5.0.3"

dependencies {
    api(project(":core"))
    implementation("org.graalvm.polyglot:polyglot:$graalVersion")
    runtimeOnly("org.graalvm.polyglot:js:$graalVersion")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // 문구를 단정하는 테스트는 한국어 기준이다(core 와 같다).
    systemProperty("betteruiux.lang", (project.findProperty("lang") ?: "ko_kr").toString())
}

// ---- 배포용 묶음 ----
// 선택 모듈을 "모드 jar 하나"로 묶는다: GraalJS 의존성 jar 들의 내용 + 우리 클래스 + 모드 메타데이터(Fabric/NeoForge 둘 다).
// 사용: ./gradlew :script-graal:bundleJar  →  build/libs/script-graal-<버전>-bundle.jar 를 mods 폴더에 넣는다(Better UI/UX 와 함께).
val truffleServices = "META-INF/services/com.oracle.truffle.api.provider.TruffleLanguageProvider"
val bundleExtra = layout.buildDirectory.dir("bundle-extra")

// 묶음에는 GraalJS(org.graalvm.*)만 넣는다. 우리 프로젝트(core/api)는 Better UI/UX 본 모드가 이미 갖고 있으므로 넣으면
// 오래된 사본이 클래스로더에서 본 모드를 가려 NoSuchMethodError 가 난다. core 가 끌어오는 라이브러리(javacpp·FFmpeg 바인딩·JCodec·
// 소리 해독기)도 본 모드 jar 에 이미 있다: 함께 넣으면 NeoForge 가 두 모듈에 같은 패키지가 있다며 시작하지 못한다
// ("Module better_uiux contains package org.bytedeco.javacpp.chrono, module better_uiux_script exports package ...", 깨끗한 인스턴스 확인 2026-11-28).
val externalJars = configurations.runtimeClasspath.map { cp ->
    cp.incoming.artifactView {
        componentFilter { id -> id is org.gradle.api.artifacts.component.ModuleComponentIdentifier && id.group.startsWith("org.graalvm") }
    }.files.filter { it.name.endsWith(".jar") }
}

val mergeServices = tasks.register("mergeTruffleServices") {
    val jars = externalJars
    inputs.files(jars)
    outputs.dir(bundleExtra)
    doLast {
        // 이 서비스 파일만 두 jar(js-language, regex)에 있어서 합쳐야 한다.
        val lines = linkedSetOf<String>()
        jars.get().forEach { jar ->
            zipTree(jar).matching { include(truffleServices) }.files.forEach { f ->
                f.readLines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { lines += it }
            }
        }
        val out = bundleExtra.get().file(truffleServices).asFile
        out.parentFile.mkdirs()
        out.writeText(lines.joinToString("\n", postfix = "\n"))
    }
}

tasks.register<Jar>("bundleJar") {
    archiveClassifier = "bundle"
    manifest { attributes("Multi-Release" to "true") }   // Truffle 이 META-INF/versions/ 의 버전별 클래스를 쓰므로 반드시 필요하다
    dependsOn(mergeServices)
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(sourceSets.main.get().output)
    from(bundleExtra)
    from(layout.projectDirectory.dir("bundle-meta")) {
        filesMatching(listOf("fabric.mod.json", "META-INF/neoforge.mods.toml")) { expand("version" to project.version.toString()) }
    }
    from(externalJars.map { jars -> jars.map { zipTree(it) } }) {
        exclude("META-INF/MANIFEST.MF", "module-info.class", "META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", truffleServices)
    }
    // 본 모드와 같은 패키지가 들어가면 NeoForge 가 시작하지 못한다(위 externalJars 주석): 묶음의 클래스는 이 패키지들 아래에만 있어야 한다
    doLast {
        val allowed = listOf("com/oracle/", "org/graalvm/", "dev/magyul/betteruiux/script/graal/", "META-INF/")
        val stray = mutableListOf<String>()
        val zip = ZipFile(archiveFile.get().asFile)
        try {
            for (e in Collections.list(zip.entries())) {
                val n = e.name
                if (n.endsWith(".class") && allowed.none { prefix -> n.startsWith(prefix) } && stray.size < 5) stray.add(n)
            }
        } finally {
            zip.close()
        }
        if (stray.isNotEmpty()) throw GradleException("script-graal 묶음에 GraalJS 밖의 클래스가 있다(본 모드와 패키지가 겹칠 수 있다): $stray")
    }
}

plugins {
    id("net.fabricmc.fabric-loom") version "1.19-SNAPSHOT" // gradle.properties의 loom_version과 맞출 것
}

repositories {
    mavenCentral()
    maven("https://maven.terraformersmc.com/releases/") { name = "TerraformersMC" }   // ModMenu(선택 의존성)
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

dependencies {
    val mc = providers.gradleProperty("minecraft_version").get()
    add("minecraft", "com.mojang:minecraft:$mc")
    implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    implementation("net.fabricmc.fabric-api:fabric-api:${providers.gradleProperty("fabric_api_version").get()}")

    implementation(project(":core"))
    include(project(":core"))
    include(project(":api"))   // core 가 api 에 의존한다(UiGfx, DrawList …). 빠지면 배포 jar 가 NoClassDefFoundError(code-issues 0.1)
    include("org.jcodec:jcodec:0.2.5")          // 영상(mp4/H.264) 해독 라이브러리(순수 Java)
    // FFmpeg 의 Java 바인딩(네이티브는 넣지 않는다: 실행 중에 내려받는다, core 의 media/NativeFfmpeg). 버전은 core 와 같게.
    include("org.bytedeco:javacpp:1.5.14")
    include("org.bytedeco:ffmpeg:8.1.2-1.5.14") { isTransitive = false }
    include("org.bytedeco:javacv:1.5.14") { isTransitive = false }
    // FFmpeg 를 못 쓸 때의 순수 Java 소리 해독기(Ogg Vorbis, Opus, FLAC, AAC)
    include("org.jcraft:jorbis:0.0.17")
    include("io.github.jaredmdobson:concentus:1.0.2")
    include("org.jflac:jflac-codec:1.5.2")
    include(project(":shaded-jaad"))
    // ModMenu(선택): 있으면 모드 목록의 설정 버튼이 설정 화면(ConfigScreen)을 연다. 컴파일에만 쓰고 배포 jar 에는 넣지 않는다.
    compileOnly("com.terraformersmc:modmenu:21.0.1")
    // -PmodMenu : 개발 실행에 ModMenu 를 함께 띄운다(기본은 끔: GameTest 의 타이틀 화면이 바뀌지 않게).
    if (providers.gradleProperty("modMenu").isPresent) localRuntime("com.terraformersmc:modmenu:21.0.1")
    // 개발 실행에서만 스크립트 런타임(GraalJS)을 함께 띄운다. 배포 jar 에는 넣지 않는다(선택 모듈).
}

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("fabric.mod.json") { expand("version" to project.version) }
}

// 26.x 공통 백엔드 소스를 로더 모듈이 함께 컴파일한다(두 로더 모두 같은 공식 이름의 마인크래프트 클래스를 사용).
sourceSets.main {
    java.srcDir("../backend-mc26/src/main/java")
    resources.srcDir("../backend-mc26/src/main/resources")
    // 언어 파일은 core 에 있다(core 도 직접 읽는다). core 는 jar 안의 jar 라 게임의 리소스팩에 잡히지 않으므로 모드 리소스에도 넣는다.
    resources.srcDir("../core/src/main/resources")
}

// 개발 실행(runClient)에서만 스크립트 런타임(GraalJS)을 클래스패스에 더한다. 배포 jar 에는 넣지 않는 선택 모듈이고,
// 일반 의존성으로 걸면 Loom 이 GraalJS jar 를 리맵하려다 실패하므로 Loom 이 모르는 별도 설정으로 풀어서 실행 태스크에만 붙인다.
val scriptRuntimeDeps = configurations.dependencyScope("scriptRuntimeDeps")
val scriptRuntime = configurations.resolvable("scriptRuntime") {
    extendsFrom(scriptRuntimeDeps.get())
    attributes { attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage::class.java, Usage.JAVA_RUNTIME)) }
}
dependencies {
    add("scriptRuntimeDeps", project(":script-graal"))
    add("scriptRuntimeDeps", project(":shader-glsl"))   // 셰이더 애드온(AGPL-3.0)도 개발 실행·GameTest 에만(F10f, S5)
}
// -PscriptFromMods : 개발용 클래스패스를 붙이지 않고, run/mods 에 넣은 배포용 묶음(bundleJar)으로 스크립트 런타임을 확인한다.
if (!providers.gradleProperty("scriptFromMods").isPresent) tasks.matching { it.name == "runClient" || it.name == "runClientGameTest" }.configureEach {   // GameTest 도 스크립트(mcv) 화면을 확인한다
    // GraalJS 의 일부 의존성은 .pom 파일이 같이 풀려 나오는데 jar 가 아니라서 로더가 읽다가 실패한다: jar 만 붙인다.
    (this as JavaExec).classpath(scriptRuntime.get().filter { it.name.endsWith(".jar") })
}

// 전용 서버 스모크(./gradlew :fabric:runServerSmoke): 진짜 전용 서버를 build/run/serverSmoke 에서 띄워 확인하고 끈다(../gradle/server-smoke.gradle.kts).
loom {
    accessWidenerPath = file("src/main/resources/better_uiux.accesswidener")   // Slot.x/y, imageWidth/Height 의 final 을 푼다(F10e)
    runs {
        register("serverSmoke") {
            server()
            name("Server Smoke")
            runDir("build/run/serverSmoke")
            ideConfigGenerated(false)
        }
    }
}
apply(from = "../gradle/server-smoke.gradle.kts")

// 인게임 클라이언트 GameTest(./gradlew :fabric:runClientGameTest): 실제 창/월드/입력으로 에디터를 검증한다.
// EULA 동의(eula)는 켜지 않는다: 동의는 사용자가 직접 해야 한다. 전용 서버 시험(DedicatedServerClientGameTest)은 사용자가 동의한
// run/eula.txt 를 GameTest 실행 폴더로 복사해 쓰고(아래 doFirst), 그 파일이 없으면 건너뛴다. 나머지는 싱글플레이(내장 서버)라 필요 없다.
fabricApi {
    configureTests {
        createSourceSet.set(true)
        modId.set("better-uiux-test")
        enableGameTests.set(false)
        enableClientGameTests.set(true)
    }
}

// -PgameTests=UimlBinding,ApiDemo : 클래스 이름에 이 글자가 든 GameTest 만 돌린다(쉼표로 여럿). 없으면 전부(오래 걸린다: 약 8분).
// 작업 중에는 바뀐 부분의 GameTest 만 돌리고, 전체는 마지막에 한 번 돌린다.
tasks.named<ProcessResources>("processGametestResources") {
    val only = providers.gradleProperty("gameTests")
    inputs.property("gameTests", only.orElse(""))
    doLast {
        val wanted = only.orNull?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
        val f = destinationDir.resolve("fabric.mod.json")
        @Suppress("UNCHECKED_CAST")
        val json = groovy.json.JsonSlurper().parse(f) as MutableMap<String, Any>
        @Suppress("UNCHECKED_CAST")
        val entrypoints = json["entrypoints"] as MutableMap<String, Any>
        @Suppress("UNCHECKED_CAST")
        val all = entrypoints["fabric-client-gametest"] as List<String>
        // WikiShots(위키 이미지 찍기, F11h)는 이름으로 고를 때만 돈다(전체 실행에서는 뺀다)
        if (wanted.isNullOrEmpty()) {
            entrypoints["fabric-client-gametest"] = all.filter { !it.endsWith(".WikiShotsClientGameTest") }
            f.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(json)))
            return@doLast
        }
        val kept = all.filter { c -> wanted.any { c.substringAfterLast('.').contains(it, ignoreCase = true) } }
        if (kept.isEmpty()) throw GradleException("-PgameTests=${only.get()} 에 맞는 GameTest 가 없다: ${all.map { it.substringAfterLast('.') }}")
        entrypoints["fabric-client-gametest"] = kept
        f.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(json)))
        logger.lifecycle("GameTest 만 실행: ${kept.map { it.substringAfterLast('.') }}")
    }
}

// 실제 권한 플러그인 확인용: fabric/build/gametest-mods 에 둔 모드 jar(예: LuckPerms)는 GameTest 실행 폴더의 mods 에만 복사한다
// (개발용 run 폴더와 배포물에는 들어가지 않는다). 폴더가 비어 있으면 아무것도 하지 않는다.
tasks.matching { it.name == "runClientGameTest" }.configureEach {
    (this as JavaExec).args("--width", "1920", "--height", "1080")
    // GameTest 는 화면의 문구(한국어)를 단정한다: 게임 언어와 상관없이 모드의 문구를 한국어로 고정한다(-Plang=en_us 로 바꿀 수 있다).
    // WikiShots(위키 이미지)는 영어 UI 로 찍는다(영어·한국어 쪽이 같은 그림을 쓴다, F11h)
    val wikiShots = providers.gradleProperty("gameTests").orNull?.contains("WikiShots", ignoreCase = true) == true
    (this as JavaExec).jvmArgs("-Dbetteruiux.lang=" + (project.findProperty("lang") ?: if (wikiShots) "en_us" else "ko_kr"))
    if (wikiShots) (this as JavaExec).jvmArgs("-Dbetteruiux.wikiImages=" + rootProject.layout.projectDirectory.dir("wiki/images").asFile.absolutePath)
    // 편집기 브리지의 찾기 파일을 사용자 홈(~/.better-uiux/bridges)이 아니라 빌드 폴더에 쓴다(GameTest 가 탐침으로 붙는다)
    (this as JavaExec).environment("BETTERUIUX_BRIDGE_DIR", layout.buildDirectory.dir("run/clientGameTest/bridges").get().asFile.absolutePath)
    // -PgfxBackend=vulkan|opengl : 그래픽 백엔드를 실행 인자로 고정해서 같은 GameTest(픽셀 검사 포함)를 돌린다(없으면 게임 기본값).
    providers.gradleProperty("gfxBackend").orNull?.let { (this as JavaExec).args("--graphicsBackend", it) }   // 전체화면 모니터 크기: GUI 배율 3·4 까지 확인한다
    doFirst {
        val eula = file("run/eula.txt")
        if (eula.isFile && eula.readText().lines().any { it.trim() == "eula=true" }) {
            eula.copyTo(layout.buildDirectory.file("run/clientGameTest/eula.txt").get().asFile, overwrite = true)
        }
        copy {
            from(layout.buildDirectory.dir("gametest-mods"))
            include("*.jar")
            into(layout.buildDirectory.dir("run/clientGameTest/mods"))
        }
    }
}

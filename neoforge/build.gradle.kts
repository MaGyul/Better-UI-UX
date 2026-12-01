plugins {
    `java-library`
    id("net.neoforged.moddev") version "2.0.148"
}

repositories { mavenCentral() }

java.toolchain.languageVersion = JavaLanguageVersion.of(25)

neoForge {
    version = providers.gradleProperty("neo_version").get()

    runs {
        register("client") {
            client()
            // 개발용 자동 접속: -PquickPlay=localhost:25565 (이름은 Dev)
            providers.gradleProperty("quickPlay").orNull?.let { programArguments.addAll("--username", "Dev", "--quickPlayMultiplayer", it) }
            systemProperty("forge.logging.markers", "REGISTRIES")
        }
        // 스모크 테스트(./gradlew :neoforge:runSmokeClient): 타이틀 화면에서 CSS3 데모를 열어 렌더링을 확인하고 종료한다(NeoSmoke).
        register("smokeClient") {
            client()
            systemProperty("betteruiux.smoke", "true")
        }
        // 미디어 스모크(./gradlew :neoforge:runSmokeMediaClient): <audio>/<video> 재생, 소리, 컨트롤 바, 정리를 확인하고 종료한다(NeoMediaSmoke).
        register("smokeMediaClient") {
            client()
            systemProperty("betteruiux.smoke.media", "true")
        }
        register("server") {
            server()
            programArgument("--nogui")
        }
        // 전용 서버 스모크(./gradlew :neoforge:runServerSmoke): build/run/serverSmoke 에서 띄워 확인하고 끈다(../gradle/server-smoke.gradle.kts).
        register("serverSmoke") {
            server()
            programArgument("--nogui")
            gameDirectory = layout.buildDirectory.dir("run/serverSmoke").get().asFile
        }
    }

    mods {
        register("better_uiux") {
            sourceSet(sourceSets.main.get())
        }
    }
}

apply(from = "../gradle/server-smoke.gradle.kts")

dependencies {
    implementation(project(":core"))
    // 개발 실행에서만 스크립트 런타임(GraalJS)을 함께 띄운다. 배포 jar 에는 넣지 않는다(선택 모듈).
    runtimeOnly(project(":script-graal"))
    runtimeOnly(project(":shader-glsl"))   // 셰이더 애드온(AGPL-3.0, F10f S5)도 개발 실행에서만
}

// 배포 jar에 core 클래스를 합친다(M0 단순화; 추후 JarJar로 전환 가능).
tasks.jar {
    from(project(":core").extensions.getByType<SourceSetContainer>()["main"].output)
    // core 가 의존하는 api 모듈(UiGfx, DrawList …)도 합친다. 빠지면 배포 jar 가 NoClassDefFoundError(code-issues 0.1)
    from(project(":api").extensions.getByType<SourceSetContainer>()["main"].output)
    // 영상/소리 해독 라이브러리(JCodec 순수 Java, FFmpeg 의 Java 바인딩 javacpp/ffmpeg/javacv, 순수 Java 소리 해독기)도 같은 jar 에 합친다.
    // FFmpeg 네이티브는 넣지 않는다(실행 중에 내려받는다). module-info 는 빼야 모드 jar 가 엉뚱한 이름의 모듈이 되지 않는다.
    val bundled = listOf("jcodec", "javacpp-", "ffmpeg-", "javacv-", "jorbis", "concentus", "jflac", "shaded-jaad")
    from(configurations.runtimeClasspath.map { cp -> cp.filter { f -> f.name.endsWith(".jar") && bundled.any { f.name.startsWith(it) } }.map { zipTree(it) } }) {
        exclude("META-INF/MANIFEST.MF", "META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "module-info.class", "META-INF/versions/*/module-info.class")
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.processResources {
    val props = mapOf(
        "mod_version" to project.version.toString(),
        "neo_version" to providers.gradleProperty("neo_version").get(),
        "minecraft_version_range" to "[26.3]",
    )
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}

// 26.x 공통 백엔드 소스를 로더 모듈이 함께 컴파일한다(두 로더 모두 같은 공식 이름의 마인크래프트 클래스를 사용).
sourceSets.main {
    java.srcDir("../backend-mc26/src/main/java")
    resources.srcDir("../backend-mc26/src/main/resources")
    // 언어 파일(core 에 있다)이 게임의 리소스팩에도 잡히게 모드 리소스에 넣는다. jar 에서는 core 출력과 겹치지만 내용이 같다(EXCLUDE).
    resources.srcDir("../core/src/main/resources")
}

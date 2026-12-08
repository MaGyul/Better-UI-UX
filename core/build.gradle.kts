plugins {
    `java-library`
}

repositories { mavenCentral() }

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}

dependencies {
    api(project(":api"))
    // 영상(H.264/mp4) 해독: 순수 Java(JCodec), 네이티브 없음.
    implementation("org.jcodec:jcodec:0.2.5")
    // 여러 형식의 영상/소리 해독: FFmpeg(bytedeco). 여기에는 Java 바인딩만 넣고, 네이티브는 실행 중에 내려받는다(media/NativeFfmpeg).
    // 버전을 바꾸면 media/FfmpegNatives 의 고정 표(크기/sha256)도 같이 바꾼다.
    implementation("org.bytedeco:javacpp:1.5.14")
    implementation("org.bytedeco:ffmpeg:8.1.2-1.5.14") { isTransitive = false }
    implementation("org.bytedeco:javacv:1.5.14") { isTransitive = false }   // FFmpegFrameGrabber 만 쓴다(opencv 등 전이 의존성은 받지 않는다)
    // FFmpeg 를 못 쓸 때(오프라인 등)의 순수 Java 소리 해독기: Ogg Vorbis(JOrbis, LGPL), Opus(Concentus, BSD), FLAC(jFLAC, LGPL).
    implementation("org.jcraft:jorbis:0.0.17")
    implementation("io.github.jaredmdobson:concentus:1.0.2")
    implementation("org.jflac:jflac-codec:1.5.2")
    // AAC: JCodec 에 들어 있는 옛 JAAD 대신 고쳐진 포크를 옮겨 담아 쓴다(shaded-jaad 참고)
    implementation(project(":shaded-jaad"))
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // 골든(스냅샷) 파일을 다시 만들 때: ./gradlew :core:test -Pgolden.update=true
    systemProperty("golden.update", (project.findProperty("golden.update") ?: "false").toString())
    // 문구를 단정하는 테스트와 골든은 한국어 기준이다. 다른 언어로 돌려 보려면: ./gradlew :core:test -Plang=en_us
    systemProperty("betteruiux.lang", (project.findProperty("lang") ?: "ko_kr").toString())
    // 실제 FFmpeg 네이티브 확인(NativeFfmpegRealTest): -PffmpegJars=<받아 둔 bytedeco 플랫폼 jar 폴더> [-PffmpegMedia=<파일,...>]
    systemProperty("betteruiux.ffmpeg.jars", (project.findProperty("ffmpegJars") ?: "").toString())
    systemProperty("betteruiux.ffmpeg.media", (project.findProperty("ffmpegMedia") ?: "").toString())
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    // NeoForge 가 게임을 띄우는 것과 같게(::1 이 기본 루프백): 브리지가 IPv4 로 열리는지 함께 본다
    jvmArgs("-Djava.net.preferIPv6Addresses=system")
}

// UIML XSD 스키마(IDE 자동 완성·검사용)를 TagSpecs 에서 다시 만든다: ./gradlew :core:generateUimlSchema
tasks.register<JavaExec>("generateUimlSchema") {
    group = "documentation"
    description = "Generates docs/schema/uiml.xsd from TagSpecs"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("dev.magyul.betteruiux.core.doc.UimlSchema")
    args(rootProject.file("docs/schema/uiml.xsd").absolutePath)
}

// 스크립트 기준 타입(.d.ts, 게임 없이: 레지스트리 id 는 string)을 만든다: ./gradlew :core:baselineTypes → core/build/uiux-types
// VS Code 확장이 게임에 연결되기 전에 쓰는 타입(docs/editor-code-plan.md D1). 내장 모듈 타입은 backend-mc26 리소스에서 읽는다.
tasks.register<JavaExec>("baselineTypes") {
    group = "build"
    description = "Generates baseline script type definitions into build/uiux-types"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("dev.magyul.betteruiux.core.types.BaselineTypes")
    args(layout.buildDirectory.dir("uiux-types").get().asFile.absolutePath,
        rootProject.file("backend-mc26/src/main/resources/assets/better_uiux/types/modules").absolutePath)
}

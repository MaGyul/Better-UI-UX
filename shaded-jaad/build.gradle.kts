plugins {
    `java-library`
    id("com.gradleup.shadow") version "9.6.1"
}

repositories { mavenCentral() }

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}

// AAC 순수 Java 해독기(JAAD 포크, Apache-2.0)를 우리 패키지로 옮겨 담는다.
// JCodec jar 안에도 같은 패키지(net.sourceforge.jaad)의 옛 사본이 있어서 그대로 두면 클래스가 충돌한다.
// 옛 사본은 PNS(perceptual noise substitution)를 쓰는 AAC(FFmpeg 기본 인코더 등)를 거의 무음으로 푼다.
val bundle: Configuration by configurations.creating

dependencies {
    bundle("com.tianscar.javasound:jaad:0.9.4")
}

tasks.shadowJar {
    configurations = listOf(bundle)
    archiveClassifier.set("")
    relocate("net.sourceforge.jaad", "dev.magyul.betteruiux.shaded.jaad")
    // javax.sound 플러그인 등록(META-INF/services)은 빼서 게임 전체의 소리 형식 목록에 끼어들지 않게 한다
    exclude("META-INF/services/**", "module-info.class", "META-INF/versions/*/module-info.class", "META-INF/maven/**")
}

tasks.jar { enabled = false }

// 이 프로젝트를 쓰는 쪽(core)은 옮겨 담은 jar 만 받는다(원래 jaad jar 는 전이 의존성으로 새지 않는다).
listOf("apiElements", "runtimeElements").forEach { name ->
    configurations.named(name) {
        outgoing.artifacts.clear()
        outgoing.artifact(tasks.shadowJar)
        outgoing.variants.clear()                                  // 같은 빌드 안에서 빈 classes 폴더 변형을 고르지 않게
    }
}

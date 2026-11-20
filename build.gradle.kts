allprojects {
    group = "dev.magyul.betteruiux"
    version = "0.1.0-SNAPSHOT"
}

// 배포 jar 검사(./gradlew build 에 묶임): 로더 jar 에 api·core 클래스가 실제로 들어갔는지 본다.
// 개발 실행과 GameTest 는 클래스패스에 모듈이 따로 있어서, jar 에서 빠져도 드러나지 않는다(code-issues 0.1).
// Fabric 은 META-INF/jars 의 jar 안 jar 로, NeoForge 는 같은 jar 에 합쳐 넣으므로 둘 다 찾는다.
val releaseJarClasses = listOf(
    "dev/magyul/betteruiux/api/UiGfx.class",
    "dev/magyul/betteruiux/core/doc/UiDocument.class",
)
configure(listOf(project(":fabric"), project(":neoforge"))) {
    pluginManager.withPlugin("java") {
        val jarFile = tasks.named<Jar>("jar").flatMap { it.archiveFile }
        val verify = tasks.register("verifyReleaseJar") {
            group = "verification"
            description = "Checks that the release jar contains the api and core classes."
            inputs.file(jarFile)
            val need = releaseJarClasses
            doLast {
                val file = jarFile.get().asFile
                val found = mutableSetOf<String>()
                fun scan(zip: java.util.zip.ZipInputStream) {
                    while (true) {
                        val e = zip.nextEntry ?: break
                        if (e.name in need) found += e.name
                        else if (e.name.startsWith("META-INF/jars/") && e.name.endsWith(".jar"))
                            scan(java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(zip.readBytes())))
                    }
                }
                java.util.zip.ZipInputStream(file.inputStream().buffered()).use { scan(it) }
                val missing = need - found
                if (missing.isNotEmpty()) throw GradleException("${file.name} 에 빠진 클래스: $missing")
            }
        }
        tasks.named("build") { dependsOn(verify) }
    }
}

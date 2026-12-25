// 전용 서버 스모크(./gradlew :fabric:runServerSmoke, :neoforge:runServerSmoke): 진짜 전용 서버를 build/run/serverSmoke 에서 띄우고,
// 시험용 server-ui/ 를 깔고, 콘솔(표준 입력)로 명령을 넣은 뒤 stop 으로 끈다. 끝나면 서버 로그를 검사한다.
// 볼 것: 전용 서버에서 모드가 튕기지 않는다(클라이언트 전용 클래스 로드 등), 번들 만들기(F9e: 폴더·zip, 크기 상한), 서버 명령 등록.
// 클라이언트가 접속해야 하는 확인(열기·닫기·발행)은 Fabric 클라이언트 GameTest 가 한다.
// EULA: 이 스크립트는 동의하지 않는다. 로더의 run/eula.txt(사용자가 동의한 파일)를 복사하고, 없으면 멈춘다.

val smokeDir = layout.buildDirectory.dir("run/serverSmoke")
val eulaSource = file("run/eula.txt")

fun writeZip(target: java.io.File, entries: Map<String, String>) {
    java.util.zip.ZipOutputStream(target.outputStream()).use { z ->
        for ((name, text) in entries) {
            z.putNextEntry(java.util.zip.ZipEntry(name))
            z.write(text.toByteArray())
            z.closeEntry()
        }
    }
}

tasks.matching { it.name == "runServerSmoke" }.configureEach {
    val t = this as JavaExec
    group = "verification"
    description = "전용 서버를 띄워 번들·명령을 확인하고 끈다(로그 검사)"
    t.timeout.set(java.time.Duration.ofMinutes(5))                     // 멈추면 실패로 끝낸다
    t.doFirst {
        val dir = smokeDir.get().asFile
        if (!eulaSource.isFile || !eulaSource.readText().lines().any { it.trim() == "eula=true" }) {
            throw GradleException("${eulaSource} 에 eula=true 가 없다: 마인크래프트 EULA(https://aka.ms/MinecraftEULA) 동의는 사용자가 직접 한다")
        }
        dir.deleteRecursively()                                         // 매번 새 월드·새 설정으로
        dir.mkdirs()
        eulaSource.copyTo(dir.resolve("eula.txt"))
        dir.resolve("server.properties").writeText(
            // 두 로더의 스모크가 병렬 빌드(org.gradle.parallel)로 같이 돌 수 있어 포트를 나눈다
            listOf("online-mode=false", "server-port=" + (if (project.name == "neoforge") 25598 else 25599), "generate-structures=false",
                "spawn-protection=0", "enable-rcon=false", "sync-chunk-writes=false").joinToString("\n", postfix = "\n"))
        val ui = dir.resolve("config/better-uiux/server-ui")
        ui.resolve("icons").mkdirs()
        ui.resolve("shop").mkdirs()
        ui.resolve("index.uiml").writeText("<screen><text>smoke</text></screen>\n")
        ui.resolve("icons/coin.png").writeText("png")                  // 평면 화면이 쓰는 그림 폴더(팩 아님)
        writeZip(ui.resolve("icons.zip"), mapOf("coin.png" to "png"))   // manifest 없는 그냥 압축: 폴더가 남는다
        ui.resolve("shop/manifest.json").writeText("{\"format\": 1}\n")
        ui.resolve("shop/index.uiml").writeText("<screen><text>folder</text></screen>\n")
        writeZip(ui.resolve("shop.zip"), mapOf("manifest.json" to "{\"format\": 1}", "index.uiml" to "<screen/>"))   // 올바른 팩 폴더가 이긴다
        ui.resolve("big.png").writeBytes(ByteArray(9 * 1024 * 1024))   // 8MB 상한을 넘는다: 이 파일만 빠진다
        val commands = dir.resolve("smoke-commands.txt")
        // 플레이어가 없으니 vanilla 의 "No player was found" 가 나와야 한다(명령이 등록됐다는 뜻. 없으면 "Unknown or incomplete command")
        // 월드에 놓인 UI(F13d): 월드 스폰의 청크를 잡아 두고 놓은 뒤, 저장되는 data 태그를 읽어 본다
        commands.writeText(listOf("serverui state SmokeNobody k v", "forceload add 0 0", "serverui display spawn server:shop 120 60 0.5 100 0.5 90 0",
            "serverui display spawn nosuch", "serverui display spawn server:shop 5 5", "stop").joinToString("\n", postfix = "\n"))
        // 서버가 "Done" 을 찍은 뒤에 넘긴다: 바닐라 콘솔은 줄을 읽을 때 명령 출처를 만드는데, 월드가 생기기 전에 읽으면
        // 출처의 level 이 null 이라 실행할 때 모든 명령이 NPE("An unexpected error occurred")로 실패한다
        val log = dir.resolve("logs/latest.log")
        t.standardInput = object : java.io.InputStream() {
            private var data: java.io.InputStream? = null
            private fun ready(): java.io.InputStream {
                data?.let { return it }
                val deadline = System.nanoTime() + java.time.Duration.ofMinutes(4).toNanos()
                while (System.nanoTime() < deadline && !(log.isFile && log.readText().contains("Done ("))) Thread.sleep(250)
                return commands.inputStream().also { data = it }
            }
            override fun read(): Int = ready().read()
            override fun read(b: ByteArray, off: Int, len: Int): Int = ready().read(b, off, len)
            override fun close() { data?.close() }
        }
    }
    t.doLast {
        val dir = smokeDir.get().asFile
        val log = dir.resolve("logs/latest.log")
        if (!log.isFile) throw GradleException("서버 로그가 없다: $log")
        val text = log.readText()
        val problems = mutableListOf<String>()
        fun need(what: String, ok: Boolean) { if (!ok) problems.add(what) }
        need("번들 파일 4개(index.uiml, icons/coin.png, shop/manifest.json, shop/index.uiml)", text.contains("server UI bundle: 4 files"))
        need("big.png 크기 상한 경고", Regex("server-ui/big\\.png is not served: over the file size limit").containsMatchIn(text))
        need("shop.zip 은 폴더에 진다", text.contains("server-ui/shop.zip is not served"))
        need("icons.zip 은 팩이 아니다(폴더가 남는다)", text.contains("icons.zip") && !text.contains("server-ui/icons/:"))
        need("/serverui 등록(No player was found)", text.contains("No player was found") && !text.contains("Unknown or incomplete command"))
        need("/serverui display spawn", text.contains("Placed the screen server:shop (120 x 60)"))
        need("번들에 없는 화면을 알린다", text.contains("the server bundle has no screen nosuch"))
        need("작은 크기는 거절한다", text.contains("Integer must not be less than 16"))
        need("정상 종료(Stopping server)", text.contains("Stopping server"))
        val bad = Regex("NoClassDefFoundError|ClassNotFoundException|invalid dist|Attempted to load class|Mixin apply failed|Exception in server tick loop")
        text.lines().filter { bad.containsMatchIn(it) }.take(5).forEach { problems.add("로그: ${it.trim()}") }
        dir.resolve("crash-reports").listFiles()?.forEach { problems.add("크래시 보고서: ${it.name}") }
        if (problems.isNotEmpty()) throw GradleException("전용 서버 스모크 실패 ($log):\n - " + problems.joinToString("\n - "))
        logger.lifecycle("전용 서버 스모크 통과: $log")
    }
}

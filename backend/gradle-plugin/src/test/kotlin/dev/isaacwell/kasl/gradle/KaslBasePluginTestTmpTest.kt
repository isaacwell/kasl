package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.io.TempDirDeletionStrategy
import java.io.File

/**
 * 공통 플러그인(`dev.isaacwell.kasl.base`)의 임시 폴더 검사를 작은 Java 프로젝트의 `test` 작업으로 실제로 돌려 본다 (Gradle TestKit).
 *
 * 테스트 의존성(JUnit, Error Prone)은 Maven Central에서 받는다. TestKit의 Gradle 사용자 폴더(`build/testkit`)에 남아 두 번째부터는 받지 않는다.
 */
class KaslBasePluginTestTmpTest {
    // Windows에서 TestKit의 Gradle 데몬이 끝난 뒤에도 파일을 열어 둘 수 있어, 지우지 못한 파일은 경고만 남긴다(KaslSitePluginTest와 같다)
    @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures::class)
    lateinit var dir: File

    private fun writeProject(
        testBody: String,
        extraDependencies: String = "",
    ) {
        File(dir, "settings.gradle.kts").writeText(
            """
            dependencyResolutionManagement {
                repositories {
                    mavenCentral()
                }
            }
            rootProject.name = "m"
            """.trimIndent(),
        )
        // 컴파일을 데몬 안에서 하게 데몬 JVM에 javac 내부 패키지를 연다(없으면 컴파일 작업이 실패한다)
        File(dir, "gradle.properties").writeText("org.gradle.jvmargs=${(listOf("-Xmx512m") + InProcessJavac.JVM_ARGS).joinToString(" ")}\n")
        // JUnit의 버전은 이 테스트가 쓰는 것과 같게 한다(Spring Boot BOM을 따른다)
        val junit = Test::class.java.`package`.implementationVersion
        File(dir, "build.gradle.kts").writeText(
            """
            plugins {
                id("dev.isaacwell.kasl.base")
            }
            dependencies {
                testImplementation(platform("org.junit:junit-bom:$junit"))
                testImplementation("org.junit.jupiter:junit-jupiter")
                $extraDependencies
            }
            """.trimIndent(),
        )
        val source = File(dir, "src/test/java/t/TmpTest.java")
        source.parentFile.mkdirs()
        source.writeText(
            """
            package t;

            import java.nio.file.Files;
            import java.nio.file.Path;
            import org.junit.jupiter.api.Test;

            class TmpTest {
                @Test
                void writes() throws Exception {
                    Path tmp = Path.of(System.getProperty("java.io.tmpdir"));
                    $testBody
                }
            }
            """.trimIndent(),
        )
    }

    private fun runner(): GradleRunner =
        GradleRunner
            .create()
            .withProjectDir(dir)
            .withTestKitDir(File(System.getProperty("kasl.testkit.dir")))
            .withPluginClasspath()
            .withArguments("test", "--stacktrace")

    @Test
    @DisplayName("테스트가 임시 폴더에 남기면 test가 실패하고, 고친 뒤에는 작업 앞에서 지난 잔재를 비우고 통과한다")
    fun test_leftover_failsThenCleansOnNextRun() {
        // Given: 임시 폴더에 파일을 남기는 테스트
        writeProject("""Files.createDirectories(tmp.resolve("leak-1234567")).resolve("a.txt").toFile().createNewFile();""")

        // When
        val failed = runner().buildAndFail()

        // Then: 작업마다 따로 둔 폴더(build/tmp/test-tmp/test)를 보고 묶은 경로를 알린다
        assertThat(failed.output)
            .contains("임시 폴더 검사(:test)")
            .contains("leak-*/a.txt 1개")
            .contains(File(dir, "build/tmp/test-tmp/test").absolutePath)
        assertThat(File(dir, "build/tmp/test-tmp/test/leak-1234567/a.txt")).isFile()

        // Given: 테스트를 고쳤다. 만든 파일을 JVM 종료 훅에서 지운다(Spring 컨텍스트 캐시가 닫히는 때와 같다)
        writeProject(
            """
            Path file = Files.createFile(tmp.resolve("closing.txt"));
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    Thread.sleep(500);
                    Files.delete(file);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }));
            """.trimIndent(),
        )

        // When
        val passed = runner().build()

        // Then: 지난 실행의 잔재는 작업 앞에서 지워졌고, 종료 훅의 정리는 검사 전에 끝났다
        assertThat(passed.output).contains("임시 폴더 검사(:test): 남은 것 없음")
        assertThat(File(dir, "build/tmp/test-tmp/test").list()).isEmpty()
    }

    @Test
    @DisplayName("JNA는 네이티브 라이브러리를 임시 폴더 밖의 build/tmp/jna에 풀고, 지난 JVM이 지우지 못하고 .x를 붙인 파일을 시작할 때 지운다")
    fun test_jna_unpacksOutsideTestTmpAndCleansMarkedLeftovers() {
        // Given: Windows에서 지난 JVM이 남긴 것과 같은 모양(불러온 DLL은 지우지 못해 .x 표시를 붙인다, JNA Native.markTemporaryFile)
        val jnaDir = File(dir, "build/tmp/jna")
        jnaDir.mkdirs()
        val stale = File(jnaDir, "jna4374607437009604388.dll").apply { writeText("x") }
        val marker = File(jnaDir, "jna4374607437009604388.dll.x").apply { createNewFile() }
        // 테스트가 JNA를 실제로 불러 풀린 위치를 확인한다(KASL 모듈은 Windows에서 Testcontainers를 거쳐 JNA를 쓴다)
        writeProject(
            """
            Path jnaTmp = Path.of(System.getProperty("jna.tmpdir"));
            if (jnaTmp.startsWith(tmp)) {
                throw new AssertionError("jna.tmpdir가 임시 폴더 안에 있습니다: " + jnaTmp);
            }
            if (com.sun.jna.Native.POINTER_SIZE <= 0) {
                throw new AssertionError("JNA를 불러오지 못했습니다");
            }
            Path loaded = Path.of(System.getProperty("jnidispatch.path"));
            if (!loaded.startsWith(jnaTmp)) {
                throw new AssertionError("JNA가 jna.tmpdir 밖에 풀렸습니다: " + loaded);
            }
            """.trimIndent(),
            extraDependencies = "testImplementation(\"net.java.dev.jna:jna:${System.getProperty("kasl.test.jna.version")}\")",
        )

        // When
        val result = runner().build()

        // Then: 풀린 라이브러리가 검사하는 임시 폴더에 남지 않았고, 지난 잔재는 JNA가 지웠다(Native.removeTemporaryFiles)
        assertThat(result.output).contains("임시 폴더 검사(:test): 남은 것 없음")
        assertThat(stale).doesNotExist()
        assertThat(marker).doesNotExist()
    }

    @Test
    @DisplayName("zstd-jni는 네이티브 라이브러리를 임시 폴더 바로 아래에 libzstd-jni-* 이름으로 풀고, 검사는 그것을 남은 것으로 보지 않는다")
    fun test_zstdJni_unpacksAtTopOfTestTmpAndPasses() {
        // Given: 테스트가 zstd-jni를 실제로 불러 압축한다(kasl-infra-tools의 배포 테스트와 같다). 풀린 위치는 리눅스에서만
        // /proc/self/maps로 본다(불러온 뒤 지워져 "(deleted)"가 붙는다). Windows에서는 DLL이 잠겨 남고 검사가 그 이름만 지운다
        writeProject(
            """
            byte[] packed = com.github.luben.zstd.Zstd.compress(new byte[] {1, 2, 3});
            if (packed.length == 0) {
                throw new AssertionError("zstd-jni로 압축하지 못했습니다");
            }
            Path maps = Path.of("/proc/self/maps");
            if (Files.isReadable(maps)) {
                String line = Files.readAllLines(maps).stream().filter(l -> l.contains("/libzstd-jni-")).findFirst()
                        .orElseThrow(() -> new AssertionError("불러온 zstd-jni 라이브러리를 찾지 못했습니다"));
                Path loaded = Path.of(line.substring(line.indexOf('/')).replace(" (deleted)", ""));
                if (!loaded.getParent().equals(tmp) || !loaded.getFileName().toString().startsWith("libzstd-jni-")) {
                    throw new AssertionError("zstd-jni가 임시 폴더 바로 아래가 아닌 곳에 풀렸습니다: " + loaded);
                }
            }
            """.trimIndent(),
            extraDependencies = "testImplementation(\"com.github.luben:zstd-jni:${System.getProperty("kasl.test.zstd.version")}\")",
        )

        // When
        val result = runner().build()

        // Then
        assertThat(result.output).contains("임시 폴더 검사(:test): 남은 것 없음")
        assertThat(File(dir, "build/tmp/test-tmp/test").list()).isEmpty()
    }
}

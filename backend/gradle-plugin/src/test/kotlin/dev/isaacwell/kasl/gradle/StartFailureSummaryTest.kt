package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.io.TempDirDeletionStrategy
import java.io.File

/** 앱이 시작하지 못한 테스트의 원인 요약. */
class StartFailureSummaryTest {
    // Windows에서 TestKit의 Gradle 데몬이 끝난 뒤에도 파일을 열어 둘 수 있다(KaslBasePluginTestTmpTest와 같다)
    @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures::class)
    lateinit var dir: File

    private fun loadFailure(root: Throwable): Throwable =
        IllegalStateException("Failed to load ApplicationContext for [WebMergedContextConfiguration@1]", RuntimeException("중간", root))

    @Test
    @DisplayName("같은 원인은 한 번만 적고, 다시 시작하지 않은 테스트는 수만 적는다")
    fun text_sameRoot_isListedOnce() {
        // Given
        val summary = StartFailureSummary(":test")

        // When
        repeat(3) { summary.add(loadFailure(IllegalArgumentException("문구 키가 없습니다: site.a"))) }
        summary.add(loadFailure(IllegalArgumentException("둘째\n줄")))
        repeat(2) { summary.add(IllegalStateException("ApplicationContext failure threshold (1) exceeded: skipping")) }
        summary.add(AssertionError("보통의 실패"))

        // Then
        assertThat(summary.text()).isEqualTo(
            """

            앱이 시작하지 못해 실패한 테스트가 6개입니다(:test). 원인:
              - java.lang.IllegalArgumentException: 문구 키가 없습니다: site.a (테스트 3개)
              - java.lang.IllegalArgumentException: 둘째
                줄 (테스트 1개)
              나머지 2개는 같은 설정의 앱이 이미 시작에 실패해 다시 시작하지 않았습니다
            """.trimIndent(),
        )
    }

    @Test
    @DisplayName("긴 원인은 줄이고, 원인이 많으면 나머지의 수만 적는다")
    fun text_longOrMany_isShortened() {
        // Given
        val summary = StartFailureSummary(":test")

        // When
        summary.add(loadFailure(IllegalStateException("가".repeat(5000))))
        repeat(StartFailureSummary.MAX_ROOTS + 1) { summary.add(loadFailure(IllegalStateException("원인 $it"))) }

        // Then
        val text = summary.text().orEmpty()
        assertThat(text.length).isLessThan(StartFailureSummary.MAX_LENGTH + 700)
        assertThat(text).contains("그 밖의 원인 2가지는 위의 출력에 있습니다")
    }

    @Test
    @DisplayName("시작 실패가 없으면 아무것도 적지 않는다")
    fun text_otherFailures_isNull() {
        // Given
        val summary = StartFailureSummary(":test")

        // When
        summary.add(AssertionError("보통의 실패", IllegalStateException("원인")))

        // Then
        assertThat(summary.text()).isNull()
    }

    @Test
    @DisplayName("실제 test 작업의 끝에 원인을 적고, 설정 캐시를 다시 쓴 빌드에서도 적는다")
    fun test_contextFailure_isSummarizedWithConfigurationCache() {
        // Given: 앱을 띄우지 못한 테스트 둘. 원인의 예외는 Gradle이 모르는 클래스다
        File(dir, "settings.gradle.kts").writeText(
            "dependencyResolutionManagement {\n    repositories {\n        mavenCentral()\n    }\n}\nrootProject.name = \"m\"\n",
        )
        File(dir, "gradle.properties").writeText("org.gradle.jvmargs=${(listOf("-Xmx512m") + InProcessJavac.JVM_ARGS).joinToString(" ")}\n")
        val junit = Test::class.java.`package`.implementationVersion
        File(dir, "build.gradle.kts").writeText(
            """
            plugins {
                id("dev.isaacwell.kasl.base")
            }
            dependencies {
                testImplementation(platform("org.junit:junit-bom:$junit"))
                testImplementation("org.junit.jupiter:junit-jupiter")
            }
            """.trimIndent(),
        )
        File(dir, "src/test/java/t").mkdirs()
        File(dir, "src/test/java/t/ContextTest.java").writeText(
            """
            package t;

            import org.junit.jupiter.api.Test;

            class ContextTest {
                static class MissingSetting extends RuntimeException {
                    private static final long serialVersionUID = 1L;

                    MissingSetting() {
                        super("site.name 설정이 없습니다");
                    }
                }

                @Test
                void first() {
                    throw new IllegalStateException("Failed to load ApplicationContext for [x]", new MissingSetting());
                }

                @Test
                void second() {
                    throw new IllegalStateException("Failed to load ApplicationContext for [x]", new MissingSetting());
                }
            }
            """.trimIndent(),
        )
        val runner =
            GradleRunner
                .create()
                .withProjectDir(dir)
                .withTestKitDir(File(System.getProperty("kasl.testkit.dir")))
                .withPluginClasspath()
                // 빌드 사이에 쓸 수 있는 메모리가 바뀌어도 예산이 같게 정한다(TestJvms)
                .withEnvironment(System.getenv() + ("KASL_TEST_JVMS" to "1"))
                .withArguments("test", "--configuration-cache")

        // When
        val stored = runner.buildAndFail().output
        val reused = runner.buildAndFail().output

        // Then
        val expected = "앱이 시작하지 못해 실패한 테스트가 2개입니다(:test). 원인:\n  - t.ContextTest\$MissingSetting: site.name 설정이 없습니다 (테스트 2개)"
        assertThat(stored.replace("\r\n", "\n")).containsOnlyOnce(expected)
        assertThat(reused.replace("\r\n", "\n")).contains("Reusing configuration cache").containsOnlyOnce(expected)
    }
}

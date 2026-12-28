package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** 설정 캐시와 테스트 JVM의 예산. 쓸 수 있는 메모리는 늘 바뀌므로, 잰 값이 아니라 정한 예산이 바뀔 때만 설정을 다시 한다. */
class TestJvmsConfigurationCacheTest {
    @TempDir
    lateinit var dir: File

    /** 빌드의 출력에 나온 예산을 잰 차례대로. 설정 캐시를 확인할 때 한 번 재고, 설정을 다시 하면 그때 또 잰다. */
    private fun budgets(output: String): List<String> =
        Regex("테스트 JVM: 동시에 (\\d+)개까지")
            .findAll(output)
            .map { it.groupValues[1] }
            .toList()
            .also { check(it.isNotEmpty()) { output } }

    private fun build(): String =
        GradleRunner
            .create()
            .withProjectDir(dir)
            .withTestKitDir(File(System.getProperty("kasl.testkit.dir")))
            .withPluginClasspath()
            .withArguments("help", "--configuration-cache")
            .build()
            .output

    @Test
    @DisplayName("쓸 수 있는 메모리가 달라져도 예산이 같으면 설정 캐시를 다시 쓰고, 예산은 빌드마다 알린다")
    fun test_configurationCache_ignoresMemoryChange() {
        // Given
        File(dir, "settings.gradle.kts").writeText("rootProject.name = \"m\"\n")
        File(dir, "build.gradle.kts").writeText("plugins {\n    id(\"dev.isaacwell.kasl.base\")\n}\n")
        var before = budgets(build()).last()

        repeat(3) {
            // When
            val output = build()

            // Then: 다른 일이 메모리를 써 예산이 정말 바뀌었으면 설정을 다시 하는 것이 맞다. 캐시를 확인할 때 잰 값(첫 값)으로
            // 가른다: 바뀌어서 설정을 다시 하는 동안 메모리가 돌아오면 마지막 값은 앞 빌드와 같아진다
            assertThat(output).doesNotContain("meminfo")
            val measured = budgets(output)
            if (measured.first() == before) {
                assertThat(output).contains("Reusing configuration cache")
            }
            before = measured.last()
        }
    }
}

package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.io.TempDirDeletionStrategy
import java.io.File

/** Node의 캐시 위치. 하위 프로세스를 띄우는 작업이 모두 받는지는 공통 플러그인을 실제로 적용해 본다 (Gradle TestKit). */
class NodeCachesTest {
    @Nested
    @DisplayName("environment 테스트")
    inner class EnvironmentTest {
        @Test
        @DisplayName("정하지 않은 캐시 폴더는 루트의 build/ 아래로 준다")
        fun environment_unset_pointsUnderRootBuild() {
            // Given
            val root = File("/r")

            // When
            val env = NodeCaches.environment(root, mapOf("NODE_COMPILE_CACHE" to ""))

            // Then
            assertThat(env).containsExactlyInAnyOrderEntriesOf(
                mapOf(
                    "NODE_COMPILE_CACHE" to File(root, "build/node-compile-cache").absolutePath,
                    "PLAYWRIGHT_TRANSFORM_CACHE_DIR" to File(root, "build/playwright-transform-cache").absolutePath,
                ),
            )
        }

        @Test
        @DisplayName("사용자나 실행 스크립트가 이미 정한 값은 건드리지 않는다")
        fun environment_alreadySet_leavesIt() {
            // When
            val env = NodeCaches.environment(File("/r"), mapOf("NODE_COMPILE_CACHE" to "/mine"))

            // Then
            assertThat(env).containsOnlyKeys("PLAYWRIGHT_TRANSFORM_CACHE_DIR")
        }
    }

    @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures::class)
    lateinit var dir: File

    @Test
    @DisplayName("공통 플러그인은 Test·Exec·JavaExec 작업 모두에, 플러그인 뒤에 등록한 작업에도 캐시 폴더를 준다")
    fun basePlugin_processTasks_getCacheDirs() {
        // Given
        File(dir, "settings.gradle.kts").writeText("rootProject.name = \"m\"\n")
        File(dir, "gradle.properties").writeText("org.gradle.jvmargs=${(listOf("-Xmx512m") + InProcessJavac.JVM_ARGS).joinToString(" ")}\n")
        File(dir, "build.gradle.kts").writeText(
            """
            plugins {
                id("dev.isaacwell.kasl.base")
            }
            tasks.register<Exec>("late") { commandLine("true") }
            tasks.register<JavaExec>("lateJava")
            gradle.projectsEvaluated {
                for (name in listOf("test", "late", "lateJava")) {
                    val task = tasks.getByName(name) as org.gradle.process.ProcessForkOptions
                    println("env " + name + " " + task.environment["NODE_COMPILE_CACHE"] + " " + task.environment["PLAYWRIGHT_TRANSFORM_CACHE_DIR"])
                }
            }
            """.trimIndent(),
        )

        // When
        val result =
            GradleRunner
                .create()
                .withProjectDir(dir)
                .withTestKitDir(File(System.getProperty("kasl.testkit.dir")))
                .withPluginClasspath()
                .withEnvironment(System.getenv() - setOf("NODE_COMPILE_CACHE", "PLAYWRIGHT_TRANSFORM_CACHE_DIR"))
                .withArguments("help")
                .build()

        // Then
        val build = dir.canonicalFile.resolve("build")
        for (name in listOf("test", "late", "lateJava")) {
            assertThat(result.output).contains(
                "env $name ${build.resolve("node-compile-cache").absolutePath} ${build.resolve("playwright-transform-cache").absolutePath}",
            )
        }
    }
}

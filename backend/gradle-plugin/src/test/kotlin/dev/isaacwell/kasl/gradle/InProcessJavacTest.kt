package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.io.TempDirDeletionStrategy
import java.io.File
import java.util.Properties

/** Java 컴파일을 Gradle 데몬 안에서 하는지 보는 장치. */
class InProcessJavacTest {
    @Nested
    @DisplayName("InProcessJavac.problem 테스트")
    inner class ProblemTest {
        private val home = File(System.getProperty("java.home"))

        @Test
        @DisplayName("fork가 꺼져 있고 툴체인이 데몬 JVM이면 문제가 없다")
        fun problem_inProcess_isNull() {
            assertThat(InProcessJavac.problem(":m:compileJava", false, home, home)).isNull()
        }

        @Test
        @DisplayName("fork가 켜져 있으면 gradle.properties에 넣을 인자를 모두 알린다")
        fun problem_forked_listsJvmArgs() {
            // When
            val problem = InProcessJavac.problem(":m:compileJava", true, home, home)

            // Then
            assertThat(problem)
                .startsWith(":m:compileJava: Java 컴파일이 Gradle 데몬 밖에서 돌았습니다")
                .contains("org.gradle.jvmargs", InProcessJavac.JVM_ARGS.joinToString(" "))
                .doesNotContain("gradle-daemon-jvm.properties")
        }

        @Test
        @DisplayName("툴체인이 데몬 JVM과 다르면 데몬 JVM 설정을 알린다")
        fun problem_otherToolchain_mentionsDaemonJvm(
            @TempDir other: File,
        ) {
            // When
            val problem = InProcessJavac.problem(":m:compileJava", false, other, home)

            // Then
            assertThat(problem)
                .contains("gradle/gradle-daemon-jvm.properties(toolchainVersion=${KaslVersions.JAVA})")
                .doesNotContain("options.fork = true")
        }
    }

    @Test
    @DisplayName("KASL 저장소의 gradle.properties는 장치가 요구하는 인자를 모두 데몬 JVM에 준다")
    fun repository_gradleProperties_hasJvmArgs() {
        // Given: 이 테스트는 backend/gradle-plugin에서 돈다
        val properties = Properties().apply { File("../../gradle.properties").inputStream().use { load(it) } }

        // Then
        assertThat(properties.getProperty("org.gradle.jvmargs").split(" "))
            .containsSubsequence(InProcessJavac.JVM_ARGS)
        assertThat(File("../../gradle/gradle-daemon-jvm.properties").readText())
            .contains("toolchainVersion=${KaslVersions.JAVA}\n")
    }

    @Nested
    @DisplayName("TestKit으로 돌린 컴파일")
    inner class CompileTest {
        // Windows에서 TestKit의 Gradle 데몬이 끝난 뒤에도 파일을 열어 둘 수 있어, 지우지 못한 파일은 경고만 남긴다(KaslSitePluginTest와 같다)
        @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures::class)
        lateinit var dir: File

        private fun writeProject(jvmArgs: String?) {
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
            File(dir, "build.gradle.kts").writeText(
                """
                plugins {
                    id("dev.isaacwell.kasl.base")
                }
                """.trimIndent(),
            )
            File(dir, "gradle.properties").writeText(if (jvmArgs == null) "" else "org.gradle.jvmargs=$jvmArgs\n")
            val source = File(dir, "src/main/java/m/Hello.java")
            source.parentFile.mkdirs()
            source.writeText("package m;\n\npublic final class Hello {\n    private Hello() {\n    }\n}\n")
        }

        private fun runner(): GradleRunner =
            GradleRunner
                .create()
                .withProjectDir(dir)
                .withTestKitDir(File(System.getProperty("kasl.testkit.dir")))
                .withPluginClasspath()
                .withArguments("compileJava", "--stacktrace")

        @Test
        @DisplayName("데몬 JVM에 javac 내부 패키지가 열려 있지 않으면 Error Prone이 컴파일을 별도 프로세스로 돌려 compileJava가 실패한다")
        fun compileJava_withoutJvmArgs_fails() {
            // Given: 힙만 정하고 javac 내부 패키지를 열지 않았다
            writeProject("-Xmx512m")

            // When
            val result = runner().buildAndFail()

            // Then
            assertThat(result.output)
                .contains(":compileJava: Java 컴파일이 Gradle 데몬 밖에서 돌았습니다")
                .contains("options.fork = true")
                .contains(InProcessJavac.JVM_ARGS.joinToString(" "))
        }

        @Test
        @DisplayName("데몬 JVM에 javac 내부 패키지를 열면 compileJava가 데몬 안에서 통과한다")
        fun compileJava_withJvmArgs_passes() {
            // Given
            writeProject((listOf("-Xmx512m") + InProcessJavac.JVM_ARGS).joinToString(" "))

            // When
            val result = runner().build()

            // Then
            assertThat(result.output).doesNotContain("Gradle 데몬 밖에서")
            assertThat(File(dir, "build/classes/java/main/m/Hello.class")).isFile()
        }
    }
}

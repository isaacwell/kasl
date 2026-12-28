package dev.isaacwell.kasl.gradle

import groovy.json.JsonSlurper
import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.io.TempDirDeletionStrategy
import java.io.File
import java.util.zip.ZipFile

/** 설정 속성의 설명 파일(`kaslConfigurationMetadata`)의 규칙과, 공통 플러그인으로 실제로 만든 jar. */
class ConfigurationMetadataTest {
    @Nested
    @DisplayName("plainDescription 테스트")
    inner class PlainDescription {
        @Test
        @DisplayName("Javadoc 표기를 글로 푼다")
        fun test_plainDescription_unwrapsTags() {
            assertThat(plainDescription("날짜({@code MM-dd}), {@literal a<b}")).isEqualTo("날짜(MM-dd), a<b")
            assertThat(plainDescription("{@link #MAX}, {@link Limits#MAX}, {@link a.b.Limits}, {@link Limits}"))
                .isEqualTo("MAX, MAX, Limits, Limits")
            assertThat(plainDescription("{@link #name(A, B)}와 {@link Limits#MAX 상한}")).isEqualTo("name와 상한")
            assertThat(plainDescription("{@code {a}}와 <b>끌 수 없다</b>, /srv/<사이트>")).isEqualTo("{a}와 끌 수 없다, /srv/<사이트>")
        }

        @Test
        @DisplayName("모르는 표기와 닫히지 않은 표기는 그대로 둔다: 검사가 잡는다")
        fun test_plainDescription_keepsUnknownTags() {
            assertThat(plainDescription("{@value #MAX}")).isEqualTo("{@value #MAX}")
            assertThat(plainDescription("{@code a")).isEqualTo("{@code a")
        }
    }

    @Nested
    @DisplayName("metadataProblems 테스트")
    inner class MetadataProblems {
        private val source = PropertiesSource("AProperties.java", "a.AProperties")

        private fun metadata(
            name: String = "kasl.a.x",
            description: String? = "설명",
            groupType: String = "a.AProperties",
        ): Map<String, Any?> =
            mapOf(
                "groups" to listOf(mutableMapOf<String, Any?>("name" to "kasl.a", "sourceType" to groupType)),
                "properties" to listOf(mutableMapOf("name" to name, "sourceType" to groupType, "description" to description)),
            )

        @Test
        @DisplayName("설명과 묶음이 모두 있으면 문제가 없다")
        fun test_metadataProblems_complete() {
            assertThat(metadataProblems(metadata(), listOf(source))).isEmpty()
        }

        @Test
        @DisplayName("설명 없는 kasl 속성, 남은 표기, 빠진 묶음, 없는 파일을 알린다")
        fun test_metadataProblems_reported() {
            assertThat(metadataProblems(metadata(description = null), listOf(source))).singleElement().asString().contains("kasl.a.x")
            assertThat(metadataProblems(metadata(description = " "), listOf(source))).hasSize(1)
            assertThat(metadataProblems(metadata(description = "{@value #X}"), listOf(source))).singleElement().asString().contains("{@")
            assertThat(metadataProblems(metadata(groupType = "a.APropertiesOther"), listOf(source)))
                .singleElement()
                .asString()
                .contains("AProperties.java")
            assertThat(metadataProblems(emptyMap(), listOf(source))).hasSize(1)
        }

        @Test
        @DisplayName("사이트가 만든 속성에 설명이 없는 것은 문제가 아니라 경고 대상이다")
        fun test_metadataProblems_siteProperty() {
            val site = metadata(name = "site.x", description = null)
            assertThat(metadataProblems(site, listOf(source))).isEmpty()
            assertThat(undescribedSiteProperties(site)).containsExactly("site.x")
        }
    }

    @Test
    @DisplayName("설정 속성의 선언만 고르고 주석과 import는 고르지 않는다")
    fun test_declaresConfigurationProperties() {
        assertThat(declaresConfigurationProperties("@ConfigurationProperties(\"a\")\nrecord A() {}")).isTrue()
        assertThat(declaresConfigurationProperties("  @Validated @ConfigurationProperties(prefix = P)")).isTrue()
        assertThat(declaresConfigurationProperties("import x.ConfigurationProperties;\n/**\n * @ConfigurationProperties\n */")).isFalse()
        assertThat(declaresConfigurationProperties("@ConfigurationPropertiesScan")).isFalse()
    }

    @Nested
    @DisplayName("jar 테스트")
    inner class JarContent {
        // Windows에서 TestKit의 Gradle 데몬이 끝난 뒤에도 파일을 열어 둘 수 있어, 지우지 못한 파일은 경고만 남긴다(KaslSitePluginTest와 같다)
        @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures::class)
        lateinit var dir: File

        private fun write(
            path: String,
            text: String,
        ) {
            val file = File(dir, path)
            file.parentFile.mkdirs()
            file.writeText(text.trimIndent() + "\n")
        }

        /** 설정 record. [documented]가 거짓이면 `x`의 설명이 없다. */
        private fun writeProperties(documented: Boolean) =
            write(
                "src/main/java/t/Limits.java",
                """
                package t;

                import org.springframework.boot.context.properties.ConfigurationProperties;
                import org.springframework.boot.context.properties.NestedConfigurationProperty;
                import org.springframework.boot.context.properties.bind.DefaultValue;

                /**
                 * 설정.
                 *
                 * ${if (documented) "@param x 한도({@code 개})" else "x의 설명을 빠뜨렸다."}
                 * @param inner
                 *            안쪽
                 */
                @ConfigurationProperties("kasl.t")
                public record Limits(@DefaultValue("3") int x, @NestedConfigurationProperty @DefaultValue Inner inner) {
                }
                """,
            )

        private fun createProject() {
            write(
                "settings.gradle.kts",
                """
                dependencyResolutionManagement {
                    repositories {
                        mavenCentral()
                    }
                }
                buildCache {
                    local {
                        directory = file("build-cache")
                    }
                }
                rootProject.name = "m"
                """,
            )
            // 컴파일을 데몬 안에서 하게 데몬 JVM에 javac 내부 패키지를 연다(없으면 컴파일 작업이 실패한다)
            write("gradle.properties", "org.gradle.jvmargs=${(listOf("-Xmx512m") + InProcessJavac.JVM_ARGS).joinToString(" ")}")
            // annotationProcessor의 생성기는 플러그인이 뺀다: 사이트가 Spring Boot의 안내대로 더한 경우다
            write(
                "build.gradle.kts",
                """
                plugins {
                    id("dev.isaacwell.kasl.base")
                }
                dependencies {
                    implementation("org.springframework.boot:spring-boot:${KaslVersions.SPRING_BOOT}")
                    testImplementation(platform("org.junit:junit-bom:${Test::class.java.`package`.implementationVersion}"))
                    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor:${KaslVersions.SPRING_BOOT}")
                }
                """,
            )
            writeProperties(documented = true)
            // 묶음의 타입이 다른 파일에 있어도 그 Javadoc을 읽는다
            write(
                "src/main/java/t/Inner.java",
                """
                package t;

                /**
                 * 안쪽 설정.
                 *
                 * @param y
                 *            안쪽 한도
                 */
                public record Inner(int y) {
                }
                """,
            )
            write("src/main/java/t/Other.java", "package t;\n\nclass Other {\n}")
        }

        private fun runner(vararg arguments: String): GradleRunner =
            GradleRunner
                .create()
                .withProjectDir(dir)
                .withTestKitDir(File(System.getProperty("kasl.testkit.dir")))
                .withPluginClasspath()
                // 테스트 JVM의 예산을 고정한다: 재면 쓸 수 있는 메모리에 따라 예산이 바뀌어 설정 캐시를 다시 만들 수 있다(TestJvmsTest가 본다)
                .withArguments(*arguments, "-P${TestJvms.PROPERTY}=1", "--configuration-cache", "--build-cache", "--stacktrace")

        private fun BuildResult.outcome(task: String): TaskOutcome? = task(":$task")?.outcome

        /** jar에 하나뿐인 설명 파일의 속성 이름과 설명. */
        private fun descriptions(): Map<String, String?> =
            ZipFile(File(dir, "build/libs/m.jar")).use { jar ->
                val entry =
                    jar
                        .entries()
                        .asSequence()
                        .filter { it.name == METADATA_PATH }
                        .single()
                val json = JsonSlurper().parse(jar.getInputStream(entry), "UTF-8") as Map<*, *>
                (json["properties"] as List<*>).associate { (it as Map<*, *>)["name"] as String to it["description"] as String? }
            }

        @Test
        @DisplayName("설정이 아닌 클래스만 고친 증분 빌드에서도 설명이 그대로이고, 설정 캐시와 빌드 캐시에서 되살아난다")
        fun test_jar_keepsDescriptionsIncrementally() {
            // Given
            createProject()
            val expected = mapOf("kasl.t.x" to "한도(개)", "kasl.t.inner.y" to "안쪽 한도")

            // When: 처음 빌드
            runner("jar").build()

            // Then
            assertThat(descriptions()).isEqualTo(expected)

            // When: 설정이 아닌 클래스만 고침
            write("src/main/java/t/Other.java", "package t;\n\nclass Other {\n    int z;\n}")
            val incremental = runner("jar").build()

            // Then
            assertThat(incremental.output).contains("Reusing configuration cache")
            assertThat(incremental.outcome("compileJava")).isEqualTo(TaskOutcome.SUCCESS)
            assertThat(descriptions()).isEqualTo(expected)

            // When: 산출물을 지우고 빌드 캐시에서 되살림
            File(dir, "build").deleteRecursively()
            val cached = runner("jar").build()

            // Then
            assertThat(cached.outcome("kaslConfigurationMetadata")).isEqualTo(TaskOutcome.FROM_CACHE)
            assertThat(descriptions()).isEqualTo(expected)
        }

        @Test
        @DisplayName("kasl 속성의 설명을 지우면 check와 jar가 모두 실패하고 속성 이름을 알린다")
        fun test_jar_failsWithoutDescription() {
            // Given
            createProject()
            writeProperties(documented = false)

            // When / Then
            for (task in listOf("jar", "check")) {
                // 포맷 검사는 이 테스트와 관계없고 도구를 따로 받는다
                val failed = runner(task, "-x", "spotlessCheck").buildAndFail()
                assertThat(failed.output).contains("kasl.t.x: 설명이 없습니다")
                assertThat(failed.outcome("kaslConfigurationMetadata")).isEqualTo(TaskOutcome.FAILED)
            }
            assertThat(File(dir, "build/libs/m.jar")).doesNotExist()
        }
    }
}

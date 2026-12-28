package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * 문구 사전 검사가 잘못된 UTF-8, BOM, `\uXXXX` 이스케이프와 같은 키를 찾는지 본다. 작업은 공통 규칙(`dev.isaacwell.kasl.base`)을 적용한
 * 테스트 모듈에서 실제로 돌려 본다 (Gradle TestKit).
 */
class MessageChecksTest {
    @TempDir
    lateinit var dir: File

    @Nested
    @DisplayName("messageFileProblems 테스트")
    inner class MessageFileProblemsTest {
        @Test
        @DisplayName("한글을 그대로 쓴 UTF-8 파일은 문제가 없다")
        fun messageFileProblems_utf8_isEmpty() {
            // Given
            val bytes = "# 주석\nkasl.hello=안녕하세요\nkasl.path=C:\\\\users\\\\u1234\n".toByteArray(Charsets.UTF_8)

            // When
            val problems = messageFileProblems(bytes)

            // Then
            assertThat(problems).isEmpty()
        }

        @Test
        @DisplayName("잘못된 UTF-8 바이트가 있으면 처음 나온 줄을 알린다")
        fun messageFileProblems_latin1_reportsLine() {
            // Given
            val bytes = "kasl.a=ok\nkasl.b=caf\u00e9\nkasl.c=\u00e9\n".toByteArray(Charsets.ISO_8859_1)

            // When
            val problems = messageFileProblems(bytes)

            // Then
            assertThat(problems).singleElement().asString().startsWith("2: 올바른 UTF-8이 아닙니다")
        }

        @Test
        @DisplayName("\\uXXXX 이스케이프가 있는 줄을 모두 알린다")
        fun messageFileProblems_unicodeEscape_reportsLines() {
            // Given
            val bytes = "kasl.a=\\uc548\\ub155\nkasl.b=그대로\n# \\uD55C\n".toByteArray(Charsets.UTF_8)

            // When
            val problems = messageFileProblems(bytes)

            // Then
            assertThat(problems).hasSize(2)
            assertThat(problems[0]).startsWith("1: \\uXXXX 이스케이프")
            assertThat(problems[1]).startsWith("3: \\uXXXX 이스케이프")
        }

        @Test
        @DisplayName("BOM으로 시작하면 거부한다")
        fun messageFileProblems_bom_isRejected() {
            // Given
            val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "kasl.a=가\n".toByteArray(Charsets.UTF_8)

            // When
            val problems = messageFileProblems(bytes)

            // Then
            assertThat(problems).singleElement().asString().contains("BOM")
        }
    }

    @Nested
    @DisplayName("messageKeys 테스트")
    inner class MessageKeysTest {
        @Test
        @DisplayName("주석과 빈 줄을 건너뛰고, 이어진 줄은 한 항목으로, 구분자(=, :, 공백)와 이스케이프는 Properties처럼 읽는다")
        fun messageKeys_propertiesSyntax_readsKeysAndLines() {
            // Given
            val text = "# 주석\n! 주석\n\nsite.a=가\n  site.b : 나 \\\n    이어짐\nsite\\ c 다\nsite.d=라\\\\\nsite.e\n"

            // When
            val keys = messageKeys(text)

            // Then
            assertThat(keys).containsExactly(
                "site.a" to 4,
                "site.b" to 5,
                "site c" to 7,
                "site.d" to 8,
                "site.e" to 9,
            )
        }
    }

    @Nested
    @DisplayName("quoteProblems 테스트")
    inner class QuoteProblemsTest {
        @Test
        @DisplayName("값의 홑따옴표는 자리 값이 있든 없든, 이어진 줄에 있든 그 항목의 줄을 알린다")
        fun quoteProblems_singleQuote_reportsLines() {
            // Given
            val text = "site.a=the site's {0}\nsite.b=today's\nsite.c=가 \\\n  it's\nsite.d=''두 개''\n"

            // When
            val problems = quoteProblems(text)

            // Then
            assertThat(problems.map { it.substringBefore(':') }).containsExactly("1", "2", "3", "5")
        }

        @Test
        @DisplayName("U+2019, 주석의 홑따옴표, 자리 값이 있는 줄의 두 개짜리는 문제가 아니다")
        fun quoteProblems_safeForms_isEmpty() {
            // Given
            val text = "# it's\nsite.a=the site’s {0}\n# don't\nsite.b=''{0}'' 검색 결과 {1,number,#}페이지\n"

            // When
            val problems = quoteProblems(text)

            // Then
            assertThat(problems).isEmpty()
        }
    }

    @Nested
    @DisplayName("duplicateKeyProblems 테스트")
    inner class DuplicateKeyProblemsTest {
        private val root = "src/main/resources/messages/"

        @Test
        @DisplayName("한 사전의 언어 변형끼리 같은 키는 문제가 아니다")
        fun duplicateKeyProblems_localeVariants_isEmpty() {
            // Given
            val files =
                listOf(
                    MessageFile(root + "site/notice.properties", "site.notice.menu=공지\n"),
                    MessageFile(root + "site/notice_en.properties", "site.notice.menu=Notices\n"),
                    MessageFile(root + "site.properties", "kasl.error.forbidden=바꾼 문구\n"),
                )

            // When
            val problems = duplicateKeyProblems(files)

            // Then
            assertThat(problems).isEmpty()
        }

        @Test
        @DisplayName("두 사전에 같은 키가 있으면 두 자리를 함께 알린다")
        fun duplicateKeyProblems_sameKeyInTwoBundles_reportsBoth() {
            // Given
            val files =
                listOf(
                    MessageFile(root + "site.properties", "site.a=가\nsite.notice.menu=공지\n"),
                    MessageFile(root + "site/notice.properties", "site.notice.menu=알림\n"),
                )

            // When
            val problems = duplicateKeyProblems(files)

            // Then
            assertThat(problems)
                .singleElement()
                .asString()
                .startsWith("src/main/resources/messages/site.properties:2: 키 site.notice.menu 가 다른 사전 파일에도 있습니다")
                .contains("src/main/resources/messages/site/notice.properties:1")
        }

        @Test
        @DisplayName("언어가 달라도 두 사전에 같은 키가 있으면 알린다(앞 사전의 기본 파일 값이 뒤 사전의 번역보다 먼저 쓰인다)")
        fun duplicateKeyProblems_sameKeyAcrossLanguages_isReported() {
            // Given
            val files =
                listOf(
                    MessageFile(root + "site/a.properties", "site.x=가\n"),
                    MessageFile(root + "site/b.properties", "site.b=나\n"),
                    MessageFile(root + "site/b_en.properties", "site.x=X\n"),
                )

            // When
            val problems = duplicateKeyProblems(files)

            // Then
            assertThat(problems).singleElement().asString().contains("site.x").contains("site/b_en.properties:1")
        }

        @Test
        @DisplayName("한 파일 안의 같은 키는 두 번째 줄을 알린다")
        fun duplicateKeyProblems_sameKeyInOneFile_reportsSecondLine() {
            // Given
            val files = listOf(MessageFile(root + "kasl/audit.properties", "kasl.a=가\n# 주석\nkasl.a=나\n"))

            // When
            val problems = duplicateKeyProblems(files)

            // Then
            assertThat(problems).containsExactly(
                "src/main/resources/messages/kasl/audit.properties:3: 키 kasl.a 가 이 파일의 1 번째 줄에도 있습니다",
            )
        }

        @Test
        @DisplayName("기본 파일이 없는 언어 변형(기능 이름에 _를 쓴 파일 포함)을 알린다")
        fun duplicateKeyProblems_variantWithoutBase_isReported() {
            // Given
            val files =
                listOf(
                    MessageFile(root + "site/notice_en.properties", "site.notice.menu=Notices\n"),
                    MessageFile(root + "site/example_post.properties", "site.example-post.menu=소식\n"),
                )

            // When
            val problems = duplicateKeyProblems(files)

            // Then
            assertThat(problems).hasSize(2).allMatch { it.contains("기본 언어 파일") }
        }

        @Test
        @DisplayName("사전의 자리(소스 세트, 템플릿 원본)가 다르면 같은 키를 비교하지 않는다")
        fun duplicateKeyProblems_differentRoots_isEmpty() {
            // Given
            val files =
                listOf(
                    MessageFile(root + "site.properties", "site.title=데모 교회\n"),
                    MessageFile("src/test/resources/messages/site/test.properties", "site.title=테스트\n"),
                    MessageFile("src/main/site-template/backend/src/main/resources/messages/site.properties", "site.title=템플릿\n"),
                )

            // When
            val problems = duplicateKeyProblems(files)

            // Then
            assertThat(problems).isEmpty()
        }
    }

    @Nested
    @DisplayName("checkKaslMessages 테스트")
    inner class CheckKaslMessagesTest {
        private fun createModule() {
            File(dir, "settings.gradle.kts").writeText("rootProject.name = \"module\"\n")
            File(dir, "build.gradle.kts").writeText("plugins {\n    id(\"dev.isaacwell.kasl.base\")\n}\n")
        }

        private fun message(
            path: String,
            bytes: ByteArray,
        ) {
            val file = File(dir, path)
            file.parentFile.mkdirs()
            file.writeBytes(bytes)
        }

        private fun runner(vararg arguments: String): GradleRunner =
            GradleRunner
                .create()
                .withProjectDir(dir)
                .withTestKitDir(File(System.getProperty("kasl.testkit.dir")))
                .withPluginClasspath()
                .withArguments(*arguments, "--stacktrace")

        @Test
        @DisplayName("UTF-8 문구 사전은 통과하고 check가 이 작업을 부른다")
        fun checkKaslMessages_utf8_succeeds() {
            // Given
            createModule()
            message("src/main/resources/messages/site.properties", "site.title=데모 교회\n".toByteArray(Charsets.UTF_8))
            message("src/test/resources/messages/site_en.properties", "site.title=Demo church\n".toByteArray(Charsets.UTF_8))

            // When
            val result = runner("checkKaslMessages").build()
            val plan = runner("check", "--dry-run").build()

            // Then
            assertThat(result.task(":checkKaslMessages")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
            assertThat(plan.output).contains(":checkKaslMessages SKIPPED")
        }

        @Test
        @DisplayName("ISO-8859-1로 저장한 문구 사전은 파일과 줄을 알리며 실패한다")
        fun checkKaslMessages_latin1_fails() {
            // Given
            createModule()
            message("src/main/resources/messages/site.properties", "site.a=a\nsite.b=caf\u00e9\n".toByteArray(Charsets.ISO_8859_1))

            // When
            val result = runner("checkKaslMessages").buildAndFail()

            // Then
            assertThat(result.output)
                .contains("src/main/resources/messages/site.properties:2: 올바른 UTF-8이 아닙니다")
        }

        @Test
        @DisplayName("\\uXXXX 이스케이프가 있는 문구 사전은 파일과 줄을 알리며 실패한다")
        fun checkKaslMessages_unicodeEscape_fails() {
            // Given
            createModule()
            message("src/main/resources/messages/site.properties", "site.a=a\nsite.b=\\uc548\\ub155\n".toByteArray(Charsets.UTF_8))
            message("src/main/resources/other/plain.properties", "plain=\\uc548\n".toByteArray(Charsets.UTF_8))

            // When
            val result = runner("checkKaslMessages").buildAndFail()

            // Then
            assertThat(result.output)
                .contains("src/main/resources/messages/site.properties:2: \\uXXXX 이스케이프가 있습니다")
                .contains("UTF-8 글자 그대로 씁니다")
                .doesNotContain("plain.properties")
        }

        @Test
        @DisplayName("한 모듈의 두 사전 파일에 같은 키가 있으면 두 자리를 알리며 실패한다")
        fun checkKaslMessages_duplicateKey_fails() {
            // Given
            createModule()
            message("src/main/resources/messages/site.properties", "site.notice.menu=공지\n".toByteArray(Charsets.UTF_8))
            message("src/main/resources/messages/site/notice.properties", "site.notice.menu=알림\n".toByteArray(Charsets.UTF_8))
            message("src/main/resources/messages/site/notice_en.properties", "site.notice.menu=Notices\n".toByteArray(Charsets.UTF_8))

            // When
            val result = runner("checkKaslMessages").buildAndFail()

            // Then
            assertThat(result.output)
                .contains("문구 사전에 같은 키가 여러 곳에 있거나")
                .contains("src/main/resources/messages/site.properties:1: 키 site.notice.menu 가 다른 사전 파일에도 있습니다")
                .contains("src/main/resources/messages/site/notice.properties:1")
        }

        @Test
        @DisplayName("값에 홑따옴표가 있는 문구 사전은 파일과 줄을 알리며 실패한다")
        fun checkKaslMessages_singleQuote_fails() {
            // Given
            createModule()
            message("src/main/resources/messages/site.properties", "site.a=a\nsite.b=the site's {0}\n".toByteArray(Charsets.UTF_8))

            // When
            val result = runner("checkKaslMessages").buildAndFail()

            // Then
            assertThat(result.output).contains("src/main/resources/messages/site.properties:2: 값에 홑따옴표(')가 있습니다")
        }

        @Test
        @DisplayName("문구 사전이 없는 모듈은 건너뛴다")
        fun checkKaslMessages_noMessages_isSkipped() {
            // Given
            createModule()

            // When
            val result = runner("checkKaslMessages").build()

            // Then
            assertThat(result.task(":checkKaslMessages")?.outcome).isEqualTo(TaskOutcome.NO_SOURCE)
        }
    }
}

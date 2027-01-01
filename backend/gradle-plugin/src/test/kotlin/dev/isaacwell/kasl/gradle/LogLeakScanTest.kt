package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.gradle.api.GradleException
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.junit.jupiter.params.provider.ValueSource
import java.io.File

/**
 * 로그 전체 누출 검사가 테스트 출력에서 표시 값을 찾는지 확인한다.
 */
class LogLeakScanTest {
    companion object {
        /** 모양 검사가 잡아야 하는 줄(모양 이름, 출력 줄). 견본 값은 실행 때 조각을 이어 만든다. */
        @JvmStatic
        fun shapeSamples(): List<Arguments> =
            listOf(
                Arguments.of("email", "2026 INFO 가입: hong.gildong+news@example.co.kr 확인"),
                Arguments.of("resident-number", "본인확인 실패 ${residentNumber("900101", "1234567")}"),
                Arguments.of("resident-number", "외국인 ${residentNumber("991231", "5234567")},"),
                Arguments.of("mobile-phone", "연락처=${phone("010", "5550", "0199")}"),
                Arguments.of("mobile-phone", "phone:01055500199 끝"),
                Arguments.of("mobile-phone", "+82 10-5550-0199"),
                Arguments.of("phone", "사무실 ${phone("02", "555", "0199")}"),
                Arguments.of("phone", phone("031", "555", "0199")),
                Arguments.of("jwt", "id_token ${jwt("eyJhbGciOiJIUzI1NiJ9", "eyJzdWIiOiIxMjM0In0", "c2lnbmF0dXJl")}"),
                Arguments.of("auth-header", "Authorization: Bearer abcDEF0123456789xyz"),
                Arguments.of("secret-value", "login password=Hunter2-Good-Pass"),
                Arguments.of("secret-value", "{\"resetToken\": \"q8Zx-0123-abcd-9999\"}"),
                Arguments.of("secret-value", "SPRING_DATASOURCE_PASSWORD=s3cr3tValue"),
            )
    }

    @TempDir
    lateinit var dir: File

    private fun createOutput(
        name: String,
        text: String,
    ): File = File(dir, name).apply { writeText("<testsuite><system-out><![CDATA[$text]]></system-out></testsuite>") }

    /** 표시 값 파일. 줄은 kasl-test의 LogLeakMarkers가 쓰는 형식 그대로 준다("+값"은 찾을 값, "!값"은 일부러 내보낸 값). */
    private fun createMarkers(vararg lines: String): File = File(dir, "markers.txt").apply { writeText(lines.joinToString("\n") + "\n") }

    @Nested
    @DisplayName("find 테스트")
    inner class FindTest {
        @Test
        @DisplayName("출력에 나온 표시 값만, 나온 파일과 함께 돌려준다")
        fun find_markerInOutput_returnsMarkerAndFile() {
            // Given
            val leaking = createOutput("TEST-a.xml", "2026 INFO 링크 https://example.org/setup?token=Zx9_secretToken-0123 보냄")
            val clean = createOutput("TEST-b.xml", "2026 INFO 아무 일 없음")

            // When
            val found = LogLeakScan.find(listOf("Zx9_secretToken-0123", phone("010", "5550", "0199")), listOf(leaking, clean))

            // Then
            assertThat(found).isEqualTo(mapOf("Zx9_secretToken-0123" to setOf("TEST-a.xml:1")))
        }

        @Test
        @DisplayName("기호가 섞인 값은 가장 긴 토막으로 찾는다")
        fun find_markerWithSymbols_matchesLongestPiece() {
            // Given
            val output = createOutput("TEST-a.xml", "session=abcdEFGH12345678+tail")

            // When
            val found = LogLeakScan.find(listOf("abcdEFGH12345678+tail/x="), listOf(output))

            // Then
            assertThat(found.keys).containsExactly("abcdEFGH12345678+tail/x=")
        }

        @Test
        @DisplayName("영문·숫자가 이어지지 않는 값(한글, 빈칸이 든 값)도 찾는다")
        fun find_markerWithoutAsciiRun_isFound() {
            // Given
            val output = createOutput("TEST-a.xml", "2026 WARN 본인확인 실패 name=시험성명영일구구, memo=quiet river 9 lamps")

            // When
            val found = LogLeakScan.find(listOf("시험성명영일구구", "quiet river 9 lamps", "다른성명이삼사오"), listOf(output))

            // Then
            assertThat(found).isEqualTo(
                mapOf("시험성명영일구구" to setOf("TEST-a.xml:1"), "quiet river 9 lamps" to setOf("TEST-a.xml:1")),
            )
        }

        @Test
        @DisplayName("다른 영문·숫자에 붙어 찍힌 값도 찾는다")
        fun find_markerGluedToOtherLetters_isFound() {
            // Given
            val output = createOutput("TEST-a.xml", "key=prefixZx9secretToken0123suffix")

            // When
            val found = LogLeakScan.find(listOf("Zx9secretToken0123"), listOf(output))

            // Then
            assertThat(found.keys).containsExactly("Zx9secretToken0123")
        }

        @Test
        @DisplayName("긴 값은 앞부분만 찍혀도 찾고, 앞부분만 나왔다고 알린다")
        fun find_onlyHeadOfLongMarker_isFoundAsPartial() {
            // Given
            val output = createOutput("TEST-a.xml", "token=Zx9_secretTo… (잘라서 찍음)")

            // When
            val found = LogLeakScan.find(listOf("Zx9_secretToken-0123"), listOf(output))

            // Then
            assertThat(found).isEqualTo(mapOf("Zx9_secretToken-0123" to setOf("TEST-a.xml:1(앞 12자만)")))
        }

        @Test
        @DisplayName("앞 네 글자만 보이게 가린 값은 누출로 세지 않는다")
        fun find_maskedToFourCharacters_isNotFound() {
            // Given
            val output = createOutput("TEST-a.xml", "token=Zx9_…(20자)")

            // When
            val found = LogLeakScan.find(listOf("Zx9_secretToken-0123"), listOf(output))

            // Then
            assertThat(found).isEmpty()
        }

        @Test
        @DisplayName("값이 많고 서로 겹쳐도(한 값이 다른 값의 일부) 모두 찾는다")
        fun find_overlappingMarkers_findsAll() {
            // Given
            val output = createOutput("TEST-a.xml", "a=session-abcdef-0001 b=xxabcdef-0001-tail")
            val markers = (1..2000).map { "filler-marker-%05d".format(it) } + listOf("session-abcdef-0001", "abcdef-0001")

            // When
            val found = LogLeakScan.find(markers, listOf(output))

            // Then
            assertThat(found.keys).containsExactlyInAnyOrder("session-abcdef-0001", "abcdef-0001")
        }
    }

    @Nested
    @DisplayName("find 테스트: XML이 바꿔 적는 글자")
    inner class FindEscapedTest {
        @Test
        @DisplayName("&·<·>·\"가 든 값이 속성 값(테스트 이름, 실패 메시지)에 바꿔 적힌 형태로 나와도 찾는다")
        fun find_markerEscapedInAttribute_isFound() {
            // Given
            val output =
                File(dir, "TEST-a.xml").apply {
                    writeText("<testsuite><testcase name=\"[1] Tom &amp; &lt;Jerry&gt; &quot;0199&quot;\"/></testsuite>")
                }

            // When
            val found = LogLeakScan.find(listOf("Tom & <Jerry> \"0199\""), listOf(output))

            // Then
            assertThat(found.keys).containsExactly("Tom & <Jerry> \"0199\"")
        }

        @Test
        @DisplayName("따옴표는 그대로이고 &·<·>만 바꿔 적힌 본문의 값도 찾는다")
        fun find_markerEscapedInText_isFound() {
            // Given
            val output =
                File(dir, "TEST-a.xml").apply {
                    writeText("<testsuite><failure>expected \"a&amp;b=secret&lt;1&gt;\" but was</failure></testsuite>")
                }

            // When
            val found = LogLeakScan.find(listOf("\"a&b=secret<1>\""), listOf(output))

            // Then
            assertThat(found.keys).containsExactly("\"a&b=secret<1>\"")
        }

        @Test
        @DisplayName("]]>가 든 값이 CDATA 안에서 쪼개져 적혀도 찾는다")
        fun find_markerSplitInCdata_isFound() {
            // Given
            val output = createOutput("TEST-a.xml", "token=abc]]]]><![CDATA[>def-0123 logged")

            // When
            val found = LogLeakScan.find(listOf("abc]]>def-0123"), listOf(output))

            // Then
            assertThat(found.keys).containsExactly("abc]]>def-0123")
        }

        @Test
        @DisplayName("긴 값의 앞부분에 든 &도 바꿔 적힌 형태로 찾고, 앞부분만 나왔다고 알린다")
        fun find_headOfMarkerEscaped_isFoundAsPartial() {
            // Given
            val output =
                File(dir, "TEST-a.xml").apply { writeText("<testsuite><testcase name=\"key=Zx9&amp;secretTo…\"/></testsuite>") }

            // When
            val found = LogLeakScan.find(listOf("Zx9&secretToken-0123"), listOf(output))

            // Then
            assertThat(found).isEqualTo(mapOf("Zx9&secretToken-0123" to setOf("TEST-a.xml:1(앞 12자만)")))
        }
    }

    @Nested
    @DisplayName("check 테스트")
    inner class CheckTest {
        @Test
        @DisplayName("!로 시작하는 표시 값도 '일부러 내보낸 값'으로 읽지 않고 찾는다")
        fun check_markerStartingWithBang_isScanned() {
            // Given
            createOutput("TEST-a.xml", "password=!bang-secret-0199 logged")
            val markers = createMarkers("+!bang-secret-0199")

            // When, Then
            assertThatThrownBy { LogLeakScan.check(markers, dir) }
                .isInstanceOf(GradleException::class.java)
                .hasMessageContaining("!ban…(17자): TEST-a.xml:1")
        }

        @Test
        @DisplayName("종류 표시가 없는 줄이 있으면 조용히 읽지 않고 실패한다")
        fun check_lineWithoutKind_fails() {
            // Given
            createOutput("TEST-a.xml", "nothing to see")
            val markers = createMarkers("recovery-code-ABCD-1234")

            // When, Then
            assertThatThrownBy { LogLeakScan.check(markers, dir) }
                .isInstanceOf(GradleException::class.java)
                .hasMessageContaining("종류 표시")
        }

        @Test
        @DisplayName("표시 값이 출력에 나오면 실패하고, 메시지에는 값 전체를 찍지 않는다")
        fun check_leak_failsWithoutPrintingValue() {
            // Given
            createOutput("TEST-a.xml", "token recovery-code-ABCD-1234 logged")
            val markers = createMarkers("+recovery-code-ABCD-1234")

            // When, Then
            assertThatThrownBy { LogLeakScan.check(markers, dir) }
                .isInstanceOf(GradleException::class.java)
                .hasMessageContaining("reco…(23자): TEST-a.xml:1")
                .hasMessageContaining("폴더·패키지·계정 이름")
                .hasMessageNotContaining("recovery-code-ABCD-1234")
        }

        @Test
        @DisplayName("표시 값이 출력에 없으면 통과한다")
        fun check_noLeak_succeeds() {
            // Given
            createOutput("TEST-a.xml", "nothing to see")
            val markers = createMarkers("+recovery-code-ABCD-1234")

            // When
            val result = runCatching { LogLeakScan.check(markers, dir) }

            // Then
            assertThat(result.isSuccess).isTrue()
        }

        @Test
        @DisplayName("일부러 내보낸 값으로 알린 값(! 줄)은 출력에 나와도 통과한다")
        fun check_allowedValue_succeeds() {
            // Given
            createOutput("TEST-a.xml", "https://example.org/setup#recovery-code-ABCD-1234")
            val markers = createMarkers("+recovery-code-ABCD-1234", "!recovery-code-ABCD-1234")

            // When
            val result = runCatching { LogLeakScan.check(markers, dir) }

            // Then
            assertThat(result.isSuccess).isTrue()
        }

        @Test
        @DisplayName("표시 값 파일이 없으면 통과하되, 검사하지 않았다고 알린다")
        fun check_noMarkersFile_reportsNotScanned() {
            // Given
            createOutput("TEST-a.xml", "recovery-code-ABCD-1234")

            // When
            val result = LogLeakScan.check(File(dir, "none.txt"), dir)

            // Then
            assertThat(result.scanned).isFalse()
            assertThat(result.summary()).contains("검사하지 않았습니다")
        }

        @Test
        @DisplayName("검사했으면 표시 값과 출력 파일의 수를 알린다")
        fun check_scanned_reportsCounts() {
            // Given
            createOutput("TEST-a.xml", "nothing to see")
            val markers = createMarkers("+recovery-code-ABCD-1234", "+another-marker-0001", "!another-marker-0001")

            // When
            val result = LogLeakScan.check(markers, dir)

            // Then
            assertThat(result.scanned).isTrue()
            assertThat(result.markers).isEqualTo(1)
            assertThat(result.outputs).isEqualTo(1)
        }

        @Test
        @DisplayName("표시 값이 있는데 훑을 출력 파일이 없으면 실패한다")
        fun check_markersButNoOutputs_fails() {
            // Given
            val markers = createMarkers("+recovery-code-ABCD-1234")
            val empty = File(dir, "empty").apply { mkdirs() }

            // When, Then
            assertThatThrownBy { LogLeakScan.check(markers, empty) }
                .isInstanceOf(GradleException::class.java)
                .hasMessageContaining("출력 파일이 없")
        }

        @Test
        @DisplayName("너무 짧은 표시 값이 파일에 있으면 조용히 빼지 않고 실패한다")
        fun check_tooShortMarker_fails() {
            // Given
            createOutput("TEST-a.xml", "nothing to see")
            val markers = createMarkers("+short")

            // When, Then
            assertThatThrownBy { LogLeakScan.check(markers, dir) }
                .isInstanceOf(GradleException::class.java)
                .hasMessageContaining("8자")
        }
    }

    @Nested
    @DisplayName("모양 검사 테스트")
    inner class ShapeTest {
        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.gradle.LogLeakScanTest#shapeSamples")
        @DisplayName("개인정보·비밀 값의 모양을 찾는다")
        fun findShapes_personalOrSecretShape_isFound(
            shape: String,
            line: String,
        ) {
            // Given
            val output = createOutput("TEST-a.xml", "앞 줄\n$line\n뒤 줄")

            // When
            val hits = LogLeakScan.findShapes(listOf(output), emptySet())

            // Then
            assertThat(hits.map { it.shape }).contains(shape)
            assertThat(hits.map { it.file }).containsOnly("TEST-a.xml")
            assertThat(hits.map { it.line }).containsOnly(2)
        }

        @ParameterizedTest
        @ValueSource(
            strings = [
                "2026-12-11T21:43:37.394+09:00  INFO 1832822 --- [    Test worker] Starting using Java 25.0.5.1 with PID 1832822",
                "jdbc:postgresql://127.0.0.1:15432/demoe2e?currentSchema=site",
                "dev.isaacwell.kasl.mail.Mail@6a5b3c2 queued, id=1733900000000",
                "요청 id 0101234567890123 처리",
                "token: expired-and-removed",
                "password=\${KASL_DB_PASSWORD}",
                "Basic authentication is disabled for the admin area",
                "uuid 3f2a1b4c-0101-2345-6789-0a1b2c3d4e5f",
                "버전 2026.12.11, 2026-12-11, 10:15:30",
            ],
        )
        @DisplayName("흔한 로그 줄(시각, 버전, 주소, 객체 이름, 낱말뿐인 값)은 잡지 않는다")
        fun findShapes_ordinaryLine_isNotFound(line: String) {
            // Given
            val output = createOutput("TEST-a.xml", line)

            // When
            val hits = LogLeakScan.findShapes(listOf(output), emptySet())

            // Then
            assertThat(hits).isEmpty()
        }

        @Test
        @DisplayName("테스트 이름과 실패 메시지(표준 출력 밖)의 값은 보지 않는다")
        fun findShapes_outsideStandardStreams_isIgnored() {
            // Given
            val output =
                File(dir, "TEST-a.xml").apply {
                    writeText(
                        "<testsuite><testcase name=\"[1] value = &quot;office@example.org&quot;\"/>" +
                            "<system-out><![CDATA[clean]]></system-out><system-err><![CDATA[]]></system-err></testsuite>",
                    )
                }

            // When
            val hits = LogLeakScan.findShapes(listOf(output), emptySet())

            // Then
            assertThat(hits).isEmpty()
        }

        @Test
        @DisplayName("표준 오류에 나온 값도 찾는다")
        fun findShapes_standardError_isFound() {
            // Given
            val output =
                File(dir, "TEST-a.xml").apply {
                    writeText("<testsuite><system-out><![CDATA[]]></system-out><system-err><![CDATA[to=member@example.org]]></system-err></testsuite>")
                }

            // When
            val hits = LogLeakScan.findShapes(listOf(output), emptySet())

            // Then
            assertThat(hits.map { it.value }).containsExactly("member@example.org")
        }

        @Test
        @DisplayName("일부러 내보낸 값(! 줄)에 든 모양은 뺀다")
        fun check_allowedShape_succeeds() {
            // Given
            createOutput("TEST-a.xml", "보낼 주소: ops-contact@example.org")
            val markers = createMarkers("!ops-contact@example.org")

            // When
            val result = runCatching { LogLeakScan.check(markers, dir) }

            // Then
            assertThat(result.isSuccess).isTrue()
        }

        @Test
        @DisplayName("같은 값이 여러 줄에 나오면 파일에서 처음 나온 줄 하나만 알린다(표준 출력 앞의 줄도 센다)")
        fun findShapes_repeatedValue_reportsFirstLineOfFile() {
            // Given
            val output =
                File(dir, "TEST-a.xml").apply {
                    writeText(
                        "<testsuite>\n<testcase/>\n<system-out><![CDATA[시작\nmail a-0199@example.org\na-0199@example.org]]></system-out>\n" +
                            "<system-err><![CDATA[b-0199@example.org]]></system-err></testsuite>",
                    )
                }

            // When
            val hits = LogLeakScan.findShapes(listOf(output), emptySet())

            // Then
            assertThat(hits.map { it.value to it.line }).containsExactly("a-0199@example.org" to 4, "b-0199@example.org" to 6)
        }

        @Test
        @DisplayName("표시 값이 없는 작업도 모양이 나오면 실패하고, 메시지에는 값 전체를 찍지 않는다")
        fun check_shapeWithoutMarkers_fails() {
            // Given
            createOutput("TEST-a.xml", "2026 INFO 가입 신청: applicant-0199@example.org")

            // When, Then
            assertThatThrownBy { LogLeakScan.check(File(dir, "none.txt"), dir) }
                .isInstanceOf(GradleException::class.java)
                .hasMessageContaining("email ap…(26자): TEST-a.xml:1")
                .hasMessageNotContaining("applicant-0199")
        }

        @Test
        @DisplayName("표시 값이 없고 모양도 없으면 통과하되, 표시 값은 검사하지 않았다고 알린다")
        fun check_noMarkersNoShapes_reportsNotScanned() {
            // Given
            createOutput("TEST-a.xml", "nothing to see")

            // When
            val result = LogLeakScan.check(File(dir, "none.txt"), dir)

            // Then
            assertThat(result.scanned).isFalse()
            assertThat(result.summary()).contains("검사하지 않았습니다").contains("형식은 출력 파일 1개")
        }

        @Test
        @DisplayName("플러그인에 든 모양 파일을 읽는다")
        fun shapes_bundledFile_isParsed() {
            // When
            val names = LogLeakScan.shapes.map { it.name }

            // Then
            assertThat(names).contains("email", "resident-number", "mobile-phone", "phone", "jwt", "auth-header", "secret-value")
        }

        @Test
        @DisplayName("틀린 모양 줄은 조용히 건너뛰지 않고 실패한다")
        fun parseShapes_badLine_fails() {
            // When, Then
            assertThatThrownBy { LogLeakScan.parseShapes("# 주석\nemail\t[a-z]+@x\\.org\n") }
                .isInstanceOf(GradleException::class.java)
                .hasMessageContaining("모양 파일의 줄이 틀렸습니다")
        }
    }
}

/*
 * 개인정보·비밀 값 모양의 가짜 견본은 조각을 이어 만든다. 이어진 값이 소스에 그대로 있으면 gitleaks와 공개 준비 검사(./kasl-repo check leaks)가
 * 진짜 값으로 잡는다.
 */
private fun residentNumber(
    front: String,
    back: String,
): String = "$front-$back"

private fun phone(vararg parts: String): String = parts.joinToString("-")

private fun jwt(vararg parts: String): String = parts.joinToString(".")

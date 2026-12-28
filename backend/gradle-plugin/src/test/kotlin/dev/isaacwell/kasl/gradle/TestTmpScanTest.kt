package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.gradle.api.GradleException
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.UUID

/**
 * 테스트 임시 폴더 검사가 작업 폴더에 남은 것을 찾고 묶어 알리는지 확인한다.
 */
class TestTmpScanTest {
    @TempDir
    lateinit var dir: File

    private fun file(
        path: String,
        bytes: Int = 0,
    ): File {
        val file = File(dir, path)
        file.parentFile.mkdirs()
        file.writeBytes(ByteArray(bytes))
        return file
    }

    @Nested
    @DisplayName("check 테스트")
    inner class CheckTest {
        @Test
        @DisplayName("빈 폴더면 통과하고 결과 한 줄을 돌려준다")
        fun check_empty_passes() {
            // When
            val summary = TestTmpScan.check(dir, ":m:test", emptyList())

            // Then
            assertThat(summary).isEqualTo("남은 것 없음")
        }

        @Test
        @DisplayName("폴더가 없어도 통과한다(작업 앞에서 만들지만, 지워졌어도 남은 것은 없다)")
        fun check_missing_passes() {
            // When
            val summary = TestTmpScan.check(File(dir, "none"), ":m:test", emptyList())

            // Then
            assertThat(summary).isEqualTo("남은 것 없음")
        }

        @Test
        @DisplayName("중첩된 UUID 폴더가 남으면 실패하고, 메시지에 접은 경로·개수·크기·고치는 법이 나온다")
        fun check_nestedUuidFolders_failsWithGroupedPaths() {
            // Given: 업로드 폴더 아래 테스트마다 UUID 폴더가 남은 상태
            repeat(3) { file("kasl-test-uploads/${UUID.randomUUID()}/files/a.bin", 1024) }

            // When, Then
            assertThatThrownBy { TestTmpScan.check(dir, ":kasl-board:test", emptyList()) }
                .isInstanceOf(GradleException::class.java)
                .hasMessageContaining("임시 폴더 검사(:kasl-board:test)")
                .hasMessageContaining("3개(3.0KB)")
                .hasMessageContaining("kasl-test-uploads/* 3개 3.0KB (예: kasl-test-uploads/")
                .hasMessageContaining(dir.absolutePath)
                .hasMessageContaining("@TempDir")
                .hasMessageContaining("@AfterAll")
                .hasMessageContaining("KaslPostgresInitializer")
                .hasMessageNotContaining("T32")
        }

        @Test
        @DisplayName("UUID 폴더가 하나뿐이어도 실패한다")
        fun check_singleUuidFolder_fails() {
            // Given
            file("kasl-test-uploads/${UUID.randomUUID()}/x.txt")

            // When, Then
            assertThatThrownBy { TestTmpScan.check(dir, ":m:test", emptyList()) }
                .hasMessageContaining("kasl-test-uploads/* 1개")
        }

        @Test
        @DisplayName("빈 하위 폴더 하나만 남아도 실패한다")
        fun check_emptySubfolder_fails() {
            // Given
            File(dir, "maintenance-preview-1234567").mkdirs()

            // When, Then
            assertThatThrownBy { TestTmpScan.check(dir, ":m:test", emptyList()) }
                .hasMessageContaining("1개(0B)")
                .hasMessageContaining("maintenance-preview-* 1개")
        }

        @Test
        @DisplayName("예외 glob에 맞는 것만 남으면 통과한다")
        fun check_allowedOnly_passes() {
            // Given
            file("jna-123456/libjnidispatch.so", 10)
            val allowed = listOf(TestTmpScan.Allowed("jna-*/**", null, "라이브러리가 풀어 둔 파일"))

            // When
            val summary = TestTmpScan.check(dir, ":m:test", allowed)

            // Then
            assertThat(summary).isEqualTo("남은 것 없음(예외 1개에 맞는 1개는 셈에서 뺌)")
        }

        @Test
        @DisplayName("예외에 맞지 않는 것이 함께 남으면 그것만 알린다")
        fun check_allowedAndOther_reportsOther() {
            // Given
            file("jna-123456/libjnidispatch.so", 10)
            file("kasl-uploads/a.txt")
            val allowed = listOf(TestTmpScan.Allowed("jna-*/**", null, "라이브러리가 풀어 둔 파일"))

            // When, Then
            assertThatThrownBy { TestTmpScan.check(dir, ":m:test", allowed) }
                .hasMessageContaining("kasl-uploads/a.txt")
                .hasMessageNotContaining("jna-")
        }

        @Test
        @DisplayName("쓰이지 않은 예외가 있으면 실패한다")
        fun check_unusedAllowed_fails() {
            // Given
            val allowed = listOf(TestTmpScan.Allowed("jna-*/**", null, "라이브러리가 풀어 둔 파일"))

            // When, Then
            assertThatThrownBy { TestTmpScan.check(dir, ":m:test", allowed) }
                .hasMessageContaining("쓰이지 않은 예외")
                .hasMessageContaining("jna-*/**")
                .hasMessageContaining("라이브러리가 풀어 둔 파일")
        }

        @Test
        @DisplayName("다른 OS의 예외는 쓰지 않고, 쓰이지 않았다고 탓하지도 않는다")
        fun check_otherOsAllowed_ignored() {
            // Given
            file("jna-123456/libjnidispatch.dll")
            val allowed = listOf(TestTmpScan.Allowed("jna-*/**", "windows", "잠긴 파일"))

            // When, Then: 리눅스에서는 이 예외가 없는 것과 같다
            assertThatThrownBy { TestTmpScan.check(dir, ":m:test", allowed, os = "linux") }
                .hasMessageContaining("jna-*/libjnidispatch.dll 1개")
                .hasMessageNotContaining("쓰이지 않은 예외")
            assertThat(TestTmpScan.check(dir, ":m:test", allowed, os = "windows")).startsWith("남은 것 없음")
            File(dir, "jna-123456").deleteRecursively()
            assertThat(TestTmpScan.check(dir, ":m:test", allowed, os = "linux")).isEqualTo("남은 것 없음")
        }

        @Test
        @DisplayName("플러그인의 예외 목록은 비어 있다")
        fun allowed_isEmpty() {
            assertThat(TestTmpScan.ALLOWED).isEmpty()
        }

        @Test
        @DisplayName("Mockito가 Windows에서 남기는 mockitoboot*.jar는 작업 폴더 바로 아래의 것만 지우고 통과하며, 지운 것을 결과에 적는다")
        fun check_mockitoBootJar_removedAndNoted() {
            // Given: Windows에서 남은 모양(JVM이 끝난 뒤라 지울 수 있다)
            file("mockitoboot1234567890123456789.jar", 1900)

            // When
            val summary = TestTmpScan.check(dir, ":m:test", emptyList())

            // Then
            assertThat(summary).isEqualTo(
                "남은 것 없음, JVM이 끝날 때까지 열려 있던 라이브러리 파일 1개를 지움: mockitoboot1234567890123456789.jar",
            )
            assertThat(File(dir, "mockitoboot1234567890123456789.jar")).doesNotExist()
        }

        @Test
        @DisplayName("zstd-jni가 Windows에서 남기는 libzstd-jni-*.dll도 작업 폴더 바로 아래의 것은 지우고 통과한다")
        fun check_zstdJniDll_removedAndNoted() {
            // Given: Windows에서 실제로 남는 이름(JVM이 끝난 뒤라 지울 수 있다)
            file("libzstd-jni-1.5.7-282571811243304342251.dll", 1000)
            file("sub/libzstd-jni-1.5.7-28123.dll")

            // When, Then: 하위 폴더의 것은 지우지 않고 남은 것으로 실패한다
            assertThatThrownBy { TestTmpScan.check(dir, ":m:test", emptyList()) }
                .isInstanceOf(GradleException::class.java)
                .hasMessageContaining("sub/libzstd-jni-1.5.7-28123.dll")
            assertThat(File(dir, "libzstd-jni-1.5.7-282571811243304342251.dll")).doesNotExist()

            // Given: 바로 아래의 것만 남은 경우
            File(dir, "sub").deleteRecursively()
            file("libzstd-jni-1.5.7-282571811243304342251.dll", 1000)

            // When
            val summary = TestTmpScan.check(dir, ":m:test", emptyList())

            // Then
            assertThat(summary).isEqualTo(
                "남은 것 없음, JVM이 끝날 때까지 열려 있던 라이브러리 파일 1개를 지움: libzstd-jni-1.5.7-282571811243304342251.dll",
            )
        }

        @Test
        @DisplayName("이름이 같아도 하위 폴더의 것이나 다른 이름(mockitoboot*.txt)은 지우지 않고 남은 것으로 실패한다")
        fun check_mockitoBootJarElsewhere_fails() {
            // Given
            file("sub/mockitoboot1.jar")
            file("mockitoboot2.txt")

            // When, Then
            assertThatThrownBy { TestTmpScan.check(dir, ":m:test", emptyList()) }
                .isInstanceOf(GradleException::class.java)
                .hasMessageContaining("sub/mockitoboot1.jar")
                .hasMessageContaining("mockitoboot2.txt")
        }

        @Test
        @DisplayName("열려 있던 파일이 없으면(리눅스·macOS, Mockito를 쓰지 않는 모듈) 결과는 그대로이고 실패하지 않는다")
        fun check_noHeldFiles_plainSummary() {
            // When
            val summary = TestTmpScan.check(dir, ":m:test", emptyList())

            // Then
            assertThat(summary).isEqualTo("남은 것 없음")
            assertThat(TestTmpScan.HELD_UNTIL_EXIT.map { it.glob }).containsExactly("mockitoboot*.jar", "libzstd-jni-*.dll")
        }
    }

    @Nested
    @DisplayName("leftovers 테스트")
    inner class LeftoversTest {
        @Test
        @DisplayName("파일과 빈 폴더를 끝까지 찾고, 안에 무엇이 있는 폴더는 따로 세지 않는다")
        fun leftovers_nested_listsLeaves() {
            // Given
            file("a/b/c.txt", 5)
            File(dir, "a/empty").mkdirs()

            // When
            val entries = TestTmpScan.leftovers(dir)

            // Then
            assertThat(entries).containsExactly(
                TestTmpScan.Entry("a/b/c.txt", 5, false),
                TestTmpScan.Entry("a/empty", 0, true),
            )
        }

        @Test
        @DisplayName("링크는 따라가지 않고 링크 하나로 센다")
        fun leftovers_symlink_notFollowed() {
            // Given: 작업 폴더 밖의 폴더를 가리키는 링크
            val outside = File(dir, "outside")
            File(outside, "big.bin").apply { parentFile.mkdirs() }.writeBytes(ByteArray(100))
            val work = File(dir, "work").apply { mkdirs() }
            try {
                Files.createSymbolicLink(File(work, "link").toPath(), outside.toPath())
            } catch (e: Exception) {
                // Windows에서 링크를 만들 권한이 없으면 건너뛴다
                assumeTrue(false, "링크를 만들 수 없습니다: ${e.message}")
            }

            // When
            val entries = TestTmpScan.leftovers(work)

            // Then
            assertThat(entries).containsExactly(TestTmpScan.Entry("link", 0, false))
        }
    }

    @Nested
    @DisplayName("groups·fold 테스트")
    inner class GroupsTest {
        @Test
        @DisplayName("앞 두 단계로 묶고 UUID와 다섯 자리 이상의 숫자를 *로 접는다")
        fun groups_foldsUuidAndNumbers() {
            // Given
            val entries =
                listOf(
                    TestTmpScan.Entry("kasl-uploads/${UUID.randomUUID()}/a", 1, false),
                    TestTmpScan.Entry("kasl-uploads/${UUID.randomUUID()}/b", 2, false),
                    TestTmpScan.Entry("upload1234567890.tmp", 3, false),
                    TestTmpScan.Entry("v2/x", 4, false),
                )

            // When
            val groups = TestTmpScan.groups(entries)

            // Then
            assertThat(groups.map { Triple(it.key, it.count, it.size) }).containsExactly(
                Triple("kasl-uploads/*", 2, 3L),
                Triple("upload*.tmp", 1, 3L),
                Triple("v2/x", 1, 4L),
            )
        }

        @Test
        @DisplayName("크기를 사람이 읽는 단위로 적는다")
        fun human_units() {
            assertThat(TestTmpScan.human(0)).isEqualTo("0B")
            assertThat(TestTmpScan.human(1023)).isEqualTo("1023B")
            assertThat(TestTmpScan.human(1536)).isEqualTo("1.5KB")
            assertThat(TestTmpScan.human(312L * 1024 * 1024)).isEqualTo("312.0MB")
        }
    }

    @Nested
    @DisplayName("reset 테스트")
    inner class ResetTest {
        private fun canCreate(file: File): Boolean =
            try {
                file.createNewFile()
            } catch (e: IOException) {
                false
            }

        @Test
        @DisplayName("지난 실행이 남긴 것을 모두 지우고 빈 폴더를 만든다")
        fun reset_leftovers_emptiesFolder() {
            // Given
            val work = File(dir, "test")
            File(work, "kasl-test-uploads/${UUID.randomUUID()}/f").mkdirs()
            File(work, "kasl-test-uploads/x.txt").writeText("x")

            // When
            TestTmpScan.reset(work)

            // Then
            assertThat(work).isDirectory()
            assertThat(work.list()).isEmpty()
        }

        @Test
        @DisplayName("폴더가 없으면 만든다")
        fun reset_missing_creates() {
            // When
            TestTmpScan.reset(File(dir, "a/b"))

            // Then
            assertThat(File(dir, "a/b")).isDirectory()
        }

        @Test
        @DisplayName("링크는 따라가지 않고 링크만 지운다")
        fun reset_symlink_keepsTarget() {
            // Given
            val target = File(dir, "target")
            File(target, "keep.txt").apply { parentFile.mkdirs() }.writeText("keep")
            val work = File(dir, "work").apply { mkdirs() }
            try {
                Files.createSymbolicLink(File(work, "link").toPath(), target.toPath())
            } catch (e: Exception) {
                assumeTrue(false, "링크를 만들 수 없습니다: ${e.message}")
            }

            // When
            TestTmpScan.reset(work)

            // Then
            assertThat(work.list()).isEmpty()
            assertThat(File(target, "keep.txt")).hasContent("keep")
        }

        @Test
        @DisplayName("지우지 못한 것이 있으면 그 경로와 까닭을 알리고 실패한다")
        fun reset_undeletable_failsWithPath() {
            // Given: 쓰기 권한이 없는 폴더 안의 파일은 지울 수 없다(Windows의 잠긴 파일 대신 리눅스·macOS에서 같은 실패를 만든다)
            assumeTrue(TestTmpScan.currentOs() != "windows", "Windows는 권한으로 막을 수 없습니다")
            val work = File(dir, "work")
            val locked = File(work, "locked")
            File(locked, "f.txt").apply { parentFile.mkdirs() }.writeText("x")
            assumeTrue(locked.setWritable(false), "권한을 바꿀 수 없습니다")
            try {
                assumeTrue(!canCreate(File(locked, "probe")), "root로 돌면 권한이 막지 못합니다")

                // When, Then
                assertThatThrownBy { TestTmpScan.reset(work) }
                    .isInstanceOf(GradleException::class.java)
                    .hasMessageContaining("비우지 못했습니다")
                    .hasMessageContaining(File(locked, "f.txt").absolutePath)
                    .hasMessageContaining("AccessDeniedException")
                    .hasMessageContaining("Windows")
            } finally {
                locked.setWritable(true)
            }
        }
    }
}

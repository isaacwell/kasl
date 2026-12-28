package dev.isaacwell.kasl.access;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.KrIpListProblem;
import dev.isaacwell.kasl.access.internal.KrIpListStatus;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 국내 IP 목록: 파일 읽기, IPv4·IPv6 판정, 바뀌면 다시 읽기, 파일이 없거나 깨졌을 때. 목록은 문서용 대역으로 만든다.
 */
class KrIpRangesTest {

    private static final String LIST = """
            # 국내(KR) IP 대역. 출처: 시험
            198.51.100.0/24
            192.0.2.0/25
            192.0.2.64/26

            2001:db8:aaaa::/48
            """;

    @TempDir
    private Path temp;

    private final MutableClock clock = new MutableClock();

    private Path createFile(String content, Instant modifiedAt) {
        Path file = temp.resolve("kr-ip-ranges");
        try {
            Files.writeString(file, content);
            Files.setLastModifiedTime(file, FileTime.from(modifiedAt));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return file;
    }

    private Path createFile(String content) {
        return createFile(content, Instant.parse("2026-11-25T03:00:00Z"));
    }

    private static InetAddress createAddress(String text) {
        return InetAddress.ofLiteral(text);
    }

    @Nested
    @DisplayName("contains 테스트")
    class ContainsTest {

        @Test
        @DisplayName("목록의 IPv4 대역 안의 주소는 국내다")
        void contains_ipv4InsideRange_true() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);

            // When
            boolean domestic = ranges.contains(createAddress("198.51.100.200"));

            // Then
            assertThat(domestic).isTrue();
        }

        @Test
        @DisplayName("대역의 첫 주소와 끝 주소도 국내다")
        void contains_rangeBoundaries_true() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);

            // When
            boolean[] domestic = {ranges.contains(createAddress("198.51.100.0")),
                    ranges.contains(createAddress("198.51.100.255"))};

            // Then
            assertThat(domestic).containsExactly(true, true);
        }

        @Test
        @DisplayName("목록의 대역 바로 밖의 주소는 국내가 아니다")
        void contains_ipv4JustOutsideRange_false() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);

            // When
            boolean[] domestic = {ranges.contains(createAddress("198.51.99.255")),
                    ranges.contains(createAddress("198.51.101.0")), ranges.contains(createAddress("192.0.2.128"))};

            // Then
            assertThat(domestic).containsExactly(false, false, false);
        }

        @Test
        @DisplayName("목록의 IPv6 대역 안의 주소는 국내다")
        void contains_ipv6InsideRange_true() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);

            // When
            boolean domestic = ranges.contains(createAddress("2001:db8:aaaa:ffff::1"));

            // Then
            assertThat(domestic).isTrue();
        }

        @Test
        @DisplayName("목록의 IPv6 대역 밖의 주소는 국내가 아니다")
        void contains_ipv6OutsideRange_false() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);

            // When
            boolean domestic = ranges.contains(createAddress("2001:db8:aaab::1"));

            // Then
            assertThat(domestic).isFalse();
        }

        @Test
        @DisplayName("파일이 바뀌면 확인 간격이 지난 뒤의 판정부터 새 목록을 쓴다(재시작 없이)")
        void contains_fileReplaced_usesNewListAfterInterval() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);
            ranges.contains(createAddress("203.0.113.9"));
            createFile(LIST + "203.0.113.0/24\n", Instant.parse("2026-12-02T03:00:00Z"));
            clock.advance(Duration.ofSeconds(KrIpRanges.CHECK_SECONDS + 1));

            // When
            boolean domestic = ranges.contains(createAddress("203.0.113.9"));

            // Then
            assertThat(domestic).isTrue();
        }

        @Test
        @DisplayName("확인 간격 안에서는 파일을 다시 보지 않는다")
        void contains_fileReplacedWithinInterval_keepsOldList() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);
            ranges.contains(createAddress("203.0.113.9"));
            createFile(LIST + "203.0.113.0/24\n", Instant.parse("2026-12-02T03:00:00Z"));

            // When
            boolean domestic = ranges.contains(createAddress("203.0.113.9"));

            // Then
            assertThat(domestic).isFalse();
        }
    }

    @Nested
    @DisplayName("refresh 테스트")
    class RefreshTest {

        @Test
        @DisplayName("파일이 바뀌었으면 확인 간격을 기다리지 않고 바로 다시 읽는다")
        void refresh_fileReplaced_reloadsImmediately() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);
            ranges.refresh();
            createFile(LIST + "203.0.113.0/24\n", Instant.parse("2026-12-02T03:00:00Z"));

            // When
            ranges.refresh();

            // Then
            assertThat(ranges.contains(createAddress("203.0.113.9"))).isTrue();
        }

        @Test
        @DisplayName("새 파일에 읽을 수 없는 줄이 있으면 통째로 버리고 앞서 읽은 목록을 계속 쓴다")
        void refresh_newFileInvalid_keepsPreviousList() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);
            ranges.refresh();
            createFile("203.0.113.0/24\n대역이 아닌 줄\n", Instant.parse("2026-12-02T03:00:00Z"));

            // When
            ranges.refresh();

            // Then
            assertThat(ranges.contains(createAddress("198.51.100.200"))).isTrue();
        }

        @Test
        @DisplayName("새 파일이 깨졌으면 상태에 문제를 알린다")
        void refresh_newFileInvalid_reportsProblem() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);
            ranges.refresh();
            createFile("203.0.113.0/24\n대역이 아닌 줄\n", Instant.parse("2026-12-02T03:00:00Z"));

            // When
            ranges.refresh();

            // Then
            assertThat(ranges.status()
                    .problem()).isEqualTo(KrIpListProblem.INVALID);
        }

        @Test
        @DisplayName("읽은 뒤 파일이 사라져도 앞서 읽은 목록을 계속 쓴다")
        void refresh_fileDeletedAfterLoad_keepsPreviousList() throws IOException {
            // Given
            Path file = createFile(LIST);
            KrIpRanges ranges = new KrIpRanges(file, clock);
            ranges.refresh();
            Files.delete(file);

            // When
            ranges.refresh();

            // Then
            assertThat(ranges.available()).isTrue();
        }
    }

    @Nested
    @DisplayName("available 테스트")
    class AvailableTest {

        @Test
        @DisplayName("파일 경로를 설정하지 않았으면 목록이 없는 것으로 본다")
        void available_notConfigured_false() {
            // Given
            KrIpRanges ranges = new KrIpRanges(null, clock);

            // When
            boolean available = ranges.available();

            // Then
            assertThat(available).isFalse();
        }

        @Test
        @DisplayName("파일이 없으면 목록이 없는 것으로 본다")
        void available_fileMissing_false() {
            // Given
            KrIpRanges ranges = new KrIpRanges(temp.resolve("kr-ip-ranges"), clock);

            // When
            boolean available = ranges.available();

            // Then
            assertThat(available).isFalse();
        }

        @Test
        @DisplayName("파일에 설명 줄만 있으면 목록이 없는 것으로 본다")
        void available_fileWithoutRanges_false() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile("# 국내(KR) IP 대역\n"), clock);

            // When
            boolean available = ranges.available();

            // Then
            assertThat(available).isFalse();
        }

        @Test
        @DisplayName("없던 파일이 생기면 확인 간격 뒤에 목록이 생긴다(서버의 첫 갱신)")
        void available_fileAppearsLater_true() {
            // Given
            KrIpRanges ranges = new KrIpRanges(temp.resolve("kr-ip-ranges"), clock);
            ranges.available();
            createFile(LIST);
            clock.advance(Duration.ofSeconds(KrIpRanges.CHECK_SECONDS + 1));

            // When
            boolean available = ranges.available();

            // Then
            assertThat(available).isTrue();
        }
    }

    @Nested
    @DisplayName("status 테스트")
    class StatusTest {

        @Test
        @DisplayName("겹치는 대역을 합친 뒤의 IPv4 대역 수를 알려 준다")
        void status_overlappingRanges_countsMerged() {
            // Given: 192.0.2.64/26은 192.0.2.0/25 안에 든다
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);

            // When
            KrIpListStatus status = ranges.status();

            // Then
            assertThat(status.ipv4Ranges()).isEqualTo(2);
        }

        @Test
        @DisplayName("IPv6 대역 수를 알려 준다")
        void status_loaded_countsIpv6() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST), clock);

            // When
            KrIpListStatus status = ranges.status();

            // Then
            assertThat(status.ipv6Ranges()).isEqualTo(1);
        }

        @Test
        @DisplayName("목록 파일의 수정 시각을 알려 준다")
        void status_loaded_reportsFileModifiedAt() {
            // Given
            KrIpRanges ranges = new KrIpRanges(createFile(LIST, Instant.parse("2026-11-25T03:00:00Z")), clock);

            // When
            KrIpListStatus status = ranges.status();

            // Then
            assertThat(status.fileModifiedAt()).isEqualTo(Instant.parse("2026-11-25T03:00:00Z"));
        }

        @Test
        @DisplayName("파일이 없으면 이유를 알려 준다")
        void status_fileMissing_reportsMissing() {
            // Given
            KrIpRanges ranges = new KrIpRanges(temp.resolve("kr-ip-ranges"), clock);

            // When
            KrIpListStatus status = ranges.status();

            // Then
            assertThat(status.problem()).isEqualTo(KrIpListProblem.MISSING);
        }
    }
}

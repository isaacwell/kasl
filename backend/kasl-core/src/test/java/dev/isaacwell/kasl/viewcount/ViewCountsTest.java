package dev.isaacwell.kasl.viewcount;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * 조회수: 중복 방지(방문자 단위는 IPv4 주소·IPv6 /64, 날마다 바뀌는 비밀 값. User-Agent는 넣지 않는다), 봇 제외, 1분 일괄 반영, DB에 IP를 남기지 않는 것.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ViewCountsTest {

    private static final String BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/141.0";

    private static final Owner POST = Owner.of("test-article", 7);

    @Autowired
    private ViewCounts viewCounts;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        // 앞 테스트가 메모리에 모아 둔 조회를 비운다(값은 아래에서 지워진다).
        viewCounts.flush();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        // 날짜를 바꿔 "이미 센 방문자"의 기억을 비운다.
        clock.reset();
        clock.advance(Duration.ofDays(400));
        viewCounts.record(Owner.of("test-reset", 1), createRequest("198.51.100.1", BROWSER));
        viewCounts.flush();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private static MockHttpServletRequest createRequest(String ip, @Nullable String userAgent) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/public/test/articles/7");
        request.setRemoteAddr(ip);
        if (userAgent != null) {
            request.addHeader("User-Agent", userAgent);
        }
        return request;
    }

    private static long storedCount(Owner owner) {
        return TestArticles.db()
                .sql("SELECT coalesce(sum(count), 0) FROM kasl.view_count WHERE owner_type = :type AND owner_id = :id")
                .param("type", owner.type())
                .param("id", owner.id())
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("record 테스트")
    class RecordTest {

        @Test
        @DisplayName("브라우저의 조회는 한 번으로 센다")
        void record_browserVisit_isCounted() {
            // Given
            MockHttpServletRequest request = createRequest("203.0.113.10", BROWSER);

            // When
            viewCounts.record(POST, request);

            // Then
            assertThat(viewCounts.get(POST)).isEqualTo(1);
        }

        @Test
        @DisplayName("같은 방문자가 같은 글을 같은 날 다시 봐도 한 번이다")
        void record_sameVisitorSameDay_isCountedOnce() {
            // Given
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));

            // When
            boolean counted = viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));

            // Then
            assertThat(List.of(counted, viewCounts.get(POST) == 1)).containsExactly(false, true);
        }

        @Test
        @DisplayName("같은 IP에서 User-Agent만 바꿔 다시 봐도 한 번이다(값을 바꿔 조회수를 올릴 수 없다)")
        void record_sameIpOtherUserAgent_isCountedOnce() {
            // Given
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));

            // When
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER + " Edition/2"));

            // Then
            assertThat(viewCounts.get(POST)).isEqualTo(1);
        }

        @Test
        @DisplayName("같은 IPv6 /64 대역의 다른 주소는 한 방문자로 센다")
        void record_sameIpv6Prefix_isCountedOnce() {
            // Given
            viewCounts.record(POST, createRequest("2001:db8:1:2::10", BROWSER));

            // When
            viewCounts.record(POST, createRequest("2001:db8:1:2:aaaa:bbbb:cccc:dddd", BROWSER));

            // Then
            assertThat(viewCounts.get(POST)).isEqualTo(1);
        }

        @Test
        @DisplayName("IP가 다른 방문자는 따로 센다")
        void record_differentIp_isCountedSeparately() {
            // Given
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));

            // When
            viewCounts.record(POST, createRequest("203.0.113.11", BROWSER));

            // Then
            assertThat(viewCounts.get(POST)).isEqualTo(2);
        }

        @Test
        @DisplayName("같은 방문자라도 다른 글은 따로 센다")
        void record_sameVisitorOtherPost_isCountedSeparately() {
            // Given
            Owner other = Owner.of("test-article", 8);
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));

            // When
            viewCounts.record(other, createRequest("203.0.113.10", BROWSER));

            // Then
            assertThat(viewCounts.get(other)).isEqualTo(1);
        }

        @Test
        @DisplayName("날짜가 바뀌면 같은 방문자를 다시 센다")
        void record_sameVisitorNextDay_isCountedAgain() {
            // Given
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));
            clock.advance(Duration.ofDays(1));

            // When
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));

            // Then
            assertThat(viewCounts.get(POST)).isEqualTo(2);
        }

        @ParameterizedTest
        @ValueSource(strings = {"Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)",
                "Mozilla/5.0 (compatible; Yeti/1.1; +https://naver.me/spd)", "facebookexternalhit/1.1",
                "GPTBot/1.2", "curl/8.9.1"})
        @DisplayName("알려진 봇의 조회는 세지 않는다")
        void record_knownBot_isNotCounted(String userAgent) {
            // Given
            MockHttpServletRequest request = createRequest("203.0.113.10", userAgent);

            // When
            viewCounts.record(POST, request);

            // Then
            assertThat(viewCounts.get(POST)).isZero();
        }

        @Test
        @DisplayName("User-Agent가 없는 요청은 세지 않는다")
        void record_withoutUserAgent_isNotCounted() {
            // Given
            MockHttpServletRequest request = createRequest("203.0.113.10", null);

            // When
            viewCounts.record(POST, request);

            // Then
            assertThat(viewCounts.get(POST)).isZero();
        }

        @Test
        @DisplayName("웹 요청 밖에서 부르면 아무것도 세지 않는다")
        void record_outsideWebRequest_isNotCounted() {
            // Given
            Owner owner = POST;

            // When
            boolean counted = viewCounts.record(owner);

            // Then
            assertThat(counted).isFalse();
        }
    }

    @Nested
    @DisplayName("flush 테스트")
    class FlushTest {

        @Test
        @DisplayName("반영하기 전에는 DB에 쓰지 않는다")
        void flush_beforeFlush_nothingIsStored() {
            // Given
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));

            // When
            long stored = storedCount(POST);

            // Then
            assertThat(stored).isZero();
        }

        @Test
        @DisplayName("모은 조회를 DB의 값에 더한다")
        void flush_pendingViews_areAddedToStoredCount() {
            // Given
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));
            viewCounts.flush();
            viewCounts.record(POST, createRequest("203.0.113.11", BROWSER));
            viewCounts.record(POST, createRequest("203.0.113.12", BROWSER));

            // When
            viewCounts.flush();

            // Then
            assertThat(storedCount(POST)).isEqualTo(3);
        }

        @Test
        @DisplayName("반영한 뒤에도 조회수는 같은 값이다(두 번 더해지지 않는다)")
        void flush_afterFlush_countIsNotDoubled() {
            // Given
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));

            // When
            viewCounts.flush();

            // Then
            assertThat(viewCounts.get(POST)).isEqualTo(1);
        }

        @Test
        @DisplayName("조회수 테이블에는 IP나 User-Agent가 남지 않는다")
        void flush_storedRow_hasNoVisitorData() {
            // Given
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));
            viewCounts.flush();

            // When
            String row = TestArticles.db()
                    .sql("SELECT row_to_json(v)::text FROM kasl.view_count v")
                    .query(String.class)
                    .single();

            // Then
            assertThat(row).doesNotContain("203.0.113.10", "Mozilla")
                    .contains("\"count\":1");
        }
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("여러 글의 조회수를 한 번에 주고 조회되지 않은 글은 0이다")
        void get_manyPosts_returnsCountsWithZeros() {
            // Given
            viewCounts.record(Owner.of("test-article", 1), createRequest("203.0.113.10", BROWSER));
            viewCounts.flush();
            viewCounts.record(Owner.of("test-article", 1), createRequest("203.0.113.11", BROWSER));
            viewCounts.record(Owner.of("test-article", 2), createRequest("203.0.113.10", BROWSER));

            // When
            Map<Long, Long> counts = viewCounts.get("test-article", List.of(1L, 2L, 3L));

            // Then
            assertThat(counts).containsExactly(Map.entry(1L, 2L), Map.entry(2L, 1L), Map.entry(3L, 0L));
        }

        @Test
        @DisplayName("지운 글의 조회수는 0이다")
        void delete_post_removesCount() {
            // Given
            viewCounts.record(POST, createRequest("203.0.113.10", BROWSER));
            viewCounts.flush();

            // When
            viewCounts.delete(POST);

            // Then
            assertThat(viewCounts.get(POST)).isZero();
        }
    }
}

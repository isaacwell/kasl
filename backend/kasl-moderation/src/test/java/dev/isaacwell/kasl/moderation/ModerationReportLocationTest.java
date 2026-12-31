package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.MemoryPosts;
import dev.isaacwell.kasl.moderation.internal.ReportLocations;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletResponse;

/** 다른 도메인에 있는 글의 게시 위치. */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationReportLocationTest.Targets.class}, properties = "kasl.report.location-hosts=shop.example.com,한글.example.com")
class ModerationReportLocationTest extends MeasureTestSupport {

    private static final String AUTHOR = "located-author@example.com";

    @Autowired
    private RemotePosts posts;

    @Autowired
    private Reports reports;

    @Override
    MemoryPosts posts() {
        return posts;
    }

    private long post(String address) {
        long id = posts.create();
        posts.addresses.put(id, URI.create(address));
        posts.noticeTo(id, AUTHOR);
        return id;
    }

    private static @Nullable String location() {
        return db().sql("SELECT coalesce(max(location), '-') FROM kasl.report")
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("publicAddress 테스트")
    class PublicAddressTest {

        @Test
        @DisplayName("허용한 호스트의 전체 주소를 신고 기록과 게시자에게 보내는 메일에 남긴다. 호스트는 대소문자와 한글을 구분하지 않고 비교한다")
        void report_allowedHost_keepsAddress() {
            // Given
            report(post("https://SHOP.example.com/items/7?color=red"), "SPAM");
            String shop = location();
            long korean = post("https://한글.example.com/글");

            // When
            long id = report(korean, "ILLEGAL_FILMING");

            // Then
            assertThat(shop).isEqualTo("https://shop.example.com/items/7?color=red");
            assertThat(view(id).get("location")
                    .asString()).isEqualTo("https://xn--bj0bj06e.example.com/%EA%B8%80");
            assertThat(sentTo(AUTHOR).getFirst()
                    .text()).contains("https://xn--bj0bj06e.example.com/%EA%B8%80");
        }

        @ParameterizedTest
        @ValueSource(strings = {"https://evil.example.net/items/7", "ftp://shop.example.com/7",
                "https://shop.example.com@evil.example.net/7", "https://user@shop.example.com/7",
                "https://shop.example.com/7#top", "javascript:alert(1)"})
        @DisplayName("받지 않는 주소면 방문자의 신고는 위치 없이 접수하고 점검 알림에 표시한다")
        void report_rejectedAddress_isReceivedWithoutLocation(String address) {
            // Given
            long post = post(address);

            // When
            report(post, "SPAM");

            // Then
            assertThat(location() + " " + reports.locationRejectedCount()).isEqualTo("- 1");
        }

        @Test
        @DisplayName("받지 않는 주소면 관리자의 등록, 직접 조치, 법적 요청은 422로 거절하고 글을 차단하지 않는다")
        void register_rejectedAddress_isUnprocessable() {
            // Given
            long post = post("https://evil.example.net/items/7");

            // When
            MockHttpServletResponse agency = reportAdmin().postJson(REPORTS + "/agency", "{" + target(post)
                    + ",\"requestKind\":\"AGENCY\",\"agencyName\":\"시험상담소\",\"channel\":\"EMAIL\","
                    + "\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");
            MockHttpServletResponse operator = reportAdmin().postJson(REPORTS + "/operator", "{" + target(post)
                    + ",\"reason\":\"SPAM\",\"action\":\"REMOVE\",\"note\":\"광고\"}");
            MockHttpServletResponse legal = reportAdmin().postJson(LEGAL, "{\"basis\":\"KCSC_CORRECTION\","
                    + "\"measure\":\"DELETE_OR_BLOCK\",\"requester\":\"시험심의위원회\",\"opinion\":\"GIVEN\","
                    + "\"notifyReason\":\"시험\",\"notifyAuthor\":true,\"receivedOn\":\"2026-04-06\",\"targets\":[{"
                    + target(post) + "}]}");

            // Then
            assertThat(List.of(agency.getStatus(), operator.getStatus(), legal.getStatus())).containsOnly(422);
            assertThat(posts.blocked(post)).isFalse();
            assertThat(db().sql("SELECT count(*) FROM kasl.report")
                    .query(Long.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("법적 요청의 기록에도 허용한 호스트의 전체 주소를 남긴다")
        void register_allowedHost_keepsAddress() {
            // Given
            long post = post("https://shop.example.com/items/7");

            // When
            correction(post, true);

            // Then
            assertThat(db().sql("SELECT location FROM kasl.legal_request_target")
                    .query(String.class)
                    .single()).isEqualTo("https://shop.example.com/items/7");
        }
    }

    @Nested
    @DisplayName("listed 테스트")
    class ListedTest {

        @ParameterizedTest
        @ValueSource(strings = {"https://shop.example.com", "shop.example.com:8443", "shop.example.com/items", "",
                "a b"})
        @DisplayName("설정에 호스트 이름이 아닌 값이 있으면 시작하지 않는다")
        void listed_notHostName_isRejected(String name) {
            assertThatThrownBy(() -> ReportLocations.listed(List.of(name))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.report.location-hosts");
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Targets {

        @Bean
        RemotePosts remotePosts() {
            return new RemotePosts();
        }
    }

    /** 글마다 다른 도메인에 있는 종류. */
    static class RemotePosts extends MemoryPosts {

        private final Map<Long, URI> addresses = new ConcurrentHashMap<>();

        @Override
        public String type() {
            return "remote-post";
        }

        @Override
        public @Nullable URI publicAddress(long targetId) {
            return addresses.get(targetId);
        }
    }
}

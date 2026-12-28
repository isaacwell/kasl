package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.security.internal.IpRange;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpResolverTest {

    private static final String CADDY = "10.89.0.2";

    private static ClientIpResolver createResolver() {
        return new ClientIpResolver(List.of(IpRange.parse(CADDY), IpRange.parse("fd00:89::2")));
    }

    private static MockHttpServletRequest createRequestFrom(String remoteAddress) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/public/test/ping");
        request.setRemoteAddr(remoteAddress);
        return request;
    }

    @Nested
    @DisplayName("fromTrustedProxy 테스트")
    class FromTrustedProxyTest {

        @Test
        @DisplayName("신뢰 프록시 주소에서 온 연결이면 참이다")
        void fromTrustedProxy_caddy_true() {
            // Given
            MockHttpServletRequest request = createRequestFrom(CADDY);

            // When
            boolean trusted = createResolver().fromTrustedProxy(request);

            // Then
            assertThat(trusted).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"10.89.0.1", "127.0.0.1", "203.0.113.7", "not-an-address"})
        @DisplayName("그 밖의 출발지는 헤더와 관계없이 거짓이다")
        void fromTrustedProxy_otherSources_false(String remote) {
            // Given
            MockHttpServletRequest request = createRequestFrom(remote);
            request.addHeader("CF-Connecting-IP", CADDY);

            // When
            boolean trusted = createResolver().fromTrustedProxy(request);

            // Then
            assertThat(trusted).isFalse();
        }
    }

    @Nested
    @DisplayName("resolve 테스트")
    class ResolveTest {

        @Test
        @DisplayName("신뢰하는 프록시(Caddy) 주소에서 온 CF-Connecting-IP는 방문자 IP로 쓴다")
        void resolve_headerFromTrustedProxy_usesHeader() {
            // Given
            MockHttpServletRequest request = createRequestFrom(CADDY);
            request.addHeader("CF-Connecting-IP", "203.0.113.7");

            // When
            ClientAddress address = createResolver().resolve(request);

            // Then
            assertThat(address.ip()).isEqualTo("203.0.113.7");
        }

        @Test
        @DisplayName("신뢰하는 프록시가 아닌 곳에서 온 CF-Connecting-IP는 무시하고 원격 주소를 쓴다")
        void resolve_headerFromUntrustedSource_ignoresHeader() {
            // Given: cloudflared가 앱에 직접 닿았거나 같은 네트워크의 다른 컨테이너가 헤더를 지어 넣은 경우
            MockHttpServletRequest request = createRequestFrom("10.89.0.99");
            request.addHeader("CF-Connecting-IP", "203.0.113.7");

            // When
            ClientAddress address = createResolver().resolve(request);

            // Then
            assertThat(address.ip()).isEqualTo("10.89.0.99");
        }

        @Test
        @DisplayName("신뢰하는 프록시 설정이 없으면 어떤 헤더도 믿지 않는다")
        void resolve_noTrustedProxies_ignoresHeader() {
            // Given
            MockHttpServletRequest request = createRequestFrom(CADDY);
            request.addHeader("CF-Connecting-IP", "203.0.113.7");

            // When
            ClientAddress address = new ClientIpResolver(List.of()).resolve(request);

            // Then
            assertThat(address.ip()).isEqualTo(CADDY);
        }

        @ParameterizedTest
        @ValueSource(strings = {"not-an-ip", "203.0.113.7, 198.51.100.1", "999.1.1.1", "203.0.113", "1", "",
                "example.com",
                "203.0.113.7:443", "fe80::1%eth0"})
        @DisplayName("헤더 값이 IP 주소 하나가 아니면 버리고 원격 주소를 쓴다")
        void resolve_malformedHeader_fallsBackToRemoteAddress(String value) {
            // Given
            MockHttpServletRequest request = createRequestFrom(CADDY);
            request.addHeader("CF-Connecting-IP", value);

            // When
            ClientAddress address = createResolver().resolve(request);

            // Then
            assertThat(address.ip()).isEqualTo(CADDY);
        }

        @Test
        @DisplayName("같은 헤더가 두 번 오면 어느 것이 프록시의 값인지 알 수 없으므로 버린다")
        void resolve_duplicatedHeader_fallsBackToRemoteAddress() {
            // Given
            MockHttpServletRequest request = createRequestFrom(CADDY);
            request.addHeader("CF-Connecting-IP", "203.0.113.7");
            request.addHeader("CF-Connecting-IP", "198.51.100.1");

            // When
            ClientAddress address = createResolver().resolve(request);

            // Then
            assertThat(address.ip()).isEqualTo(CADDY);
        }

        @Test
        @DisplayName("IPv6 방문자 주소와 IPv6 프록시 주소도 다룬다")
        void resolve_ipv6_usesHeader() {
            // Given
            MockHttpServletRequest request = createRequestFrom("fd00:89::2");
            request.addHeader("CF-Connecting-IP", "2001:db8:1:2::1");

            // When
            ClientAddress address = createResolver().resolve(request);

            // Then
            assertThat(address.rateLimitKey()).isEqualTo("2001:db8:1:2::/64");
        }

        @Test
        @DisplayName("신뢰하는 프록시에서 와도 설정하지 않은 다른 IP 헤더는 보지 않고 CF-Connecting-IP를 쓴다")
        void resolve_claimedOperatorHeader_ignored() {
            // Given
            MockHttpServletRequest request = createRequestFrom(CADDY);
            request.addHeader("X-Kasl-Operator-Ip", "10.200.0.5");
            request.addHeader("CF-Connecting-IP", "203.0.113.7");

            // When
            ClientAddress address = createResolver().resolve(request);

            // Then
            assertThat(address.ip()).isEqualTo("203.0.113.7");
        }

        @Test
        @DisplayName("설정한 방문자 IP 헤더(kasl.proxy.client-ip-header)를 쓰고 기본 헤더는 보지 않는다")
        void resolve_customHeader_usesConfiguredHeaderOnly() {
            // Given: 앞단이 X-Real-IP로 넘기는 환경에서 방문자가 CF-Connecting-IP를 지어 넣은 경우
            MockHttpServletRequest request = createRequestFrom(CADDY);
            request.addHeader("X-Real-IP", "198.51.100.1");
            request.addHeader("CF-Connecting-IP", "203.0.113.7");
            ClientIpResolver resolver = new ClientIpResolver(List.of(IpRange.parse(CADDY)), "X-Real-IP");

            // When
            ClientAddress address = resolver.resolve(request);

            // Then
            assertThat(address.ip()).isEqualTo("198.51.100.1");
        }

        @Test
        @DisplayName("설정한 헤더도 신뢰 프록시가 아닌 곳에서 오면 무시한다")
        void resolve_customHeaderFromUntrustedSource_ignoresHeader() {
            // Given
            MockHttpServletRequest request = createRequestFrom("10.89.0.99");
            request.addHeader("X-Real-IP", "198.51.100.1");
            ClientIpResolver resolver = new ClientIpResolver(List.of(IpRange.parse(CADDY)), "X-Real-IP");

            // When
            ClientAddress address = resolver.resolve(request);

            // Then
            assertThat(address.ip()).isEqualTo("10.89.0.99");
        }

        @Test
        @DisplayName("같은 요청에서는 한 번만 판정하고 같은 결과를 돌려준다")
        void resolve_calledTwice_returnsCachedResult() {
            // Given
            MockHttpServletRequest request = createRequestFrom(CADDY);
            request.addHeader("CF-Connecting-IP", "203.0.113.7");
            ClientIpResolver resolver = createResolver();
            ClientAddress first = resolver.resolve(request);

            // When
            ClientAddress second = resolver.resolve(request);

            // Then
            assertThat(second).isSameAs(first);
        }
    }

    @Nested
    @DisplayName("IpRange 테스트")
    class IpRangeTest {

        @Test
        @DisplayName("대역은 그 안의 주소를 품고 밖의 주소는 품지 않는다")
        void contains_cidr_matchesOnlyInside() {
            // Given
            IpRange range = IpRange.parse("10.89.0.0/24");

            // When
            List<Boolean> results = List.of(range.contains(IpRange.parseAddress("10.89.0.200")
                    .orElseThrow()),
                    range.contains(IpRange.parseAddress("10.89.1.1")
                            .orElseThrow()));

            // Then
            assertThat(results).containsExactly(true, false);
        }

        @Test
        @DisplayName("IPv4를 감싼 IPv6 표기는 IPv4 주소로 읽는다")
        void parseAddress_ipv4MappedIpv6_returnsIpv4() {
            // Given
            String text = "::ffff:203.0.113.7";

            // When
            String address = IpRange.parseAddress(text)
                    .orElseThrow()
                    .getHostAddress();

            // Then
            assertThat(address).isEqualTo("203.0.113.7");
        }

        @Test
        @DisplayName("IPv4의 횟수 제한 단위는 주소 그대로다")
        void clientUnit_ipv4_isAddressItself() {
            // Given
            ClientAddress address = new ClientAddress(IpRange.parseAddress("203.0.113.7")
                    .orElseThrow());

            // When
            String key = address.rateLimitKey();

            // Then
            assertThat(key).isEqualTo("203.0.113.7");
        }
    }
}

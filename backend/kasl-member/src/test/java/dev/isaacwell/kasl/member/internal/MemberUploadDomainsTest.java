package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 회원 업로드의 media 도메인 검사: 등록 도메인(공개 접미사 목록 기준 eTLD+1)이 본 사이트와 달라야 한다.
 */
class MemberUploadDomainsTest {

    @Nested
    @DisplayName("registrableDomain 테스트")
    class RegistrableDomainTest {

        @Test
        @DisplayName("하위 도메인을 떼고 등록 도메인을 돌려준다")
        void registrableDomain_subdomain_returnsRegistrableDomain() {
            // Given
            URI url = URI.create("https://www.example.org/path");

            // When
            String domain = MemberUploadDomains.registrableDomain(url);

            // Then
            assertThat(domain).isEqualTo("example.org");
        }

        @Test
        @DisplayName("or.kr처럼 두 토막인 공개 접미사 아래에서는 세 토막이 등록 도메인이다")
        void registrableDomain_twoLabelPublicSuffix_returnsThreeLabels() {
            // Given
            URI url = URI.create("https://media.example.or.kr");

            // When
            String domain = MemberUploadDomains.registrableDomain(url);

            // Then
            assertThat(domain).isEqualTo("example.or.kr");
        }

        @Test
        @DisplayName("localhost와 IP 주소는 등록 도메인을 구할 수 없다")
        void registrableDomain_localhostOrIp_returnsNull() {
            // Given
            URI[] urls = {URI.create("http://localhost:8080"), URI.create("http://127.0.0.1:8080")};

            // When & Then
            assertThat(urls).allSatisfy(url -> assertThat(MemberUploadDomains.registrableDomain(url)).isNull());
        }
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("media 도메인이 본 사이트의 하위 도메인이면(등록 도메인이 같으면) 시작을 거부한다")
        void verify_mediaIsSubdomainOfSite_throws() {
            // Given
            URI site = URI.create("https://www.example.org");
            URI media = URI.create("https://media.example.org");

            // When & Then
            assertThatThrownBy(() -> MemberUploadDomains.verify(site, media, true)).isInstanceOf(
                    IllegalStateException.class)
                    .hasMessageContaining("example.org");
        }

        @Test
        @DisplayName("media 도메인의 등록 도메인이 다르면 통과한다")
        void verify_differentRegistrableDomains_passes() {
            // Given
            URI site = URI.create("https://www.example.org");
            URI media = URI.create("https://files.example-media.org");

            // When & Then
            assertThatCode(() -> MemberUploadDomains.verify(site, media, true)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("같은 공개 접미사(or.kr) 아래의 서로 다른 이름은 다른 등록 도메인으로 본다")
        void verify_sameMultiLabelSuffixDifferentNames_passes() {
            // Given
            URI site = URI.create("https://www.example.or.kr");
            URI media = URI.create("https://example-media.or.kr");

            // When & Then
            assertThatCode(() -> MemberUploadDomains.verify(site, media, true)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("운영 환경에서 media 주소가 없으면 시작을 거부한다")
        void verify_productionWithoutMediaUrl_throws() {
            // Given
            URI site = URI.create("https://www.example.org");

            // When & Then
            assertThatThrownBy(() -> MemberUploadDomains.verify(site, null, true)).isInstanceOf(
                    IllegalStateException.class)
                    .hasMessageContaining("kasl.media.base-url");
        }

        @Test
        @DisplayName("개발 환경의 localhost 주소는 판정하지 않고 통과한다")
        void verify_developmentLocalhost_passes() {
            // Given
            URI site = URI.create("http://localhost:8080");
            URI media = URI.create("http://localhost:8081");

            // When & Then
            assertThatCode(() -> MemberUploadDomains.verify(site, media, false)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("개발 환경이어도 실제 도메인 둘의 등록 도메인이 같으면 거부한다")
        void verify_developmentWithSameRealDomains_throws() {
            // Given
            URI site = URI.create("https://dev.example.org");
            URI media = URI.create("https://media.example.org");

            // When & Then
            assertThatThrownBy(() -> MemberUploadDomains.verify(site, media, false)).isInstanceOf(
                    IllegalStateException.class);
        }
    }
}

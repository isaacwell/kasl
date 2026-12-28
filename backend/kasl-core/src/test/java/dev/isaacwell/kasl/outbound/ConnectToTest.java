package dev.isaacwell.kasl.outbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.outbound.internal.ConnectTo;
import dev.isaacwell.kasl.outbound.internal.ConnectToSocketFactory;
import dev.isaacwell.kasl.outbound.internal.OutboundProperties;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 연결할 주소를 바꾸는 규칙의 형식과 맞추기.
 */
class ConnectToTest {

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("curl의 --connect-to 형식을 읽고 원래 호스트는 소문자로 둔다")
        void parse_curlForm_readsFourParts() {
            // When
            ConnectTo rule = ConnectTo.parse("Email-SMTP.ap-northeast-2.amazonaws.com:587:10.90.6.10:587");

            // Then
            assertThat(rule)
                    .isEqualTo(new ConnectTo("email-smtp.ap-northeast-2.amazonaws.com", 587, "10.90.6.10", 587));
        }

        @ParameterizedTest
        @DisplayName("넷이 아닌 형식, 범위 밖 포트, IPv6 주소는 받지 않는다")
        @ValueSource(strings = {"", "smtp.example.org", "smtp.example.org:587", "smtp.example.org:587:10.90.6.10",
                "smtp.example.org:0:10.90.6.10:587", "smtp.example.org:587:10.90.6.10:70000",
                "[::1]:587:10.90.6.10:587", "smtp.example.org:587:10.90.6.10:587:1"})
        void parse_wrongForm_throws(String value) {
            // When, Then
            assertThatThrownBy(() -> ConnectTo.parse(value)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("matches 테스트")
    class MatchesTest {

        @Test
        @DisplayName("호스트는 대소문자를 가리지 않고 포트까지 같아야 맞는다")
        void matches_hostAndPort_caseInsensitive() {
            // Given
            ConnectTo rule = ConnectTo.parse("smtp.example.org:587:10.90.6.10:587");

            // When, Then
            assertThat(List.of(rule.matches("SMTP.example.org", 587), rule.matches("smtp.example.org", 465),
                    rule.matches("other.example.org", 587))).containsExactly(true, false, false);
        }
    }

    @Nested
    @DisplayName("OutboundProperties 테스트")
    class OutboundPropertiesTest {

        @Test
        @DisplayName("틀린 형식의 설정이면 만들어지지 않는다(앱이 시작하지 않는다)")
        void new_wrongForm_throws() {
            // When, Then
            assertThatThrownBy(() -> new OutboundProperties(List.of("smtp.example.org:587")))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("규칙이 없으면 소켓 팩토리를 만들지 않는다")
        void socketFactory_empty_isNull() {
            // When
            ConnectToSocketFactory factory = new OutboundProperties(List.of()).socketFactory();

            // Then
            assertThat(factory).isNull();
        }

        @Test
        @DisplayName("PostgreSQL 주소에는 드라이버의 socketFactory와 규칙들을 넘긴다")
        void postgresConnectionProperties_postgresUrl_hasFactory() {
            // Given
            OutboundProperties properties = new OutboundProperties(
                    List.of("db.example.org:6543:10.90.6.10:6543", "smtp.example.org:587:10.90.6.10:587"));

            // When
            Map<String, String> connection = properties
                    .postgresConnectionProperties("jdbc:postgresql://db.example.org:6543/site");

            // Then
            assertThat(connection).containsExactlyInAnyOrderEntriesOf(Map.of("socketFactory",
                    ConnectToSocketFactory.class.getName(), "socketFactoryArg",
                    "db.example.org:6543:10.90.6.10:6543,smtp.example.org:587:10.90.6.10:587"));
        }

        @Test
        @DisplayName("PostgreSQL이 아닌 주소에는 아무것도 넣지 않는다")
        void postgresConnectionProperties_otherUrl_isEmpty() {
            // Given
            OutboundProperties properties = new OutboundProperties(List.of("db.example.org:6543:10.90.6.10:6543"));

            // When
            Map<String, String> connection = properties.postgresConnectionProperties("jdbc:h2:mem:x");

            // Then
            assertThat(connection).isEmpty();
        }
    }

    @Nested
    @DisplayName("ConnectToSocketFactory.resolve 테스트")
    class ResolveTest {

        @Test
        @DisplayName("규칙에 맞는 원래 주소는 연결할 주소로 바꾼다(이름이 풀리지 않아도)")
        void resolve_matching_redirects() {
            // Given
            ConnectToSocketFactory factory = new ConnectToSocketFactory(
                    " db.example.org:6543:10.90.6.10:6543 , smtp.example.org:587:10.90.6.10:587 ");

            // When
            InetSocketAddress target = factory.resolve(InetSocketAddress.createUnresolved("DB.example.org", 6543));

            // Then
            assertThat(target).isEqualTo(new InetSocketAddress("10.90.6.10", 6543));
        }

        @Test
        @DisplayName("규칙에 맞지 않는 주소는 그대로 둔다")
        void resolve_notMatching_keepsOriginal() {
            // Given
            ConnectToSocketFactory factory = new ConnectToSocketFactory("db.example.org:6543:10.90.6.10:6543");
            InetSocketAddress original = InetSocketAddress.createUnresolved("db.example.org", 5432);

            // When
            InetSocketAddress target = factory.resolve(original);

            // Then
            assertThat(target).isSameAs(original);
        }
    }
}

package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.member.MemberConsentItem;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * 선택 동의 항목의 등록 검사: 틀린 등록은 까닭을 알리고 앱이 시작하지 않는다.
 */
class MemberConsentsTest {

    private static MemberConsents createConsents(String... keys) {
        List<MemberConsentItem> items = List.of(keys)
                .stream()
                .map(key -> new MemberConsentItem(key, "test.name", "test.label", "test.data", "1"))
                .toList();
        return new MemberConsents(JdbcClient.create(new DriverManagerDataSource()), items, new StaticMessageSource(),
                Clock.systemUTC());
    }

    @Nested
    @DisplayName("생성자 테스트")
    class ConstructorTest {

        @ParameterizedTest
        @ValueSource(strings = {"sensitive-membership", "provision-3"})
        @DisplayName("회원 모듈이 사용하는 이름으로 등록하면 겹친 등록이 아니라 쓸 수 없는 이름이라고 알린다")
        void constructor_reservedKey_tellsReserved(String key) {
            // When & Then
            assertThatThrownBy(() -> createConsents(key)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("회원 모듈이 사용하는 이름")
                    .hasMessageContaining(key);
        }

        @Test
        @DisplayName("같은 이름을 두 번 등록하면 실패한다")
        void constructor_duplicateKey_fails() {
            // When & Then
            assertThatThrownBy(() -> createConsents("newsletter", "newsletter")).isInstanceOf(
                    IllegalStateException.class)
                    .hasMessageContaining("두 번 등록됐습니다");
        }
    }

    @Nested
    @DisplayName("policyFacts 테스트")
    class PolicyFactsTest {

        @Test
        @DisplayName("처리하는 개인정보 항목을 적지 않은 동의가 있으면 처리방침에 적을 수 없어 실패한다")
        void policyFacts_withoutDataKey_fails() {
            // Given
            List<MemberConsentItem> items = List.of(new MemberConsentItem("newsletter", "test.name", "test.label",
                    null, "1"));

            // When & Then
            assertThatThrownBy(() -> MemberConsents.policyFacts(items)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("dataKey")
                    .hasMessageContaining("newsletter");
        }
    }
}

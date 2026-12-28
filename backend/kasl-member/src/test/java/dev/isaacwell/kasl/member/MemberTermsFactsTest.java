package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 약관과 처리방침 초안에 적는 회원 모듈의 사실. 사실이 없으면 초안에 기간이나 항목이 빠지므로 실제 앱이 내는 값을 본다.
 */
class MemberTermsFactsTest {

    private static Map<String, String> facts(List<PolicyFactProvider> providers) {
        return providers.stream()
                .flatMap(provider -> provider.facts()
                        .stream())
                .collect(Collectors.toMap(PolicyFact::key, PolicyFact::value));
    }

    @Nested
    @DisplayName("장기 미이용 회원의 파기를 켠 사이트 테스트")
    @KaslIntegrationTest(classes = MemberTestApplication.class)
    class EnabledTest {

        @Autowired
        private List<PolicyFactProvider> providers;

        @Test
        @DisplayName("파기하기 전에 미리 알리는 기간과 해지 전에 의견을 받는 날수를 낸다")
        void facts_dormantEnabled_includeNoticePeriod() {
            // When
            Map<String, String> facts = facts(providers);

            // Then
            assertThat(facts).containsEntry("member.dormant-notice", "P30D")
                    .containsEntry("member.termination-opinion-days", "30");
        }

        @Test
        @DisplayName("사이트가 회원 가입에 더한 항목의 이름과 필수·선택을 내고, 민감정보는 따로 낸다")
        void facts_extensionRegistered_includeItems() {
            // When
            Map<String, String> facts = facts(providers);

            // Then
            assertThat(facts).containsEntry("member.extension.items", "site.member.profile.department:optional")
                    .containsEntry("member.extension.sensitive-items", "site.member.profile.position");
        }

        @Test
        @DisplayName("사이트가 따로 받는 선택 동의는 이름과 처리하는 항목을 내고, 모듈이 만드는 민감정보 동의는 넣지 않는다")
        void facts_consentRegistered_includeNameAndData() {
            // When
            Map<String, String> facts = facts(providers);

            // Then
            assertThat(facts).containsEntry("member.consent.items",
                    "site.member.consent.birthday.name:site.member.consent.birthday.data");
        }
    }

    @Nested
    @DisplayName("장기 미이용 회원의 파기를 끈 사이트 테스트")
    @KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.member.dormant.enabled=false")
    class DisabledTest {

        @Autowired
        private List<PolicyFactProvider> providers;

        @Test
        @DisplayName("미리 알리는 기간을 내지 않는다")
        void facts_dormantDisabled_omitNoticePeriod() {
            // When
            Map<String, String> facts = facts(providers);

            // Then
            assertThat(facts).containsEntry("member.dormant-purge", "off")
                    .doesNotContainKey("member.dormant-notice");
        }
    }
}

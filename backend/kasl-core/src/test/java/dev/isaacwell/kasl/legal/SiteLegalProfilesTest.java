package dev.isaacwell.kasl.legal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.internal.PolicyImports;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * 운영 주체의 법적 성격의 점검 알림: 영리 목적의 운영 주체인데 정보통신서비스 제공자가 아니라고 답한 구성(정보통신망법 제2조 ① 3호와 어긋날 수 있음)과 부가통신사업자인데 그렇게 답한 구성(어긋남)은 막지
 * 않고 늘 알린다.
 */
class SiteLegalProfilesTest {

    private static SiteLegalProfile createProfile(OrganizationType type, CisoDesignation ciso) {
        return new SiteLegalProfile(type, List.of(), SensitiveMembership.NO, TelecomBusiness.NO, DamageGuarantee.BELOW,
                ciso, PreventiveMeasureOperator.NO, SiteSales.NONE);
    }

    private static SiteLegalProfile createTelecomProfile(OrganizationType type) {
        return new SiteLegalProfile(type, List.of(), SensitiveMembership.NO, TelecomBusiness.YES, DamageGuarantee.BELOW,
                CisoDesignation.NOT_PROVIDER, PreventiveMeasureOperator.NO, SiteSales.NONE);
    }

    private static List<String> codes(SiteLegalProfiles profiles) {
        return profiles.reviewAlerts()
                .stream()
                .map(alert -> alert.type()
                        .code() + ":" + alert.reason())
                .toList();
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        @Test
        @DisplayName("영리 목적의 운영 주체가 정보통신서비스 제공자가 아니라고 답하면 점검 알림을 늘 띄운다")
        void reviewAlerts_commercialNotProvider_hasMismatchAlert() {
            // Given
            SiteLegalProfiles profiles = new SiteLegalProfiles(createProfile(OrganizationType.COMMERCIAL,
                    CisoDesignation.NOT_PROVIDER));

            // When
            List<String> codes = codes(profiles);

            // Then
            assertThat(codes).containsExactly("commercial-ciso-not-provider:open");
        }

        @ParameterizedTest
        @EnumSource(OrganizationType.class)
        @DisplayName("부가통신사업자가 정보통신서비스 제공자가 아니라고 답하면 영리·비영리 모두 두 답을 다시 보라는 알림 하나만 띄운다")
        void reviewAlerts_telecomNotProvider_hasTelecomAlertOnly(OrganizationType type) {
            // Given
            SiteLegalProfiles profiles = new SiteLegalProfiles(createTelecomProfile(type));

            // When
            List<String> codes = codes(profiles);

            // Then
            assertThat(codes).containsExactly("telecom-ciso-not-provider:open");
        }

        @Test
        @DisplayName("영리 목적의 운영 주체가 지정만(신고 면제)으로 답하면 점검 알림이 없다")
        void reviewAlerts_commercialDesignate_hasNoAlert() {
            // Given
            SiteLegalProfiles profiles = new SiteLegalProfiles(createProfile(OrganizationType.COMMERCIAL,
                    CisoDesignation.DESIGNATE));

            // When
            List<String> codes = codes(profiles);

            // Then
            assertThat(codes).isEmpty();
        }

        @Test
        @DisplayName("비영리 단체는 정보통신서비스 제공자가 아니라고 답해도 점검 알림이 없다")
        void reviewAlerts_nonprofitNotProvider_hasNoAlert() {
            // Given
            SiteLegalProfiles profiles = new SiteLegalProfiles(createProfile(OrganizationType.NONPROFIT,
                    CisoDesignation.NOT_PROVIDER));

            // When
            List<String> codes = codes(profiles);

            // Then
            assertThat(codes).isEmpty();
        }
    }

    @Nested
    @DisplayName("policyFacts 테스트")
    class PolicyFactsTest {

        private static String cisoFact(SiteLegalProfile profile) {
            return new SiteLegalProfiles(profile).policyFacts()
                    .stream()
                    .filter(fact -> PolicyImports.FACT_CISO.equals(fact.key()))
                    .map(PolicyFact::value)
                    .collect(Collectors.joining());
        }

        @Test
        @DisplayName("내부 관리계획의 침해사고 신고에 채우는 사실: 제공자가 아니라는 답이 다른 답과 어긋나면 화면의 안내와 같게 제공자다")
        void policyFacts_ciso_followsProviderJudgment() {
            // Given
            List<SiteLegalProfile> profiles = List.of(createTelecomProfile(OrganizationType.NONPROFIT),
                    createProfile(OrganizationType.COMMERCIAL, CisoDesignation.NOT_PROVIDER),
                    createProfile(OrganizationType.NONPROFIT, CisoDesignation.NOT_PROVIDER),
                    createProfile(OrganizationType.NONPROFIT, CisoDesignation.DESIGNATE));

            // When
            List<String> facts = profiles.stream()
                    .map(PolicyFactsTest::cisoFact)
                    .toList();

            // Then
            assertThat(facts).containsExactly("provider", "provider", "not-provider", "designate");
        }
    }
}

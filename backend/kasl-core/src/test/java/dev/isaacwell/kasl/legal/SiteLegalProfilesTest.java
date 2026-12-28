package dev.isaacwell.kasl.legal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 기관의 법적 성격의 점검 알림: 영리 기관인데 정보통신서비스 제공자가 아니라고 답한 구성(정보통신망법 제2조 ① 3호와 어긋날 수 있음)은 막지 않고 늘 알린다.
 */
class SiteLegalProfilesTest {

    private static SiteLegalProfile createProfile(OrganizationType type, CisoDesignation ciso) {
        return new SiteLegalProfile(type, List.of(), SensitiveMembership.NO, TelecomBusiness.NO, DamageGuarantee.BELOW,
                ciso, PreventiveMeasureOperator.NO, SiteSales.NONE);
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
        @DisplayName("영리 기관이 정보통신서비스 제공자가 아니라고 답하면 점검 알림을 늘 띄운다")
        void reviewAlerts_commercialNotProvider_hasMismatchAlert() {
            // Given
            SiteLegalProfiles profiles = new SiteLegalProfiles(createProfile(OrganizationType.COMMERCIAL,
                    CisoDesignation.NOT_PROVIDER));

            // When
            List<String> codes = codes(profiles);

            // Then
            assertThat(codes).containsExactly("commercial-ciso-not-provider:open");
        }

        @Test
        @DisplayName("영리 기관이 지정만(신고 면제)으로 답하면 점검 알림이 없다")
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
        @DisplayName("비영리 기관은 정보통신서비스 제공자가 아니라고 답해도 점검 알림이 없다")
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
}

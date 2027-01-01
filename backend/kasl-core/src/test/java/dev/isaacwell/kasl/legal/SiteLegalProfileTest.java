package dev.isaacwell.kasl.legal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 운영 주체의 법적 성격의 판단: 모르는 질문은 엄격한 쪽(질문 4·7은 "아니요"와 같게), 운영 주체의 종류마다 갈리는 의무.
 */
class SiteLegalProfileTest {

    private static SiteLegalProfile createProfile(OrganizationType type, SensitiveMembership sensitive) {
        return new SiteLegalProfile(type, List.of(), sensitive, TelecomBusiness.NO, DamageGuarantee.BELOW,
                CisoDesignation.NOT_PROVIDER, PreventiveMeasureOperator.NO, SiteSales.NONE);
    }

    @Nested
    @DisplayName("organizationType 테스트")
    class OrganizationTypeTest {

        @Test
        @DisplayName("영리 사업자만 영리로 본다")
        void commercial_types_onlyCommercialIsTrue() {
            // Given
            SiteLegalProfile commercial = createProfile(OrganizationType.COMMERCIAL, SensitiveMembership.NO);
            SiteLegalProfile nonprofit = createProfile(OrganizationType.NONPROFIT, SensitiveMembership.NO);

            // When
            List<Boolean> flags = List.of(commercial.commercial(), nonprofit.commercial());

            // Then
            assertThat(flags).containsExactly(true, false);
        }

        @Test
        @DisplayName("설정 파일의 이름은 소문자다")
        void code_values_areLowerCase() {
            // Given
            List<OrganizationType> types = List.of(OrganizationType.values());

            // When
            List<String> codes = types.stream()
                    .map(OrganizationType::code)
                    .toList();

            // Then
            assertThat(codes).containsExactly("nonprofit", "commercial");
        }
    }

    @Nested
    @DisplayName("informationServiceProvider 테스트")
    class InformationServiceProviderTest {

        @ParameterizedTest
        @CsvSource({"COMMERCIAL, NO, REPORT, true,", "COMMERCIAL, YES, DESIGNATE, true,",
                "COMMERCIAL, NO, NOT_PROVIDER, true, COMMERCIAL", "NONPROFIT, YES, NOT_PROVIDER, true, TELECOM",
                "COMMERCIAL, YES, NOT_PROVIDER, true, TELECOM", "NONPROFIT, YES, REPORT, true,",
                "NONPROFIT, YES, DESIGNATE, true,", "NONPROFIT, NO, REPORT, true,", "NONPROFIT, NO, DESIGNATE, true,",
                "NONPROFIT, NO, NOT_PROVIDER, false,"})
        @DisplayName("영리, 부가통신사업자, 최고책임자 지정 가운데 하나라도 그렇다고 답했으면 제공자이고, 제공자가 아니라는 답과 어긋나면 그 이유를 준다")
        void informationServiceProvider_answers_anyMeansProvider(OrganizationType type, TelecomBusiness telecom,
                CisoDesignation ciso, boolean provider, @Nullable ProviderAnswersConflict conflict) {
            // Given
            SiteLegalProfile profile = new SiteLegalProfile(type, List.of(), SensitiveMembership.NO, telecom,
                    DamageGuarantee.BELOW, ciso, PreventiveMeasureOperator.NO, SiteSales.NONE);

            // When
            LegalNotices notices = LegalNotices.of(profile);

            // Then
            assertThat(notices.provider()).isEqualTo(provider);
            assertThat(notices.providerAnswersConflict()).isEqualTo(conflict);
        }
    }

    @Nested
    @DisplayName("commercialWithoutCiso 테스트")
    class CommercialWithoutCisoTest {

        @Test
        @DisplayName("영리 목적의 운영 주체가 정보통신서비스 제공자가 아니라고 답하면 정보통신망법 제2조 ① 3호와 어긋날 수 있다고 본다")
        void commercialWithoutCiso_commercialNotProvider_isTrue() {
            // Given
            SiteLegalProfile profile = createProfile(OrganizationType.COMMERCIAL, SensitiveMembership.NO);

            // When
            boolean mismatch = profile.commercialWithoutCiso();

            // Then
            assertThat(mismatch).isTrue();
        }

        @Test
        @DisplayName("영리 목적의 운영 주체가 지정만(신고 면제)으로 답하면 어긋나지 않는다")
        void commercialWithoutCiso_commercialDesignate_isFalse() {
            // Given
            SiteLegalProfile profile = new SiteLegalProfile(OrganizationType.COMMERCIAL, List.of(),
                    SensitiveMembership.NO, TelecomBusiness.NO, DamageGuarantee.BELOW, CisoDesignation.DESIGNATE,
                    PreventiveMeasureOperator.NO, SiteSales.NONE);

            // When
            boolean mismatch = profile.commercialWithoutCiso();

            // Then
            assertThat(mismatch).isFalse();
        }

        @Test
        @DisplayName("비영리 단체는 정보통신서비스 제공자가 아니라고 답해도 어긋나지 않는다")
        void commercialWithoutCiso_nonprofitNotProvider_isFalse() {
            // Given
            SiteLegalProfile profile = createProfile(OrganizationType.NONPROFIT, SensitiveMembership.NO);

            // When
            boolean mismatch = profile.commercialWithoutCiso();

            // Then
            assertThat(mismatch).isFalse();
        }
    }

    @Nested
    @DisplayName("telecomWithoutCiso 테스트")
    class TelecomWithoutCisoTest {

        @Test
        @DisplayName("부가통신사업자이면서 정보통신서비스 제공자가 아니라는 답만 어긋난다고 본다(영리인지와 관계없다)")
        void telecomWithoutCiso_combinations_onlyYesAndNotProvider() {
            // Given
            List<SiteLegalProfile> profiles = List.of(
                    withTelecom(TelecomBusiness.YES, CisoDesignation.NOT_PROVIDER),
                    withTelecom(TelecomBusiness.YES, CisoDesignation.DESIGNATE),
                    withTelecom(TelecomBusiness.NO, CisoDesignation.NOT_PROVIDER));

            // When
            List<Boolean> mismatches = profiles.stream()
                    .map(SiteLegalProfile::telecomWithoutCiso)
                    .toList();

            // Then
            assertThat(mismatches).containsExactly(true, false, false);
        }

        private static SiteLegalProfile withTelecom(TelecomBusiness telecom, CisoDesignation ciso) {
            return new SiteLegalProfile(OrganizationType.NONPROFIT, List.of(), SensitiveMembership.NO, telecom,
                    DamageGuarantee.BELOW, ciso, PreventiveMeasureOperator.NO, SiteSales.NONE);
        }
    }

    @Nested
    @DisplayName("childProtectionReporter 테스트")
    class ChildProtectionReporterTest {

        @Test
        @DisplayName("아청법 제34조 ②의 기관을 하나라도 고르면 신고의무 기관이고, 목록은 enum의 순서로 정리된다")
        void childProtectionReporter_selected_isTrueAndSorted() {
            // Given
            SiteLegalProfile profile = new SiteLegalProfile(OrganizationType.NONPROFIT, List.of(
                    ChildProtectionFacility.YOUTH_ACTIVITY, ChildProtectionFacility.KINDERGARTEN,
                    ChildProtectionFacility.KINDERGARTEN), SensitiveMembership.NO, TelecomBusiness.NO,
                    DamageGuarantee.BELOW, CisoDesignation.NOT_PROVIDER, PreventiveMeasureOperator.NO, SiteSales.NONE);

            // When
            boolean reporter = profile.childProtectionReporter();

            // Then
            assertThat(List.of(reporter, profile.childProtectionFacilities())).containsExactly(true, List.of(
                    ChildProtectionFacility.KINDERGARTEN, ChildProtectionFacility.YOUTH_ACTIVITY));
        }

        @Test
        @DisplayName("해당 없음(none)이면 신고의무 기관이 아니고 목록이 비어 있다")
        void childProtectionReporter_none_isFalseAndEmpty() {
            // Given
            SiteLegalProfile profile = new SiteLegalProfile(OrganizationType.NONPROFIT,
                    List.of(ChildProtectionFacility.NONE), SensitiveMembership.NO, TelecomBusiness.NO,
                    DamageGuarantee.BELOW, CisoDesignation.NOT_PROVIDER, PreventiveMeasureOperator.NO, SiteSales.NONE);

            // When
            boolean reporter = profile.childProtectionReporter();

            // Then
            assertThat(List.of(reporter, profile.childProtectionFacilities())).containsExactly(false, List.of());
        }
    }

    @Nested
    @DisplayName("damageGuaranteeDuty 테스트")
    class DamageGuaranteeDutyTest {

        @Test
        @DisplayName("손해배상책임 보장은 대상만 안내하고 이행 점검에서 묻는다(면제·기준 미만은 묻지 않는다)")
        void damageGuaranteeDuty_values_onlyRequired() {
            // Given
            List<DamageGuarantee> answers = List.of(DamageGuarantee.values());

            // When
            List<Boolean> duties = answers.stream()
                    .map(DamageGuarantee::duty)
                    .toList();

            // Then
            assertThat(duties).containsExactly(true, false, false);
        }
    }

    @Nested
    @DisplayName("cisoReportDuty 테스트")
    class CisoReportDutyTest {

        @Test
        @DisplayName("정보보호 최고책임자는 지정·신고 대상만 이행 점검에서 묻는다(지정만·제공자 아님은 묻지 않는다)")
        void cisoReportDuty_values_onlyReport() {
            // Given
            List<CisoDesignation> answers = List.of(CisoDesignation.values());

            // When
            List<Boolean> duties = answers.stream()
                    .map(CisoDesignation::reportDuty)
                    .toList();

            // Then
            assertThat(duties).containsExactly(true, false, false);
        }
    }
}

package dev.isaacwell.kasl.legal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * 설정 파일의 운영 주체의 법적 성격: 일곱 질문의 답이 모두 있어야 하고(질문 7은 질문 4가 "아니요"면 없어도 된다), 공공기관·학교는 받지 않으며, 질문 2의 "해당 없음"은
 * {@code [none]}이다.
 */
class LegalPropertiesTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(LegalProperties.class)
    static class LegalPropertiesConfiguration {
    }

    /** 일곱 답이 모두 있는 설정에 {@code changes}를 덮은 것. 값이 빈 글자면 그 키를 뺀다. */
    private static Map<String, String> createAnswers(Map<String, String> changes) {
        Map<String, String> values = new HashMap<>(Map.of("kasl.legal.organization-type", "nonprofit",
                "kasl.legal.child-protection-facilities", "none", "kasl.legal.sensitive-membership", "no",
                "kasl.legal.telecom-business", "no", "kasl.legal.damage-guarantee", "below", "kasl.legal.ciso",
                "designate", "kasl.legal.sales.kinds", "none"));
        values.putAll(changes);
        return values;
    }

    private static String[] createProperties(String... extra) {
        return Stream.concat(createAnswers(Map.of()).entrySet()
                .stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue()), Stream.of(extra))
                .toArray(String[]::new);
    }

    private static SiteLegalProfile bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values)).bindOrCreate("kasl.legal",
                LegalProperties.class)
                .profile();
    }

    @Nested
    @DisplayName("profile 테스트")
    class ProfileTest {

        @Test
        @DisplayName("답을 적지 않으면 앱(스프링 컨텍스트)이 시작하지 않는다")
        void context_withoutOrganizationType_failsToStart() {
            // Given
            ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(
                    LegalPropertiesConfiguration.class);

            // When / Then
            runner.run(context -> assertThat(context).hasFailed()
                    .getFailure()
                    .rootCause()
                    .hasMessageStartingWith(LegalProperties.MISSING_ANSWERS));
        }

        @Test
        @DisplayName("운영 주체의 종류가 공공기관·학교(public)면 지원 대상이 아니라는 근거와 고칠 값을 알리는 오류로 시작하지 않는다")
        void profile_public_failsWithGuidance() {
            for (String value : List.of("public", "PUBLIC")) {
                // Given
                Map<String, String> values = createAnswers(Map.of("kasl.legal.organization-type", value));

                // When / Then
                assertThatThrownBy(() -> bind(values)).isInstanceOf(BindException.class)
                        .rootCause()
                        .hasMessage(LegalProperties.PUBLIC_ORGANIZATION_TYPE)
                        .hasMessageContaining("제27조 ①")
                        .hasMessageContaining("https://www.egovframe.go.kr/")
                        .hasMessageContaining("https://www.krds.go.kr/");
            }
        }

        @Test
        @DisplayName("운영 주체의 종류가 공공기관·학교(public)면 앱(스프링 컨텍스트)이 시작하지 않는다")
        void context_public_failsToStart() {
            // Given
            ApplicationContextRunner runner = new ApplicationContextRunner()
                    .withUserConfiguration(LegalPropertiesConfiguration.class)
                    .withPropertyValues("kasl.legal.organization-type=public");

            // When / Then
            runner.run(context -> assertThat(context).hasFailed()
                    .getFailure()
                    .rootCause()
                    .hasMessage(LegalProperties.PUBLIC_ORGANIZATION_TYPE));
        }

        @Test
        @DisplayName("운영 주체의 종류는 대소문자를 가리지 않고 읽는다")
        void profile_upperCase_binds() {
            // Given
            Map<String, String> values = createAnswers(Map.of("kasl.legal.organization-type", "COMMERCIAL"));

            // When
            SiteLegalProfile profile = bind(values);

            // Then
            assertThat(profile.organizationType()).isEqualTo(OrganizationType.COMMERCIAL);
        }

        @Test
        @DisplayName("답이 하나도 없으면 일곱 질문을 한 번에 모두 알리고 시작하지 않는다")
        void profile_nothing_failsWithAllQuestions() {
            // Given
            Map<String, String> values = Map.of("kasl.legal.records-retention-years", "3");

            // When / Then
            assertThatThrownBy(() -> bind(values)).isInstanceOf(BindException.class)
                    .rootCause()
                    .hasMessageStartingWith(LegalProperties.MISSING_ANSWERS)
                    .hasMessageContainingAll("organization-type(질문 1", "child-protection-facilities(질문 2",
                            "sensitive-membership(질문 3", "telecom-business(질문 4", "damage-guarantee(질문 5",
                            "ciso(질문 6", "preventive-measure-operator(질문 7", "sales.kinds(물건이나 유료 서비스의 판매)");
        }

        @Test
        @DisplayName("답이 빠졌거나 비었으면(빈 목록 포함) 그 질문만 알리고 시작하지 않는다")
        void profile_oneMissing_failsWithThatQuestion() {
            for (String key : List.of("organization-type", "child-protection-facilities", "sensitive-membership",
                    "telecom-business", "damage-guarantee", "ciso")) {
                // Given
                Map<String, String> values = createAnswers(Map.of("kasl.legal." + key, "",
                        "kasl.legal.preventive-measure-operator", "no"));

                // When / Then
                assertThatThrownBy(() -> bind(values)).as(key)
                        .isInstanceOf(BindException.class)
                        .rootCause()
                        .hasMessageStartingWith(LegalProperties.MISSING_ANSWERS + key + "(질문")
                        .hasMessageNotContaining("; ");
            }
        }

        @Test
        @DisplayName("질문 2~7에 unknown을 적으면 다른 잘못된 값과 같이 받지 않는다")
        void profile_unknown_fails() {
            for (String key : List.of("child-protection-facilities", "sensitive-membership", "telecom-business",
                    "damage-guarantee", "ciso", "preventive-measure-operator")) {
                // Given
                Map<String, String> values = createAnswers(Map.of("kasl.legal." + key, "unknown"));

                // When / Then
                assertThatThrownBy(() -> bind(values)).as(key)
                        .isInstanceOf(BindException.class);
            }
        }

        @Test
        @DisplayName("질문 2에 해당 없음(none)과 기관을 함께 적으면 시작하지 않는다")
        void profile_noneWithFacility_fails() {
            // Given
            Map<String, String> values = createAnswers(Map.of("kasl.legal.child-protection-facilities",
                    "none,school"));

            // When / Then
            assertThatThrownBy(() -> bind(values)).isInstanceOf(BindException.class)
                    .rootCause()
                    .hasMessage(LegalProperties.NONE_WITH_FACILITIES);
        }

        @Test
        @DisplayName("운영 주체의 종류에는 모름(unknown)이 없어 받지 않는다")
        void profile_oldValue_fails() {
            // Given
            Map<String, String> values = Map.of("kasl.legal.organization-type", "unknown");

            // When / Then
            assertThatThrownBy(() -> bind(values)).isInstanceOf(BindException.class)
                    .rootCause()
                    .hasMessage(LegalProperties.UNKNOWN_ORGANIZATION_TYPE + "unknown");
        }

        @Test
        @DisplayName("질문 2를 none으로 적으면 해당 없음이고, 따옴표 친 yes·no와 질문 5·6의 소문자 이름(not-provider)을 읽는다")
        void profile_answered_bindsValues() {
            // Given
            Map<String, String> values = Map.of("kasl.legal.organization-type", "nonprofit",
                    "kasl.legal.child-protection-facilities", "none", "kasl.legal.sensitive-membership", "yes",
                    "kasl.legal.telecom-business", "no", "kasl.legal.damage-guarantee", "exempt", "kasl.legal.ciso",
                    "not-provider", "kasl.legal.sales.kinds", "none");

            // When
            SiteLegalProfile profile = bind(values);

            // Then
            assertThat(profile).isEqualTo(new SiteLegalProfile(OrganizationType.NONPROFIT, List.of(),
                    SensitiveMembership.YES, TelecomBusiness.NO, DamageGuarantee.EXEMPT,
                    CisoDesignation.NOT_PROVIDER, PreventiveMeasureOperator.NO, SiteSales.NONE));
        }

        @Test
        @DisplayName("질문 5·6에 없는 값은 받지 않는다")
        void profile_unknownScaleValue_fails() {
            // Given
            Map<String, String> values = createAnswers(Map.of("kasl.legal.ciso", "yes"));

            // When / Then
            assertThatThrownBy(() -> bind(values)).isInstanceOf(BindException.class);
        }

        @Test
        @DisplayName("질문 7을 적지 않으면 질문 4가 아니요일 때 아니요이고, 예면 답이 없다고 알리고 시작하지 않는다")
        void profile_preventiveMissing_followsTelecom() {
            // Given
            Map<String, String> no = createAnswers(Map.of("kasl.legal.telecom-business", "no"));
            Map<String, String> yes = createAnswers(Map.of("kasl.legal.telecom-business", "yes"));

            // When
            PreventiveMeasureOperator answer = bind(no).preventiveMeasureOperator();

            // Then
            assertThat(answer).isEqualTo(PreventiveMeasureOperator.NO);
            assertThatThrownBy(() -> bind(yes)).rootCause()
                    .hasMessageStartingWith(LegalProperties.MISSING_ANSWERS + "preventive-measure-operator(질문 7");
        }

        @Test
        @DisplayName("질문 7에 적은 yes를 읽고 사전조치의무사업자의 의무를 강제한다")
        void profile_preventiveYes_isEnforced() {
            // Given
            Map<String, String> values = createAnswers(Map.of("kasl.legal.telecom-business", "yes",
                    "kasl.legal.preventive-measure-operator", "yes"));

            // When
            SiteLegalProfile profile = bind(values);

            // Then
            assertThat(List.of(profile.preventiveMeasureOperator()
                    .name(), String.valueOf(profile.preventiveMeasureDuty()))).containsExactly("YES", "true");
        }
    }

    @Nested
    @DisplayName("sales 테스트")
    class SalesTest {

        private static Map<String, String> selling(String... changes) {
            Map<String, String> values = createAnswers(Map.of("kasl.legal.sales.kinds", "goods,digital",
                    "kasl.legal.sales.buyers", "anyone", "kasl.legal.sales.recurring", "prorated-refund",
                    "kasl.legal.sales.hosting-provider", "주식회사 호스팅"));
            for (int index = 0; index < changes.length; index += 2) {
                values.put("kasl.legal.sales." + changes[index], changes[index + 1]);
            }
            return values;
        }

        private static void assertFails(Map<String, String> values, String... parts) {
            assertThatThrownBy(() -> bind(values)).isInstanceOf(BindException.class)
                    .rootCause()
                    .hasMessageContainingAll(parts);
        }

        @Test
        @DisplayName("파는 것의 종류가 없거나 빈 목록이면 팔지 않음으로 보지 않고 시작하지 않는다")
        void sales_missingKinds_fails() {
            // Given
            Map<String, String> missing = createAnswers(Map.of());
            missing.remove("kasl.legal.sales.kinds");
            Map<String, String> empty = createAnswers(Map.of("kasl.legal.sales.kinds", ""));

            // When, Then
            for (Map<String, String> values : List.of(missing, empty)) {
                assertFails(values, LegalProperties.MISSING_ANSWERS, "sales.kinds(물건이나 유료 서비스의 판매)", "[none]");
            }
        }

        @Test
        @DisplayName("[none]이면 팔지 않는 사이트다")
        void sales_none_doesNotSell() {
            // When
            SiteSales sales = bind(createAnswers(Map.of())).sales();

            // Then
            assertThat(sales).isEqualTo(SiteSales.NONE);
            assertThat(sales.sells()).isFalse();
        }

        @Test
        @DisplayName("파는 것, 주문할 수 있는 사람, 정기 결제를 읽어 판단으로 바꾼다")
        void sales_selling_readsDeclaration() {
            // When
            SiteSales sales = bind(selling()).sales();

            // Then
            assertThat(sales).isEqualTo(new SiteSales(List.of(SalesKind.GOODS, SalesKind.DIGITAL), SalesBuyers.ANYONE,
                    RecurringPayment.PRORATED_REFUND));
            assertThat(List.of(sales.sells(), sales.sellsGoods(), sales.sellsDigital(), sales.sellsService(),
                    sales.guestBuyers())).containsExactly(true, true, true, false, true);
        }

        @ParameterizedTest
        @EnumSource(RecurringPayment.class)
        @DisplayName("정기 결제의 값은 설정에 적는 이름으로 모두 읽힌다")
        void sales_recurring_readsEveryCode(RecurringPayment expected) {
            // When
            SiteSales sales = bind(selling("recurring", expected.code())).sales();

            // Then
            assertThat(sales.recurring()).isEqualTo(expected);
        }

        @Test
        @DisplayName("파는데 주문할 수 있는 사람이나 정기 결제가 없으면 빠진 것을 모두 알리고 시작하지 않는다")
        void sales_sellingWithoutDetails_fails() {
            // When, Then
            assertFails(selling("buyers", "", "recurring", ""), LegalProperties.SALES_MISSING,
                    "kasl.legal.sales.buyers", "kasl.legal.sales.recurring");
        }

        @Test
        @DisplayName("팔지 않는다면서 판매의 다른 설정을 적으면 시작하지 않는다")
        void sales_noneWithDetails_fails() {
            // When, Then
            assertFails(selling("kinds", "none"), LegalProperties.SALES_NONE_WITH_SETTINGS,
                    "kasl.legal.sales.buyers, kasl.legal.sales.recurring, kasl.legal.sales.hosting-provider");
        }

        @Test
        @DisplayName("팔지 않음과 파는 것을 함께 적거나 모르는 값·키를 적으면 시작하지 않는다")
        void sales_wrongValues_fails() {
            // When, Then
            assertFails(selling("kinds", "none,goods"), LegalProperties.SALES_NONE_WITH_KINDS);
            assertThatThrownBy(() -> bind(selling("kinds", "market"))).isInstanceOf(BindException.class);
            new ApplicationContextRunner().withUserConfiguration(LegalPropertiesConfiguration.class)
                    .withPropertyValues(createProperties("kasl.legal.sales.kind=goods"))
                    .run(context -> assertThat(context).hasFailed());
        }
    }

    @Nested
    @DisplayName("bind 테스트")
    class BindTest {

        @Test
        @DisplayName("모르는 키(report-records-retention-years)나 오타 키가 있으면 조용히 버리지 않고 앱이 시작하지 않는다")
        void context_unknownKey_failsToStart() {
            for (String key : new String[]{"kasl.legal.report-records-retention-years",
                    "kasl.legal.review-record-retention-years"}) {
                // Given
                ApplicationContextRunner runner = new ApplicationContextRunner()
                        .withUserConfiguration(LegalPropertiesConfiguration.class)
                        .withPropertyValues(createProperties(key + "=3"));

                // When / Then
                runner.run(context -> assertThat(context).hasFailed());
            }
        }

        @Test
        @DisplayName("보관 기간의 키는 받는다")
        void context_retentionKeys_starts() {
            // Given
            ApplicationContextRunner runner = new ApplicationContextRunner()
                    .withUserConfiguration(LegalPropertiesConfiguration.class)
                    .withPropertyValues(createProperties("kasl.legal.records-retention-years=3",
                            "kasl.legal.request-documents-retention-months=6",
                            "kasl.legal.review-records-retention-years=1"));

            // When / Then
            runner.run(context -> assertThat(context.getBean(LegalProperties.class)
                    .reviewRecordsRetentionYears()).isEqualTo(1));
        }
    }
}

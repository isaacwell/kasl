package dev.isaacwell.kasl.legal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.time.Period;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/**
 * 사이트가 고른 기록의 보관 기간: 운영 환경에서는 꼭 적고, 질문 4가 예면 접속 로그는 93일 고정이며, 서버가 지우는 날수와 다르면 시작하지 않는다. 법정 하한이 있는 기록(사전조치의무사업자의 불법촬영물등
 * 신고, 정기 권한 점검)은 고른 값이 짧으면 큰 값을 쓴다.
 */
class RetentionChoicesTest {

    private static LegalProperties bind(Map<String, String> values) {
        Map<String, String> all = new HashMap<>(values);
        Map.of("organization-type", "nonprofit", "child-protection-facilities", "none", "sensitive-membership", "no",
                "telecom-business", "no", "damage-guarantee", "below", "ciso", "designate", "sales.kinds", "none")
                .forEach((key, value) -> all.putIfAbsent("kasl.legal." + key, value));
        return new Binder(new MapConfigurationPropertySource(all)).bindOrCreate("kasl.legal", LegalProperties.class);
    }

    private static Map<String, String> createChosen(String telecom) {
        Map<String, String> values = new HashMap<>();
        values.put("kasl.legal.telecom-business", telecom);
        values.put("kasl.legal.records-retention-years", "5");
        values.put("kasl.legal.records-retention-reason", "분쟁에 답하기 위해");
        values.put("kasl.legal.review-records-retention-years", "2");
        values.put("kasl.legal.review-records-retention-reason", "점검 이행을 보이기 위해");
        values.put("kasl.legal.preventive-measure-operator", "no");
        values.put("kasl.legal.backup-retention-days", "60");
        return values;
    }

    private static RetentionChoices createReportChoices(String preventive, String recordYears) {
        Map<String, String> values = createChosen("yes");
        values.put("kasl.legal.preventive-measure-operator", preventive);
        values.put("kasl.legal.records-retention-years", recordYears);
        return RetentionChoices.resolve(bind(values), false);
    }

    private static RetentionChoices createReviewChoices(String reviewYears) {
        Map<String, String> values = createChosen("no");
        values.put("kasl.legal.review-records-retention-years", reviewYears);
        return RetentionChoices.resolve(bind(values), false);
    }

    private static Map<String, String> createDocuments(String recordYears, String documentMonths) {
        Map<String, String> values = createChosen("no");
        values.put("kasl.legal.records-retention-years", recordYears);
        values.put("kasl.legal.request-documents-retention-months", documentMonths);
        values.put("kasl.legal.request-documents-retention-reason", "요청 처리 문의에 답하기 위해");
        values.put("kasl.legal.access-log-keep-days", "60");
        return values;
    }

    @Nested
    @DisplayName("resolve 테스트")
    class ResolveTest {

        @Test
        @DisplayName("운영 환경에서 기록 기간·이유와 접속 로그 날수가 없으면 무엇을 적어야 하는지 알리고 시작하지 않는다")
        void resolve_productionWithoutValues_fails() {
            // Given
            LegalProperties properties = bind(Map.of());

            // When / Then
            assertThatThrownBy(() -> RetentionChoices.resolve(properties, true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.legal.records-retention-years가 없습니다")
                    .hasMessageContaining("kasl.legal.records-retention-reason이 없습니다")
                    .hasMessageContaining("kasl.legal.review-records-retention-years가 없습니다")
                    .hasMessageContaining("kasl.legal.review-records-retention-reason이 없습니다")
                    .hasMessageContaining("kasl.legal.access-log-keep-days가 없습니다");
        }

        @Test
        @DisplayName("개발·테스트에서 값이 없으면 처리 기록·점검 기록은 권장값 3년, 접속 로그는 93일이고 이유와 기관 요청 서류는 비어 있다")
        void resolve_developmentWithoutValues_usesRecommended() {
            // Given
            LegalProperties properties = bind(Map.of());

            // When
            RetentionChoices choices = RetentionChoices.resolve(properties, false);

            // Then
            assertThat(List.of(choices.processingRecords(), choices.reviewRecords())).containsExactly(Period.ofYears(3),
                    Period.ofYears(3));
            assertThat(choices.processingRecordsReason()).isNull();
            assertThat(choices.reviewRecordsReason()).isNull();
            assertThat(choices.requestDocumentsMonths()).isNull();
            assertThat(choices.accessLogKeepDays()).isEqualTo(93);
            assertThat(choices.accessLogFixedByLaw()).isFalse();
        }

        @Test
        @DisplayName("질문 4가 예면 접속 로그 날수를 적지 않아도 운영 환경에서 시작하고 93일로 고정한다")
        void resolve_telecomYes_fixesAt93() {
            // Given
            LegalProperties properties = bind(createChosen("yes"));

            // When
            RetentionChoices choices = RetentionChoices.resolve(properties, true);

            // Then
            assertThat(choices.accessLogKeepDays()).isEqualTo(93);
            assertThat(choices.accessLogFixedByLaw()).isTrue();
            assertThat(choices.processingRecords()).isEqualTo(Period.ofYears(5));
            assertThat(choices.reviewRecords()).isEqualTo(Period.ofYears(2));
            assertThat(choices.processingRecordsReason()).isEqualTo("분쟁에 답하기 위해");
        }

        @Test
        @DisplayName("질문 4가 예인데 접속 로그 날수를 93이 아닌 값으로 적으면 시작하지 않는다(줄일 수 없다)")
        void resolve_telecomYesWithOtherDays_fails() {
            // Given
            Map<String, String> values = createChosen("yes");
            values.put("kasl.legal.access-log-keep-days", "60");
            LegalProperties properties = bind(values);

            // When / Then
            assertThatThrownBy(() -> RetentionChoices.resolve(properties, false))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("93일로 고정합니다");
        }

        @Test
        @DisplayName("질문 4가 아니요면 사이트가 고른 접속 로그 날수를 쓴다")
        void resolve_telecomNo_usesChosenDays() {
            // Given
            Map<String, String> values = createChosen("no");
            values.put("kasl.legal.access-log-keep-days", "60");
            LegalProperties properties = bind(values);

            // When
            RetentionChoices choices = RetentionChoices.resolve(properties, true);

            // Then
            assertThat(choices.accessLogKeepDays()).isEqualTo(60);
            assertThat(choices.accessLogFixedByLaw()).isFalse();
        }

        @Test
        @DisplayName("서버가 지우는 날수(site.conf)가 앱의 값과 다르면 시작하지 않는다")
        void resolve_deployedDaysDiffer_fails() {
            // Given
            Map<String, String> values = createChosen("no");
            values.put("kasl.legal.access-log-keep-days", "60");
            values.put("kasl.legal.deployed-access-log-keep-days", "93");
            LegalProperties properties = bind(values);

            // When / Then
            assertThatThrownBy(() -> RetentionChoices.resolve(properties, true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ACCESS_LOG_KEEP_DAYS = 93");
        }

        @Test
        @DisplayName("서버가 지우는 날수가 앱의 값과 같으면 시작한다")
        void resolve_deployedDaysMatch_succeeds() {
            // Given
            Map<String, String> values = createChosen("no");
            values.put("kasl.legal.access-log-keep-days", "60");
            values.put("kasl.legal.deployed-access-log-keep-days", "60");
            LegalProperties properties = bind(values);

            // When
            RetentionChoices choices = RetentionChoices.resolve(properties, true);

            // Then
            assertThat(choices.accessLogKeepDays()).isEqualTo(60);
        }

        @ParameterizedTest
        @CsvSource({"60, 90, true", "90, 60, true", ", 60, true", "90, 90, false", "60, , false"})
        @DisplayName("서버가 알린 백업 날수가 앱의 값과 다르면 시작하지 않고, 같거나 알리지 않으면 시작한다")
        void resolve_deployedBackupDays_mustMatch(@Nullable String app, @Nullable String deployed, boolean refused) {
            // Given
            Map<String, String> values = createChosen("no");
            values.remove("kasl.legal.backup-retention-days");
            if (app != null) {
                values.put("kasl.legal.backup-retention-days", app);
            }
            if (deployed != null) {
                values.put("kasl.legal.deployed-backup-keep-days", deployed);
            }
            LegalProperties properties = bind(values);

            // When
            Throwable thrown = catchThrowable(() -> RetentionChoices.resolve(properties, false));

            // Then
            if (refused) {
                assertThat(thrown).isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("가운데 큰 값 = " + deployed + ")가 앱의 값")
                        .hasMessageContaining("application.yaml을 " + deployed + "로 수정하고");
            } else {
                assertThat(thrown).isNull();
            }
        }

        @Test
        @DisplayName("범위 밖의 해 수와 날수는 받지 않는다")
        void resolve_outOfRange_fails() {
            // Given
            Map<String, String> values = createChosen("no");
            values.put("kasl.legal.records-retention-years", "0");
            values.put("kasl.legal.review-records-retention-years", "11");
            values.put("kasl.legal.access-log-keep-days", "0");
            LegalProperties properties = bind(values);

            // When / Then
            assertThatThrownBy(() -> RetentionChoices.resolve(properties, false))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("records-retention-years는 1~10")
                    .hasMessageContaining("review-records-retention-years는 1~10")
                    .hasMessageContaining("access-log-keep-days는 1~3650");
        }

        @Test
        @DisplayName("기관 요청 서류의 달 수가 1~120 밖이면 모든 환경에서 시작하지 않는다")
        void resolve_documentsOutOfRange_fails() {
            for (String months : new String[]{"0", "121"}) {
                // Given
                LegalProperties properties = bind(createDocuments("10", months));

                // When / Then
                assertThatThrownBy(() -> RetentionChoices.resolve(properties, false))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("request-documents-retention-months는 1~120");
            }
        }

        @Test
        @DisplayName("기관 요청 서류가 처리 기록보다 길면(13달과 1년) 처리방침의 기간이 어긋나므로 시작하지 않는다")
        void resolve_documentsLongerThanRecords_fails() {
            // Given
            LegalProperties properties = bind(createDocuments("1", "13"));

            // When / Then
            assertThatThrownBy(() -> RetentionChoices.resolve(properties, false))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("처리 기록 이하로 수정하세요");
        }

        @Test
        @DisplayName("기관 요청 서류가 처리 기록과 같으면(12달과 1년) 시작한다")
        void resolve_documentsEqualToRecords_succeeds() {
            // Given
            LegalProperties properties = bind(createDocuments("1", "12"));

            // When
            RetentionChoices choices = RetentionChoices.resolve(properties, true);

            // Then
            assertThat(choices.requestDocumentsMonths()).isEqualTo(12);
        }

        @Test
        @DisplayName("서류와 처리 기록의 비교는 사전조치의무사업자의 3년이 아니라 고른 처리 기록 값으로 한다")
        void resolve_documentsComparedWithChosenRecords_fails() {
            // Given
            Map<String, String> values = createDocuments("1", "24");
            values.put("kasl.legal.telecom-business", "yes");
            values.put("kasl.legal.preventive-measure-operator", "yes");
            LegalProperties properties = bind(values);

            // When / Then
            assertThatThrownBy(() -> RetentionChoices.resolve(properties, false))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("처리 기록 이하로 수정하세요");
        }

        @Test
        @DisplayName("운영 환경에서 기관 요청 서류의 달 수만 적고 이유가 없으면 시작하지 않는다")
        void resolve_productionDocumentsWithoutReason_fails() {
            // Given
            Map<String, String> values = createDocuments("3", "6");
            values.remove("kasl.legal.request-documents-retention-reason");
            LegalProperties properties = bind(values);

            // When / Then
            assertThatThrownBy(() -> RetentionChoices.resolve(properties, true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("request-documents-retention-reason이 없습니다");
        }
    }

    @Nested
    @DisplayName("illegalFilmingReportRecords 테스트")
    class IllegalFilmingReportRecordsTest {

        @Test
        @DisplayName("사전조치의무사업자가 처리 기록을 1·2년으로 골라도 시작하고 불법촬영물등 신고 기록에는 3년을 적용한다")
        void illegalFilmingReportRecords_preventiveYesShort_appliesThreeYears() {
            for (String years : new String[]{"1", "2"}) {
                // Given
                RetentionChoices choices = createReportChoices("yes", years);

                // When
                Period applied = choices.illegalFilmingReportRecords();

                // Then
                assertThat(applied).isEqualTo(Period.ofYears(3));
            }
        }

        @Test
        @DisplayName("사전조치의무사업자라도 처리 기록 자체(다른 신고와 정보주체 기록에 쓰는 값)는 고른 값 그대로다")
        void illegalFilmingReportRecords_preventiveYesShort_keepsChosenProcessingRecords() {
            // Given
            RetentionChoices choices = createReportChoices("yes", "1");

            // When
            Period chosen = choices.processingRecords();

            // Then
            assertThat(chosen).isEqualTo(Period.ofYears(1));
        }

        @Test
        @DisplayName("사전조치의무사업자가 3년보다 길게 고르면 불법촬영물등 신고 기록도 그 값이다")
        void illegalFilmingReportRecords_preventiveYesLong_usesChosen() {
            // Given
            RetentionChoices choices = createReportChoices("yes", "5");

            // When
            Period applied = choices.illegalFilmingReportRecords();

            // Then
            assertThat(applied).isEqualTo(Period.ofYears(5));
        }

        @Test
        @DisplayName("사전조치의무사업자가 아니면 불법촬영물등 신고 기록도 고른 값이다")
        void illegalFilmingReportRecords_preventiveNo_usesChosen() {
            // Given
            RetentionChoices choices = createReportChoices("no", "1");

            // When
            Period applied = choices.illegalFilmingReportRecords();

            // Then
            assertThat(applied).isEqualTo(Period.ofYears(1));
        }
    }

    @Nested
    @DisplayName("accountReviewRecords 테스트")
    class AccountReviewRecordsTest {

        @Test
        @DisplayName("점검 기록을 1·2년으로 골라도 정기 권한 점검 기록에는 안전성 확보조치 기준 제5조 ③의 3년을 적용한다")
        void accountReviewRecords_short_appliesThreeYears() {
            for (String years : new String[]{"1", "2"}) {
                // Given
                RetentionChoices choices = createReviewChoices(years);

                // When
                Period applied = choices.accountReviewRecords();

                // Then
                assertThat(applied).isEqualTo(Period.ofYears(3));
            }
        }

        @Test
        @DisplayName("점검 기록을 3년보다 길게 고르면 정기 권한 점검 기록도 그 값이다")
        void accountReviewRecords_long_usesChosen() {
            // Given
            RetentionChoices choices = createReviewChoices("5");

            // When
            Period applied = choices.accountReviewRecords();

            // Then
            assertThat(applied).isEqualTo(Period.ofYears(5));
        }
    }

    @Nested
    @DisplayName("requireRequestDocuments 테스트")
    class RequireRequestDocumentsTest {

        @Test
        @DisplayName("기관 요청 서류의 값이 없으면(지금 정하지 않음) 개발·테스트에서도 신고 모듈이 시작하지 않게 한다")
        void requireRequestDocuments_missing_failsInEveryEnvironment() {
            for (boolean production : new boolean[]{false, true}) {
                // Given
                Map<String, String> values = createChosen("no");
                values.put("kasl.legal.access-log-keep-days", "60");
                RetentionChoices choices = RetentionChoices.resolve(bind(values), production);

                // When / Then
                assertThatThrownBy(choices::requireRequestDocuments).isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("request-documents-retention-months가 없습니다");
            }
        }

        @Test
        @DisplayName("기관 요청 서류의 값이 있으면 그 달 수를 기간으로 돌려준다")
        void requireRequestDocuments_present_returnsMonths() {
            // Given
            RetentionChoices choices = RetentionChoices.resolve(bind(createDocuments("3", "6")), false);

            // When
            Period documents = choices.requireRequestDocuments();

            // Then
            assertThat(documents).isEqualTo(Period.ofMonths(6));
        }
    }
}

package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 기관 요청 기록 화면의 보관 기간 근거 목록에 보이는 참고값이 {@link ComplianceDefaults}의 값과 같은지 본다. API는 근거 목록을 인자 없이 읽으므로 숫자가 문구에 직접 들어 있다. 보관
 * 기간은 설정 파일에서 고르고 근거는 기관 요청 기록 화면에 보인다.
 */
class LegalRequestRetentionHelpTest {

    private static final String KEY = "kasl.legal-request.retention.basis";

    @Nested
    @DisplayName("recordsHelp 테스트")
    class RecordsHelpTest {

        @Test
        @DisplayName("한국어 도움말의 참고값은 ComplianceDefaults의 값과 조문을 함께 적는다")
        void recordsHelp_korean_matchesComplianceDefaults() throws IOException {
            // Given
            String resource = "messages/kasl-moderation.properties";

            // When
            String help = help(resource);

            // Then
            assertThat(ComplianceDefaults.ELECTION_OFFENCE_PRESCRIPTION.getMonths()).isEqualTo(6);
            assertThat(help).contains("선거일 후 6개월(제268조 제1항)");
            assertThat(help).contains("공소시효는 " + ComplianceDefaults.NETWORK_ORDER_OFFENCE_PRESCRIPTION.getYears()
                    + "년입니다(형사소송법 제249조 제1항 제5호)");
            assertThat(help).contains(ComplianceDefaults.FINE_IMPOSITION_LIMITATION.getYears()
                    + "년이 지나면 부과할 수 없습니다(질서위반행위규제법 제19조 제1항)");
            assertThat(help).contains("안 날부터 " + ComplianceDefaults.ADMINISTRATIVE_SUIT_DAYS + "일");
            assertThat(help).contains("있은 날부터 " + ComplianceDefaults.ADMINISTRATIVE_SUIT_MAX.getYears()
                    + "년 안에 제기합니다(행정소송법 제20조 제1항·제2항");
            assertThat(help).contains("받은 날부터 " + ComplianceDefaults.CORRECTION_OBJECTION_DAYS + "일");
            assertThat(help).contains("안 날부터 " + ComplianceDefaults.TORT_CLAIM_PRESCRIPTION.getYears()
                    + "년, 불법행위를 한 날부터 "
                    + ComplianceDefaults.TORT_CLAIM_PRESCRIPTION_MAX.getYears() + "년이 지나면 시효로 소멸합니다(민법 제766조 제1항·제2항)");
        }

        @Test
        @DisplayName("영어 도움말의 참고값도 ComplianceDefaults의 값과 같은 숫자를 적는다")
        void recordsHelp_english_matchesComplianceDefaults() throws IOException {
            // Given
            String resource = "messages/kasl-moderation_en.properties";

            // When
            String help = help(resource);

            // Then
            assertThat(help).contains("prescribes 6 months after election day (Art. 268(1))");
            assertThat(help)
                    .contains("prescribes in " + ComplianceDefaults.NETWORK_ORDER_OFFENCE_PRESCRIPTION.getYears()
                            + " years (Criminal Procedure Act Art. 249(1) item 5)");
            assertThat(help).contains(ComplianceDefaults.FINE_IMPOSITION_LIMITATION.getYears()
                    + " years after the violation ended (Act on the Regulation of Violations of Public Order Art. 19(1))");
            assertThat(help).contains(
                    "within " + ComplianceDefaults.ADMINISTRATIVE_SUIT_DAYS + " days (about 3 months) after learning");
            assertThat(help).contains(ComplianceDefaults.ADMINISTRATIVE_SUIT_MAX.getYears()
                    + " year after it was made (Administrative Litigation Act Art. 20(1) and (2)");
            assertThat(help).contains(
                    "due " + ComplianceDefaults.CORRECTION_OBJECTION_DAYS + " days (about 1 month) after receipt");
            assertThat(help)
                    .contains("lapses " + ComplianceDefaults.TORT_CLAIM_PRESCRIPTION.getYears() + " years after")
                    .contains("and " + ComplianceDefaults.TORT_CLAIM_PRESCRIPTION_MAX.getYears()
                            + " years after the act (Civil Act Art. 766(1) and (2))");
        }
    }

    private static String help(String resource) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = Objects.requireNonNull(LegalRequestRetentionHelpTest.class.getClassLoader()
                .getResourceAsStream(resource), resource);
                Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return Objects.requireNonNull(properties.getProperty(KEY), KEY);
    }
}

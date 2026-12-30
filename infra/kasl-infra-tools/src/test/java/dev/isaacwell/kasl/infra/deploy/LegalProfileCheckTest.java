package dev.isaacwell.kasl.infra.deploy;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 배포 전의 운영 주체의 법적 성격 경고: 공공기관, 빠진 운영 주체의 종류, "모름"이 남았으면 경고만 하고 배포는 막지 않는다. */
class LegalProfileCheckTest {

    private static Path createSite(Path root, String yaml) throws IOException {
        Path config = root.resolve(LegalProfileCheck.SITE_CONFIG);
        Files.createDirectories(config.getParent());
        Files.writeString(config, yaml);
        return root;
    }

    @Nested
    @DisplayName("warnings 테스트")
    class WarningsTest {

        @Test
        @DisplayName("답이 없는 질문과 받지 않는 값(unknown)을 한 번에 모두 적고 앱이 시작하지 않는다고 경고한다")
        void warnings_missingOrWrongAnswers_listsEveryQuestion(@TempDir Path temp) throws IOException {
            // Given
            Path site = createSite(temp, """
                    kasl:
                      admin:
                        path: /mgr-x
                      # 운영 주체의 법적 성격
                      legal:
                        # 설명
                        child-protection-facilities: []
                        telecom-business: "unknown"
                        ciso: unknown
                      i18n:
                        default-locale: ko
                    spring:
                      sensitive-membership: "no"
                    """);

            // When
            List<String> warnings = LegalProfileCheck.warnings(site);

            // Then
            assertThat(warnings).hasSize(10);
            assertThat(warnings.getFirst()).startsWith("경고: ")
                    .contains("앱이 시작되지 않습니다");
            assertThat(warnings.subList(1, 9)).satisfiesExactly(
                    line -> assertThat(line).contains("1 운영 주체의 종류(organization-type): 답변이 없습니다"),
                    line -> assertThat(line).contains("2 아청법", "답변이 없습니다", "[none]"),
                    line -> assertThat(line).contains("3 회원 사실의 민감정보", "답변이 없습니다. yes | no 가운데"),
                    line -> assertThat(line).contains("4 부가통신사업자", "받지 않는 값입니다(unknown)"),
                    line -> assertThat(line).contains("5 손해배상책임 보장", "답변이 없습니다"),
                    line -> assertThat(line).contains("6 정보보호 최고책임자", "받지 않는 값입니다(unknown)"),
                    line -> assertThat(line).contains("7 사전조치의무사업자", "답변이 없습니다"),
                    line -> assertThat(line).contains("판매(sales.kinds)", "답변이 없습니다", "[none]"));
            assertThat(warnings.getLast()).contains("application.yaml의 kasl.legal에 기재하고 다시 빌드하세요");
        }

        @Test
        @DisplayName("운영 주체의 종류가 public(공공기관·학교)이면 다른 받지 않는 값처럼 앱이 시작하지 않는다고 경고한다")
        void warnings_public_warnsStartup(@TempDir Path temp) throws IOException {
            // Given
            Path site = createSite(temp, """
                    kasl:
                      legal:
                        organization-type: public
                        child-protection-facilities: [none]
                        sensitive-membership: "no"
                        telecom-business: "no"
                        damage-guarantee: below
                        sales:
                          kinds: [none]
                        ciso: designate
                    """);

            // When
            List<String> warnings = LegalProfileCheck.warnings(site);

            // Then
            assertThat(warnings).hasSize(3);
            assertThat(warnings.get(0)).contains("앱이 시작되지 않습니다");
            assertThat(warnings.get(1)).contains("받지 않는 값입니다(public)", "nonprofit | commercial 가운데 하나");
        }

        @Test
        @DisplayName("운영 주체의 종류가 없거나 받지 않는 값(school-private)이면 앱이 시작하지 않는다고 경고한다")
        void warnings_missingOrOldOrganizationType_warnsStartup(@TempDir Path temp) throws IOException {
            // Given
            Path missing = createSite(temp.resolve("missing"), """
                    kasl:
                      legal:
                        child-protection-facilities: [none]
                        sensitive-membership: "no"
                        telecom-business: "no"
                    """);
            Path old = createSite(temp.resolve("old"), """
                    kasl:
                      legal:
                        organization-type: school-private
                        child-protection-facilities: [none]
                        sensitive-membership: "no"
                        telecom-business: "no"
                    """);

            // When
            List<String> missingWarnings = LegalProfileCheck.warnings(missing);
            List<String> oldWarnings = LegalProfileCheck.warnings(old);

            // Then
            assertThat(missingWarnings.get(0)).contains("앱이 시작되지 않습니다");
            assertThat(missingWarnings.get(1)).contains("1 운영 주체의 종류", "답변이 없습니다");
            assertThat(oldWarnings.get(0)).contains("앱이 시작되지 않습니다");
            assertThat(oldWarnings.get(1)).contains("받지 않는 값입니다(school-private)");
        }

        @Test
        @DisplayName("일곱 질문에 모두 답했으면 경고가 없다(질문 4가 no면 질문 7은 없어도 되고, 여러 줄 목록도 읽는다)")
        void warnings_allAnswered_isEmpty(@TempDir Path temp) throws IOException {
            // Given
            Path site = createSite(temp, """
                    kasl:
                      legal:
                        organization-type: nonprofit
                        child-protection-facilities:
                          - school
                        sensitive-membership: "no"
                        telecom-business: "no"
                        damage-guarantee: exempt
                        sales:
                          kinds: [none]
                        ciso: not-provider
                    """);

            // When
            List<String> warnings = LegalProfileCheck.warnings(site);

            // Then
            assertThat(warnings).isEmpty();
        }

        @Test
        @DisplayName("질문 4가 no가 아닌데 질문 7(사전조치의무사업자)이 없으면 앱이 시작하지 않는다고 경고한다")
        void warnings_missingPreventive_warnsStartup(@TempDir Path temp) throws IOException {
            // Given
            Path site = createSite(temp, """
                    kasl:
                      legal:
                        organization-type: commercial
                        child-protection-facilities: [none]
                        sensitive-membership: "no"
                        telecom-business: "yes"
                        damage-guarantee: below
                        sales:
                          kinds: [none]
                        ciso: designate
                    """);

            // When
            List<String> warnings = LegalProfileCheck.warnings(site);

            // Then
            assertThat(warnings.get(0)).contains("앱이 시작되지 않습니다");
            assertThat(warnings.get(1)).contains("preventive-measure-operator", "답변이 없습니다");
        }

        @Test
        @DisplayName("영리 목적의 운영 주체가 정보통신서비스 제공자가 아니라고 답하면 정보통신망법 제2조 ① 3호를 들어 경고한다(배포는 막지 않는다)")
        void warnings_commercialNotProvider_warnsMismatch(@TempDir Path temp) throws IOException {
            // Given
            Path site = createSite(temp, """
                    kasl:
                      legal:
                        organization-type: commercial
                        child-protection-facilities: [none]
                        sensitive-membership: "no"
                        telecom-business: "no"
                        damage-guarantee: below
                        sales:
                          kinds: [none]
                        ciso: not-provider
                    """);

            // When
            List<String> warnings = LegalProfileCheck.warnings(site);

            // Then
            assertThat(warnings).hasSize(3);
            assertThat(String.join("\n", warnings)).contains("commercial(영리)", "not-provider", "제2조 ① 3호",
                    "제45조의3 ①", "designate나 report");
        }

        @Test
        @DisplayName("영리 목적의 운영 주체가 지정만(신고 면제)으로 답하면 경고가 없다")
        void warnings_commercialDesignate_isEmpty(@TempDir Path temp) throws IOException {
            // Given
            Path site = createSite(temp, """
                    kasl:
                      legal:
                        organization-type: commercial
                        child-protection-facilities: [none]
                        sensitive-membership: "no"
                        telecom-business: "no"
                        damage-guarantee: below
                        sales:
                          kinds: [none]
                        ciso: designate
                    """);

            // When
            List<String> warnings = LegalProfileCheck.warnings(site);

            // Then
            assertThat(warnings).isEmpty();
        }

        @Test
        @DisplayName("사이트 저장소 밖에서 실행하면(설정 파일이 없으면) 경고하지 않는다")
        void warnings_noSiteConfig_isEmpty(@TempDir Path temp) {
            // When
            List<String> warnings = LegalProfileCheck.warnings(temp);

            // Then
            assertThat(warnings).isEmpty();
        }
    }
}

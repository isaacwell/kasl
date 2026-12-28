package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyImports;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 달라진 사실 가운데 문서를 고쳐야 하는 것 고르기.
 */
class PolicyFactUseTest {

    private static final String BACKUP = "retention.backup-days";

    private static final String REPLAY = "retention.replay-days";

    @Nested
    @DisplayName("affecting 테스트")
    class AffectingTest {

        @Test
        @DisplayName("값이 달라져도 초안의 글이 그대로면 고칠 사실이 아니다")
        void affecting_draftUnchanged_isEmpty() {
            // Given
            Map<String, String> stored = Map.of(BACKUP, "30", REPLAY, "60");
            Map<String, String> now = Map.of(BACKUP, "30", REPLAY, "90");

            // When
            Set<String> result = PolicyFactUse.affecting(PolicyKind.PRIVACY_POLICY, stored, now, Set.of(REPLAY),
                    List.of(facts -> "백업은 " + facts.get(BACKUP) + "일"));

            // Then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("함께 달라진 사실 가운데 글을 바꾸는 것만 고른다")
        void affecting_twoChanged_onlyWritten() {
            // Given
            Map<String, String> stored = Map.of(BACKUP, "30", REPLAY, "60");
            Map<String, String> now = Map.of(BACKUP, "14", REPLAY, "90");

            // When
            Set<String> result = PolicyFactUse.affecting(PolicyKind.PRIVACY_POLICY, stored, now, Set.of(BACKUP,
                    REPLAY), List.of(facts -> "백업은 " + facts.get(BACKUP) + "일"));

            // Then
            assertThat(result).containsExactly(BACKUP);
        }

        @Test
        @DisplayName("다른 사실이 함께 있어야 문장이 되는 값도 고른다(기능을 켜면서 그 기능의 값이 생긴 때)")
        void affecting_writtenOnlyTogether_listsBoth() {
            // Given
            Map<String, String> now = Map.of("module.member", "enabled", "member.keep-login", "P30D");
            Function<Map<String, String>, String> draft = facts -> facts.containsKey("module.member")
                    ? "로그인 유지 " + facts.get("member.keep-login")
                    : "회원 없음";

            // When
            Set<String> result = PolicyFactUse.affecting(PolicyKind.PRIVACY_POLICY, Map.of(), now, now.keySet(), List
                    .of(draft));

            // Then
            assertThat(result).containsExactly("member.keep-login", "module.member");
        }

        @Test
        @DisplayName("지금의 답으로 만든 글이 그대로여도 답 없이 만든 글이 달라지면 고른다(시행한 뒤에 답을 바꾼 때)")
        void affecting_onlySecondDraftDiffers_isListed() {
            // Given
            Map<String, String> stored = Map.of(BACKUP, "30");
            Map<String, String> now = Map.of(BACKUP, "14");

            // When
            Set<String> result = PolicyFactUse.affecting(PolicyKind.PRIVACY_POLICY, stored, now, Set.of(BACKUP), List
                    .of(facts -> "같은 글", facts -> "백업은 " + facts.get(BACKUP) + "일"));

            // Then
            assertThat(result).containsExactly(BACKUP);
        }

        @Test
        @DisplayName("두 값이 모두 달라져야 글이 바뀌는 때에는 두 사실을 모두 고른다")
        void affecting_onlyBothTogetherChange_listsAll() {
            // Given
            Map<String, String> stored = Map.of(BACKUP, "30", REPLAY, "60");
            Map<String, String> now = Map.of(BACKUP, "14", REPLAY, "90");
            Function<Map<String, String>, String> draft = facts -> facts.equals(stored)
                    || "60".equals(facts.get(REPLAY))
                    || "30".equals(facts.get(BACKUP)) ? "앞" : "뒤";

            // When
            Set<String> result = PolicyFactUse.affecting(PolicyKind.PRIVACY_POLICY, stored, now, Set.of(BACKUP,
                    REPLAY), List.of(draft));

            // Then
            assertThat(result).containsExactly(BACKUP, REPLAY);
        }

        @Test
        @DisplayName("사이트가 등록한 사실은 초안이 모르므로 달라지면 언제나 고른다")
        void affecting_siteFact_isAlwaysListed() {
            // Given
            String fact = "site.newsletter-vendor";

            // When
            Set<String> result = PolicyFactUse.affecting(PolicyKind.PRIVACY_POLICY, Map.of(fact, "가"), Map.of(fact,
                    "나"), Set.of(fact), List.of(facts -> "같은 글"));

            // Then
            assertThat(result).containsExactly(fact);
        }

        @Test
        @DisplayName("정보보호 최고책임자를 지정·신고에서 지정만으로 바꾸면 내부 관리계획의 글은 그대로다")
        void affecting_cisoStillProvider_isEmpty() {
            // Given
            String fact = PolicyImports.FACT_CISO;

            // When
            Set<String> result = PolicyFactUse.affecting(PolicyKind.INTERNAL_PLAN, Map.of(fact, "report"), Map.of(
                    fact, "designate"), Set.of(fact), List.of(facts -> "같은 글"));

            // Then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("이용약관의 문의처는 담당부서가 있으면 성명을 적지 않으므로 보호책임자가 바뀌어도 그대로다")
        void affecting_termsOfficerWithDepartment_isEmpty() {
            // Given
            Map<String, String> stored = Map.of(PolicyContacts.FACT_OFFICER, "a",
                    PolicyContacts.FACT_OFFICER_DEPARTMENT, "d");
            Map<String, String> now = Map.of(PolicyContacts.FACT_OFFICER, "b",
                    PolicyContacts.FACT_OFFICER_DEPARTMENT, "d");

            // When
            Set<String> result = PolicyFactUse.affecting(PolicyKind.TERMS, stored, now, Set.of(
                    PolicyContacts.FACT_OFFICER), List.of(facts -> "같은 글"));

            // Then
            assertThat(result).isEmpty();
        }
    }
}

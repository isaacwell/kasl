package dev.isaacwell.kasl.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.policy.MemberNickname;
import dev.isaacwell.kasl.policy.PersonalDataProcessing;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.ProcessingBasis;
import dev.isaacwell.kasl.policy.ProcessingSubjects;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

/** 사이트 기능의 처리 선언이 처리방침의 사실이 되는 모양. */
class SiteProcessingFactsTest {

    private static StaticMessageSource createMessages(Map<String, String> texts) {
        StaticMessageSource messages = new StaticMessageSource();
        texts.forEach((name, text) -> messages.addMessage("site.counsel.policy." + name, KaslLocales.ADMIN_LOCALE,
                text));
        return messages;
    }

    private static PersonalDataProcessing createDeclaration(ProcessingBasis basis, MemberNickname nickname) {
        return PersonalDataProcessing.of("counsel", basis, ProcessingSubjects.SITE_USERS, nickname,
                "site.counsel.policy");
    }

    @Nested
    @DisplayName("facts 테스트")
    class FactsTest {

        @Test
        @DisplayName("선언마다 근거와 푼 글을 내고, 문구가 없는 부분은 내지 않는다")
        void facts_declaration_returnsResolvedTexts() {
            // Given
            SiteProcessingFacts facts = new SiteProcessingFacts(List.of(createDeclaration(ProcessingBasis.CONTRACT,
                    MemberNickname.NOT_SHOWN)), createMessages(
                            Map.of("name", "상담 신청", "purpose", "상담", "items",
                                    "이름, 전화번호", "retention", "상담이 끝난 날부터 1년", "law", "쓰지 않는 글", "nickname.shown",
                                    "쓰지 않는 글", "child.purpose", "상담을 해 드려요.")),
                    null);

            // When
            List<PolicyFact> result = facts.facts();

            // Then
            assertThat(result).containsExactlyInAnyOrder(PolicyFact.of("processing.counsel.basis", "contract"),
                    PolicyFact.of("processing.counsel.subjects", "site-users"),
                    PolicyFact.of("processing.counsel.emails", "false"),
                    PolicyFact.of("processing.counsel.name", "상담 신청"),
                    PolicyFact.of("processing.counsel.purpose", "상담"),
                    PolicyFact.of("processing.counsel.items", "이름, 전화번호"),
                    PolicyFact.of("processing.counsel.retention", "상담이 끝난 날부터 1년"),
                    PolicyFact.of("processing.counsel.child-purpose", "상담을 해 드려요."));
        }

        @Test
        @DisplayName("법령상 의무는 근거 법령을, 닉네임이 보이는 기능은 볼 수 있는 사람과 함께 보이는 정보를 더 낸다")
        void facts_lawAndNickname_addsTheirTexts() {
            // Given
            SiteProcessingFacts facts = new SiteProcessingFacts(List.of(createDeclaration(
                    ProcessingBasis.LEGAL_OBLIGATION, MemberNickname.SHOWN_TO_OTHERS)), createMessages(
                            Map.of("law",
                                    "「소득세법」 제160조의3", "nickname.audience", "로그인한 회원", "nickname.shown", "닉네임")),
                    null);

            // When
            List<PolicyFact> result = facts.facts();

            // Then
            assertThat(result).contains(PolicyFact.of("processing.counsel.basis", "law"),
                    PolicyFact.of("processing.counsel.law", "「소득세법」 제160조의3"),
                    PolicyFact.of("processing.counsel.nickname-audience", "로그인한 회원"),
                    PolicyFact.of("processing.counsel.nickname-shown", "닉네임"));
        }
    }
}

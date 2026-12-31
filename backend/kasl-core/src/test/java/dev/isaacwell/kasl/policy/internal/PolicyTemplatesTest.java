package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyRecipient;
import dev.isaacwell.kasl.policy.TermsAudience;
import dev.isaacwell.kasl.policy.TermsPurpose;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.context.support.StaticMessageSource;

/**
 * 처리방침·내부 관리계획·아동용 개인정보 안내 초안 템플릿: 늘 들어가는 항목과 사실이 있을 때만 들어가는 모듈 조건부 항목·문단.
 */
class PolicyTemplatesTest {

    /** 초안에 넣는 개인정보처리자의 이름. */
    private static final String PROCESSOR = "데모재단";

    private static PolicyTemplates createTemplates() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return new PolicyTemplates(messages);
    }

    private static Map<String, String> createCoreFacts() {
        return Map.of("retention.visitor-access-log", "P3M");
    }

    /** AI를 켜고 위탁·국외 이전 칸을 사이트가 적은 사실. */
    private static Map<String, String> createAiTransferFacts(String training) {
        Map<String, String> facts = new HashMap<>();
        facts.put("ai.provider", "anthropic");
        facts.put("ai.visitor-assistant", "true");
        facts.put("ai.transfer.recipient", "Anthropic, PBC");
        facts.put("ai.transfer.contact", "privacy@example.com");
        facts.put("ai.transfer.country", "미국");
        facts.put("ai.transfer.retention", "입력 후 30일 보관 뒤 삭제");
        facts.put("ai.transfer.training", training);
        facts.put("ai.transfer.basis", "「개인정보 보호법」 제28조의8제1항제3호");
        return facts;
    }

    /** 사이트 기능 하나의 처리 선언이 내는 사실. */
    private static Map<String, String> createProcessingFacts(String basis) {
        Map<String, String> facts = new HashMap<>(createCoreFacts());
        facts.put("processing.counsel.name", "상담 신청");
        facts.put("processing.counsel.basis", basis);
        facts.put("processing.counsel.subjects", "site-users");
        facts.put("processing.counsel.emails", "false");
        facts.put("processing.counsel.purpose", "상담 접수와 답변");
        facts.put("processing.counsel.items", "이름 & 전화번호");
        facts.put("processing.counsel.retention", "상담이 끝난 날부터 1년");
        return facts;
    }

    @Nested
    @DisplayName("draft 테스트: 사이트 기능이 선언한 처리")
    class SiteProcessingTest {

        @Test
        @DisplayName("선언한 처리는 공개 폼의 행 다음에 근거와 선언의 글 그대로 한 행이 되고 글은 이스케이프한다")
        void draft_siteProcessing_addsRowAfterForms() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createProcessingFacts("contract");
            facts.put("form.contact.personal-data", "true");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).containsSubsequence("contact",
                    "<tr><td>「개인정보 보호법」 제15조제1항제4호(계약의 체결·이행)</td><td>상담 접수와 답변</td>"
                            + "<td>이름 &amp; 전화번호</td><td>상담이 끝난 날부터 1년</td></tr>",
                    "보안 사고의 원인 확인");
        }

        @Test
        @DisplayName("법령상 의무로 선언한 처리는 근거 칸에 법령과 조문을 함께 적는다")
        void draft_legalObligation_writesLaw() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createProcessingFacts("law");
            facts.put("processing.counsel.law", "「소득세법」 제160조의3");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<td>「개인정보 보호법」 제15조제1항제2호(법령상 의무 준수: 「소득세법」 제160조의3)</td><td>상담 접수와 답변</td>");
        }

        @Test
        @DisplayName("아동용 안내의 이용, 받는 정보, 보관 기간에 쉬운 말로 한 줄씩 적고, 쉬운 말이 없는 곳은 어른용 글을 적는다")
        void draft_childNotice_writesPlainWordsOrAdultText() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createProcessingFacts("contract");
            facts.put("member.under-14", "guardian-consent");
            facts.put("processing.counsel.child-purpose", "궁금한 것을 물으면 답해요.");
            facts.put("processing.counsel.child-items", "물어볼 때 적은 이름과 전화번호");

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<li><p>궁금한 것을 물으면 답해요.</p></li>", "<li><p>물어볼 때 적은 이름과 전화번호</p></li>",
                    "<li><p>상담 신청: 상담이 끝난 날부터 1년</p></li>");
        }

        @ParameterizedTest
        @CsvSource({"false, 다만 다음 기능에는", "true, 다음 기능에도"})
        @DisplayName("회원 사실이 민감정보이면 닉네임이 보이는 기능과 볼 수 있는 사람, 함께 표시되는 정보를 표로 적는다")
        void draft_nicknameShown_writesTable(boolean comments, String lead) {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createProcessingFacts("contract");
            facts.put("module.member", "enabled");
            facts.put("legal.sensitive-membership", "true");
            facts.put("comment.member", comments ? "on" : "off");
            facts.put("processing.counsel.nickname-audience", "로그인한 회원");
            facts.put("processing.counsel.nickname-shown", "닉네임, 글의 제목");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<p>" + lead + " 회원의 닉네임 등이 표시되어 그 사람이 회원이라는 사실이 다른 사람에게 알려질 수 있습니다.</p>",
                    "<th>기능</th><th>볼 수 있는 사람</th><th>함께 표시되는 정보</th></tr>"
                            + "<tr><td>상담 신청</td><td>로그인한 회원</td><td>닉네임, 글의 제목</td></tr>");
        }

        @Test
        @DisplayName("닉네임이 보이는 기능이 없으면 그 문장과 표를 두지 않고, 회원 사실이 민감정보가 아니면 있어도 적지 않는다")
        void draft_noNicknameOrNotSensitive_omitsTable() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> none = createProcessingFacts("contract");
            none.put("module.member", "enabled");
            none.put("legal.sensitive-membership", "true");
            Map<String, String> notSensitive = new HashMap<>(none);
            notSensitive.put("legal.sensitive-membership", "false");
            notSensitive.put("processing.counsel.nickname-audience", "로그인한 회원");
            notSensitive.put("processing.counsel.nickname-shown", "닉네임");

            // When
            String withoutNickname = templates.draft(PolicyKind.PRIVACY_POLICY, none, PROCESSOR);
            String withoutSensitive = templates.draft(PolicyKind.PRIVACY_POLICY, notSensitive, PROCESSOR);

            // Then
            assertThat(withoutNickname).contains("민감정보의 공개 가능성")
                    .doesNotContain("볼 수 있는 사람");
            assertThat(withoutSensitive).doesNotContain("민감정보의 공개 가능성", "볼 수 있는 사람");
        }

        @Test
        @DisplayName("서버나 백업이 해외이면 이용하는 사람이 낸 정보의 처리마다 이용계약(제28조의8 제1항 제3호)을 이전의 근거로 한 줄씩 적는다")
        void draft_siteUsersTransferred_citesContract() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createProcessingFacts("consent");
            facts.put(PolicyTemplates.ANSWER_OVERSEAS_POSTS, "all");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<li><p>상담 신청: 이용하는 사람과 데모재단 사이의 이용계약(이용약관)의 이행을 위하여 필요한 처리위탁·보관으로서 "
                    + "이 처리방침에 공개한 경우(같은 항 제3호)</p></li>");
        }

        @Test
        @DisplayName("이메일만 해외로 보내면 이메일을 보내는 처리만 적고, 국외 이전이 없으면 적지 않는다")
        void draft_mailTransferred_listsMailingProcessingsOnly() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> mailing = createProcessingFacts("contract");
            mailing.put(PolicyTemplates.ANSWER_OVERSEAS_POSTS, "email");
            mailing.put("processing.counsel.emails", "true");
            Map<String, String> notMailing = new HashMap<>(mailing);
            notMailing.put("processing.counsel.emails", "false");
            Map<String, String> domestic = createProcessingFacts("contract");

            // When
            String listed = templates.draft(PolicyKind.PRIVACY_POLICY, mailing, PROCESSOR);
            String unlisted = templates.draft(PolicyKind.PRIVACY_POLICY, notMailing, PROCESSOR);
            String none = templates.draft(PolicyKind.PRIVACY_POLICY, domestic, PROCESSOR);

            // Then
            assertThat(listed).contains("상담 신청(보내는 이메일의 주소와 내용): 이용하는 사람과");
            assertThat(unlisted).doesNotContain("이용하는 사람과");
            assertThat(none).doesNotContain("이용하는 사람과");
        }

        @Test
        @DisplayName("자기 정보를 직접 내지 않은 사람의 처리는 계약을 근거로 적지 않고 국외로 이전된다는 사실만 적는다")
        void draft_otherPeopleTransferred_statesFactWithoutContract() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createProcessingFacts("contract");
            facts.put("processing.counsel.subjects", "other-people");
            facts.put(PolicyTemplates.ANSWER_OVERSEAS_POSTS, "all");
            facts.put(PolicyTemplates.ANSWER_OVERSEAS_OTHERS, "all");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html)
                    .contains("<p>&quot;상담 신청&quot;에서 처리하는 개인정보도 위 표의 이전받는 자를 통해",
                            "정보주체와의 계약이나 정보주체의 동의를 이전의 근거로 적지 않습니다.")
                    .doesNotContain("이용하는 사람과");
        }
    }

    @Nested
    @DisplayName("draft 테스트")
    class DraftTest {

        @Test
        @DisplayName("코어만 있는 사이트의 처리방침은 작성지침 표준 제목의 필수 항목을 차례대로 둔다")
        void draft_coreOnly_hasRequiredSectionsInOrder() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).containsSubsequence("<h2>개인정보의 처리 목적, 처리하는 개인정보의 항목, 처리 및 보유 기간</h2>",
                    "<h2>개인정보의 파기 절차 및 방법에 관한 사항</h2>", "<h2>개인정보의 제3자 제공에 관한 사항</h2>",
                    "<h2>추가적인 이용·제공이 지속적으로 발생 시 판단 기준</h2>", "<h2>개인정보 처리업무의 위탁에 관한 사항</h2>",
                    "<h2>개인정보의 국외 수집 및 이전에 관한 사항</h2>", "<h2>개인정보의 안전성 확보조치에 관한 사항</h2>",
                    "<h2>가명정보 처리에 관한 사항</h2>", "<h2>개인정보 자동 수집 장치의 설치·운영 및 그 거부에 관한 사항</h2>",
                    "<h2>정보주체와 법정대리인의 권리·의무 및 행사방법에 관한 사항</h2>", "개인정보의 열람청구를 접수·처리하는 부서",
                    "<h2>정보주체의 권익침해에 대한 구제방법</h2>", "<h2>개인정보 처리방침의 변경에 관한 사항</h2>");
        }

        @Test
        @DisplayName("모듈의 사실이 없으면 아동 항목과 생성형 AI 부록, 로그인 유지 쿠키, 신고인 정보를 넣지 않는다")
        void draft_coreOnly_omitsModuleSections() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).doesNotContain("14세 미만 아동의 개인정보 처리에 관한 사항", "생성형 AI 서비스", "로그인 유지 쿠키", "방송미디어통신심의위원회",
                    "권리침해 정보의 삭제요청", "불법촬영물");
        }

        @Test
        @DisplayName("방문자 접속 로그의 보유 기간은 사실의 값을 글로 바꿔 적는다")
        void draft_accessLogRetention_isWrittenInKorean() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).contains("<td>93일. 보안 사고의 원인 확인과 부정 이용 대응에 필요한 기간 동안 보관한 뒤 파기합니다.</td>");
        }

        @Test
        @DisplayName("보유 기간 항목은 진행 중인 수사·조사와 분쟁에만 사유가 끝날 때까지 보관하고 본인이 지운 정보에는 적용하지 않는다고 밝힌다")
        void draft_processing_disclosesHoldException() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).contains(
                    "<p>위 표의 보유 기간이 지났더라도 다음 사유가 진행 중이면 그 사유가 끝날 때까지 관련 정보만 보관한 뒤 지체 없이 파기합니다(「개인정보 보호법」 제15조제1항제6호).</p>",
                    "<li><p>정보주체와의 분쟁(소송, 조정, 민원, 권리침해 신고)이 진행 중이어서 그 처리에 필요한 경우: 해당 분쟁이 해결될 때까지",
                    "보관이 계속 필요한지는 1년 이내의 주기로 다시 확인합니다. 정보주체가 직접 삭제하거나 탈퇴하여 삭제한 정보는 위 두 사유로는 더 보관하지 않습니다.")
                    // 신고를 받지 않는 사이트에는 신고 처리 중의 보관이 없다
                    .doesNotContain("신고가 접수되어 처리 중인 게시물·댓글은");
        }

        @Test
        @DisplayName("신고를 받는 사이트는 처리 중에 작성자가 지운 글을 처리가 끝날 때까지 보관한다고 적고, 유통방지 조치의 근거는 부가통신사업자에게만 붙인다")
        void draft_reportHold_disclosesHeldContent() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("report.records", "P3Y;PT120H");
            facts.put("comment.guest", "nickname");

            // When
            String plain = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            facts.put("module.member", "true");
            facts.put("legal.telecom-business", "yes");
            String telecom = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(plain)
                    .contains("그 신고의 처리를 마칠 때까지 그 내용과 작성자 정보(비회원이 쓴 것이면 닉네임과 통지용 이메일 주소, 접속 정보를 변환한 값)를 보관한 뒤",
                            "알리기 위한 것이며(「정보통신망 이용촉진 및 정보보호 등에 관한 법률」 제44조의2제2항), 보관하는 동안에는",
                            "신고된 게시물·댓글의 주소와 번호")
                    .doesNotContain("제22조의5제1항");
            assertThat(telecom).contains("작성자 정보(회원이 쓴 것이면 회원 번호, 비회원이 쓴 것이면",
                    "제44조의2제2항, 「전기통신사업법」 제22조의5제1항), 보관하는 동안에는");
        }

        @Test
        @DisplayName("회원 행은 회원이 한 일의 기록과 보관 기간을, IP 차단 행은 IP를 남기는 기록과 횟수 제한을, 표 뒤에는 메일 발송 대기를 적는다")
        void draft_auditAndTransientRecords_areDisclosed() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("module.member", "true");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("서비스 이용 기록(가입, 로그인, 정보 변경, 동의와 철회, 탈퇴의 일시와 회원 번호)",
                    "서비스 이용 기록은 3년 동안 보관한 뒤 파기합니다.",
                    "관리자 화면에 로그인하려고 한 접속의 기록은 3년 동안 보관한 뒤 파기합니다.",
                    "요청 횟수를 세는 데 사용하는 IP 주소는 세기 시작한 때부터 길어도 하루가 지나면 그 뒤 1시간 안에 지웁니다.",
                    "보내지 못하면 24시간(여러 사람에게 한꺼번에 보내는 이메일은 5일) 동안 다시 보내고", "보낸 일시와 결과를 30일 동안 보관한 뒤 파기합니다.");
        }

        @Test
        @DisplayName("사이트가 따로 받는 선택 동의는 동의마다 근거·이름·항목·보유 기간의 행을 두고, 아동용 안내에도 적는다")
        void draft_memberConsentItems_haveOwnRows() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("module.member", "true");
            facts.put("member.under-14", "guardian-consent");
            facts.put("member.consent.items", "site.member.department:site.member.phone");

            // When
            String privacy = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);
            facts.remove("member.consent.items");
            String without = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(privacy).contains("<td>「개인정보 보호법」 제15조제1항제1호(동의)</td>", "회원이 선택하여 따로 동의한 &quot;",
                    "회원이 동의를 철회하거나 회원 정보를 파기할 때까지.");
            assertThat(child).contains("따로 동의한 일에 써요: ", "따로 동의했을 때: ",
                    "따로 동의한 일에 쓰는 정보: 동의를 취소하거나 회원에서 탈퇴할 때까지", "회원이 한 일의 기록: 3년.");
            assertThat(without).doesNotContain("회원이 선택하여 따로 동의한");
        }

        @Test
        @DisplayName("내부 관리계획 13호는 백업을 두지 않으면(0일) 백업에 남은 것을 말하지 않는다")
        void draft_planWithoutBackup_omitsBackupRemainder() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("retention.backup-days", "30");
            String withBackup = templates.draft(PolicyKind.INTERNAL_PLAN, facts, PROCESSOR);
            facts.put("retention.backup-days", "0");

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, facts, PROCESSOR);

            // Then
            assertThat(withBackup).contains("재생할 수 없게 삭제한다(백업에 남은 것은");
            assertThat(html).contains("재생할 수 없게 삭제한다.")
                    .doesNotContain("백업에 남은 것은");
        }

        @ParameterizedTest(name = "{0}")
        // 내부 관리계획의 빈 초안에는 목록이 없다
        @EnumSource(value = PolicyKind.class, names = "INTERNAL_PLAN", mode = EnumSource.Mode.EXCLUDE)
        @DisplayName("점으로 표시하는 목록의 글은 숫자와 점으로 시작하지 않는다(\"• 1. …\"로 보이지 않게)")
        void draft_bulletItems_doNotStartWithNumbers(PolicyKind kind) {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(kind, createAiTransferFacts("not-used"), PROCESSOR);

            // Then
            assertThat(html).contains("<li>")
                    .doesNotContainPattern("<li>(<p>)?\\s*\\d+\\.");
        }

        @Test
        @DisplayName("변경 항목의 예고 일수는 PolicyNotice의 권장 값(중대한 변경 30일, 그 밖 7일)이다")
        void draft_changes_usesNoticeDays() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).contains("특별한 사정이 없으면 중대한 변경은 시행 30일 전, 그 밖의 변경은 시행 7일 전에 알립니다");
        }

        @Test
        @DisplayName("파기 항목은 삭제한 개인정보가 백업에 남는 기간을 ComplianceDefaults의 백업 보관 기간(60일)으로 밝힌다")
        void draft_destruction_disclosesBackupRetention() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html + " " + ComplianceDefaults.BACKUP_RETENTION_MAX)
                    .contains("삭제한 개인정보는 장애 복구용 백업에 [작성 필요: 백업 보관 기간(서버를 관리하는 담당자에게 확인한다).")
                    .endsWith(" P60D");
        }

        @Test
        @DisplayName("14세 미만 가입을 법정대리인 동의로 켠 회원 사이트에만 아동 항목을 둔다")
        void draft_guardianConsent_addsChildrenSection() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String blocked = templates.draft(PolicyKind.PRIVACY_POLICY,
                    Map.of("module.member", "enabled", "member.under-14", "block"), PROCESSOR);
            String allowed = templates.draft(PolicyKind.PRIVACY_POLICY,
                    Map.of("module.member", "enabled", "member.under-14", "guardian-consent"), PROCESSOR);

            // Then
            assertThat(List.of(blocked.contains("<h2>14세 미만 아동의 개인정보 처리에 관한 사항</h2>"),
                    allowed.contains("<h2>14세 미만 아동의 개인정보 처리에 관한 사항</h2>"))).containsExactly(false, true);
        }

        @Test
        @DisplayName("아동 항목은 사실이 준 확인 방법과 \"만 14세 미만 확인됨\" 계정의 동의 기한, 법정대리인의 권리와 만 14세 뒤의 권리를 적는다")
        void draft_guardianFact_fillsMethodAndDeadline() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, Map.of("module.member", "enabled",
                    "member.under-14", "guardian-consent", "member.under-14.guardian", "phone-identity;PT240H"),
                    PROCESSOR);

            // Then
            assertThat(html).contains("다음 방법으로 확인합니다: 법정대리인의 본인확인(휴대전화 인증)", "아동의 가입 정보를 받기 전에, 같은 화면에서 먼저",
                    "아동이 탈퇴하는 등 개인정보가 필요 없게 될 때까지 보관합니다", "10일 안에 법정대리인의 동의를 받지 못하면", "동의한 적이 없다는 이의가 있으면",
                    "아동이 만 14세가 되면 본인이 직접");
        }

        @Test
        @DisplayName("처리방침의 아동 항목은 쉬운 안내 절 대신 아동용 개인정보 안내의 공개 주소로 가는 링크 한 줄을 둔다")
        void draft_guardianFact_linksToChildPrivacy() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY,
                    Map.of("module.member", "enabled", "member.under-14", "guardian-consent"), PROCESSOR);

            // Then
            assertThat(html).contains("<a href=\"/privacy/children\">아동용 개인정보 안내</a>")
                    .doesNotContain("어린이를 위한 쉬운 안내");
        }

        @Test
        @DisplayName("로그인 유지를 켠 회원 사이트는 자동 수집 장치에 로그인 유지 쿠키와 그 기간을 적는다")
        void draft_keepLogin_addsCookieWithPeriod() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY,
                    Map.of("module.member", "enabled", "member.keep-login", "P30D"), PROCESSOR);

            // Then
            assertThat(html).contains("로그인 유지 쿠키: 회원이 로그인할 때", "최대 30일 동안");
        }

        @Test
        @DisplayName("로그인 유지가 꺼져 있으면 로그인 유지 쿠키를 적지 않는다")
        void draft_keepLoginOff_omitsCookie() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY,
                    Map.of("module.member", "enabled", "member.keep-login", "off"), PROCESSOR);

            // Then
            assertThat(html).doesNotContain("로그인 유지 쿠키");
        }

        @Test
        @DisplayName("불법촬영물 정식 신고를 받으면 신고인 정보의 행(동의, 처리 완료일부터 사실의 보유 기간)을 적는다")
        void draft_illegalFilmingReporter_addsRow() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY,
                    Map.of("report.illegal-filming-reporter", "P3Y;consent-1"), PROCESSOR);

            // Then
            assertThat(html).contains("성명, 전화번호(휴대폰), 이메일 주소, 생년월일(선택)", "<td>처리 완료일부터 3년</td>");
        }

        @Test
        @DisplayName("심의 요청 때 제공하는 곳이 방송미디어통신심의위원회면 제3자 제공 항목에 적는다")
        void draft_reviewProvision_addsThirdParty() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, Map.of("report.review-provision", "kcsc"),
                    PROCESSOR);

            // Then
            assertThat(html).contains("<td>방송미디어통신심의위원회</td>", "아래의 경우 말고는",
                    "<td>「전기통신사업법 시행령」 제30조의5제3항(같은 시행령 별지 서식의 안내)</td>");
        }

        @Test
        @DisplayName("심의를 요청하지 않는 사이트는 정식 신고서를 받아도 처리방침과 아동용 안내에 위원회 제공을 적지 않는다")
        void draft_noReviewProvision_hasNoCommission() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = Map.of("report.illegal-filming-reporter", "P3Y;consent-1-no-review");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR) + templates.draft(
                    PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("유통 신고·삭제요청의 접수와 처리")
                    .doesNotContain("방송미디어통신심의위원회");
        }

        @Test
        @DisplayName("신고인 정보의 사실 값에 기간이 없으면 기본 보유 기간(처리 완료일부터 3년)을 적는다")
        void draft_illegalFilmingReporterWithoutPeriod_usesDefault() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY,
                    Map.of("report.illegal-filming-reporter", "on"), PROCESSOR);

            // Then
            assertThat(html).contains("<td>처리 완료일부터 3년</td>");
        }

        @Test
        @DisplayName("권리침해 신고에서 비회원 이메일을 받으면 그 행을 적고, 날 단위의 시간 기간은 날로 적는다")
        void draft_rightsEmail_addsRowWithDays() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY,
                    Map.of("report.rights-email", "PT120H;consent-1"), PROCESSOR);

            // Then
            assertThat(html).contains("이메일 주소(회원이 아닌 신고인이 입력한 경우)", "<td>처리 완료일부터 5일</td>");
        }

        @Test
        @DisplayName("비회원 댓글을 받으면 처리 목적 표에 그 행을 적고 접속 정보 해시의 보관 기간을 날로 적는다")
        void draft_commentGuest_addsRowWithIpHashDays() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, Map.of("comment.guest",
                    "nickname,password-hash,ip-hash,email-optional,reply-notice-optional", "comment.ip-hash-retention",
                    "PT168H"), PROCESSOR);

            // Then
            assertThat(html).contains("비회원 댓글의 게시와 본인 수정·삭제",
                    "답글 알림(따로 동의한 경우)",
                    "<td>댓글을 삭제할 때까지(접속 정보는 작성일부터 7일). 신고가 접수되어 처리 중인 댓글은 표 아래에 적은 대로 신고 처리가 끝날 때까지 보관합니다. 이메일 주소는 본인이 지우면 그때 파기하고, 답글 알림은 끄면 그때부터 보내지 않습니다. 인증하지 않은 이메일 주소는 저장하지 않으며, 인증 확인에 사용하는 값(주소를 되돌릴 수 없게 변환한 값)은 인증 뒤 30분이 지나거나, 인증하지 않은 채 인증 코드의 기한이 지나면 그 뒤 1시간 안에 지웁니다. 같은 주소로 인증 코드와 삭제 확인 링크를 보낸 횟수를 세는 값(주소를 되돌릴 수 없게 변환한 값)은 세기 시작한 때부터 하루가 지나면 그 뒤 1시간 안에 지웁니다.</td>");
        }

        @Test
        @DisplayName("비회원 댓글이 없으면 그 행을 적지 않는다")
        void draft_noCommentGuest_omitsRow() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, Map.of("comment.member", "on"), PROCESSOR);

            // Then
            assertThat(html).doesNotContain("비회원 댓글의 게시와 본인 수정·삭제");
        }

        @ParameterizedTest
        @CsvSource({"comment.guest, nickname", "member.signup-mode, open"})
        @DisplayName("이메일 인증 코드를 쓰는 사이트(비회원 댓글, 회원)는 세션 쿠키의 쓰임에 코드를 요청한 브라우저의 확인을 적는다")
        void draft_emailCode_addsBrowserCheckToSessionCookie(String fact, String value) {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String privacy = templates.draft(PolicyKind.PRIVACY_POLICY, Map.of(fact, value), PROCESSOR);
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, Map.of(fact, value), PROCESSOR);

            // Then
            assertThat(privacy).contains("이메일 인증 코드를 요청한 브라우저의 확인");
            assertThat(child).contains("이메일로 받은 인증 번호를 넣는 사람이");
        }

        @Test
        @DisplayName("이메일 인증 코드를 쓰지 않는 사이트는 세션 쿠키의 쓰임에 로그인과 위조 요청 방지만 적는다")
        void draft_noEmailCode_keepsPlainSessionCookie() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String privacy = templates.draft(PolicyKind.PRIVACY_POLICY, Map.of(), PROCESSOR);
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, Map.of(), PROCESSOR);

            // Then
            assertThat(privacy).contains("세션 쿠키: 로그인 상태 유지와, 다른 사이트가")
                    .doesNotContain("이메일 인증 코드를 요청한 브라우저");
            assertThat(child).contains("로그인한 상태를 기억해요.")
                    .doesNotContain("이메일로 받은 인증 번호를 넣는 사람이");
        }

        @Test
        @DisplayName("권리침해 신고인 이메일의 사실 값에 기간이 없으면 보유 기간은 작성할 자리다")
        void draft_rightsEmailWithoutPeriod_leavesPlaceholder() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, Map.of("report.rights-email", "on"), PROCESSOR);

            // Then
            assertThat(html).contains("[작성 필요: 권리침해 신고인 이메일 주소의 보유 기간]");
        }

        @Test
        @DisplayName("이용·제공 내역 통지 대상인 회원 사이트는 권리 항목에 통지 주기와 세 가지 거부 방법(내 정보, 메일 링크, 전화·서면 요청)을 적는다")
        void draft_usageNoticeTargetWithMember_listsThreeRefusalWays() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, Map.of("module.member", "enabled",
                    "privacy.usage-notice", "target"), PROCESSOR);

            // Then
            assertThat(html).containsSubsequence("<h2>정보주체와 법정대리인의 권리·의무 및 행사방법에 관한 사항</h2>",
                    "제20조의2에 따라", "1년에 1회 이상", "화면에서 통지를 받지 않도록",
                    "링크로 선택할 수 있습니다", "전화, 서면, 이메일 등으로 데모재단");
        }

        @Test
        @DisplayName("회원 모듈이 없는 통지 대상 사이트는 전화·서면 요청만 거부 방법으로 적는다")
        void draft_usageNoticeTargetWithoutMember_listsRequestOnly() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, Map.of("privacy.usage-notice", "target"),
                    PROCESSOR);

            // Then
            assertThat(html).contains("전화, 서면, 이메일 등으로 데모재단")
                    .doesNotContain("화면에서 통지를 받지 않도록", "링크로 선택할 수 있습니다");
        }

        @Test
        @DisplayName("통지 대상이 아니면 이용·제공 내역 통지 문단을 넣지 않는다")
        void draft_notUsageNoticeTarget_omitsNotice() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, Map.of("module.member", "enabled"), PROCESSOR);

            // Then
            assertThat(html).doesNotContain("제20조의2");
        }

        @Test
        @DisplayName("AI 모듈을 켜면 생성형 AI 부록과 AI 공급자의 위탁·국외 이전 자리를 둔다")
        void draft_aiProvider_addsAppendixAndTransfer() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, Map.of("ai.provider", "anthropic",
                    "ai.visitor-assistant", "true", "ai.admin-assistant", "false", "ai.tasks", ""), PROCESSOR);

            // Then
            assertThat(html).contains("<h2>생성형 AI 서비스의 개인정보 처리에 관한 사항</h2>", "방문자 AI:",
                    "[작성 필요: AI 서비스 제공 업체의 법인 이름]", "[작성 필요: AI 서비스 제공 업체의 법인 이름과 연락처]")
                    .doesNotContain("anthropic");
        }

        @Test
        @DisplayName("사이트가 위탁·국외 이전 칸을 적으면 그 값으로 수탁자·국외 이전 표와 학습 활용 문장을 채우고 AI 공급자의 작성할 자리를 남기지 않는다")
        void draft_aiTransferFacts_fillsTransferCells() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createAiTransferFacts("not-used"), PROCESSOR);

            // Then
            assertThat(html).contains("<td>Anthropic, PBC</td>", "Anthropic, PBC (연락처: privacy@example.com)",
                    "미국. 이전 시기와 방법: AI 기능을 이용할 때마다 암호화된 네트워크로 전송", "보유 기간: 입력 후 30일 보관 뒤 삭제",
                    "제28조의8제1항제3호", "AI 서비스 제공 업체도 계약 조건에 따라 입력한 내용을 AI 모델 학습에 사용하지 않습니다")
                    .doesNotContain("anthropic", "[작성 필요: AI 서비스 제공 업체", "[작성 필요: 「개인정보 보호법」");
        }

        @Test
        @DisplayName("AI 공급자가 학습에 쓴다고 적으면 그 사실과 덧붙인 설명(거부 방법)을 적는다")
        void draft_aiTrainingUsed_writesUsedSentenceAndNote() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createAiTransferFacts("used");
            facts.put("ai.transfer.training-note", "공급자의 설정 화면에서 거부할 수 있습니다");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("다만 AI 서비스 제공 업체는 계약 조건에 따라 입력한 내용을 AI 모델 학습에 사용할 수 있습니다",
                    "학습 활용에 관한 안내: 공급자의 설정 화면에서 거부할 수 있습니다");
        }

        @Test
        @DisplayName("연락처와 법적 근거를 적지 않으면 그 칸만 작성할 자리로 남는다")
        void draft_aiTransferWithoutContact_leavesContactPlaceholder() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createAiTransferFacts("not-used");
            facts.remove("ai.transfer.contact");
            facts.remove("ai.transfer.basis");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("Anthropic, PBC (연락처: [작성 필요: AI 서비스 제공 업체의 개인정보 문의 연락처])",
                    "[작성 필요: 「개인정보 보호법」 제28조의8제1항의 해당 호]");
        }

        @Test
        @DisplayName("대체 텍스트 제안이 이미지를 보내면 국외 이전 항목에 이미지를 적는다")
        void draft_altTextImages_listsImagesAsTransferredItem() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY,
                    Map.of("ai.provider", "anthropic", "ai.tasks", "alt-text", "ai.alt-text-images", "true"),
                    PROCESSOR);

            // Then
            assertThat(html).contains("AI 기능에 입력한 글, 대체 텍스트 제안을 요청한 이미지");
        }

        @Test
        @DisplayName("공개 폼이 개인정보를 받으면 그 폼의 행을 두고 보유 기간은 폼의 값으로 적는다")
        void draft_personalDataForm_addsFormRow() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY,
                    Map.of("form.inquiry.personal-data", "true", "form.inquiry.retention", "P1Y",
                            "form.survey.personal-data", "false"),
                    PROCESSOR);

            // Then
            assertThat(html).contains("[작성 필요: &quot;inquiry&quot; 양식의 처리 목적]", "<td>제출한 날부터 1년</td>")
                    .doesNotContain("survey");
        }

        @Test
        @DisplayName("내부 관리계획은 18개 호를 번호 순으로 두고, 모든 관리자에게 알린다는 머리말로 시작한다")
        void draft_internalPlan_hasEighteenNumberedSections() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).startsWith("<p>이 문서는 「개인정보의 안전성 확보조치 기준」 제4조에 따른")
                    .containsSubsequence("<h2>1. 보호 조직 구성·운영</h2>", "<h2>4. 취급자 관리·감독·교육</h2>",
                            "<h2>14. 유출사고 대응 계획</h2>", "<h2>18. 그 밖에 필요한 사항</h2>");
        }

        @Test
        @DisplayName("내부 관리계획의 4호 교육은 고시 제4조 ②의 세 요소로 작성할 자리를 나눈다")
        void draft_internalPlan_splitsEducationIntoThree() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).containsSubsequence("[작성 필요: 교육의 목적과 대상", "[작성 필요: 교육 내용",
                    "[작성 필요: 교육 일정과 방법(연 1회 이상)]");
        }

        @Test
        @DisplayName("내부 관리계획은 설정이 없으면 기본값(세션 15분)을, 법정 값(유출 통지 72시간)은 ComplianceDefaults의 값을 문장에 넣는다")
        void draft_internalPlan_usesComplianceValues() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).contains("15분 동안 업무 처리가 없으면 자동으로 로그아웃시킨다", "72시간 안에 정보주체에게 알리고");
        }

        @Test
        @DisplayName("운영을 맡긴 경우의 문장(1·3·6·7·8·14·16호)은 도우미의 칸이 만들므로 템플릿에 작성할 자리로 두지 않는다")
        void draft_internalPlan_leavesAgencyLinesToHelper() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).doesNotContain("운영을 맡겼으면");
        }

        @Test
        @DisplayName("내부 관리계획은 사이트가 바꾼 설정값(관리자 비활동 만료, 장기 미사용 안내, 권한 점검 간격)을 상수 대신 쓴다")
        void draft_internalPlan_usesConfiguredValues() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = Map.of(PolicyTemplates.AUTH_ADMIN_IDLE_TIMEOUT, "PT10M",
                    PolicyTemplates.REVIEW_DORMANT_ACCOUNT_NOTICE, "P120D", PolicyTemplates.REVIEW_ACCOUNT_MAX_INTERVAL,
                    "P3M");

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, facts, PROCESSOR);

            // Then
            assertThat(html).contains("10분 동안 업무 처리가 없으면 자동으로 로그아웃시킨다", "마지막 로그인 뒤 120일", "최대 3개월마다");
        }

        @Test
        @DisplayName("AI 모듈을 켠 사이트의 내부 관리계획은 AI 취약점 점검과 위험 관리 문장을 더한다")
        void draft_internalPlanWithAi_addsAiLines() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, Map.of("ai.provider", "anthropic"), PROCESSOR);

            // Then
            assertThat(html).contains("프롬프트 인젝션", "AI 프라이버시 리스크 관리 모델", "생성형 인공지능(AI) 개발·활용을 위한 개인정보 처리 안내서");
        }

        @Test
        @DisplayName("코어만 있는 사이트의 내부 관리계획에는 작성할 자리가 22곳 있다(운영을 맡긴 경우의 문장은 모두 도우미의 칸이 만든다, 16호의 수탁자·재수탁자 칸 둘, 점검 기록 보관 기간의 이유 칸 포함)")
        void draft_internalPlan_hasNineteenPlaceholders() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(PolicyDocuments.placeholders(html)).isEqualTo(22);
        }
    }

    /** 사이트 설정에 보호책임자·담당부서·열람 청구 접수 부서를 모두 적은 값(초안 템플릿에만 넘기는 값). */
    private static Map<String, String> createContactFacts() {
        Map<String, String> facts = new HashMap<>(createCoreFacts());
        facts.put(PolicyContacts.DRAFT_OFFICER_NAME, "김하늘");
        facts.put(PolicyContacts.DRAFT_OFFICER_TITLE, "사무국장");
        facts.put(PolicyContacts.DRAFT_OFFICER_PHONE, "02-123-4567");
        facts.put(PolicyContacts.DRAFT_OFFICER_EMAIL, "privacy@example.org");
        facts.put(PolicyContacts.DRAFT_OFFICER_DEPARTMENT, "사무국");
        facts.put(PolicyContacts.DRAFT_ACCESS_DEPARTMENT, "민원실");
        facts.put(PolicyContacts.DRAFT_ACCESS_CONTACT, "02-000-4568");
        return facts;
    }

    /** 처리방침의 보호책임자 항목: 그 제목부터 다음 제목(권익침해 구제방법) 앞까지. */
    private static String officerSection(String html) {
        int start = html.indexOf("<h2>개인정보 보호책임자의 성명");
        int end = html.indexOf("<h2>정보주체의 권익침해에 대한 구제방법</h2>");
        assertThat(start).as("보호책임자 항목").isNotNegative();
        return html.substring(start, end);
    }

    @Nested
    @DisplayName("draft 테스트: 사이트 설정의 공용 값")
    class DraftContactsTest {

        @Test
        @DisplayName("보호책임자·담당부서·접수 부서를 사이트 설정에 적었으면 처리방침의 그 자리를 채운다")
        void draft_contactsSet_fillsOfficerAndDepartments() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createContactFacts(), PROCESSOR);

            // Then
            assertThat(html).contains("개인정보 보호책임자: 김하늘(사무국장), 전화번호 02-123-4567, 이메일 privacy@example.org")
                    .contains("개인정보 보호 담당부서(고충 처리): 사무국, 전화번호 02-123-4567, 이메일 privacy@example.org")
                    .contains("열람청구를 접수·처리하는 부서: 민원실(02-000-4568)")
                    .doesNotContain("작성 필요: 성명, 직위")
                    .doesNotContain("작성 필요: 열람청구를 접수");
        }

        @Test
        @DisplayName("권장 값(이메일)만 비었으면 작성할 자리 없이 그 값만 빠진다")
        void draft_officerEmailMissing_dropsOnlyThatValue() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.remove(PolicyContacts.DRAFT_OFFICER_EMAIL);

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(officerSection(html)).contains("개인정보 보호책임자: 김하늘(사무국장), 전화번호 02-123-4567</p>")
                    .contains("개인정보 보호 담당부서(고충 처리): 사무국, 전화번호 02-123-4567</p>")
                    .doesNotContain("이메일", "[작성 필요");
        }

        @Test
        @DisplayName("성명만 적고 부서·직위가 없으면 보호책임자 줄만 쓰고 ②도 보호책임자로 안내한다")
        void draft_nameOnly_writesOfficerLineOnly() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.remove(PolicyContacts.DRAFT_OFFICER_TITLE);
            facts.remove(PolicyContacts.DRAFT_OFFICER_DEPARTMENT);

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(officerSection(html))
                    .contains("<li><p>개인정보 보호책임자: 김하늘, 전화번호 02-123-4567, 이메일 privacy@example.org</p></li>")
                    .contains("아래와 같이 개인정보 보호책임자를 지정하고 있습니다")
                    .contains("관한 사항을 개인정보 보호책임자에게 문의하실 수 있습니다")
                    .doesNotContain("개인정보 보호 담당부서(고충 처리)", "[작성 필요");
        }

        @Test
        @DisplayName("성명 없이 부서만 적었으면 부서 줄과 부서가 맡는다는 ①, 담당부서로 묻는 ②를 쓴다")
        void draft_departmentOnly_writesDepartmentSentences() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.remove(PolicyContacts.DRAFT_OFFICER_NAME);
            facts.remove(PolicyContacts.DRAFT_OFFICER_TITLE);

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(officerSection(html)).contains("불만처리 및 피해구제 등을 아래 부서에서 맡고 있습니다.")
                    .contains("<li><p>개인정보 보호 담당부서(고충 처리): 사무국, 전화번호 02-123-4567, 이메일 privacy@example.org</p></li>")
                    .contains("관한 사항을 담당부서로 문의하실 수 있습니다")
                    .doesNotContain("<li><p>개인정보 보호책임자:", "[작성 필요");
        }

        @Test
        @DisplayName("성명과 부서를 모두 비웠으면 법정 최소가 빠진 것이라 한 칸의 작성할 자리로 남는다")
        void draft_noIdentity_leavesOnePlaceholder() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.remove(PolicyContacts.DRAFT_OFFICER_NAME);
            facts.remove(PolicyContacts.DRAFT_OFFICER_TITLE);
            facts.remove(PolicyContacts.DRAFT_OFFICER_DEPARTMENT);

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(officerSection(html)).contains("<li><p>개인정보 보호책임자: [작성 필요: 개인정보 보호책임자의 성명이나 개인정보 보호 담당부서의 "
                    + "이름, 그리고 전화번호나 이메일 주소]</p></li>");
        }

        @Test
        @DisplayName("성명은 있는데 전화번호와 이메일이 모두 없으면 연락처를 작성할 자리로 남긴다")
        void draft_noContact_leavesContactPlaceholder() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.remove(PolicyContacts.DRAFT_OFFICER_PHONE);
            facts.remove(PolicyContacts.DRAFT_OFFICER_EMAIL);
            facts.remove(PolicyContacts.DRAFT_OFFICER_DEPARTMENT);

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(officerSection(html)).contains(
                    "<li><p>개인정보 보호책임자: 김하늘(사무국장), [작성 필요: 개인정보 보호책임자나 담당부서의 전화번호 또는 이메일 주소]</p></li>");
        }

        @Test
        @DisplayName("열람 청구 접수 부서가 없으면 ⑥이 보호책임자 항목의 연락처로 안내하고 작성할 자리를 남기지 않는다 (표준지침 제19조 16호)")
        void draft_noAccessDepartment_pointsToOfficer() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.remove(PolicyContacts.DRAFT_ACCESS_DEPARTMENT);
            facts.remove(PolicyContacts.DRAFT_ACCESS_CONTACT);

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("⑥ 개인정보의 열람청구를 접수·처리하는 부서: 따로 두지 않고 아래 &quot;개인정보 보호책임자&quot; 항목의 연락처에서 "
                    + "접수·처리합니다.")
                    .doesNotContain("[작성 필요: 열람");
        }

        @Test
        @DisplayName("열람 청구 접수 부서의 연락처가 없으면 부서 이름만 적는다")
        void draft_accessDepartmentWithoutContact_writesNameOnly() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.remove(PolicyContacts.DRAFT_ACCESS_CONTACT);

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("열람청구를 접수·처리하는 부서: 민원실. 정정·삭제")
                    .doesNotContain("민원실(");
        }

        @Test
        @DisplayName("아동용 안내도 열람 청구 접수 부서가 없으면 보호책임자의 연락처를 요청하는 곳으로 적고 적은 연락처만 잇는다")
        void draft_childWithoutAccessDepartment_usesOfficerContact() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.put("member.under-14", "guardian-consent");
            facts.remove(PolicyContacts.DRAFT_ACCESS_DEPARTMENT);
            facts.remove(PolicyContacts.DRAFT_ACCESS_CONTACT);
            facts.remove(PolicyContacts.DRAFT_OFFICER_EMAIL);

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("요청하는 곳: 전화 02-123-4567</p>")
                    .contains("물어보세요: 전화 02-123-4567</p>")
                    .doesNotContain("[작성 필요: 개인정보 보호책임자나 담당 부서의 연락처");
        }

        @Test
        @DisplayName("아동용 안내의 요청하는 곳과 물어볼 곳도 같은 값으로 채운다")
        void draft_childWithContacts_fillsRightsAndHelp() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.put("member.under-14", "guardian-consent");

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("요청하는 곳: 민원실(02-000-4568)")
                    .contains("물어보세요: 전화 02-123-4567, 이메일 privacy@example.org");
        }

        @Test
        @DisplayName("내부 관리계획 2호에 보호책임자의 성명·직위를 적고 지정 근거만 작성할 자리로 남긴다")
        void draft_planWithOfficer_namesOfficer() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, createContactFacts(), PROCESSOR);

            // Then
            assertThat(html).contains("보호책임자: 김하늘(사무국장)")
                    .contains("[작성 필요: 보호책임자의 지정 근거(「개인정보 보호법 시행령」 제32조의 요건에")
                    .doesNotContain("[작성 필요: 보호책임자의 성명, 직위");
        }

        @Test
        @DisplayName("백업 보관 날수가 설정에 있으면 처리방침·아동용 안내·내부 관리계획의 백업 문장을 그 날수로 채운다")
        void draft_backupDaysSet_fillsBackupSentences() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.put(RetentionChoices.FACT_BACKUP_DAYS, "30");
            facts.put("member.under-14", "guardian-consent");

            // When
            String privacy = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);
            String plan = templates.draft(PolicyKind.INTERNAL_PLAN, facts, PROCESSOR);

            // Then
            assertThat(List.of(privacy.contains("장애 복구용 백업에 최대 30일 남았다가"),
                    child.contains("복사본(백업)에 남은 정보도 30일이 지나면 함께 지워져요"),
                    plan.contains("백업에 최대 30일 남았다가"), privacy.contains("[작성 필요: 백업 보관 기간"),
                    plan.contains("[작성 필요: 백업의 보관 기간"))).containsExactly(true, true, true, false, false);
        }

        @Test
        @DisplayName("백업이 없으면(0) 백업 문장을 넣지 않는다")
        void draft_noBackup_omitsBackupSentence() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.put(RetentionChoices.FACT_BACKUP_DAYS, "0");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("③ 파기절차: 정해진 보유 기간이 지나면 시스템이 매일 자동으로 파기하고 파기 기록을 남깁니다. 복구한 뒤에도")
                    .doesNotContain("장애 복구용 백업");
        }

        @ParameterizedTest(name = "사실 {0}, 백업 {1}일이면 {2}")
        @CsvSource(textBlock = """
                , 60, 60일
                60, 0, 60일
                400, 400, 400일
                """)
        @DisplayName("다시 적용 기록을 두는 날수를 처리방침·아동용 안내·내부 관리계획에 밝히고, 백업이 없어도 적는다")
        void draft_replayRecords_disclosesDays(@Nullable String replayDays, String backupDays, String expected) {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.put(RetentionChoices.FACT_BACKUP_DAYS, backupDays);
            facts.put("member.under-14", "guardian-consent");
            if (replayDays != null) {
                facts.put(PolicyTemplates.RETENTION_REPLAY_DAYS, replayDays);
            }

            // When
            String privacy = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);
            String plan = templates.draft(PolicyKind.INTERNAL_PLAN, facts, PROCESSOR);

            // Then
            assertThat(privacy).contains("복구한 뒤에도 삭제와 동의 철회가 유지되도록 그 처리 사실의 기록(내부 관리번호와 처리 일시, 차단한 IP 주소이며 "
                    + "이름과 연락처는 포함하지 않습니다)을 최대 " + expected + " 두었다가 순차적으로 삭제합니다.</p>");
            assertThat(child).contains("기록(이름이나 연락처는 없어요)도 " + expected + " 동안 두었다가 지워요.");
            assertThat(plan).contains("서버와 서버 밖 저장소에 최대 " + expected + " 두었다가 삭제한다.");
        }

        @Test
        @DisplayName("차단한 IP 주소의 항목과 보유 기간을 처리방침의 표와 아동용 안내에 적는다")
        void draft_blockedIp_isDisclosed() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createContactFacts();
            facts.put("member.under-14", "guardian-consent");

            // When
            String privacy = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(privacy).contains("차단한 IP 주소(여러 주소를 묶어 차단한 경우 그 범위), 차단한 일시와 기한, 차단 사유",
                    "기한이 지난 차단은 매일 자동으로 삭제하고",
                    "차단·해제한 이력과 차단된 접속, 의심스러운 요청이라 거부한 접속, 관리자 화면에 로그인하려고 한 접속의 기록은 3년 동안 보관한 뒤 파기합니다");
            assertThat(child).contains("막은 인터넷 주소(IP 주소), 막은 때와 이유", "막기가 끝날 때까지(막았다는 기록은 3년)");
        }

        @Test
        @DisplayName("처리자 이름의 작성할 자리는 운영 주체의 종류를 따른다(영리면 상호)")
        void draft_commercialWithoutName_usesTradeNamePlaceholder() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("legal.organization-type", "commercial");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts);

            // Then
            assertThat(html).startsWith("<p>[작성 필요: 개인정보처리자의 이름(상호)]은(는) ");
        }

        @Test
        @DisplayName("공공기관 사이트의 처리자 이름 자리는 비영리와 같다")
        void draft_publicWithoutName_usesNonprofitPlaceholder() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("legal.organization-type", "public");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts);

            // Then
            assertThat(html).startsWith("<p>[작성 필요: 개인정보처리자의 이름(법인·단체 이름)]은(는) ");
        }
    }

    @Nested
    @DisplayName("childPrivacyAvailable 테스트")
    class ChildPrivacyAvailableTest {

        @Test
        @DisplayName("만 14세 미만 가입을 법정대리인 동의로 켠 사실이 있을 때만 아동용 안내를 쓸 수 있다")
        void childPrivacyAvailable_under14Fact_decides() {
            // Given
            Map<String, String> none = createCoreFacts();
            Map<String, String> blocked = Map.of("member.under-14", "block");
            Map<String, String> allowed = Map.of("member.under-14", "guardian-consent");

            // When
            List<Boolean> results = List.of(PolicyTemplates.childPrivacyAvailable(none),
                    PolicyTemplates.childPrivacyAvailable(blocked), PolicyTemplates.childPrivacyAvailable(allowed));

            // Then
            assertThat(results).containsExactly(false, false, true);
        }
    }

    @Nested
    @DisplayName("draft(CHILD_PRIVACY) 테스트")
    class ChildDraftTest {

        private static Map<String, String> createChildFacts() {
            return Map.of("module.member", "enabled", "member.under-14", "guardian-consent",
                    "member.under-14.guardian", "phone-identity;PT240H", "retention.visitor-access-log", "P3M");
        }

        @Test
        @DisplayName("아동용 안내는 작성지침 부록 2의 권장 항목을 쉬운 말 제목으로 차례대로 둔다")
        void draft_childPrivacy_hasEasyHeadingsInOrder() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, createChildFacts(), PROCESSOR);

            // Then
            assertThat(html).containsSubsequence("<h2>내 정보는 무엇에 이용되나요?</h2>", "<h2>어떤 정보를 받나요?</h2>",
                    "<h2>내 정보를 언제까지 보관(저장)하나요?</h2>", "<h2>내 정보는 어떻게 지우나요?</h2>",
                    "<h2>내 정보를 다른 곳에 주거나 맡기나요?</h2>", "<h2>내 정보가 다른 나라로 가나요?</h2>",
                    "<h2>내 정보를 어떻게 지키나요?</h2>", "<h2>홈페이지가 자동으로 모으는 정보가 있나요?</h2>",
                    "<h2>나는 어떤 권리가 있나요?</h2>", "<h2>도움이 필요하면 어디에 물어보나요?</h2>");
        }

        @Test
        @DisplayName("아동용 안내는 사이트의 사실(회원 탈퇴까지, 보호자 동의 기록과 만 14세 미만 확인 뒤 10일, 접속 로그 3개월, 백업 60일)로 기간을 채운다")
        void draft_childPrivacy_fillsPeriodsFromFacts() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, createChildFacts(), PROCESSOR);

            // Then
            assertThat(html).contains("회원 정보: 회원에서 탈퇴할 때까지", "보호자가 동의했다는 기록: 회원에서 탈퇴할 때까지",
                    "10일 안에 보호자가 동의하지 않으면 회원 정보와 쓴 글을 지워요",
                    "만 14세가 되었습니다&quot;를 눌러 알려 주세요",
                    "홈페이지에 들어올 때 남는 정보: 93일<", "예: &quot;60일이 지나면&quot;");
        }

        @Test
        @DisplayName("아동용 안내의 파기 항목은 법원·수사기관의 요청이나 법에 따라 그때의 내용을 따로 보관하고 고치거나 지우거나 탈퇴해도 남았다가 끝나면 지운다고 쉬운 말로 알린다")
        void draft_childPrivacy_destructionMentionsLegalPreservation() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, createChildFacts(), PROCESSOR);

            // Then
            assertThat(html).containsSubsequence("<h2>내 정보는 어떻게 지우나요?</h2>", "예: &quot;60일이 지나면&quot;",
                    "법원이나 경찰 같은 수사기관이 보관하라고 했거나 법에서 보관하라고 정한 정보는 그때의 내용을 따로 안전하게 보관해요. 나중에 글을 고치거나 지우거나 탈퇴해도 따로 보관한 내용은 그 기간이 끝날 때까지 남아 있고, 끝나면 바로 지워요.",
                    "종이에 적힌 정보는 잘게 자르거나 태워서 없애요.", "<h2>내 정보를 다른 곳에 주거나 맡기나요?</h2>");
        }

        @Test
        @DisplayName("아동용 안내는 처리방침으로 가는 링크와 권익침해 구제 기관의 연락처를 둔다")
        void draft_childPrivacy_linksPrivacyAndRemedy() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, createChildFacts(), PROCESSOR);

            // Then
            assertThat(html).contains("<a href=\"/privacy\">개인정보 처리방침 보기</a>", "1833-6972", "(국번없이) 118",
                    "(국번없이) 182");
        }

        @Test
        @DisplayName("아동용 안내에도 사이트가 쓸 자리가 남아 그대로는 시행할 수 없다")
        void draft_childPrivacy_hasPlaceholders() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, createChildFacts(), PROCESSOR);

            // Then
            assertThat(PolicyDocuments.placeholders(html)).isEqualTo(6);
        }

        @Test
        @DisplayName("AI 공급자가 있으면 아동용 안내도 다른 나라로 가는 정보와 맡긴 회사에 AI를 적는다")
        void draft_childPrivacyWithAi_mentionsOverseas() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, Map.of("member.under-14", "guardian-consent",
                    "ai.provider", "anthropic", "ai.visitor-assistant", "true"), PROCESSOR);

            // Then
            assertThat(html).contains("다른 나라에 있는 AI 회사로 보내져요", "AI 도우미로 여러분의 질문에 답해요",
                    "[작성 필요: AI 서비스 제공 업체가 있는 나라와 회사 이름]")
                    .doesNotContain("anthropic");
        }

        @Test
        @DisplayName("사이트가 위탁·국외 이전 칸을 적으면 아동용 안내도 그 나라와 회사 이름을 적는다")
        void draft_childPrivacyWithAiTransfer_namesCountryAndRecipient() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createAiTransferFacts("not-used");
            facts.put("member.under-14", "guardian-consent");

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("AI 회사로 보내져요(미국에 있는 Anthropic, PBC)", "Anthropic, PBC: AI 도우미의 답을 만들어요")
                    .doesNotContain("anthropic", "AI 서비스 제공 업체");
        }
    }

    @Nested
    @DisplayName("운영 주체의 법적 성격 테스트")
    class LegalProfileTest {

        private static Map<String, String> createFacts(String sensitive, String telecom) {
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("module.member", "enabled");
            facts.put("legal.sensitive-membership", sensitive);
            facts.put("legal.telecom-business", telecom);
            return facts;
        }

        @Test
        @DisplayName("공공기관 전용인 개인정보파일 등록 현황 항목은 넣지 않는다")
        void draft_anyOrganization_omitsFileRegistrationSection() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createFacts("false", "no"), PROCESSOR);

            // Then
            assertThat(html).doesNotContain("개인정보파일 등록 현황");
        }

        @Test
        @DisplayName("부가통신사업 신고를 했으면 접속 로그를 통신비밀보호법에 따라 93일(약 3개월) 보관한다고 적는다")
        void draft_telecomBusiness_citesCommunicationsSecrecyAct() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createFacts("false", "yes"), PROCESSOR);

            // Then
            assertThat(html).contains("93일(약 3개월). 「통신비밀보호법」에 따라 보관한 뒤 파기합니다.", "제15조의2")
                    .doesNotContain("부정 이용 대응에 필요한 기간 동안");
        }

        @Test
        @DisplayName("부가통신사업자는 사이트가 적은 접속 로그 날수와 관계없이 93일(약 3개월)로 적는다")
        void draft_telecomYesWithChosenDays_staysAtLegalMinimum() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createFacts("false", "yes");
            facts.put("retention.visitor-access-log-days", "60");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<td>93일(약 3개월). 「통신비밀보호법」에 따라 보관한 뒤 파기합니다.</td>")
                    .doesNotContain("60일. 보안");
        }

        @Test
        @DisplayName("부가통신사업자가 아니면 사이트가 고른 접속 로그 날수와 보관 사유를 적는다")
        void draft_notTelecomWithChosenDays_writesChosenDays() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createFacts("false", "no");
            facts.put("retention.visitor-access-log-days", "60");

            // When
            String privacy = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            facts.put("member.under-14", "guardian-consent");
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(privacy).contains(
                    "<td>60일. 보안 사고의 원인 확인과 부정 이용 대응에 필요한 기간 동안 보관한 뒤 파기합니다.</td>",
                    "<td>보안 사고의 원인 확인과 부정 이용 대응(홈페이지 접속 기록)</td>")
                    .doesNotContain("통신비밀보호법", "약 3개월");
            assertThat(child).contains("홈페이지에 들어올 때 남는 정보: 60일<");
        }

        @Test
        @DisplayName("정보주체 요구·통지·제공 기록은 사이트가 고른 기간과 고른 이유를 적는다")
        void draft_privacyRecordsChoice_writesPeriodAndReason() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("retention.privacy-records", "P5Y");
            facts.put("retention.privacy-records-reason", "요구 처리에 관한 분쟁에 답하기 위해");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<td>요구한 사람의 이름과 연락처는 처리 결과를 알리면 바로 파기합니다. 그 밖의 항목은 처리를 마친 뒤 5년 동안 보관합니다. "
                    + "이 기간을 정한 이유: 요구 처리에 관한 분쟁에 답하기 위해</td>");
        }

        @Test
        @DisplayName("기록 기간을 고른 이유가 없으면(개발 구성) 이유를 작성할 자리로 둔다")
        void draft_privacyRecordsWithoutReason_leavesPlaceholder() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).contains("<td>요구한 사람의 이름과 연락처는 처리 결과를 알리면 바로 파기합니다. 그 밖의 항목은 처리를 마친 뒤 3년 동안 보관합니다. "
                    + "[작성 필요: 이 보관 기간을 정한 이유");
        }

        @Test
        @DisplayName("신고 기록은 신고 모듈이 낸 기간(사이트가 고른 처리 기록의 값)과 처리 기록의 이유를 적는다")
        void draft_reportRecordsChoice_writesPeriodAndReason() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("report.records", "P2Y;PT120H;P2Y");
            facts.put("retention.privacy-records-reason", "처리에 관한 문의에 답하기 위해");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html)
                    .contains("<td>처리 완료일부터 2년(접속 정보는 처리 완료일부터 5일). 아직 처리 중이거나,",
                            "그 조치가 끝날 때까지 보관합니다. 이 기간을 정한 이유: 처리에 관한 문의에 답하기 위해</td>",
                            "<td>「개인정보 보호법」 제15조제1항제6호(정당한 이익: 같은 사람이 거듭 신고했는지 확인, 처리에 관한 분쟁 대응)</td>")
                    .doesNotContain("제5조제4항");
        }

        @Test
        @DisplayName("사전조치의무사업자가 처리 기록을 3년보다 짧게 고르면 불법촬영물등 신고의 3년 보관을 신고 행에 붙인다")
        void draft_reportRecordsPreventiveShort_addsIllegalFilmingSentence() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("report.records", "P1Y;PT120H;P3Y");
            facts.put("legal.preventive-measure-operator", "yes");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html)
                    .contains("그 조치가 끝날 때까지 보관합니다. 불법촬영물등 신고(다른 사유로 접수됐다가 처리 중에 불법촬영물등으로 확인한 신고를 포함합니다)의 신고서와 처리결과는",
                            "제2호(법령상 의무 준수: 불법촬영물등 신고서와 처리결과의 보관,");
        }

        @Test
        @DisplayName("사전조치의무사업자라도 처리 기록을 3년 이상 고르면 불법촬영물등 신고의 3년 문장을 붙이지 않는다. 보관 의무는 그대로라 근거에는 법령상 의무를 함께 적는다")
        void draft_reportRecordsPreventiveLong_omitsIllegalFilmingSentence() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("report.records", "P3Y;PT120H;P3Y");
            facts.put("legal.preventive-measure-operator", "yes");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).doesNotContain("3년간 보관합니다")
                    .contains(
                            "처리에 관한 분쟁 대응), 제2호(법령상 의무 준수: 불법촬영물등 신고서와 처리결과의 보관, 「불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준」 제5조제4항)</td>");
        }

        @Test
        @DisplayName("기관 요청의 연락처·서류는 설정 파일의 달 수와 고른 이유를 적는다")
        void draft_legalRequestDocuments_writesMonthsAndReason() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("legal-request.documents", "P6M");
            facts.put("legal-request.documents-reason", "요청에 관한 문의에 답하기 위해");
            facts.put("retention.privacy-records", "P2Y");
            facts.put("retention.privacy-records-reason", "처리에 관한 분쟁에 대비하기 위해");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains(
                    "본인 확인 자료)는 요청·명령의 처리를 마친 날부터 6개월 동안 보관한 뒤 파기합니다. 이 기간을 정한 이유: 요청에 관한 문의에 답하기 위해",
                    "그 밖의 처리 경과 기록은 요청·명령의 처리를 마친 날부터 2년 동안 보관한 뒤 파기합니다. 이 기간을 정한 이유: 처리에 관한 분쟁에 대비하기 위해",
                    "선거의 후보자가 보낸 요청의 처리는 같은 항 제6호", "게시물의 삭제 등을 요청한 후보자(후보자가 되려는 사람 포함): 성명")
                    // 회원 모듈이 없는 사이트에는 게시물을 작성한 회원이 없다
                    .doesNotContain("작성한 회원의 번호", "작성 회원의 번호");
        }

        @Test
        @DisplayName("회원이 있는 사이트의 기관 요청 행은 대상 게시물을 작성한 회원의 번호와, 그 번호를 서류와 함께 또는 탈퇴한 때에 지운다고 적는다")
        void draft_legalRequestWithMembers_writesAuthorNumber() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("module.member", "true");
            facts.put("legal-request.documents", "P6M");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("그 게시물을 작성한 회원의 번호",
                    "처리 경과 기록에 있는 게시물 작성 회원의 번호는 요청·명령의 처리를 마친 날부터 6개월 동안 보관한 뒤 파기합니다.",
                    "게시물을 작성한 회원이 탈퇴하면 그 회원의 번호는 탈퇴할 때 삭제합니다.");
        }

        @Test
        @DisplayName("내부 관리계획 13호는 점검·이행 기록의 고른 기간과 이유, 감사 로그를 따르는 기록의 3년을 적는다")
        void draft_planReviewRecords_writesPeriodAndReason() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("retention.review-records", "P5Y");
            facts.put("retention.review-records-reason", "이행을 보이기 위해");

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, facts, PROCESSOR);

            // Then
            assertThat(html).contains("남긴 날부터 5년 보관한 뒤 파기한다(정한 이유: 이행을 보이기 위해)",
                    "감사 로그와 같이 3년 보관한 뒤 파기한다")
                    .doesNotContain("제5조제3항에 따라 3년");
        }

        @Test
        @DisplayName("점검 기록을 3년보다 짧게 고르면 13호에 정기 권한 점검 기록의 3년을 붙인다")
        void draft_planReviewRecordsShort_addsAccountReviewSentence() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("retention.review-records", "P1Y");

            // When
            String html = templates.draft(PolicyKind.INTERNAL_PLAN, facts, PROCESSOR);

            // Then
            assertThat(html).contains("남긴 날부터 1년 보관한 뒤 파기한다(정한 이유: [작성 필요: 점검·이행 기록의 보관 기간을 정한 이유",
                    "정기 권한 점검 기록은 개인정보의 안전성 확보조치 기준 제5조제3항에 따라 3년 보관한다.");
        }

        @Test
        @DisplayName("본문은 처리자로 줄여 부르지 않고 받은 운영 주체의 이름을 조사에 맞춰 쓴다")
        void draft_processorName_replacesAbbreviation() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createFacts("false", "no"));
            facts.put("member.under-14", "guardian-consent");

            // When
            String privacy = templates.draft(PolicyKind.PRIVACY_POLICY, facts, "사단법인 나라");
            String plan = templates.draft(PolicyKind.INTERNAL_PLAN, facts, "사단법인 나라");
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, facts, "사단법인 나라");

            // Then
            assertThat(privacy).startsWith("<p>사단법인 나라는 정보주체의 자유와 권리")
                    .contains("<p>사단법인 나라는 다음의 목적을 위하여")
                    .doesNotContain("처리자는", "처리자의", "@처리자@", "(이하 &quot;처리자");
            assertThat(plan).contains("제4조에 따른 사단법인 나라의 내부 관리계획이다")
                    .doesNotContain("@처리자@");
            assertThat(child).startsWith("<p>사단법인 나라는 어린이 여러분의");
        }

        @Test
        @DisplayName("운영 주체의 이름을 받지 않으면 그 자리마다 작성할 자리고 조사는 두 표기를 둔다")
        void draft_withoutProcessorName_leavesPlaceholders() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts());

            // Then
            assertThat(html).startsWith("<p>[작성 필요: 개인정보처리자의 이름(법인·단체 이름)]은(는) 정보주체의")
                    .doesNotContain("@처리자@");
        }

        @Test
        @DisplayName("회원 사실이 민감정보면 별도 동의로 처리하는 줄을 더한다")
        void draft_sensitiveMembership_addsSeparateConsentRow() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createFacts("true", "no"), PROCESSOR);

            // Then
            assertThat(html).contains("제23조제1항제1호(다른 개인정보의 처리와 별도로 받은 동의)");
        }

        @Test
        @DisplayName("회원 사실이 민감정보가 아니면 별도 동의 줄을 넣지 않는다")
        void draft_notSensitive_omitsSeparateConsentRow() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createFacts("false", "no"), PROCESSOR);

            // Then
            assertThat(html).doesNotContain("제23조제1항제1호");
        }
    }

    @Nested
    @DisplayName("초안 작성 도우미의 답으로 채우기 테스트")
    class FillTest {

        private static Map<String, String> createMemberFacts() {
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put("module.member", "enabled");
            facts.put("member.identity.providers", "nice");
            facts.put("member.identity.store", "DI");
            return facts;
        }

        @Test
        @DisplayName("답한 자리는 글로 바뀌고, 답하지 않은 자리는 [작성 필요]로 남으며 표시 글자는 남지 않는다")
        void draft_withTextFill_replacesOnlyAnswered() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, PolicyTemplates.Fill> fills = Map.of("privacy.entrustment.other.trustee",
                    PolicyTemplates.Fill.text("가나<메일>"));

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR, fills);

            // Then
            assertThat(html).contains("가나&lt;메일&gt;")
                    .contains("[작성 필요: 백업 보관 기간")
                    .doesNotContainPattern("[\\uE000-\\uE007]");
        }

        @Test
        @DisplayName("답이 없으면 답을 넘기지 않은 초안과 같다")
        void draft_withoutFills_sameAsBefore() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String plain = templates.draft(PolicyKind.PRIVACY_POLICY, createMemberFacts(), PROCESSOR);
            String filled = templates.draft(PolicyKind.PRIVACY_POLICY, createMemberFacts(), PROCESSOR, Map.of());

            // Then
            assertThat(filled).isEqualTo(plain)
                    .doesNotContainPattern("[\\uE000-\\uE007]");
            assertThat(PolicyDocuments.placeholders(plain)).isPositive();
        }

        @Test
        @DisplayName("없음을 고르면 자리와 앞의 구분 기호를 지우고, 행·문단 지우기는 그 행·문단만 지운다")
        void draft_withDrops_removesPlaceholderRowAndParagraph() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, PolicyTemplates.Fill> fills = Map.of("privacy.entrustment.other.trustee",
                    PolicyTemplates.Fill.drop(), "privacy.entrustment.identity.trustee",
                    PolicyTemplates.Fill.dropRow(), "privacy.entrustment.subcontract",
                    PolicyTemplates.Fill.dropParagraph(), "privacy.processing.other", PolicyTemplates.Fill.dropRow());

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createMemberFacts(), PROCESSOR, fills);

            // Then
            assertThat(html).doesNotContain("; </td>")
                    .doesNotContain("본인확인 업체의 법인 이름")
                    .doesNotContain("휴대전화 등을 이용한 본인확인")
                    .doesNotContain("재수탁자")
                    .doesNotContain("위 행에 없는 처리", "그 처리의 목적")
                    .doesNotContain("<p></p>")
                    .contains("필수: 이메일 주소");
        }

        @Test
        @DisplayName("답하지 않은 표에 없는 처리와 국외 이전은 표 안의 행으로 자리를 보이고, AI가 없는 사이트에도 같은 모양의 국외 이전 표를 둔다")
        void draft_unansweredRows_keepsPlaceholdersInTables() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR);

            // Then
            assertThat(html).containsPattern("<tr><td>\\[작성 필요: 위 행에 없는 처리[^<]*</td><td>\\[작성 필요: 그 처리의 목적]</td>")
                    .containsPattern("<caption>개인정보의 국외 이전</caption><tr><th>이전받는 자\\(연락처\\)</th>.*"
                            + "<tr><td>\\[작성 필요: 백업을 해외에 보관하는지]</td><td></td>");
        }

        @Test
        @DisplayName("국외 이전이 없다고 답하면 표를 두지 않고 이전하지 않는다고 적는다")
        void draft_noOtherOverseas_writesSentenceWithoutTable() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            for (String choice : List.of("overseas-backup", "overseas-backup.records", "overseas-hosting",
                    "overseas-relay", "overseas-mail", "overseas-other")) {
                facts.put("answer." + choice, "none");
            }

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("<p>데모재단은 개인정보를 국외로 이전하지 않습니다.</p>")
                    .doesNotContain("<caption>개인정보의 국외 이전</caption>");
        }

        @Test
        @DisplayName("국외 위탁이 없다고 답하면 위탁 항목에서 국외 이전 항목을 가리키는 문단을 빼고 재수탁자 문단의 번호를 당긴다")
        void draft_noOverseas_renumbersEntrustment() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> none = new HashMap<>(createCoreFacts());
            for (String choice : List.of("overseas-backup", "overseas-backup.records", "overseas-hosting",
                    "overseas-relay", "overseas-mail", "overseas-other")) {
                none.put("answer." + choice, "none");
            }
            Map<String, String> records = new HashMap<>(none);
            records.put("answer.overseas-backup.records", "rows");
            Map<String, String> ai = new HashMap<>(none);
            ai.put("ai.provider", "anthropic");

            // When
            String withoutOverseas = templates.draft(PolicyKind.PRIVACY_POLICY, none, PROCESSOR);
            String recordsOverseas = templates.draft(PolicyKind.PRIVACY_POLICY, records, PROCESSOR);
            String withAi = templates.draft(PolicyKind.PRIVACY_POLICY, ai, PROCESSOR);

            // Then
            assertThat(withoutOverseas).contains("<p>⑤ [작성 필요: ")
                    .doesNotContain("국외에 위탁하는 경우는");
            assertThat(List.of(recordsOverseas, withAi)).allSatisfy(html -> assertThat(html).contains(
                    "<p>⑤ 개인정보 처리업무를 국외에 위탁하는 경우는", "<p>⑥ [작성 필요: "));
        }

        @Test
        @DisplayName("문단의 자리에 넣은 표와 목록은 문단을 닫고 그 뒤에 두며, 빈 문단을 남기지 않고 꺾쇠를 글자로 바꾼다")
        void draft_withTableAndList_replacesParagraph() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, PolicyTemplates.Fill> privacy = Map.of("privacy.entrustment.subcontract",
                    PolicyTemplates.Fill.table("다음과 같습니다.", "재수탁자", List.of("수탁자", "재수탁자"),
                            List.of(List.of("가나", "<b>다라</b>"), List.of("마바", "사아"))));
            Map<String, PolicyTemplates.Fill> child = Map.of("child.overseas.other", PolicyTemplates.Fill.list(
                    "다른 나라로 보내요.", List.of("미국", "일본")), "child.sharing.trustees",
                    PolicyTemplates.Fill.items(
                            List.of("서버 관리", "이메일 보내기")));

            // When
            String privacyHtml = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR, privacy);
            String childHtml = templates.draft(PolicyKind.CHILD_PRIVACY, createCoreFacts(), PROCESSOR, child);

            // Then
            assertThat(privacyHtml)
                    .contains("<p>⑥ 다음과 같습니다.</p><table><caption>재수탁자</caption><tr><th>수탁자</th><th>재수탁자</th></tr>"
                            + "<tr><td>가나</td><td>&lt;b&gt;다라&lt;/b&gt;</td></tr><tr><td>마바</td><td>사아</td></tr></table>")
                    .doesNotContain("<p></p>");
            assertThat(childHtml).contains("<p>다른 나라로 보내요.</p><ul><li><p>미국</p></li><li><p>일본</p></li></ul>")
                    .contains("<li><p>서버 관리</p></li><li><p>이메일 보내기</p></li>")
                    .doesNotContain("<p></p>");
        }

        @Test
        @DisplayName("표의 칸에 둔 링크는 이름 있는 링크로 적고 주소의 앰퍼샌드를 바꾼다")
        void draft_withLinkedCell_writesAnchor() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, PolicyTemplates.Fill> fills = Map.of("privacy.entrustment.subcontract",
                    PolicyTemplates.Fill.linkedTable("다음과 같습니다.", "재수탁자", List.of("수탁자"), List.of(List.of(
                            new PolicyTemplates.Fill.Cell("가나의 재수탁자 목록", "https://gana.example/list?a=1&b=2")))));

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR, fills);

            // Then
            assertThat(html).contains(
                    "<td><a href=\"https://gana.example/list?a=1&amp;b=2\">가나의 재수탁자 목록</a></td>");
        }

        @Test
        @DisplayName("수탁자 행은 답한 행들로 바뀐다")
        void draft_withRows_replacesTrusteeRow() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, PolicyTemplates.Fill> fills = Map.of("privacy.entrustment.other.trustee",
                    PolicyTemplates.Fill.rows(List.of(List.of("가나클라우드", "서버 운영"),
                            List.of("다라메일", "이메일 발송"))));

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, createCoreFacts(), PROCESSOR, fills);

            // Then
            assertThat(html).contains("<tr><td>가나클라우드</td><td>서버 운영</td></tr><tr><td>다라메일</td><td>이메일 발송</td></tr>")
                    .doesNotContain("그 밖의 수탁자")
                    .doesNotContain("해당 수탁자의 위탁 업무");
        }

        @Test
        @DisplayName("열람 답변의 안내를 처리방침에도 표시하면 답변을 가리키는 글(\"이 응답\") 대신 처리방침용 문장을 쓰고, 운영 주체가 고친 글은 답변에 넣는 안내라고 밝혀 옮긴다")
        void draft_accessResponseNotice_isWrittenForThePolicy() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            facts.put(PolicyTemplates.RETENTION_ACCESS_RESPONSE_NOTICE, "INCLUDE");
            Map<String, String> customized = new HashMap<>(facts);
            customized.put(PolicyTemplates.RETENTION_ACCESS_RESPONSE_NOTICE_TEXT, "이 응답에는 일부 정보가 빠질 수 있습니다.");

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String custom = templates.draft(PolicyKind.PRIVACY_POLICY, customized, PROCESSOR);

            // Then
            assertThat(html).contains("<p>개인정보의 열람을 요구하신 분께 드리는 답변에는 관련 법률이 공개를 금지하거나 제한하는 정보")
                    .doesNotContain("이 응답");
            assertThat(custom).contains(
                    "<p>개인정보의 열람을 요구하신 분께 답변할 때 다음과 같이 안내합니다. &quot;이 응답에는 일부 정보가 빠질 수 있습니다.&quot;</p>");
        }

        @Test
        @DisplayName("16호의 \"그 밖의\" 구분은 따로 적는 수탁자가 있을 때만 쓰고, 처리방침에 적은 본인확인 업체도 적는다")
        void draft_plan16_listsKnownTrustees() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> answered = createMemberFacts();
            answered.put("answer.identity-trustee", "trustee");
            answered.put("answer.identity-trustee.text", "주식회사 가나인증");

            // When
            String core = templates.draft(PolicyKind.INTERNAL_PLAN, createCoreFacts(), PROCESSOR);
            String undecided = templates.draft(PolicyKind.INTERNAL_PLAN, createMemberFacts(), PROCESSOR);
            String written = templates.draft(PolicyKind.INTERNAL_PLAN, answered, PROCESSOR);

            // Then
            assertThat(core).contains("처리방침의 위탁 항목에 적은 수탁자: ")
                    .doesNotContain("그 밖의 수탁자", "본인확인 업체");
            assertThat(undecided).contains("아래에 따로 적은 업체를 제외한 나머지: ", "본인확인 업체를 처리방침의 위탁 항목에 적었으면");
            assertThat(written).contains("본인확인 업체(주식회사 가나인증)도 수탁자로서 이 호의 관리·감독 대상이다.");
        }

        @Test
        @DisplayName("초안에 남는 자리의 키를 모듈의 사실에 따라 찾는다")
        void placeholderKeys_dependsOnFacts() {
            // Given
            PolicyTemplates templates = createTemplates();

            // When
            Set<String> core = templates.placeholderKeys(PolicyKind.PRIVACY_POLICY, createCoreFacts());
            Set<String> member = templates.placeholderKeys(PolicyKind.PRIVACY_POLICY, createMemberFacts());

            // Then
            assertThat(core).contains("privacy.entrustment.other.trustee")
                    .doesNotContain("privacy.processing.identity.basis", "privacy.entrustment.identity.trustee");
            assertThat(member).contains("privacy.processing.identity.basis",
                    "privacy.entrustment.identity.trustee");
        }
    }

    @Nested
    @DisplayName("사이트가 회원 가입에 더한 항목 테스트")
    class MemberExtensionTest {

        private static PolicyTemplates createSiteTemplates() {
            StaticMessageSource site = new StaticMessageSource();
            site.addMessage("site.member.department", Locale.KOREAN, "소속");
            site.addMessage("site.member.phone", Locale.KOREAN, "연락처");
            site.addMessage("site.member.allergy", Locale.KOREAN, "알레르기");
            ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
            messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
            messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
            messages.setFallbackToSystemLocale(false);
            messages.setParentMessageSource(site);
            return new PolicyTemplates(messages);
        }

        private static Map<String, String> createFacts(Map<String, String> extension) {
            Map<String, String> facts = new HashMap<>(Map.of("module.member", "enabled", "member.under-14",
                    "guardian-consent", "retention.visitor-access-log", "P3M"));
            facts.putAll(extension);
            return facts;
        }

        @Test
        @DisplayName("일반 항목은 회원 행에 필수·선택을 붙여 적고, 민감정보는 회원 행에 섞지 않고 별도 동의(제23조 ① 1호)의 행으로 적는다")
        void draft_extensionItems_writesMemberRowAndSensitiveRow() {
            // Given
            PolicyTemplates templates = createSiteTemplates();
            Map<String, String> facts = createFacts(Map.of("member.extension.items",
                    "site.member.department:required,site.member.phone:optional", "member.extension.sensitive-items",
                    "site.member.allergy"));

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("홈페이지가 회원 가입에서 더 받는 항목: 소속(필수), 연락처(선택)")
                    .contains("<tr><td>「개인정보 보호법」 제23조제1항제1호(다른 개인정보의 처리와 별도로 받은 동의)</td>"
                            + "<td>회원 관리와 회원 서비스 제공(회원이 동의하고 입력한 경우만)</td><td>알레르기</td>"
                            + "<td>동의를 철회하거나 회원 정보를 파기할 때까지.");
        }

        @Test
        @DisplayName("회원 업로드를 켠 사이트는 올린 파일의 보유 기간을 묻지 않고 파일이 지워지는 때를 적는다")
        void draft_memberUpload_writesWhenFilesAreDeleted() {
            // Given
            PolicyTemplates templates = createSiteTemplates();
            Map<String, String> facts = createFacts(Map.of("member.upload", "on"));

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("회원이 업로드한 파일은 그 파일을 붙인 글이 모두 삭제되거나 글에서 파일을 제거하면 파기합니다. "
                    + "처리 중인 신고가 있는 글의 파일은 신고 처리가 끝난 뒤 파기합니다. 글에 붙이지 않은 파일은 업로드한 지 24시간이 지나면 파기합니다. "
                    + "탈퇴 등으로 회원 정보를 파기한 뒤에도 글이 남아 있으면 파일도 그 글과 함께 남습니다.")
                    .doesNotContain("[작성 필요: 회원이 올린 파일");
            assertThat(child).contains("올린 파일: 파일을 붙인 글을 지우거나 글에서 파일을 뺄 때까지. "
                    + "글에 붙이지 않은 파일은 올린 지 24시간이 지나면 지워요. 누가 그 글을 신고했다면 신고를 살펴본 뒤에 지워요. "
                    + "회원에서 탈퇴해도 글이 남아 있으면 파일도 함께 남아요.")
                    .doesNotContain("[작성 필요: 올린 파일");
        }

        @Test
        @DisplayName("회원의 문서 업로드를 활성화한 사이트의 이용약관은 게시물의 종류와 기능에 문서를 적는다")
        void draft_memberUploadDocuments_termsNameDocuments() {
            // Given
            PolicyTemplates templates = createSiteTemplates();
            Map<String, String> images = createFacts(Map.of("module.member", "enabled", "member.signup-mode", "open",
                    "member.upload", "on"));
            Map<String, String> documents = new HashMap<>(images);
            documents.put("member.upload-documents", "on");

            // When
            String without = templates.draft(PolicyKind.TERMS, images, PROCESSOR);
            String with = templates.draft(PolicyKind.TERMS, documents, PROCESSOR);

            // Then
            assertThat(with).contains("이미지, 문서 파일", "이미지 업로드, 문서 업로드");
            assertThat(without).doesNotContain("문서 파일", "문서 업로드");
        }

        @Test
        @DisplayName("더한 항목이 없으면 아무것도 적지 않고 작성할 자리도 남기지 않는다")
        void draft_noExtension_writesNothing() {
            // Given
            PolicyTemplates templates = createSiteTemplates();
            Map<String, String> facts = createFacts(Map.of());

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);
            String child = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).doesNotContain("더 받는 항목", "회원 가입에 더한 항목", "제23조제1항제1호");
            assertThat(child).contains("별명(닉네임)</p></li>")
                    .doesNotContain("그 밖에 회원 가입 때 받는 정보");
        }

        @Test
        @DisplayName("아동용 안내의 회원 가입 줄은 더 받는 항목을 필수, 선택, 별도 동의로 나눠 쉬운 말로 적는다")
        void draft_childPrivacy_writesExtensionItemsInPlainWords() {
            // Given
            PolicyTemplates templates = createSiteTemplates();
            Map<String, String> facts = createFacts(Map.of("member.extension.items",
                    "site.member.department:required,site.member.phone:optional", "member.extension.sensitive-items",
                    "site.member.allergy"));

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("별명(닉네임). 그 밖에 소속도 받아요. 적고 싶을 때만 적는 정보: 연락처. 따로 동의했을 때만 받는 정보: 알레르기.</p></li>");
        }
    }

    @Nested
    @DisplayName("제공받는 자 목록 테스트")
    class RecipientTest {

        private static PolicyRecipient createRecipient(long id, String name, String article, @Nullable Integer item,
                boolean consent, boolean continuous, boolean overseas, Map<String, String> judgement) {
            return new PolicyRecipient(id, name, consent ? "02-000-0000" : null, name + " 목적", "이름, 이메일",
                    consent ? "제공 뒤 1년" : null, article, item, null, consent, continuous, overseas, judgement);
        }

        private static Map<String, String> createFacts(PolicyRecipient... recipients) {
            Map<String, String> facts = new HashMap<>(createCoreFacts());
            for (PolicyRecipient recipient : recipients) {
                facts.putAll(recipient.draftValues());
            }
            return facts;
        }

        @Test
        @DisplayName("동의를 받아 주는 곳과 동의 없이 주는 곳을 작성지침의 두 표로 나눠 적는다")
        void draft_recipients_splitsConsentTables() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createFacts(createRecipient(1, "가상 협력기관", "A17_1_1", null, true, false,
                    false, Map.of()), createRecipient(2, "가상 감독청", "A18_2", 2, false, false, false, Map.of()));

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).containsSubsequence("<caption>정보주체의 동의를 받아 제공하는 경우</caption>", "가상 협력기관",
                    "제공 뒤 1년", "「개인정보 보호법」 제17조제1항제1호(정보주체의 동의)",
                    "<caption>정보주체의 동의 없이 제공하는 경우</caption>", "「개인정보 보호법」 제18조제2항제2호", "가상 감독청");
            assertThat(html).doesNotContain("제3자에게 제공하지 않습니다. 다만");
        }

        @Test
        @DisplayName("동의 없이 계속 주는 추가적인 제공(제17조 ④)은 판단 기준 절에 네 고려 사항과 보호책임자의 점검을 적는다")
        void draft_continuousAdditional_writesJudgement() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createFacts(createRecipient(3, "가상 연계기관", "A17_4", null, false, true, false,
                    Map.of("relevance", "당초 목적과 같은 행사 운영", "predictability", "가입 때 안내", "harm", "침해 없음",
                            "safeguards", "암호화 전송")));

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).containsSubsequence("<h2>추가적인 이용·제공이 지속적으로 발생 시 판단 기준</h2>", "가상 연계기관",
                    "당초 수집 목적과 관련성이 있는지: 당초 목적과 같은 행사 운영", "암호화 전송", "개인정보 보호책임자는");
            assertThat(html).doesNotContain("지속적으로 하고 있지 않습니다");
        }

        @Test
        @DisplayName("국외 제공이면 국외 이전 절에 제3자 제공으로 적고 국가·시기·방법은 작성할 자리로 남긴다")
        void draft_overseasRecipient_leavesPlaceholder() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createFacts(createRecipient(4, "Example Partner Inc.", "A17_1_1", null, true,
                    false, true, Map.of()));

            // When
            String html = templates.draft(PolicyKind.PRIVACY_POLICY, facts, PROCESSOR);

            // Then
            assertThat(html).containsSubsequence("<h2>개인정보의 국외 수집 및 이전에 관한 사항</h2>",
                    "<caption>국외의 제3자에게 제공하는 개인정보</caption>", "Example Partner Inc.",
                    "[작성 필요: Example Partner Inc.에 이전되는 국가, 시기와 방법]");
        }

        @Test
        @DisplayName("아동용 안내의 공유 절에 제공받는 자를 쉬운 말로 미리 채운다")
        void draft_childPrivacy_prefillsRecipients() {
            // Given
            PolicyTemplates templates = createTemplates();
            Map<String, String> facts = createFacts(createRecipient(5, "가상 청소년센터", "A17_1_1", null, true, false,
                    false, Map.of()));
            facts.put("module.member", "enabled");
            facts.put("member.under-14", "guardian-consent");

            // When
            String html = templates.draft(PolicyKind.CHILD_PRIVACY, facts, PROCESSOR);

            // Then
            assertThat(html).contains("가상 청소년센터에 줘요. 받는 곳은 가상 청소년센터 목적에 써요.");
        }
    }

    /** 쉼표가 든 값은 {@code +}로 적는다. */
    private static Map<String, String> facts(@Nullable String mode, @Nullable String targets, boolean guest,
            boolean member) {
        Map<String, String> facts = new HashMap<>();
        if (mode != null) {
            facts.put("member.signup-mode", mode);
        }
        if (targets != null) {
            facts.put("report.targets", targets.replace('+', ','));
        }
        if (guest) {
            facts.put("comment.guest", "nickname,password-hash,ip-hash");
        }
        if (member) {
            facts.put("comment.member", "on");
        }
        return facts;
    }

    @Nested
    @DisplayName("termsPurpose 테스트")
    class TermsPurposeTest {

        @ParameterizedTest
        @CsvSource({", comment, false, false,", "closed, comment, false, false,",
                "closed, comment, false, true, TARGETS",
                "closed, comment+member-post, false, false, TARGETS", ", comment, true, false, GUEST",
                "open, comment, true, true, BOTH", "open, comment, false, false, SIGNUP", "closed, , false, false,"})
        @DisplayName("받고 있는 게시물이 있을 때만 신고·임시조치를 까닭으로 든다: 신고 대상이 댓글뿐이면 댓글을 받는 곳이 있어야 한다")
        void termsPurpose_targets_requiresReceivedPosts(@Nullable String mode, @Nullable String targets, boolean guest,
                boolean member, @Nullable TermsPurpose expected) {
            // When
            Optional<TermsPurpose> purpose = PolicyTemplates.termsPurpose(facts(mode, targets, guest, member));

            // Then
            assertThat(purpose).isEqualTo(Optional.ofNullable(expected));
        }

        @ParameterizedTest
        @CsvSource({", , false, SALES", "closed, comment, false, SALES", "closed, comment+member-post, false, SALES",
                "open, comment, false, SIGNUP", ", comment, true, GUEST"})
        @DisplayName("물건이나 유료 서비스를 팔면 이용약관이 필요하고, 가입이나 비회원 댓글이 막혀 있으면 그것을 먼저 든다")
        void termsPurpose_selling_requiresTerms(@Nullable String mode, @Nullable String targets, boolean guest,
                TermsPurpose expected) {
            // Given
            Map<String, String> facts = facts(mode, targets, guest, false);
            facts.put("sales.kinds", "goods");

            // When
            Optional<TermsPurpose> purpose = PolicyTemplates.termsPurpose(facts);

            // Then
            assertThat(purpose).contains(expected);
        }
    }

    @Nested
    @DisplayName("termsAudience 테스트")
    class TermsAudienceTest {

        @ParameterizedTest
        @CsvSource({", false, GUESTS", ", true, GUESTS", "open, true, BOTH", "closed, true, BOTH",
                "open, false, MEMBERS"})
        @DisplayName("회원 모듈이 없으면 비회원 댓글을 켜기 전에도 비회원용이고, 있으면 비회원 댓글을 켰을 때만 비회원을 다룬다")
        void termsAudience_storedFacts_followsMemberModuleAndGuestComments(@Nullable String mode, boolean guest,
                TermsAudience expected) {
            // When
            TermsAudience audience = PolicyTemplates.termsAudience(facts(mode, "comment", guest, false));

            // Then
            assertThat(audience).isEqualTo(expected);
        }

        @ParameterizedTest
        @CsvSource({", , BUYERS", ", comment, GUESTS", "open, , MEMBERS"})
        @DisplayName("회원도 신고 대상도 없이 팔면 구매자용 약관이다")
        void termsAudience_selling_isBuyersOnlyWithoutMembersAndPosts(@Nullable String mode, @Nullable String targets,
                TermsAudience expected) {
            // Given
            Map<String, String> facts = facts(mode, targets, false, false);
            facts.put("sales.kinds", "goods");

            // When
            TermsAudience audience = PolicyTemplates.termsAudience(facts);

            // Then
            assertThat(audience).isEqualTo(expected);
        }
    }
}

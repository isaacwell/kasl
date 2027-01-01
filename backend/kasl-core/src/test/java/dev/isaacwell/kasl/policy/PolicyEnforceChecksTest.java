package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.i18n.internal.KaslMessageSource;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceBlocker;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceBlockerType;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceItem;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceQuestion;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceReason;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyFillInPlace;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyItemResult;
import dev.isaacwell.kasl.policy.PolicyOverseasView.PolicyOverseasTransfer;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyEnforceChecks.Overseas;
import dev.isaacwell.kasl.policy.internal.PolicyEnforceChecks.Review;
import dev.isaacwell.kasl.policy.internal.PolicyEnforceChecks;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicySections;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * 시행할 때의 판정: 도우미가 만든 그대로면 아무것도 묻지 않고, 있다고 잘못 말할 수 있는 경우(제목만 남김, 열 삭제, 굵은 표시 삭제, 국가 이름 삭제)는 놓치지 않고 묻는다.
 */
class PolicyEnforceChecksTest {

    private static final KaslMessageSource MESSAGES = PolicyDraftGoldenTest.createMessages();

    private static final PolicyTemplates TEMPLATES = new PolicyTemplates(MESSAGES);

    private static final PolicyEnforceChecks CHECKS = new PolicyEnforceChecks(TEMPLATES);

    private static final PolicyOverseasView NOTICE = new PolicyOverseasView(true, List.of(), List.of());

    /** 도우미의 답으로 만든 본문과, 만들 때 쓴 값. */
    private record Composed(PolicyKind kind, Map<String, String> facts, String html) {
    }

    /** 판정할 초안. 만든 그대로의 초안에서 시작해 테스트가 볼 것만 바꾼다. */
    private static final class Draft {

        private final Composed composed;

        private String body;

        private String template;

        private String origin;

        private @Nullable String previous;

        private Map<String, String> generated;

        private @Nullable Overseas overseas;

        private boolean overseasUnanswered;

        Draft(Composed composed) {
            this.composed = composed;
            this.body = composed.html();
            this.template = composed.html();
            this.origin = composed.html();
            this.generated = PolicySections.hashes(composed.html());
            this.overseas = composed.kind() == PolicyKind.PRIVACY_POLICY
                    ? new Overseas(PolicyTemplates.noOverseasTransfer(composed.facts()), List.of(),
                            NOTICE)
                    : null;
        }

        Draft replace(String from, String to) {
            assertThat(body).as("고칠 본문")
                    .contains(from);
            body = body.replace(from, to);
            return this;
        }

        /** 그 항목의 제목 아래를 바꾼다. */
        Draft content(String heading, String html) {
            return section(heading, "<h2>" + heading + "</h2>" + html);
        }

        Draft remove(String heading) {
            return section(heading, "");
        }

        private Draft section(String heading, String html) {
            String found = PolicySections.find(body, heading)
                    .orElseThrow()
                    .html();
            return replace(found, html);
        }

        Review review() {
            return CHECKS.review(new PolicyEnforceChecks.Input(composed.kind(), body, template, origin, previous,
                    generated, composed.facts(), List.of(), PolicyDraftGoldenTest.PROCESSOR, true, null,
                    TEMPLATES.guestArticle(composed.kind(), composed.facts()), false, overseas,
                    overseasUnanswered));
        }
    }

    private static Composed compose(PolicyKind kind, Map<String, PolicyAnswer> answers) {
        Map<String, String> facts = PolicyDraftGoldenTest.createFacts();
        PolicyContacts contacts = mock(PolicyContacts.class);
        when(contacts.draftValues()).thenReturn(PolicyDraftGoldenTest.createContactValues());
        Settings settings = mock(Settings.class);
        when(settings.get(any())).thenReturn(PolicyDraftGoldenTest.stored(answers));
        PolicyQuestions questions = new PolicyQuestions(settings, PolicyDraftGoldenTest.createPolicyFacts(facts),
                TEMPLATES, contacts, MESSAGES, false, Clock.systemUTC(), () -> 1);
        Map<String, String> input = new LinkedHashMap<>(facts);
        input.putAll(PolicyDraftGoldenTest.createContactValues());
        input.putAll(questions.templateAnswers());
        return new Composed(kind, input, TEMPLATES.draft(kind, input, PolicyDraftGoldenTest.PROCESSOR,
                questions.fills()));
    }

    @SuppressWarnings("unchecked")
    private static Composed golden(String name) {
        Arguments found = PolicyDraftGoldenTest.cases()
                .filter(arguments -> name.equals(arguments.get()[0]))
                .findFirst()
                .orElseThrow();
        return compose((PolicyKind) Objects.requireNonNull(found.get()[1]),
                (Map<String, PolicyAnswer>) Objects.requireNonNull(found.get()[2]));
    }

    private static Draft privacy() {
        return new Draft(golden("privacy-team"));
    }

    /** 회원과 비회원 댓글이 있는 사이트의 약관. */
    private static Draft terms() {
        Map<String, String> facts = PolicyDraftGoldenTest.createFacts();
        facts.put("comment.member", "ip-hash");
        facts.put("comment.guest", "nickname,password-hash,ip-hash");
        String html = TEMPLATES.draft(PolicyKind.TERMS, facts, PolicyDraftGoldenTest.PROCESSOR);
        return new Draft(new Composed(PolicyKind.TERMS, facts, html));
    }

    private static String heading(PolicyKind kind, String section) {
        return TEMPLATES.sectionHeading(kind, section);
    }

    private static PolicyItemResult result(Review review, String item) {
        return review.items()
                .stream()
                .filter(found -> found.id()
                        .equals(item))
                .map(PolicyEnforceItem::result)
                .findFirst()
                .orElseThrow();
    }

    private static List<String> questionIds(Review review) {
        return review.questions()
                .stream()
                .map(PolicyEnforceQuestion::id)
                .toList();
    }

    /** 질문 하나의 까닭과 딸린 글, 고를 수 있는 답. */
    private static String asked(Review review, String id) {
        return review.questions()
                .stream()
                .filter(question -> question.id()
                        .equals(id))
                .map(question -> question.reason() + " " + question.details() + " " + question.options())
                .findFirst()
                .orElse("묻지 않음");
    }

    @Nested
    @DisplayName("review 테스트")
    class ReviewTest {

        static Stream<Arguments> composed() {
            return PolicyDraftGoldenTest.cases()
                    .map(arguments -> Arguments.of(arguments.get()[0]));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("composed")
        @DisplayName("도우미가 만든 그대로 시행하면 아무것도 묻지 않고 필수 항목을 모두 확인한다")
        void review_untouched_asksNothing(String name) {
            // Given
            Draft draft = new Draft(golden(name));

            // When
            Review review = draft.review();

            // Then
            assertThat(review.blockers()).isEmpty();
            assertThat(questionIds(review)).isEmpty();
            assertThat(review.items()).isNotEmpty()
                    .extracting(PolicyEnforceItem::result)
                    .isSubsetOf(PolicyItemResult.SAME, PolicyItemResult.NOT_APPLICABLE);
        }

        @Test
        @DisplayName("도우미가 만든 그대로인 약관도 묻지 않는다: 굵은 표시와, 동의한 것으로 보는 조항이 없음을 템플릿으로 안다")
        void review_untouchedTerms_asksNothing() {
            // When
            Review review = terms().review();

            // Then
            assertThat(questionIds(review)).isEmpty();
            assertThat(review.items()).hasSize(4)
                    .extracting(PolicyEnforceItem::result)
                    .containsOnly(PolicyItemResult.SAME);
        }

        @Test
        @DisplayName("제목과 내용이 있게 고친 항목은 있다고 판정하되, 만든 그대로와 구분한다")
        void review_editedSection_isKept() {
            // Given
            Draft draft = privacy().content(heading(PolicyKind.PRIVACY_POLICY, "destruction"), "<p>분기마다 지웁니다.</p>");

            // When
            Review review = draft.review();

            // Then
            assertThat(result(review, "privacy-destruction")).isEqualTo(PolicyItemResult.KEPT);
            assertThat(questionIds(review)).isEmpty();
        }

        @Test
        @DisplayName("제목만 남기고 내용을 지운 항목은 있다고 하지 않고 묻는다")
        void review_emptiedSection_isAsked() {
            // Given
            String heading = heading(PolicyKind.PRIVACY_POLICY, "destruction");
            Draft draft = privacy().content(heading, "<p> </p>");

            // When
            Review review = draft.review();

            // Then
            assertThat(asked(review, "item:privacy-destruction")).isEqualTo("EMPTIED [" + heading + "] [ELSEWHERE]");
        }

        @Test
        @DisplayName("지운 필수 항목은 필수 항목으로 한 번만 묻는다: 빠진 항목으로 또 묻지 않는다")
        void review_removedSection_isAskedOnce() {
            // Given
            String heading = heading(PolicyKind.PRIVACY_POLICY, "officer");
            Draft draft = privacy().remove(heading);

            // When
            Review review = draft.review();

            // Then
            assertThat(questionIds(review)).containsExactly("item:privacy-officer");
            assertThat(asked(review, "item:privacy-officer")).isEqualTo("MISSING [" + heading + "] [ELSEWHERE]");
        }

        @Test
        @DisplayName("한 표가 여러 항목을 담으므로 표에서 열만 지운 것도 그 항목으로 묻는다")
        void review_removedColumn_isAsked() {
            // Given
            String column = TEMPLATES.processingColumn("retention");
            Draft draft = privacy().replace(">" + column + "</", ">비고</");

            // When
            Review review = draft.review();

            // Then
            assertThat(asked(review, "item:privacy-retention")).isEqualTo("COLUMN [" + column + "] [ELSEWHERE]");
            assertThat(result(review, "privacy-purpose")).isEqualTo(PolicyItemResult.KEPT);
        }

        @Test
        @DisplayName("조건부 항목이 빠졌으면 답으로 해당 없음을 알 때는 묻지 않고, 해당하면 적었는지만, 모르면 해당 없음도 고를 수 있게 묻는다")
        void review_removedConditional_dependsOnApplicability() {
            // Given
            String entrustment = heading(PolicyKind.PRIVACY_POLICY, "entrustment");
            String overseas = heading(PolicyKind.PRIVACY_POLICY, "overseas");
            Draft applies = privacy().remove(entrustment);
            Draft denied = privacy().remove(overseas);
            Draft unknown = privacy().remove(overseas);
            unknown.overseas = new Overseas(false, null, NOTICE);

            // When
            Review appliesReview = applies.review();
            Review deniedReview = denied.review();
            Review unknownReview = unknown.review();

            // Then
            assertThat(asked(appliesReview, "item:privacy-entrustment")).isEqualTo("MISSING [" + entrustment
                    + "] [ELSEWHERE]");
            assertThat(result(deniedReview, "privacy-overseas")).isEqualTo(PolicyItemResult.NOT_APPLICABLE);
            assertThat(questionIds(deniedReview)).isEmpty();
            assertThat(asked(unknownReview, "item:privacy-overseas")).isEqualTo("MISSING [" + overseas
                    + "] [ELSEWHERE, NOT_APPLICABLE]");
        }

        @Test
        @DisplayName("서버가 해외에 있는데 고친 본문에 그 국가의 이름이 없으면 묻는다")
        void review_hostingCountryMissing_isAsked() {
            // Given
            Draft draft = privacy().content(heading(PolicyKind.PRIVACY_POLICY, "overseas"), "<p>해외 서버에 보관합니다.</p>");
            draft.overseas = new Overseas(false, List.of("일본"), NOTICE);

            // When
            Review review = draft.review();

            // Then
            assertThat(asked(review, "item:privacy-overseas-direct")).isEqualTo("COUNTRY [일본] [ELSEWHERE]");
            assertThat(result(review, "privacy-overseas")).isEqualTo(PolicyItemResult.KEPT);
        }

        @Test
        @DisplayName("국외 이전 목록이 버전에 고정되는 사이트에서 그 항목을 고쳤으면 폼의 안내와 같은지 묻고, 그대로면 묻지 않는다")
        void review_overseasEditedWhenFixed_isAsked() {
            // Given
            Draft edited = privacy().content(heading(PolicyKind.PRIVACY_POLICY, "overseas"), "<p>고친 문장</p>");
            edited.overseas = new Overseas(true, List.of(), NOTICE);
            Draft untouched = privacy();
            untouched.overseas = new Overseas(true, List.of(), NOTICE);

            // When
            List<List<String>> asked = List.of(questionIds(edited.review()), questionIds(untouched.review()));

            // Then
            assertThat(asked).containsExactly(List.of("overseas-match"), List.of());
        }

        @Test
        @DisplayName("국외 이전의 표에서 빈 자리만 채웠으면 묻지 않고, 안내할 업체의 이름을 지우거나 행을 더했으면 묻는다")
        void review_overseasTable_isComparedWithNotice() {
            // Given
            String heading = heading(PolicyKind.PRIVACY_POLICY, "overseas");
            String row = "<tr><td>Example Edge(privacy@example.com)</td><td>미국</td><td>60일</td><td>근거</td></tr>";
            String table = "<h2>" + heading + "</h2><table><tbody>" + row + "</tbody></table>";
            PolicyOverseasView notice = new PolicyOverseasView(true, List.of(new PolicyOverseasTransfer("relay",
                    "Example Edge", "privacy@example.com", "미국", "접속할 때", "중계", "60일")), List.of());
            List<String> bodies = List.of(table.replace("근거", "제28조의8제1항제3호"), table.replace("Example Edge", "예시 업체"),
                    table.replace("60일", "1년"), table.replace(row, row + row));

            // When
            List<Boolean> asked = bodies.stream()
                    .map(body -> {
                        Draft draft = privacy();
                        draft.template = draft.template.replace(PolicySections.find(draft.template, heading)
                                .orElseThrow()
                                .html(), table);
                        draft.overseas = new Overseas(false, List.of(), notice);
                        return questionIds(draft.content(heading, body.substring(body.indexOf("<table>")))
                                .review()).contains("overseas-match");
                    })
                    .toList();

            // Then
            assertThat(asked).containsExactly(false, true, true, true);
        }

        @Test
        @DisplayName("화면을 연 뒤에 양식이 안내할 국외 이전이 달라지면 묻는 것이 그대로여도 판정의 표시가 달라진다")
        void token_noticeChanged_differs() {
            // Given
            Draft before = privacy();
            Draft after = privacy();
            after.overseas = new Overseas(true, List.of(), new PolicyOverseasView(true, List.of(
                    new PolicyOverseasTransfer("relay", "Example Edge", "privacy@example.com", "미국", "접속할 때", "중계",
                            "60일")),
                    List.of()));

            // When
            List<String> tokens = List.of(before.review()
                    .token(),
                    after.review()
                            .token());

            // Then
            assertThat(tokens).doesNotHaveDuplicates();
        }

        @Test
        @DisplayName("약관의 굵은 표시를 지운 조항은 이름을 들어 묻고, 글이 그대로면 동의한 것으로 보는 조항은 묻지 않는다")
        void review_termsEmphasisRemoved_isAsked() {
            // Given
            Draft draft = terms();
            Matcher strong = Pattern.compile("<h2[^>]*>([^<]*)</h2>(?:(?!<h2).)*?<strong>")
                    .matcher(draft.body);
            assertThat(strong.find()).isTrue();
            String first = strong.group(1);
            String section = PolicySections.find(draft.body, first)
                    .orElseThrow()
                    .html();
            draft.replace(section, section.replaceAll("</?strong>", ""));

            // When
            Review review = draft.review();

            // Then
            assertThat(asked(review, "item:terms-important")).isEqualTo("NOT_EMPHASIZED [" + first
                    + "] [CONFIRMED]");
            assertThat(asked(review, "item:terms-no-deemed-consent")).isEqualTo("묻지 않음");
        }

        @Test
        @DisplayName("약관에 조항을 더하면 동의한 것으로 보는 조항이 없는지만 묻는다")
        void review_termsArticleAdded_asksDeemedConsent() {
            // Given
            Draft draft = terms();
            draft.body = draft.body + "<h2>제99조(주차)</h2><p>주차장은 없습니다.</p>";

            // When
            Review review = draft.review();

            // Then
            assertThat(questionIds(review)).containsExactly("item:terms-no-deemed-consent");
            assertThat(asked(review, "item:terms-no-deemed-consent")).contains("제99조(주차)");
        }

        @Test
        @DisplayName("손대지 않은 항목이 다시 만들면 달라지면 알리고, 달라진 사이트 설정 때문에만 바뀌거나 직접 수정한 항목은 여기서 묻지 않는다")
        void review_answersChanged_asksStaleSections() {
            // Given
            String entrustment = heading(PolicyKind.PRIVACY_POLICY, "entrustment");
            // 위탁의 답만 달라진 본문
            String now = privacy().section(entrustment,
                    PolicySections.find(golden("privacy-agency").html(), entrustment)
                            .orElseThrow()
                            .html()).body;
            Draft answersChanged = privacy();
            answersChanged.template = now;
            answersChanged.origin = now;
            Draft factsOnly = privacy();
            factsOnly.template = now;
            Draft edited = privacy().content(entrustment, "<p>직접 적은 위탁</p>");
            edited.template = now;
            edited.origin = now;

            // When
            Review review = answersChanged.review();

            // Then
            assertThat(asked(review, "stale")).isEqualTo("null [" + entrustment + "] [CONFIRMED]");
            assertThat(questionIds(factsOnly.review())).isEmpty();
            assertThat(questionIds(edited.review())).isEmpty();
        }

        @Test
        @DisplayName("직접 쓴 문서는 필수 항목을 찾지 못해 항목마다 묻는다: 있다고 짐작하지 않는다")
        void review_ownDocument_asksEveryRequiredItem() {
            // Given
            Draft draft = new Draft(golden("plan-team"));
            draft.body = "<p>우리 재단의 관리계획입니다.</p>";
            draft.generated = Map.of();

            // When
            Review review = draft.review();

            // Then
            assertThat(review.items()).hasSize(18)
                    .extracting(PolicyEnforceItem::result)
                    .containsOnly(PolicyItemResult.ASK);
            assertThat(review.questions()).hasSize(18)
                    .extracting(PolicyEnforceQuestion::reason)
                    .containsOnly(PolicyEnforceReason.MISSING);
        }
    }

    @Nested
    @DisplayName("blockers 테스트")
    class BlockersTest {

        @Test
        @DisplayName("작성할 자리는 항목마다 수와 첫 자리의 순번을 알리고, 국외 이전 질문에 답하지 않은 것도 막는다")
        void blockers_placeholdersAndOverseas_areListed() {
            // Given
            String body = "<h2>목적</h2><p>[작성 필요: 가] [작성 필요: 나]</p><h2>기간</h2><p>1년</p><h2>연락처</h2><p>[작성 필요: 다]</p>";

            // When
            List<PolicyEnforceBlocker> blockers = PolicyEnforceChecks.blockers(body, true);

            // Then
            assertThat(blockers).containsExactly(new PolicyEnforceBlocker(PolicyEnforceBlockerType.PLACEHOLDERS,
                    List.of(new PolicyFillInPlace("목적", 2, 0), new PolicyFillInPlace("연락처", 1, 2))),
                    new PolicyEnforceBlocker(PolicyEnforceBlockerType.OVERSEAS_ANSWERS, List.of()));
        }

        @Test
        @DisplayName("빈 본문은 막기만 하고 항목마다 묻지 않는다")
        void review_emptyBody_onlyBlocks() {
            // Given
            Draft draft = privacy();
            draft.body = "<p></p>";

            // When
            Review review = draft.review();

            // Then
            assertThat(review.blockers()).extracting(PolicyEnforceBlocker::type)
                    .containsExactly(PolicyEnforceBlockerType.EMPTY_BODY);
            assertThat(List.of(review.items(), review.questions())).containsExactly(List.of(), List.of());
        }
    }

    @Nested
    @DisplayName("token 테스트")
    class TokenTest {

        @Test
        @DisplayName("판정이 같으면 표시도 같고, 물을 것이 달라지면 표시가 바뀐다")
        void token_reviewChanged_differs() {
            // Given
            Draft removed = privacy().remove(heading(PolicyKind.PRIVACY_POLICY, "officer"));

            // When
            String first = privacy().review()
                    .token();
            String again = privacy().review()
                    .token();

            // Then
            assertThat(again).isEqualTo(first);
            assertThat(removed.review()
                    .token()).isNotEqualTo(first);
        }
    }
}

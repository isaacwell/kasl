package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.i18n.internal.KaslMessageSource;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * 이용약관 초안의 골든 테스트: 회원이 있는 여섯 사이트(가입 방식과 답이 다르다), 회원과 비회원 댓글을 함께 쓰는 두 사이트, 회원 모듈 없이 비회원 댓글만 쓰는 두 사이트, 물건이나 유료 서비스를 파는 여섯
 * 사이트의 약관 전체를 파일로 고정한다. 조항이나 고르는 조건을 고치면 바뀐 약관 전체가 드러나, 사람이 법적 내용을 함께 읽고 받아들이게 한다.
 *
 * <p>
 * 약관이 뜻대로 바뀌었으면 {@code build/policy-golden/<이름>.html}을 {@code src/test/resources/dev/isaacwell/kasl/policy/golden/}에
 * 옮긴다.
 */
class TermsDraftGoldenTest {

    private static final String CONTACT_KEY = "sales.contact";

    /** 사업자 정보의 전화번호와 전자우편주소. */
    private static final String CONTACT = "02-0000-0000, shop@example.org";

    private static final String PROCESSOR = "데모재단";

    /**
     * 초안에 없어야 하는 글: 제품 이름, 이 초안이 아닌 약관의 이름, 「약관의 규제에 관한 법률」이 무효로 보는 조항의 말투(책임을 모두 면하는 말, 아무 표시가 없는 것을 동의로 보는 말, 알리지 않는
     * 조치, 의사표시를 약관이 정하는 말), 운영자에게 다른 사람의 확인을 권하는 말.
     */
    private static final List<String> FORBIDDEN = List.of("KASL", "표준약관", "일체의 책임", "동의한 것으로 봅니다", "동의한 것으로 간주",
            "사전 통지 없이", "보낸 것으로 봅니다", "변호사");

    private static final Pattern H2 = Pattern.compile("<h2>제(\\d+)조\\(");

    private static final Pattern ARTICLE = Pattern.compile("(?=<h2)");

    private static final Pattern NUMBERED = Pattern.compile("<p>([①-⑳])");

    /** 약관의 다른 조항을 가리키는 말. 법률의 조항("「…」 제7조 제1항", "법률 제44조의7")은 뺀다. */
    private static final Pattern REFERENCE = Pattern.compile("(?<!」 )제(\\d+)조(?!의)(?: 제(\\d+)항)?");

    private static KaslMessageSource createMessages() {
        KaslMessageSource messages = new KaslMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return messages;
    }

    private static Map<String, String> createFacts(String signupMode, String under14, String... more) {
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("legal.organization-type", "nonprofit");
        facts.put("module.member", "enabled");
        facts.put("member.signup-mode", signupMode);
        facts.put("member.under-14", under14);
        facts.put("member.termination-opinion-days", "30");
        for (int i = 0; i < more.length; i += 2) {
            facts.put(more[i], more[i + 1]);
        }
        return facts;
    }

    /** 회원 모듈 없이 비회원 댓글만 받는 사이트의 사실. */
    private static Map<String, String> createGuestFacts(String... more) {
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("legal.organization-type", "nonprofit");
        facts.put("report.targets", "comment");
        facts.put("comment.guest", "nickname,password-hash,ip-hash,email-optional,reply-notice-optional");
        facts.put("comment.block-max", "P30D");
        for (int i = 0; i < more.length; i += 2) {
            facts.put(more[i], more[i + 1]);
        }
        return facts;
    }

    static Stream<Arguments> cases() {
        return Stream.concat(Stream.concat(memberCases(), guestCases()), salesCases());
    }

    /** 물건이나 유료 서비스를 파는 사이트. 파는 것, 구매자, 정기 결제, 구매안전서비스, 회원과 비회원 댓글의 유무가 다르다. */
    static Stream<Arguments> salesCases() {
        return Stream.of(
                Arguments.of("terms-sales-goods", createFacts("open", "block", "member.dormant-purge", "off",
                        "retention.backup-days", "60", "sales.kinds", "goods", "sales.buyers", "members",
                        "sales.recurring", "none", CONTACT_KEY, CONTACT, "sales.escrow", "deposit"), "disallow"),
                Arguments.of("terms-sales-digital-recurring", createFacts("open", "block", "member.dormant-purge",
                        "off", "retention.backup-days", "60", "sales.kinds", "digital,service", "sales.buyers",
                        "members", "sales.recurring", "prorated-refund", CONTACT_KEY, CONTACT), "disallow"),
                Arguments.of("terms-sales-all-anyone", createFacts("open", "block", "comment.member", "on",
                        "comment.guest", "nickname", "comment.block-max", "P30D", "report.targets", "comment",
                        "member.dormant-purge", "off", "retention.backup-days", "60", "sales.kinds",
                        "goods,digital,service", "sales.buyers", "anyone", "sales.recurring", "prorated-refund",
                        CONTACT_KEY, CONTACT, "sales.escrow", "insurance"), "disallow"),
                Arguments.of("terms-sales-guest-comments", createGuestFacts("retention.backup-days", "60",
                        "sales.kinds", "goods", "sales.buyers", "anyone", "sales.recurring", "none", CONTACT_KEY,
                        CONTACT, "sales.escrow",
                        "not-applicable"), "disallow"),
                Arguments.of("terms-sales-buyers", createBuyerFacts("goods", "none", "sales.escrow", "deposit"),
                        "disallow"),
                Arguments.of("terms-sales-buyers-service", createBuyerFacts("service", "prorated-refund"),
                        "disallow"),
                Arguments.of("terms-sales-period-end-goods", createBuyerFacts("goods", "period-end-or-refund",
                        "sales.escrow", "deposit"), "disallow"),
                Arguments.of("terms-sales-period-end-all", createBuyerFacts("goods,digital,service",
                        "period-end-or-refund", "sales.escrow", "deposit"), "disallow"));
    }

    /** 회원도 게시물도 없이 파는 사이트의 사실. */
    private static Map<String, String> createBuyerFacts(String kinds, String recurring, String... more) {
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("legal.organization-type", "commercial");
        facts.put("sales.kinds", kinds);
        facts.put("sales.buyers", "anyone");
        facts.put("sales.recurring", recurring);
        facts.put(CONTACT_KEY, CONTACT);
        for (int i = 0; i < more.length; i += 2) {
            facts.put(more[i], more[i + 1]);
        }
        return facts;
    }

    /** 회원 모듈이 없는 사이트. */
    static Stream<Arguments> guestCases() {
        return Stream.of(
                Arguments.of("terms-guest", createGuestFacts("retention.backup-days", "60"), "disallow"),
                Arguments.of("terms-guest-no-backup", createGuestFacts("retention.backup-days", "0"), "disallow"));
    }

    /** 회원 모듈이 있는 사이트. */
    static Stream<Arguments> memberCases() {
        return Stream.of(
                Arguments.of("terms-open", createFacts("open", "block", "comment.member", "on", "member.dormant-purge",
                        "P1Y", "member.dormant-notice", "P30D"), "disallow"),
                Arguments.of("terms-approval", createFacts("approval", "guardian-consent", "comment.member", "on",
                        "member.upload", "on", "member.approval-retention", "P30D", "retention.backup-days", "60",
                        "member.dormant-purge", "P2Y"), "allow"),
                Arguments.of("terms-invite", createFacts("invite", "block", "member.dormant-purge", "off",
                        "retention.backup-days", "0"), "disallow"),
                Arguments.of("terms-closed", createFacts("closed", "block", "comment.member", "on",
                        "member.dormant-purge", "P1Y", "member.dormant-notice", "P30D"), "disallow"),
                Arguments.of("terms-invite-guardian", createFacts("invite", "guardian-consent", "comment.member", "on",
                        "member.dormant-purge", "P1Y", "member.dormant-notice", "P30D"), "allow"),
                Arguments.of("terms-closed-guardian", createFacts("closed", "guardian-consent",
                        "member.dormant-purge", "off"), "disallow"),
                Arguments.of("terms-open-guest", createFacts("open", "block", "comment.member", "on", "comment.guest",
                        "nickname", "comment.block-max", "P30D", "report.targets", "comment", "member.dormant-purge",
                        "P1Y", "member.dormant-notice", "P30D", "retention.backup-days", "60"), "disallow"),
                Arguments.of("terms-invite-guest-only", createFacts("invite", "block", "comment.guest", "nickname",
                        "comment.block-max", "P30D", "report.targets", "comment", "member.dormant-purge", "off"),
                        "allow"));
    }

    private static PolicyQuestions.Stored stored(String id, String field, String value) {
        return new PolicyQuestions.Stored(PolicyAnswer.of(Map.of(field, value)), PolicyQuestions.definition(id)
                .rev(), PolicyQuestions.CATALOG);
    }

    /** 관리 화면의 [초안에 넣기]와 같은 입력(사실, 사이트 설정의 값, 답)으로 만든 약관. */
    private static String draft(Map<String, String> facts, String automated) {
        return draft(facts, automated, "refund");
    }

    private static String draft(Map<String, String> facts, String automated, String shipping) {
        Settings settings = mock(Settings.class);
        when(settings.get(any())).thenReturn(Map.of("terms-automated-signup",
                stored("terms-automated-signup", "choice", automated), "terms-eligibility",
                stored("terms-eligibility", "text", "데모재단의 후원 회원과 자원봉사자"),
                "terms-sales-withdrawal", stored("terms-sales-withdrawal", "choice", "statutory"),
                "terms-sales-shipping", stored("terms-sales-shipping", "choice", shipping)));
        PolicyContacts contacts = mock(PolicyContacts.class);
        Map<String, String> site = Map.of(PolicyContacts.DRAFT_SITE_NAME, "데모재단 홈페이지",
                PolicyContacts.DRAFT_OFFICER_DEPARTMENT, "사무국", PolicyContacts.DRAFT_OFFICER_NAME, "윤정호",
                PolicyContacts.DRAFT_OFFICER_PHONE, "02-0000-0000", PolicyContacts.DRAFT_OFFICER_EMAIL,
                "privacy@example.org");
        when(contacts.draftValues()).thenReturn(site);
        KaslMessageSource messages = createMessages();
        PolicyTemplates templates = new PolicyTemplates(messages);
        PolicyFacts policyFacts = new PolicyFacts(List.of(() -> facts.entrySet()
                .stream()
                .map(entry -> PolicyFact.of(entry.getKey(), entry.getValue()))
                .toList()));
        PolicyQuestions questions = new PolicyQuestions(settings, policyFacts, templates, contacts, messages, false,
                Clock.systemUTC(), () -> 1);
        Map<String, String> input = new LinkedHashMap<>(facts);
        input.putAll(site);
        input.putAll(questions.templateAnswers());
        return templates.draft(PolicyKind.TERMS, input, PROCESSOR, questions.fills());
    }

    private static String read(String name) throws IOException {
        try (InputStream in = TermsDraftGoldenTest.class.getResourceAsStream("golden/" + name + ".html")) {
            return in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Nested
    @DisplayName("draft 테스트")
    class DraftTest {

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.TermsDraftGoldenTest#cases")
        @DisplayName("약관 전체가 고정한 파일과 같다(바뀌면 build/policy-golden의 새 약관을 읽고 옮긴다)")
        void draft_allAnswered_matchesGolden(String name, Map<String, String> facts, String automated)
                throws IOException {
            // When
            String html = draft(facts, automated);

            // Then
            Path out = Path.of("build", "policy-golden", name + ".html");
            Files.createDirectories(out.getParent());
            Files.writeString(out, html, StandardCharsets.UTF_8);
            assertThat(html).as("뜻대로 바뀌었으면 " + out.toAbsolutePath()
                    + "을 src/test/resources/dev/isaacwell/kasl/policy/golden/에 옮깁니다")
                    .isEqualTo(read(name));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.TermsDraftGoldenTest#cases")
        @DisplayName("작성할 자리가 남지 않고, 쓰지 않기로 한 글이 없다")
        void draft_allAnswered_hasNoForbiddenText(String name, Map<String, String> facts, String automated) {
            // When
            String html = draft(facts, automated);

            // Then
            assertThat(html).doesNotContain("[작성 필요", "@처리자@", "@사이트@", "**", "(와)")
                    .doesNotContain(FORBIDDEN);
        }

        @ParameterizedTest
        @CsvSource({"goods, refund, 구매자가 주문할 때 지급한 배송비를 운영자가 환급합니다., 환급하지 않습니다",
                "goods, keep, <strong>같은 조 제1항과 제2항의 청약철회에서는 구매자가 주문할 때 지급한 배송비를 운영자가 환급하지 않습니다.</strong>, 청약철회에서도",
                "service, keep, 청약철회, 배송비"})
        @DisplayName("구매자가 마음을 바꾸었을 때 처음 배송비를 돌려주는지는 답대로 적고, 배송하는 물건이 없으면 배송비의 문장이 없다")
        void draft_shippingAnswer_selectsSentence(String kinds, String answer, String expected, String absent) {
            // When
            String html = draft(createBuyerFacts(kinds, "none"), "disallow", answer);

            // Then
            assertThat(html).contains(expected)
                    .doesNotContain(absent);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.TermsDraftGoldenTest#memberCases")
        @DisplayName("회원이 있는 사이트의 약관에는 의견을 받는 날수가 들어 있다")
        void draft_members_statesOpinionPeriod(String name, Map<String, String> facts, String automated) {
            // When
            String html = draft(facts, automated);

            // Then
            assertThat(html).contains("정지한 날부터 30일 동안 회원의 의견을 받고 나서 합니다");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource({"dev.isaacwell.kasl.policy.TermsDraftGoldenTest#memberCases",
                "dev.isaacwell.kasl.policy.TermsDraftGoldenTest#guestCases"})
        @DisplayName("팔지 않는 사이트의 약관에는 구매와 환급의 말이 없다")
        void draft_withoutSales_hasNoSalesClause(String name, Map<String, String> facts, String automated) {
            // When
            String html = draft(facts, automated);

            // Then
            assertThat(html).doesNotContain("구매", "상품", "청약철회", "환급", "결제", "해지하는 화면", "방문판매", "할부", "신용카드");
        }

        @ParameterizedTest
        @CsvSource({"goods, period-end-or-refund, true, false", "service, period-end-or-refund, true, true",
                "'goods,digital', period-end-or-refund, true, true", "service, prorated-refund, false, false",
                "digital, none, false, false"})
        @DisplayName("두 해지 방법은 그 값에만 같은 모양으로 나란히 적고, 자동 갱신의 종료일 통지는 그 값으로 용역이나 디지털 콘텐츠를 팔 때만 적는다")
        void draft_periodEndOrRefund_statesBothWays(String kinds, String recurring, boolean both, boolean notice) {
            // When
            String html = draft(createBuyerFacts(kinds, recurring), "disallow");

            // Then
            assertThat(List.of(html.contains("<ol><li><p><strong>결제한 기간이 끝날 때 끝내기: "), html.contains(
                    "<li><p><strong>바로 끝내고 환급받기: "), html.contains("50일 전부터 20일 전까지의 기간에")))
                    .containsExactly(both, both, notice);
        }

        @ParameterizedTest
        @CsvSource({"goods, true", "'goods,service', true", "digital, false", "service, false"})
        @DisplayName("신용카드 할부의 청약철회는 파는 것과 관계없이 적고, 돌려보낼 물건이 있을 때만 운영자가 그 비용을 부담한다고 적는다")
        void draft_cardInstallment_statesReturnCostOnlyForGoods(String kinds, boolean returns) {
            // When
            String html = draft(createBuyerFacts(kinds, "none"), "disallow");

            // Then
            assertThat(html).contains("신용카드로 대금을 2개월 이상의 기간에 3회 이상 나누어 내기로 하고 그 총금액이 20만 원 이상인 주문은");
            assertThat(List.of(html.contains("이 청약철회로 상품을 돌려보내는 비용은 운영자가 부담합니다."), html.contains(
                    "같은 조 제8항의 신용카드 할부 주문을"))).containsExactly(returns, returns);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.TermsDraftGoldenTest#salesCases")
        @DisplayName("파는 사이트의 약관에는 청약철회 7일, 환급 3영업일, 연 15% 지연배상금, 거래 기록의 보관 기간이 들어 있다")
        void draft_sales_statesStatutoryPeriods(String name, Map<String, String> facts, String automated) {
            // When
            String html = draft(facts, automated);

            // Then
            assertThat(html).contains("문서를 받은 날부터 7일 안에", "3영업일 안에", "연 15%의 지연배상금", "그 거래가 끝난 날부터 5년",
                    "처리가 끝난 날부터 3년", "표시·광고를 마친 날부터 6개월", "구매자의 주소를 관할하는 지방법원");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.TermsDraftGoldenTest#guestCases")
        @DisplayName("회원 모듈이 없는 사이트의 약관에는 회원·가입의 말과, 동의가 있어야 효력이 생기는 조항이 없다")
        void draft_withoutMembers_hasNoMemberClause(String name, Map<String, String> facts, String automated) {
            // When
            String html = draft(facts, automated);

            // Then
            assertThat(html).doesNotContain("회원", "가입하여", "계정", "탈퇴", "이용계약", "허락하는 것", "동의를 받", "작성자는 그 손해를")
                    .contains("임시조치의 기간은 30일 이내입니다", "최대 30일 동안 운영자의 확인을 거친 뒤에만");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.TermsDraftGoldenTest#cases")
        @DisplayName("회원용은 제17조(비회원 댓글도 받으면 제18조)까지, 방문자용은 제11조까지, 구매자용은 판매의 조를 빼고 6개 조가 있고, 팔면 판매의 조 9개(정기 결제가 있으면 10개)가 더 있으며, 조마다 항 번호가 ①부터 이어진다")
        void draft_everySite_keepsNumbersContinuous(String name, Map<String, String> facts, String automated) {
            // When
            String html = draft(facts, automated);

            // Then
            List<Integer> articles = H2.matcher(html)
                    .results()
                    .map(found -> Integer.valueOf(found.group(1)))
                    .toList();
            boolean guests = facts.containsKey("comment.guest");
            int last = facts.containsKey("member.signup-mode") ? guests ? 18 : 17 : guests ? 11 : 6;
            if (facts.containsKey("sales.kinds")) {
                last += "none".equals(facts.get("sales.recurring")) ? 9 : 10;
            }
            assertThat(articles).isEqualTo(IntStream.rangeClosed(1, last)
                    .boxed()
                    .toList());
            List<String> broken = new ArrayList<>();
            for (String article : ARTICLE.splitAsStream(html)
                    .toList()) {
                StringBuilder numbers = new StringBuilder();
                Matcher matcher = NUMBERED.matcher(article);
                while (matcher.find()) {
                    numbers.append(matcher.group(1));
                }
                if (!"①②③④⑤⑥⑦⑧⑨⑩".startsWith(numbers.toString())) {
                    broken.add(article);
                }
            }
            assertThat(broken).isEmpty();
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.TermsDraftGoldenTest#cases")
        @DisplayName("조항이 가리키는 조와 항이 그 약관에 있다(사실에 따라 빠진 항을 가리키지 않는다)")
        void draft_everySite_refersToExistingClauses(String name, Map<String, String> facts, String automated) {
            // When
            String html = draft(facts, automated);

            // Then
            List<String> articles = ARTICLE.splitAsStream(html)
                    .toList();
            List<String> broken = new ArrayList<>();
            for (String article : articles) {
                String text = article.substring(article.indexOf("</h2>"));
                Matcher matcher = REFERENCE.matcher(text);
                while (matcher.find()) {
                    String target = articles.get(Integer.parseInt(matcher.group(1)) - 1);
                    if (matcher.group(2) != null && NUMBERED.matcher(target)
                            .results()
                            .count() < Integer.parseInt(matcher.group(2))) {
                        broken.add(article.substring(0, article.indexOf("</h2>")) + ": " + matcher.group());
                    }
                }
            }
            assertThat(broken).isEmpty();
        }
    }
}

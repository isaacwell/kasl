package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.policy.PolicyNotice;
import java.nio.charset.StandardCharsets;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.web.util.HtmlUtils;

/**
 * 이용약관 초안의 조항. 회원 모듈이 있으면 회원용 17개 조이고, 비회원 댓글도 받으면 끝에 제18조(비회원이 쓴 댓글)를 더한다. 회원 모듈이 없으면 게시물을 올리는 방문자용 11개 조이고, 게시물도 받지
 * 않으면서 물건이나 유료 서비스를 파는 사이트는 구매자용이다. 파는 사이트는 어느 약관이든 판매의 조({@link SalesTerms})를 더한다. 사이트 구성에서 나온 사실(가입 방식, 만 14세 미만 가입,
 * 댓글, 회원 업로드, 장기 미이용 계정의 삭제, 백업 날수)과 초안 작성 도우미의 답으로 조항을 고른다. 문장은 문구 사전의 {@code kasl.terms.template.*}에 있다.
 *
 * <p>
 * 이용약관 초안은 공정거래위원회 전자상거래(인터넷사이버몰) 표준약관(제10023호, 2015. 6. 26. 개정)과 온라인게임 표준약관(제10069호, 2024. 2. 23. 개정)의 구성과 기준을 참고해 새로
 * 쓴 것이다. 표준약관의 문장을 옮기지 않았고, 이 초안은 표준약관이 아니다.
 *
 * <p>
 * 조항을 고칠 때 지키는 것:
 * <ul>
 * <li>사이트가 실제로 하는 일만 적는다. 알린다고 적으면 알리는 기능이 있어야 하고, 기능이 바뀌면 조항도 함께 고친다.
 * <li>「약관의 규제에 관한 법률」 제6조~제14조가 무효로 보는 조항(동의한 것으로 보는 조항, 책임을 지지 않는다는 조항, 알리지 않는 이용 제한과 해지, 운영자 쪽 법원만의 관할)을 넣지 않는다.
 * <li>회원에게 중요한 내용은 굵게 적는다(같은 법 제3조 ①·③). 문구 사전에서 {@code **}로 감싼다.
 * <li>항이 사실에 따라 빠져도 다른 조항이 가리키는 번호(제3조 제5항, 제5조 제2항, 제6조 제1항, 제7조 제1항·제2항·제5항, 제10조 제1항·제3항·제4항, 제11조 제2항, 제12조 제8항,
 * 제13조 제2항, 제14조 제1항·제2항. 비회원이 쓴 댓글의 제18조는 제3조 제1항~제3항·제6항, 제11조 제1항·제5항, 제16조 제1항~제3항)가 맞아야 한다. 회원 모듈이 없는 사이트의 초안에서는
 * 제7조 제5항·제8항이다.
 * <li>회원 모듈이 없는 사이트의 초안({@code guest.*})은 동의를 받지 않는 문서다: 운영자가 하는 일과 게시 기준만 적고, 동의가 있어야 효력이 생기는 조항(게시물을 다른 목적으로 쓰는 허락,
 * 손해배상 약정)을 넣지 않는다.
 * </ul>
 */
final class TermsTemplates {

    /** 초안 작성 도우미의 답: AI·자동 프로그램에 의한 가입과 이용({@code disallow}, {@code allow}). */
    static final String ANSWER_AUTOMATED = PolicyTemplates.ANSWER_PREFIX + "terms-automated-signup";

    /** 초안 작성 도우미의 답: 구매를 취소(청약철회)할 수 있는 기간({@code statutory}, {@code longer}과 일수). */
    static final String ANSWER_WITHDRAWAL = PolicyTemplates.ANSWER_PREFIX + "terms-sales-withdrawal";

    /** 마음을 바꾼 구매자가 청약철회를 하면 처음 배송비를 돌려주는지의 답: {@code refund}, {@code keep}. */
    static final String ANSWER_SHIPPING = PolicyTemplates.ANSWER_PREFIX + "terms-sales-shipping";

    /**
     * 이용계약을 해지하기 전에 회원의 의견을 받는 날수(회원 모듈). 법정 값이 아니다: 「민법」 제544조의 "상당한 기간"을 회원 모듈이 정한 값이다.
     */
    static final String MEMBER_TERMINATION_OPINION_DAYS = "member.termination-opinion-days";

    /** 장기 미이용 계정을 삭제하기 전에 미리 알리는 기간(회원 모듈, ISO 8601). 장기 미이용 계정의 삭제를 켰을 때만 있다. */
    static final String MEMBER_DORMANT_NOTICE = "member.dormant-notice";

    /** 의견을 받는 날수를 사실이 주지 않을 때의 값. */
    private static final String DEFAULT_OPINION_DAYS = "30";

    /** 방문자를 막는 최대 기간을 사실이 주지 않을 때(댓글을 받는 곳을 모두 끈 사이트)의 값. */
    private static final String DEFAULT_BLOCK_MAX = "P30D";

    /** 하지 않아야 할 일. */
    private static final String[] DUTIES = {"impersonation", "rights", "abuse", "illegal", "spam", "personal-data",
            "disruption"};

    /** 회원이 있는 사이트의 약관에 늘 있는 조의 수. */
    private static final int MEMBER_ARTICLES = 17;

    /** 회원 모듈 없이 게시물을 받는 사이트의 약관에 늘 있는 조의 수. */
    private static final int GUEST_ARTICLES = 11;

    /** 구매자용 약관에서 판매의 조가 시작하는 번호. */
    private static final int BUYER_SALES_ARTICLE = 5;

    /** 작성할 자리의 이름의 앞부분. */
    static final String TERMS = "terms.";

    static final String PREFIX = "kasl.terms.template.";

    /** 문구 사전에서 사이트 이름이 들어갈 자리. */
    private static final String SITE_TOKEN = "@사이트@";

    private static final Pattern STRONG = Pattern.compile("\\*\\*(.+?)\\*\\*");

    /** 제목이나 문단 하나. 목록의 항목이면 첫 묶음이 있다. */
    private static final Pattern LINE = Pattern.compile("(<li>)?<(?:h2|p)>(.*?)</(?:h2|p)>");

    private static final Pattern TAG = Pattern.compile("<[^>]*>");

    /** 항의 번호. */
    private static final String NUMBERS = "①②③④⑤⑥⑦⑧⑨⑩";

    private final MessageSource messages;

    private final PolicyTemplates templates;

    private final Map<String, String> facts;

    private final StringBuilder out = new StringBuilder();

    /** 지금까지 쌓은 조의 수. */
    private int articles;

    /** 비회원이 쓴 댓글의 조의 차례(0부터). 그 조를 더하지 않았으면 {@code null}. */
    private @Nullable Integer guestArticle;

    /** 판매의 조. 팔지 않는 사이트면 {@code null}. */
    private @Nullable SalesTerms sales;

    /** 이 조에 적은 항의 수. */
    private int clauses;

    /**
     * @param messages
     *            문구 사전
     * @param templates
     *            기간을 글로 바꾸고 작성할 자리를 만드는 템플릿
     * @param facts
     *            지금의 사실과 사이트 설정의 값, 초안 작성 도우미의 답
     */
    TermsTemplates(MessageSource messages, PolicyTemplates templates, Map<String, String> facts) {
        this.messages = messages;
        this.templates = templates;
        this.facts = facts;
    }

    /** 약관 전체(HTML). */
    String body() {
        switch (PolicyTemplates.termsAudience(facts)) {
            case BUYERS -> buyerBody(salesFrom(BUYER_SALES_ARTICLE));
            case GUESTS -> guestBody();
            case MEMBERS, BOTH -> memberBody(facts.getOrDefault(PolicyTemplates.MEMBER_SIGNUP_MODE, ""));
        }
        String site = facts.get(PolicyContacts.DRAFT_SITE_NAME);
        return out.toString()
                .replace(SITE_TOKEN, escape(site == null ? placeholder(TERMS + "site-name") : site));
    }

    /** 회원이 있는 사이트의 약관에 더한, 비회원이 쓴 댓글의 조의 차례(0부터). 그 조가 없는 약관이면 {@code null}. */
    @Nullable
    Integer guestArticle() {
        body();
        return guestArticle;
    }

    /** 청약철회 기간의 답이 만드는 항. 파는 사이트가 아니면 빈 목록. */
    List<String> withdrawalLines() {
        body();
        return sales == null
                ? List.of()
                : List.of(STRONG.matcher(sales.withdrawalPeriod())
                        .replaceAll("$1"));
    }

    /** 처음 배송비의 답이 만드는 항. 배송하는 물건을 파는 사이트가 아니면 빈 목록. */
    List<String> shippingLines() {
        body();
        return sales == null || !sales.goods()
                ? List.of()
                : List.of(STRONG.matcher(sales.shipping())
                        .replaceAll("$1"));
    }

    private SalesTerms salesFrom(int first) {
        SalesTerms created = new SalesTerms(this, facts, first);
        sales = created;
        return created;
    }

    /** 회원이 있는 사이트의 약관. */
    private void memberBody(String mode) {
        boolean selective = mode.equals("approval") || mode.equals("invite");
        boolean guests = PolicyTemplates.enabled(facts, PolicyTemplates.COMMENT_GUEST);
        SalesTerms selling = SalesFacts.sells(facts)
                ? salesFrom(guests ? MEMBER_ARTICLES + 2 : MEMBER_ARTICLES + 1)
                : null;
        article("purpose").text(selling == null ? "purpose.text" : "purpose.text-sales");
        definitions();
        article("change").clause(mode.equals("closed") ? "change.post-closed" : "change.post")
                .clause("change.scope")
                .clause(selling == null ? "change.notice" : "change.notice-sales",
                        period(PolicyNotice.TERMS_RECOMMENDED_CHANGE),
                        period(PolicyNotice.TERMS_ADVERSE_CHANGE_NOTICE))
                .clause("change.agree")
                .clause("change.disagree")
                .clause("change.previous");
        article("others").text("others.text");
        signup(mode, selective);
        article("minors").clause(minors(mode))
                .clause("minors.cancel");
        article("account").clause("account.care")
                .clause("account.theft")
                .clause("account.notice")
                .clause("account.liability")
                .clause("account.recovery");
        article("service").clause("service.features", features())
                .clause("service.suspend")
                .clause("service.end");
        article("duties").text("duties.text")
                .list("duties.item.", DUTIES);
        automated();
        posts();
        article("measures").clause("measures.request")
                .clause("measures.act")
                .clause("measures.temporary", ComplianceDefaults.TEMPORARY_MEASURE_MAX_DAYS)
                .clause("measures.objection")
                .clause("measures.exposure", ComplianceDefaults.TEMPORARY_MEASURE_MAX_DAYS)
                .clause("measures.illegal-filming")
                .clause("measures.authority")
                .clause("measures.violation");
        if (PolicyTemplates.enabled(facts, PolicyTemplates.COMMENT_MEMBER)) {
            clause("measures.close-all");
        } else if (PolicyTemplates.enabled(facts, PolicyTemplates.COMMENT_GUEST)) {
            clause("measures.close-all-guest");
        }
        restriction(selective);
        withdrawal();
        article("privacy").text("privacy.text");
        article("liability").clause("liability.operator")
                .clauseAnd("liability.force-majeure", refund(selling))
                .clause("liability.posts")
                .clause("liability.member");
        article("disputes").clause("disputes.contact", contact())
                .clause("disputes.law")
                .clauseAnd("disputes.court", court(selling));
        if (guests) {
            guestComments();
        }
        if (selling != null) {
            selling.write(SalesFacts.guestBuyers(facts) ? "sales.seller.guests-members" : null);
        }
    }

    /** 구매에 관한 소송의 관할이 다르다는 문장. 팔지 않으면 {@code null}. */
    private @Nullable String court(@Nullable SalesTerms selling) {
        return selling == null
                ? null
                : message("disputes.court-sales", selling.disputesArticle(), selling.courtClause());
    }

    /** 막을 수 없는 사유로 공급하지 못해도 받은 대금은 돌려준다는 문장. 팔지 않으면 {@code null}. */
    private @Nullable String refund(@Nullable SalesTerms selling) {
        return selling == null ? null : message("liability.force-majeure-refund", selling.supplyArticle());
    }

    /** 회원도 게시물도 없이 물건이나 유료 서비스를 파는 사이트의 약관. */
    private void buyerBody(SalesTerms selling) {
        int privacy = selling.last() + 1;
        article("buyer.purpose").text("buyer.purpose.text");
        article("definitions").items(salesDefinitions(selling));
        article("buyer.change").clause("buyer.change.post", selling.disputesArticle())
                .clause("change.scope")
                .clause("buyer.change.notice", period(PolicyNotice.TERMS_RECOMMENDED_CHANGE),
                        period(PolicyNotice.TERMS_ADVERSE_CHANGE_NOTICE))
                .clause("buyer.change.apply", BUYER_SALES_ARTICLE)
                .clause("change.previous");
        article("others").text("others.text");
        selling.write(null);
        article("buyer.privacy", privacy).text("buyer.privacy.text");
        article("buyer.liability", privacy + 1).clause("buyer.liability.operator")
                .clauseAnd("liability.force-majeure", refund(selling))
                .clause("buyer.liability.law");
    }

    private List<String> salesDefinitions(SalesTerms selling) {
        return List.of(message("sales.definitions.item.goods", selling.kindNames()),
                message("sales.definitions.item.buyer"));
    }

    /** 용어에 파는 사이트의 말(상품, 구매자)을 더한 것. */
    private List<String> withSales(List<String> definitions) {
        SalesTerms selling = sales;
        return selling == null
                ? definitions
                : Stream.concat(definitions.stream(), salesDefinitions(selling).stream())
                        .toList();
    }

    /** 회원이 있는 사이트의 약관 끝에 더하는 조: 비회원이 쓴 댓글. */
    private void guestComments() {
        guestArticle = articles;
        article("guests").clause("guests.scope")
                .clauseAnd("guests.use", backup())
                .clause("guests.own")
                .clause("guests.closed")
                .clause("guests.notice")
                .clause("guests.review", blockPeriod());
    }

    /** 회원 모듈이 없는 사이트의 약관. 비밀번호, 이메일 링크, 작성 한도, 전체 닫기는 댓글의 기능이라 댓글이 있는 사이트에만 적는다. */
    private void guestBody() {
        List<String> targets = List.of(facts.getOrDefault(PolicyTemplates.REPORT_TARGETS, "")
                .split(","));
        boolean comments = targets.contains(PolicyTemplates.REPORT_TARGET_COMMENT);
        // 다른 종류의 이름은 사이트가 정한다: 종류의 코드만으로는 방문자에게 보일 이름을 모른다
        String kinds = targets.equals(List.of(PolicyTemplates.REPORT_TARGET_COMMENT))
                ? message("definitions.post-kind.comment")
                : placeholder(TERMS + "post-kind");
        SalesTerms selling = SalesFacts.sells(facts) ? salesFrom(GUEST_ARTICLES + 1) : null;
        article("guest.purpose").text(selling == null ? "guest.purpose.text" : "guest.purpose.text-sales");
        article("guest.definitions").items(withSales(List.of(message("guest.definitions.item.author"),
                message("guest.definitions.item.post", kinds))));
        article("guest.change").clause(comments ? "guest.change.post" : "guest.change.post-plain")
                .clause("change.scope")
                .clause(selling == null ? "guest.change.notice" : "guest.change.notice-sales",
                        period(PolicyNotice.TERMS_RECOMMENDED_CHANGE),
                        period(PolicyNotice.TERMS_ADVERSE_CHANGE_NOTICE))
                .clause("guest.change.apply")
                .clause("change.previous");
        article("others").text("others.text");
        article("guest.duties").text("guest.duties.text")
                .list("duties.item.", DUTIES);
        article("guest.posts").clause("guest.posts.copyright")
                .clauseAnd("guest.posts.use", backup());
        if (comments) {
            clause("guest.posts.own").clause("guest.posts.closed");
        } else {
            clause("guest.posts.own-plain");
        }
        clause("posts.crawl");
        article("guest.measures").clause("guest.measures.request")
                .clause("guest.measures.act")
                .clause("measures.temporary", ComplianceDefaults.TEMPORARY_MEASURE_MAX_DAYS)
                .clause("guest.measures.objection")
                .clause(comments ? "guest.measures.exposure" : "guest.measures.exposure-plain",
                        ComplianceDefaults.TEMPORARY_MEASURE_MAX_DAYS)
                .clause("measures.illegal-filming")
                .clause("guest.measures.authority")
                .clause("guest.measures.violation");
        if (comments) {
            clause("guest.measures.close-all");
        }
        article("guest.limits");
        if (comments) {
            clause("guest.limits.rate").clause("guest.limits.review")
                    .clause("guest.limits.blocked", blockPeriod());
        } else {
            text("guest.limits.review");
        }
        article("guest.privacy").text("guest.privacy.text");
        article("guest.liability").clause("guest.liability.operator")
                .clauseAnd("liability.force-majeure", refund(selling))
                .clause("guest.liability.posts");
        article("guest.disputes").clause("guest.disputes.contact", contact())
                .clause("guest.disputes.law")
                .clauseAnd("guest.disputes.court", court(selling));
        if (selling != null) {
            selling.write("sales.seller.guests-authors");
        }
    }

    /** 문의처: 처리방침에 적는 정보의 담당부서(없으면 보호책임자의 성명)와 전화번호·이메일. 그 정보가 없으면 자리로 남긴다. */
    private String contact() {
        String department = facts.get(PolicyContacts.DRAFT_OFFICER_DEPARTMENT);
        String who = department == null ? facts.get(PolicyContacts.DRAFT_OFFICER_NAME) : department;
        List<String> parts = new ArrayList<>();
        String phone = facts.get(PolicyContacts.DRAFT_OFFICER_PHONE);
        if (phone != null) {
            parts.add(message("contact.phone", phone));
        }
        String email = facts.get(PolicyContacts.DRAFT_OFFICER_EMAIL);
        if (email != null) {
            parts.add(message("contact.email", email));
        }
        return who == null || parts.isEmpty()
                ? placeholder(TERMS + "contact")
                : message("contact.value", who, String.join(", ", parts));
    }

    /** 방문자를 막는 최대 기간(댓글 모듈의 사실). */
    private String blockPeriod() {
        return periodOf(facts.getOrDefault(PolicyTemplates.COMMENT_BLOCK_MAX, DEFAULT_BLOCK_MAX));
    }

    /** 용어. 게시물의 종류(댓글, 이미지)는 그 기능이 있는 사이트에만 적는다. */
    private void definitions() {
        List<String> posts = new ArrayList<>(List.of("text"));
        if (PolicyTemplates.enabled(facts, PolicyTemplates.COMMENT_MEMBER)) {
            posts.add("comment");
        }
        if (PolicyTemplates.enabled(facts, PolicyTemplates.MEMBER_UPLOAD)) {
            posts.add("upload");
        }
        if (PolicyTemplates.enabled(facts, PolicyTemplates.MEMBER_UPLOAD_DOCUMENTS)) {
            posts.add("upload-document");
        }
        String kinds = names("definitions.post-kind.", posts);
        article("definitions").items(withSales(List.of(message("definitions.item.member"),
                message("definitions.item.account"), message("definitions.item.post", kinds),
                message("definitions.item.automated"))));
    }

    private void signup(String mode, boolean selective) {
        article("signup");
        if (mode.equals("closed")) {
            // 새 가입이 없으면 가입의 절차도 자격도 적을 것이 없다
            text("signup.closed");
            return;
        }
        if (mode.equals("approval")) {
            String retention = facts.get(PolicyTemplates.MEMBER_APPROVAL_RETENTION);
            clauseAnd("signup.approval",
                    retention == null ? null : message("signup.approval-expiry", periodOf(retention)));
        } else {
            clause(mode.equals("invite") ? "signup.invite" : "signup.open");
        }
        if (selective) {
            clause("signup.eligibility", placeholder(TERMS + "eligibility"));
        }
        if (mode.equals("approval")) {
            clause("signup.refusal");
        }
        clause("signup.free");
    }

    /** 만 14세 미만의 가입 조항. 보호자의 동의는 가입 화면에서만 받으므로, 초대로만 가입하거나 가입을 닫은 사이트에는 가입하는 길을 적지 않는다. */
    private String minors(String mode) {
        if (!"guardian-consent".equals(facts.get(PolicyTemplates.MEMBER_UNDER_14))) {
            return "minors.block";
        }
        return switch (mode) {
            case "invite" -> "minors.invite-guardian";
            case "closed" -> "minors.closed-guardian";
            default -> "minors.guardian";
        };
    }

    /** 회원에게 여는 기능의 이름. 댓글과 이미지 올리기는 그 기능이 있는 사이트만 적는다. */
    private String features() {
        List<String> features = new ArrayList<>(List.of("login", "account"));
        if (PolicyTemplates.enabled(facts, PolicyTemplates.COMMENT_MEMBER)) {
            features.add("comment");
        }
        if (PolicyTemplates.enabled(facts, PolicyTemplates.MEMBER_UPLOAD)) {
            features.add("upload");
        }
        if (PolicyTemplates.enabled(facts, PolicyTemplates.MEMBER_UPLOAD_DOCUMENTS)) {
            features.add("upload-document");
        }
        return names("service.feature.", features);
    }

    /** 이름들을 쉼표로 잇는다. */
    private String names(String prefix, List<String> keys) {
        return String.join(", ", keys.stream()
                .map(key -> message(prefix + key))
                .toList());
    }

    /** AI·자동 프로그램 조의 제목과 항·호를 한 줄씩(태그 없이). 호는 번호를 붙인다. */
    List<String> automatedLines() {
        automated();
        List<String> lines = new ArrayList<>();
        int item = 0;
        Matcher matcher = LINE.matcher(out);
        while (matcher.find()) {
            String text = HtmlUtils.htmlUnescape(TAG.matcher(matcher.group(2))
                    .replaceAll(""));
            item = matcher.group(1) == null ? 0 : item + 1;
            lines.add(item == 0 ? text : item + ". " + text);
        }
        return lines;
    }

    private void automated() {
        article("automated");
        switch (facts.getOrDefault(ANSWER_AUTOMATED, "")) {
            case "disallow" -> clause("automated.disallow.rule").clause("automated.disallow.exceptions")
                    .list("automated.disallow.item.", "assistive", "autofill", "writing", "helper")
                    .clause("automated.disallow.judge")
                    .clause("automated.public");
            case "allow" -> clause("automated.allow.rule").clause("automated.allow.member")
                    .clause("automated.allow.mark")
                    .clause("automated.allow.owner")
                    .clause("automated.allow.exceptions")
                    .clause("automated.allow.violation")
                    .clause("automated.public");
            // 어느 쪽인지는 사이트가 정한다: 답하기 전에는 조항을 대신 고르지 않는다
            default -> paragraph(placeholder(TERMS + "automated-signup"));
        }
    }

    private void posts() {
        String scope = message(PolicyTemplates.enabled(facts, PolicyTemplates.MEMBER_UPLOAD)
                ? "posts.license-scope-upload"
                : "posts.license-scope");
        String license = message("posts.license", scope);
        article("posts").clause("posts.copyright")
                .numbered(joined(license, backup()))
                .clause("posts.other-use")
                .clause("posts.delete")
                .clause("posts.crawl");
    }

    /** 지운 게시물이 백업에 남는 기간의 문장. 백업이 없거나 날수를 정하지 않았으면 {@code null}. */
    private @Nullable String backup() {
        String days = facts.get(RetentionChoices.FACT_BACKUP_DAYS);
        return days == null || days.equals("0") ? null : message("posts.backup", periodOf("P" + days + "D"));
    }

    private void restriction(boolean selective) {
        String days = facts.getOrDefault(MEMBER_TERMINATION_OPINION_DAYS, DEFAULT_OPINION_DAYS);
        List<String> reasons = new ArrayList<>(List.of("duties", "automated"));
        if (selective) {
            reasons.add("eligibility");
        }
        reasons.add("authority");
        article("restriction").clause("restriction.text")
                .list("restriction.item.", reasons.toArray(String[]::new))
                .clause("restriction.notice")
                .clause("restriction.objection")
                .clause("restriction.termination", periodOf("P" + days + "D"))
                .clause("restriction.after");
    }

    private void withdrawal() {
        article("withdrawal").clause("withdrawal.anytime")
                .clause("withdrawal.data")
                .clause("withdrawal.posts");
        String dormant = facts.get(PolicyTemplates.MEMBER_DORMANT_PURGE);
        if (dormant != null && PolicyTemplates.enabled(facts, PolicyTemplates.MEMBER_DORMANT_PURGE)) {
            String notice = facts.get(MEMBER_DORMANT_NOTICE);
            if (notice == null) {
                clause("withdrawal.dormant-no-notice", periodOf(dormant));
            } else {
                clause("withdrawal.dormant", periodOf(dormant), periodOf(notice));
            }
        }
    }

    // ---- 쌓기 ----

    private TermsTemplates article(String name) {
        return heading(message(name + ".title"));
    }

    /** 앞에 있는 조의 수에 따라 번호가 달라지는 조. */
    TermsTemplates article(String name, int number) {
        return heading(message(name + ".title", number));
    }

    private TermsTemplates heading(String title) {
        clauses = 0;
        articles++;
        out.append("<h2>")
                .append(escape(title))
                .append("</h2>");
        return this;
    }

    /** 번호를 붙이지 않는 문단. */
    TermsTemplates text(String key) {
        return paragraph(message(key));
    }

    /** 번호를 붙인 항. */
    TermsTemplates clause(String key, Object... arguments) {
        return numbered(message(key, arguments));
    }

    /** 끝에 문장 하나를 더할 수 있는 항. 더할 문장이 없으면 {@code null}. */
    TermsTemplates clauseAnd(String key, @Nullable String more) {
        return numbered(joined(message(key), more));
    }

    private static String joined(String text, @Nullable String more) {
        return more == null ? text : text + " " + more;
    }

    TermsTemplates numbered(String text) {
        return paragraph(NUMBERS.charAt(clauses++) + " " + text);
    }

    private TermsTemplates paragraph(String text) {
        out.append("<p>")
                .append(strong(text))
                .append("</p>");
        return this;
    }

    /** 번호 목록(호). */
    TermsTemplates list(String prefix, String... names) {
        return items(Stream.of(names)
                .map(name -> message(prefix + name))
                .toList());
    }

    /** 이미 만든 글의 번호 목록(호). */
    TermsTemplates items(List<String> texts) {
        out.append("<ol>");
        for (String text : texts) {
            out.append("<li><p>")
                    .append(strong(text))
                    .append("</p></li>");
        }
        out.append("</ol>");
        return this;
    }

    private static String strong(String text) {
        return STRONG.matcher(escape(text))
                .replaceAll("<strong>$1</strong>");
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, StandardCharsets.UTF_8.name());
    }

    String period(Period period) {
        return periodOf(period.toString());
    }

    private String periodOf(String iso) {
        return templates.period(iso);
    }

    /** 작성할 자리. 자리의 이름은 {@code terms.} 뒤가 문구 사전의 {@code kasl.terms.template.blank.} 뒤와 같다. */
    String placeholder(String key) {
        return templates.mark(key, message("blank." + key.substring(TERMS.length())));
    }

    String message(String key, Object... arguments) {
        // 문서는 한국어로 쓴다(관리자 화면의 언어)
        return messages.getMessage(PREFIX + key, arguments, KaslLocales.ADMIN_LOCALE);
    }
}

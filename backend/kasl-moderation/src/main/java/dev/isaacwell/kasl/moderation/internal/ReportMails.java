package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.moderation.internal.Reports.ReporterKind;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportView;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 신고 기능의 알림 메일. 모두 업무 트랜잭션 안에서 발송 대기에 넣는다. 글의 내용과 상대의 정보는 넣지 않는다. 거래·서비스 안내라 수신 동의가 필요 없다.
 */
public class ReportMails {

    private static final String KEY = "kasl.report.mail.";

    private static final String KIND = "report";

    private static final String LEGAL_KIND = "legal-request";

    /** 받는 사람이 더 할 일이 없는 결과. 나머지는 {@code .next} 문단으로 할 수 있는 일과 연락처를 안내한다. */
    private static final Set<String> WITHOUT_NEXT = Set.of("author.restored", "author.access-block-restored",
            "reporter.removed", "reporter.review-requested");

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final KaslLocales locales;

    private final TypeNames typeNames;

    private final MessageSource messages;

    private final BooleanSupplier termsInForce;

    /**
     * @param composer
     *            메일을 만드는 곳
     * @param outbox
     *            메일을 내보내는 곳
     * @param locales
     *            켠 언어
     * @param typeNames
     *            글의 종류 이름(주소가 없는 글을 가리킬 때)
     * @param messages
     *            문구 사전
     * @param termsInForce
     *            시행 중인 이용약관이 있는지. 있으면 이의와 문의를 약관에 적힌 문의처로 안내한다
     */
    public ReportMails(MailComposer composer, MailOutbox outbox, KaslLocales locales, TypeNames typeNames,
            MessageSource messages, BooleanSupplier termsInForce) {
        this.composer = composer;
        this.outbox = outbox;
        this.locales = locales;
        this.typeNames = typeNames;
        this.messages = messages;
        this.termsInForce = termsInForce;
    }

    /**
     * 받는 사람의 언어. 켜지 않은 언어면 기본 언어다.
     */
    public Locale locale(String tag) {
        return locales.find(tag)
                .orElse(locales.defaultLocale());
    }

    /** 화면 주소의 언어 접두어. 켜지 않은 언어면 접두어가 없다. */
    String pathPrefix(Locale locale) {
        return locales.find(locale.toLanguageTag())
                .map(locales::pathPrefix)
                .orElse("");
    }

    /**
     * 메일의 제목과 본문에서 대상을 부르는 말. 댓글처럼 따로 부르는 종류는 {@code kasl.report.mail.noun.<종류>}에 적고, 없으면 "게시물"이다.
     *
     * @param targetType
     *            대상의 종류. 한 메일이 여러 종류를 함께 가리키면 {@code null}
     */
    String noun(@Nullable String targetType, Locale locale) {
        String own = targetType == null ? null : messages.getMessage(KEY + "noun." + targetType, null, null, locale);
        return own == null ? messages.getMessage(KEY + "noun", null, locale) : own;
    }

    /**
     * 불법촬영물 등 신고를 받은 글의 차단을 풀거나 조치하지 않기로 할 때 관리자가 확인하는 문구의 키: 종류마다 문구 사전에 {@code
     * kasl.report.confirm-not-illegal.<종류>}를 두면 그것이다. 게시물이 아닌 종류("이 고객의 사이트를 직접 확인했고…")에 맞는 말을 쓰기 위해서다.
     *
     * @return 키. 그 종류의 문구가 없으면 {@code null}
     */
    @Nullable
    String confirmNotIllegalKey(String targetType) {
        String key = "kasl.report.confirm-not-illegal." + targetType;
        return messages.getMessage(key, null, null, Locale.KOREAN) == null ? null : key;
    }

    /**
     * 종류마다 정한 확인 문구({@link #confirmNotIllegalKey}). 없으면 {@code null}이다.
     */
    @Nullable
    String confirmNotIllegal(String targetType, Locale locale) {
        String key = confirmNotIllegalKey(targetType);
        return key == null ? null : messages.getMessage(key, null, locale);
    }

    /**
     * 메일에 적는 글의 위치: 공개 화면의 전체 주소. 주소가 없는 글은 종류 이름과 번호로 가리킨다.
     *
     * @param url
     *            전체 주소. 없으면 {@code null}
     */
    String location(@Nullable String url, String targetType, long targetId, Locale locale) {
        if (url != null) {
            return url;
        }
        return messages.getMessage(KEY + "target-unlinked", new Object[]{typeNames.name(targetType, locale),
                Long.toString(targetId)}, locale);
    }

    /**
     * 신고 처리 결과의 알림. 게시자에게는 조치한 사실과 신고 사유의 종류를, 신고인에게는 처리 결과를 알린다. 의견을 내라는 안내는 의견에 따라 결과가 달라질 수 있는 조치에만 넣는다: 삭제한 글은 복구할
     * 수 없으므로 이유를 문의할 곳만 적는다.
     *
     * <p>
     * 불법촬영물등 신고이면 게시자에게 사유를 적지 않는다. 신고할 만한 사람이 글에 나온 사람으로 좁혀져 신고인이 드러날 수 있다.
     *
     * @param name
     *            문구의 이름({@code author.blocked}, {@code reporter.dismissed} 등)
     * @param report
     *            처리한 신고. 어느 글인지 받는 사람이 알 수 있게 글의 위치와 신고가 접수된 날을 적는다(정보통신망법 제44조의2 ②)
     * @param url
     *            받는 사람의 언어로 글을 여는 전체 주소. 없으면 {@code null}
     * @param title
     *            글의 제목. 게시자에게 보내는 메일에만 넣는다: 제목 자체가 침해 내용일 수 있어 신고인에게는 {@code null}로 부른다
     * @param until
     *            임시조치가 끝나는 시각. 임시조치가 아니면 {@code null}
     * @param measuredAt
     *            조치한 시각. 운영자가 직접 한 조치의 메일에 적는다
     * @param objection
     *            의견 제출 링크. 없으면 {@code null}이고 문의처를 안내한다
     */
    public void measure(String address, String localeTag, String name, ReportView report,
            Function<Locale, @Nullable String> url, @Nullable String title, @Nullable Instant until,
            Instant measuredAt, @Nullable ObjectionLink objection) {
        Locale locale = locale(localeTag);
        String noun = noun(report.targetType(), locale);
        MailTemplate.Builder builder = MailTemplate.builder(KEY + name + ".subject", noun)
                .paragraph(KEY + name + ".body", composer.siteLabel(locale), noun);
        target(builder, report.targetType(), report.targetId(), title, url.apply(locale), locale);
        boolean operator = report.reporter() == ReporterKind.OPERATOR;
        if (operator) {
            // 신고가 없었으므로 접수한 날이 아니라 조치한 날이다. 다시 공개한 메일에는 적지 않는다
            if (name.startsWith("author.operator-")) {
                builder.fact(KEY + "measured-on", KstTime.formatDate(KstTime.toDate(measuredAt), locale));
            }
        } else if (!name.startsWith("author.access-block-restored")) {
            // 불법촬영물등 신고로 가렸을 때 글쓴이에게 신고가 있었다고 알리지 않았으므로 푼 것을 알릴 때도 적지 않는다
            builder.fact(KEY + "reported-on", KstTime.formatDate(report.createdAt()
                    .atZone(KstTime.ZONE)
                    .toLocalDate(), locale));
        }
        if (name.startsWith("author.") && !report.illegalFilming()) {
            builder.fact(KEY + (operator ? "measure-reason" : "reason"),
                    messages.getMessage(KEY + "reason." + report.reason()
                            .name(), null, locale));
        }
        if (until != null) {
            // 임시조치의 기간은 법적 통지라 한국어 메일에도 시간대를 밝힌다
            builder.fact(KEY + "until", KstTime.formatWithZone(until, locale));
        }
        if (objection != null) {
            objection(builder, objection.until() == null ? "blocked" : "removed", objection, noun, locale);
        } else {
            if (!WITHOUT_NEXT.contains(name)) {
                builder.paragraph(KEY + name + ".next", contactPlace(locale), noun);
            }
            builder.paragraph(KEY + "no-link");
        }
        outbox.enqueue(KIND, composer.compose(address, locale, builder.build()));
    }

    /**
     * 불법촬영물등 신고로 글을 가렸다는 알림. 글쓴이에게 가렸다는 사실만 알린다: 사유, 신고가 있었다는 것, 글의 제목은 적지 않는다.
     *
     * @param url
     *            받는 사람의 언어로 글을 여는 전체 주소. 없으면 {@code null}
     * @param hiddenAt
     *            가린 시각
     * @param objection
     *            의견 제출 링크. 없으면 {@code null}이고 문의처를 안내한다
     */
    public void hidden(String address, String localeTag, String targetType, long targetId,
            Function<Locale, @Nullable String> url, Instant hiddenAt, @Nullable ObjectionLink objection) {
        Locale locale = locale(localeTag);
        String noun = noun(targetType, locale);
        MailTemplate.Builder builder = MailTemplate.builder(KEY + "author.hidden.subject", noun)
                .paragraph(KEY + "author.hidden.body", composer.siteLabel(locale), noun);
        target(builder, targetType, targetId, null, url.apply(locale), locale);
        builder.fact(KEY + "hidden-on", KstTime.formatDate(KstTime.toDate(hiddenAt), locale));
        if (objection != null) {
            objection(builder, "hidden", objection, noun, locale);
        } else {
            builder.paragraph(KEY + "author.hidden.next", contactPlace(locale), noun)
                    .paragraph(KEY + "no-link");
        }
        outbox.enqueue(KIND, composer.compose(address, locale, builder.build()));
    }

    /** 의견 제출 링크와 안내. 링크가 있는 메일이라 "링크가 없습니다"라는 문장 대신 링크에서 묻지 않는 것을 적는다. */
    private static void objection(MailTemplate.Builder builder, String name, ObjectionLink objection, String noun,
            Locale locale) {
        builder.paragraph(KEY + "objection." + name, noun);
        Instant until = objection.until();
        if (until != null) {
            // 기한은 마지막 날의 자정이라 그 앞 순간의 날짜가 마지막 날이다
            builder.fact(KEY + "objection.until", KstTime.formatDate(KstTime.toDate(until.minusMillis(1)), locale));
        }
        if (objection.member()) {
            builder.paragraph(KEY + "objection.login", noun);
        }
        builder.link(KEY + "objection.link", objection.url()
                .apply(locale))
                .paragraph(KEY + "objection.link-note");
    }

    /** 게시자의 의견을 받았다는 안내. 의견의 내용은 넣지 않는다. */
    public void objectionReceived(String address, String localeTag, String targetType, Instant receivedAt) {
        Locale locale = locale(localeTag);
        String noun = noun(targetType, locale);
        outbox.enqueue(KIND, composer.compose(address, locale, MailTemplate.builder(KEY + "objection-received.subject")
                .paragraph(KEY + "objection-received.body", composer.siteLabel(locale), noun)
                .fact(KEY + "objection-received.on", KstTime.formatDate(KstTime.toDate(receivedAt), locale))
                .paragraph(KEY + "no-link")
                .build()));
    }

    /**
     * 게시자의 의견을 검토한 결과와 회신. 조치의 사유와 신고가 있었는지는 적지 않는다: 불법촬영물등에 대한 조치이면 회신에서도 알리지 않는다.
     *
     * @param removed
     *            의견을 받았을 때 이미 삭제한 글이었는지
     * @param answer
     *            관리자의 회신
     */
    public void objectionAnswered(String address, String localeTag, String targetType, long targetId,
            Function<Locale, @Nullable String> url, ReportObjectionResult result, boolean removed, String answer) {
        Locale locale = locale(localeTag);
        String noun = noun(targetType, locale);
        MailTemplate.Builder builder = MailTemplate.builder(KEY + "objection-answered.subject")
                .paragraph(KEY + "objection-answered.body", composer.siteLabel(locale), noun);
        target(builder, targetType, targetId, null, url.apply(locale), locale);
        builder.fact(KEY + "objection-answered.result",
                messages.getMessage(KEY + "objection-answered.result." + (removed
                        ? "KEPT_REMOVED"
                        : result.name()), new Object[]{noun}, locale))
                .fact(KEY + "objection-answered.answer", answer)
                .paragraph(KEY + "objection-answered.next", contactPlace(locale))
                .paragraph(KEY + "no-link");
        outbox.enqueue(KIND, composer.compose(address, locale, builder.build()));
    }

    /**
     * 메일에 넣는 의견 제출 링크.
     *
     * @param url
     *            받는 사람의 언어로 여는 의견 제출 화면의 주소. 일회용 값이 들어 있다
     * @param until
     *            의견을 받는 기한. 숨김 처리되어 있는 동안 받으면 {@code null}
     * @param member
     *            그 회원으로 로그인해야 제출할 수 있는지
     */
    record ObjectionLink(Function<Locale, String> url, @Nullable Instant until, boolean member) {
    }

    /**
     * 불법촬영물 정식 신고를 받았다는 안내. 받는 주소는 신고인이 적은 것이라 주인이 확인되지 않았다: 신고인이 쓴 글(성명 등)은 넣지 않는다(남의 메일함으로 문구를 보내지 못하게).
     *
     * @param dueOn
     *            처리 결과를 알릴 기한
     */
    public void formalReceived(String address, String localeTag, LocalDate dueOn) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "formal-received.subject")
                .paragraph(KEY + "formal-received.body", composer.siteLabel(locale))
                .fact(KEY + "formal-received.due", KstTime.formatDate(dueOn, locale))
                .paragraph(KEY + "formal-received.not-you")
                .paragraph(KEY + "no-link")
                .build();
        outbox.enqueue(KIND, composer.compose(address, locale, template));
    }

    /**
     * 정식 신고의 처리 결과 통지 기한을 늘렸다는 안내 (유통방지 고시 제5조 ③). 연장 사유는 관리자가 쓴 글이다.
     */
    public void noticeExtended(String address, String localeTag, LocalDate until, String reason) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "notice-extended.subject")
                .paragraph(KEY + "notice-extended.body", composer.siteLabel(locale))
                .fact(KEY + "notice-extended.until", KstTime.formatDate(until, locale))
                .fact(KEY + "notice-extended.reason", reason)
                .paragraph(KEY + "notice-extended.next", contactPlace(locale))
                .paragraph(KEY + "no-link")
                .build();
        outbox.enqueue(KIND, composer.compose(address, locale, template));
    }

    /**
     * 기관 등의 요청과 저작권 게시중단의 알림: 게시자·권리주장자·재개 요청자·계정 정지 대상에게 보낸다. 내용은 부른 쪽이 받는 사람의 언어로 만든다.
     */
    public void legal(String address, String localeTag, Function<Locale, MailTemplate> template) {
        legal(address, localeTag, template, List.of());
    }

    /**
     * 서류 사본을 붙인 알림 (요청서·재개 요청서의 사본). 발송 대기에는 암호화 보관 번호만 두고 보낼 때 풀어 붙인다.
     *
     * @param attachmentVaultIds
     *            붙일 서류의 암호화 보관 번호
     */
    public void legal(String address, String localeTag, Function<Locale, MailTemplate> template,
            List<Long> attachmentVaultIds) {
        Locale locale = locale(localeTag);
        outbox.enqueue(LEGAL_KIND, composer.compose(address, locale, template.apply(locale)), attachmentVaultIds);
    }

    /**
     * 어느 게시물인지 적는 줄: 종류, 제목, 위치. 본문은 여러 게시판의 글을 모두 게시물이라고 부르므로 종류를 따로 적는다.
     *
     * @param title
     *            글의 제목. 없거나 적지 않으면 {@code null}
     * @param url
     *            받는 사람의 언어로 글을 여는 전체 주소. 없으면 {@code null}
     */
    void target(MailTemplate.Builder builder, String targetType, long targetId, @Nullable String title,
            @Nullable String url, Locale locale) {
        builder.fact(KEY + "target-kind", typeNames.name(targetType, locale))
                .fact(KEY + "target-title", title)
                .fact(KEY + "target", location(url, targetType, targetId, locale));
    }

    /**
     * 메일에 적는 문의할 곳: 메일의 링크 대신 사이트에서 찾는 방법을 알린다. 이의를 받는 곳은 이용약관이 정하고 가린 글의 화면도 그곳을 안내하므로, 시행 중인 약관이 있으면 약관의 문의처다. 회신을 받지
     * 않는다는 말은 메일의 꼬리말에 있다.
     */
    private String contactPlace(Locale locale) {
        return messages.getMessage(KEY + (termsInForce.getAsBoolean() ? "contact-place-terms" : "contact-place"), null,
                locale);
    }

    /** 시행 중인 이용약관이 있는지. */
    boolean termsInForce() {
        return termsInForce.getAsBoolean();
    }

    /** 메일 본문에 적는 사이트의 이름(그 언어의 이름, 정하지 않았으면 호스트). */
    public String siteLabel(Locale locale) {
        return composer.siteLabel(locale);
    }
}

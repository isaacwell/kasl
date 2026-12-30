package dev.isaacwell.kasl.forms;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.forms.FormViews.InquirySummary;
import dev.isaacwell.kasl.forms.FormViews.InquiryValue;
import dev.isaacwell.kasl.forms.FormViews.InquiryView;
import dev.isaacwell.kasl.forms.internal.FormMails;
import dev.isaacwell.kasl.forms.internal.FormSubmissionRepository.Row;
import dev.isaacwell.kasl.forms.internal.FormSubmissionRepository;
import dev.isaacwell.kasl.forms.internal.PublicForms;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.EmailAddresses;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 답변하는 폼(1:1 문의)에서 문의한 사람의 쪽: 답변 알림, 비회원의 링크, 링크 다시 받기, 회원의 "내 문의".
 *
 * <ul>
 * <li><b>알림</b>: 회원(로그인해서 낸 문의, 계정이 활성)에게는 계정 주소로 "내 정보의 내 문의에서 보세요"만 보낸다. 그 밖에는 폼의 필수 이메일 항목의 주소로 기한
 * ({@link #LINK_VALIDITY}) 있는 링크를 보낸다. 메일에는 답변 본문을 넣지 않는다.
 * <li><b>링크</b>: 토큰은 링크의 {@code #} 뒤에만 있고 DB에는 SHA-256만 둔다. 기한 안에는 여러 번 열 수 있다(답변을 고치면 같은 링크에서 고친 답변이 보인다). 같은 문의에 새
 * 링크를 보내면 앞의 링크는 쓸 수 없다.
 * <li><b>다시 받기</b>: 주소를 넣으면 그 주소로 낸 답변 있는 비회원 문의의 새 링크를 모아 보낸다. 응답은 문의가 있든 없든 같고, 문의가 없으면 메일을 보내지 않는다. 주소마다 한 시간에
 * {@link #ADDRESS_POLICY}번, 하루에 {@code kasl.forms.reply-link-per-address-day}번(기본 5)까지다(주소가 아니라 주소 해시의 앞부분으로 센다).
 * <li><b>회원</b>: 회원은 자기 문의만 본다. 회원을 파기하면 연결을 끊는다(문의는 폼의 보유 기간까지 남는다).
 * </ul>
 */
@ModuleApi
public class FormReplies {

    /** 비회원의 링크를 쓸 수 있는 기간. */
    public static final Duration LINK_VALIDITY = Duration.ofDays(7);

    /** 답변 본문의 글자 수 상한. */
    public static final int MAX_REPLY_LENGTH = 5000;

    /** 링크 다시 받기의 주소마다 한도: 한 시간에 3번. */
    public static final RateLimitPolicy ADDRESS_POLICY = RateLimitPolicy.of("form-reply-link-address", 3,
            Duration.ofHours(1));

    /** 링크 다시 받기의 주소마다 하루 한도의 종류 이름. */
    public static final String ADDRESS_DAILY_KIND = "form-reply-link-address-day";

    /** 다시 받은 메일 한 통에 싣는 문의 수의 상한(폼마다). */
    static final int RESEND_LIMIT = 10;

    private static final int TOKEN_BYTES = 32;

    private static final int MAX_TOKEN_LENGTH = 200;

    private final PublicForms forms;

    private final FormSubmissionRepository repository;

    private final FormMails mails;

    private final MessageSource messages;

    private final KaslLocales locales;

    private final RateLimiter rateLimiter;

    private final RateLimitPolicy addressDailyPolicy;

    private final Supplier<@Nullable FormMembers> members;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param forms
     *            등록된 폼
     * @param repository
     *            제출 기록 저장소
     * @param mails
     *            메일
     * @param messages
     *            문구 사전
     * @param locales
     *            켠 언어
     * @param rateLimiter
     *            링크 다시 받기의 주소마다 한도
     * @param addressDailyLimit
     *            링크 다시 받기의 주소마다 하루 한도({@code kasl.forms.reply-link-per-address-day})
     * @param members
     *            회원 모듈의 연결 지점. 회원 모듈이 없으면 {@code null}을 준다
     * @param transaction
     *            트랜잭션(링크 다시 받기는 요청 처리 밖에서 돈다)
     * @param clock
     *            현재 시각의 출처
     */
    public FormReplies(PublicForms forms, FormSubmissionRepository repository, FormMails mails,
            MessageSource messages, KaslLocales locales, RateLimiter rateLimiter, int addressDailyLimit,
            Supplier<@Nullable FormMembers> members, TransactionTemplate transaction, Clock clock) {
        this.forms = forms;
        this.repository = repository;
        this.mails = mails;
        this.messages = messages;
        this.locales = locales;
        this.rateLimiter = rateLimiter;
        this.addressDailyPolicy = RateLimitPolicy.of(ADDRESS_DAILY_KIND, addressDailyLimit, Duration.ofDays(1));
        this.members = members;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 제출에 적을 회원: 답변하는 폼에 로그인한 회원이 낸 제출이면 그 회원의 id. 아니면 {@code null}(다른 폼에는 회원을 적지 않는다).
     */
    public @Nullable Long submitter(String key, HttpServletRequest request) {
        FormMembers source = members.get();
        Optional<PublicForm> form = forms.find(key);
        if (source == null || form.isEmpty() || !form.get()
                .replyable()) {
            return null;
        }
        return source.currentMemberId(request);
    }

    /**
     * 답변이 등록되었다고 문의자에게 알린다. 답변을 쓴 트랜잭션 안에서 부른다: 회원 알림은 발송 대기에 들어가고, 비회원의 링크 메일은 커밋 뒤에 나간다.
     *
     * @param form
     *            답변한 폼
     * @param submissionId
     *            제출의 id
     * @param receivedAt
     *            제출을 받은 시각
     * @param submittedLocale
     *            제출한 화면의 언어(BCP 47)
     * @param values
     *            낸 값(항목 이름 → 값)
     * @param memberId
     *            낸 회원. 비회원이 냈거나 연결이 없으면 {@code null}
     * @return 알렸는지(알릴 주소가 없으면 거짓)
     */
    public boolean notifyReply(PublicForm form, long submissionId, Instant receivedAt, String submittedLocale,
            Map<String, Object> values, @Nullable Long memberId) {
        FormMembers source = members.get();
        if (memberId != null && source != null) {
            Optional<FormMembers.Contact> contact = source.contact(memberId);
            if (contact.isPresent()) {
                mails.notifyMemberReply(form, receivedAt, contact.get()
                        .email(),
                        contact.get()
                                .locale());
                return true;
            }
        }
        String field = form.replyEmailField();
        Object address = field == null
                ? null
                : values
                        .get(field);
        if (!(address instanceof String email) || email.isBlank()) {
            return false;
        }
        Locale locale = locales.find(submittedLocale)
                .orElse(locales.defaultLocale());
        Instant expiresAt = clock.instant()
                .plus(LINK_VALIDITY);
        String token = issueToken(submissionId, expiresAt);
        byte[] hash = hash(token);
        mails.sendReplyLink(form, receivedAt, email, locale, token, expiresAt, sent -> discardUnsent(sent, hash));
        return true;
    }

    /**
     * 비회원이 메일의 링크로 자기 문의를 연다. 기한 안에는 여러 번 열 수 있다.
     *
     * @throws NotFoundException
     *             쓸 수 없는 링크(없는 토큰, 기한이 지남, 다른 링크로 바뀜, 파기된 문의)
     */
    @Transactional(readOnly = true)
    public InquiryView viewByLink(String token, Locale locale) {
        if (token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
            throw new NotFoundException();
        }
        FormSubmissionRepository.TokenMatch match = repository.findByToken(hash(token), clock.instant())
                .orElseThrow(NotFoundException::new);
        PublicForm form = replyableForm(match.row()
                .formKey()).orElseThrow(NotFoundException::new);
        return view(form, match.row(), locale, match.expiresAt());
    }

    /**
     * 답변을 보는 링크를 다시 보낸다. 그 주소로 낸 답변 있는 비회원 문의가 없으면 아무것도 보내지 않는다. 응답은 어느 쪽이든 같다.
     *
     * <p>
     * 주소의 모양과 한도는 요청 안에서 보고(문의가 있든 없든 같다), 문의를 찾고 링크를 만드는 일은 요청 처리 밖에서 한다: 문의가 있을 때만 DB에 쓰므로 요청 안에서 하면 응답 시간으로 문의가 있는지
     * 짐작할 수 있다.
     *
     * @throws InvalidInputException
     *             이메일 주소의 모양이 아닐 때
     * @throws RateLimitExceededException
     *             그 주소로 한 시간에 {@link #ADDRESS_POLICY}번이나 하루 한도를 넘게 요청했을 때(문의가 있든 없든 센다)
     */
    public void resendLinks(String rawEmail, Locale locale) {
        String email = EmailAddresses.normalize(rawEmail)
                .orElseThrow(() -> InvalidInputException.of("email", "kasl.forms.error.email"))
                .toLowerCase(Locale.ROOT);
        String addressKey = addressKey(email);
        RateLimitResult limit = rateLimiter.hit(ADDRESS_POLICY, addressKey);
        if (!limit.allowed()) {
            throw new RateLimitExceededException(limit);
        }
        // 시간당 한도를 지난 요청만 하루 한도에 센다: 시간당 한도에 걸린 요청이 하루 몫을 쓰지 않는다.
        // 세는 문장 하나가 판정까지 하므로 동시 요청도 한도를 넘지 못한다.
        RateLimitResult daily = rateLimiter.hit(addressDailyPolicy, addressKey);
        if (!daily.allowed()) {
            throw new RateLimitExceededException(daily);
        }
        mails.outsideRequest(() -> transaction.executeWithoutResult(status -> sendLinksAgain(email, locale)));
    }

    private void sendLinksAgain(String email, Locale locale) {
        Instant expiresAt = clock.instant()
                .plus(LINK_VALIDITY);
        List<FormMails.LinkItem> items = new ArrayList<>();
        List<byte[]> hashes = new ArrayList<>();
        for (PublicForm form : forms.all()) {
            String field = form.replyEmailField();
            if (field == null) {
                continue;
            }
            for (Row row : repository.findAnsweredByEmail(form.key(), field, email, RESEND_LIMIT)) {
                String token = issueToken(row.id(), expiresAt);
                hashes.add(hash(token));
                items.add(new FormMails.LinkItem(mails.formName(form, locale), row.createdAt(), token));
            }
        }
        if (items.isEmpty()) {
            return;
        }
        mails.sendReplyLinks(email, locale, items, expiresAt, sent -> {
            for (byte[] hash : hashes) {
                discardUnsent(sent, hash);
            }
        });
    }

    /**
     * 회원이 낸 문의(최근 것부터).
     */
    @Transactional(readOnly = true)
    public List<InquirySummary> memberInquiries(long memberId, Locale locale) {
        List<String> keys = forms.all()
                .stream()
                .filter(PublicForm::replyable)
                .map(PublicForm::key)
                .toList();
        List<InquirySummary> items = new ArrayList<>();
        for (Row row : repository.listByMember(memberId, keys)) {
            PublicForm form = forms.require(row.formKey());
            items.add(new InquirySummary(row.id(), text(form.labelKey(), locale), row.createdAt(), row.reply() != null,
                    row.replyShownAt()));
        }
        return items;
    }

    /**
     * 회원이 낸 문의 하나.
     *
     * @throws NotFoundException
     *             없거나 다른 사람의 문의
     */
    @Transactional(readOnly = true)
    public InquiryView memberInquiry(long memberId, long id, Locale locale) {
        Row row = repository.findByMember(memberId, id)
                .orElseThrow(NotFoundException::new);
        PublicForm form = replyableForm(row.formKey()).orElseThrow(NotFoundException::new);
        return view(form, row, locale, null);
    }

    /**
     * 회원과 문의의 연결을 끊는다. 회원을 파기하는 트랜잭션에서 회원 모듈이 부른다. 문의는 폼의 보유 기간까지 남고, 그 뒤의 답변 알림은 문의에 적은 주소로 간다.
     *
     * @return 끊은 문의 수
     */
    public int detachMember(long memberId) {
        return repository.detachMember(memberId);
    }

    /**
     * 기한이 지난 링크 토큰을 지운다. 야간 예약 작업이 부른다.
     *
     * @return 지운 수
     */
    @Transactional
    public int purgeExpiredLinks() {
        return repository.deleteExpiredTokens(clock.instant());
    }

    private Optional<PublicForm> replyableForm(String key) {
        return forms.find(key)
                .filter(PublicForm::replyable);
    }

    /** 고르기 칸은 저장한 값 대신 그 선택지의 이름을 보인다(문의자가 고른 글자 그대로) */
    private String optionLabel(FormField field, String value, Locale locale) {
        return field.options()
                .stream()
                .filter(option -> option.value()
                        .equals(value))
                .findFirst()
                .map(option -> text(option.labelKey(), locale))
                .orElse(value);
    }

    /** 문의한 사람에게 보일 글. 날짜와 수는 그 언어의 표기로 바꾸고, 항목의 종류를 바꾸기 전에 받아 그 모양이 아닌 값은 그대로 둔다. */
    private String shownText(FormField field, String value, Locale locale) {
        try {
            return switch (field.type()) {
                case DATE -> KstTime.formatDate(LocalDate.parse(value), locale);
                case NUMBER -> NumberFormat.getIntegerInstance(locale)
                        .format(Long.parseLong(value));
                default -> optionLabel(field, value, locale);
            };
        } catch (DateTimeParseException | NumberFormatException e) {
            return value;
        }
    }

    private InquiryView view(PublicForm form, Row row, Locale locale, @Nullable Instant linkExpiresAt) {
        List<InquiryValue> values = new ArrayList<>();
        for (FormField field : form.fields()) {
            Object value = row.values()
                    .get(field.name());
            if (value == null) {
                continue;
            }
            String shown = value instanceof Boolean checked
                    ? text(checked ? "kasl.forms.value.yes" : "kasl.forms.value.no", locale)
                    : shownText(field, String.valueOf(value), locale);
            values.add(new InquiryValue(text(field.labelKey(), locale), shown));
        }
        FormSubmissionRepository.Reply reply = row.reply();
        return new InquiryView(row.id(), text(form.labelKey(), locale), row.createdAt(), values, reply != null,
                reply == null ? null : reply.body(), row.replyShownAt(), row.purgeAt(), linkExpiresAt, form.page());
    }

    private String issueToken(long submissionId, Instant expiresAt) {
        byte[] raw = new byte[TOKEN_BYTES];
        random.nextBytes(raw);
        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw);
        repository.replaceToken(submissionId, hash(token), expiresAt, clock.instant());
        return token;
    }

    private void discardUnsent(boolean sent, byte[] hash) {
        if (!sent) {
            // 보내지 못한 링크의 토큰은 버린다. 받지 못한 사람은 다시 요청한다.
            repository.deleteToken(hash);
        }
    }

    /** 주소마다의 한도의 키: 주소가 아니라 주소 해시의 앞부분이다(횟수 제한 표에 주소가 남지 않게). */
    static String addressKey(String email) {
        return HexFormat.of()
                .formatHex(hash(email))
                .substring(0, 32);
    }

    private static byte[] hash(String value) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    private String text(String key, Locale locale) {
        String text = messages.getMessage(key, null, key, locale);
        return text == null ? key : text;
    }
}

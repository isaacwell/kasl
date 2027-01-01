package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.TextInputs;
import dev.isaacwell.kasl.forms.FormField.FormOption;
import dev.isaacwell.kasl.forms.internal.FormSubmissionRequest.FormConsentRequest;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormListColumn;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormListValue;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormReceipt;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormReply;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormSubmissionDetail;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormSubmissionSummary;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormSubmissionValue;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormSummary;
import dev.isaacwell.kasl.forms.FormViews.PublicFormField;
import dev.isaacwell.kasl.forms.FormViews.PublicFormOption;
import dev.isaacwell.kasl.forms.FormViews.PublicFormTransfer;
import dev.isaacwell.kasl.forms.FormViews.PublicFormTransferItem;
import dev.isaacwell.kasl.forms.FormViews.PublicFormView;
import dev.isaacwell.kasl.html.PersonalDataPatterns;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.EmailAddresses;
import dev.isaacwell.kasl.policy.PrivacyPolicyRequiredException;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.forms.FormSubmissions;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.forms.PublicFormContacts;
import dev.isaacwell.kasl.forms.PublicFormHandler;
import dev.isaacwell.kasl.forms.PublicFormSubmission;
import dev.isaacwell.kasl.forms.FormField;
import dev.isaacwell.kasl.forms.FormFieldType;
import dev.isaacwell.kasl.forms.FormReplies;
import dev.isaacwell.kasl.forms.EnforcedPrivacyPolicy;
import dev.isaacwell.kasl.forms.OverseasTransfer;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.transaction.annotation.Transactional;

/**
 * 공개 폼의 제출과 그 처리 ({@code docs/recipes/public-screen.md} "공개 폼"). 사이트에는 폼 정의를 내주는 {@link FormSubmissions}만 공개한다.
 *
 * <ul>
 * <li><b>제출</b>: 폼 정의로 값을 검증하고, 동의를 받는 폼은 만 14세 이상이라는 확인이나 수집·이용 동의가 없으면 거부한다. 시행 중인 처리방침에 그 폼에 닿는 국외 이전이 있으면 국외 이전 동의도
 * 있어야 한다. 동의 시각, 그때 보여 준 문구, 그때 시행 중이던 처리방침의 버전 번호를 함께 저장한다. 방문자의 IP는 저장하지 않는다. 화면이 보낸 중복 제출 막기
 * 값({@link FormSubmissionRequest#idempotencyKey()})이 같은 제출이 그 폼에 남아 있으면 새로 저장하지 않고 처음 받은 결과를 돌려준다. 값은 제출 행에만 있어 행과 함께
 * 파기된다.
 * <li><b>열람</b>: 관리자의 목록·상세 열람은 코어가 응답에서 정보주체 참조({@code form-submission:<id>})를 읽어 감사 로그에 자동으로 남긴다. 목록에는 폼 정의가 고른
 * 항목({@link FormField#asListColumn()})만 싣는다(출력 항목 최소화). 그 가운데 한 줄 글은 개인정보 패턴이 걸리거나 관리자가 가린 접수면 값을 싣지 않는다.
 * <li><b>답변</b>: 답변하는 폼({@link PublicForm#replyable()})이면 관리자가 상세에서 답변을 쓴다. 처음 쓰면 상태가 "답변 완료"가 되고 문의자에게 알린다. 고칠 때는 관리자가
 * 고르면 다시 알린다. 쓰고 고친 사람·시각·알림 여부는 감사 로그에 남고 본문은 남기지 않는다 ({@link FormReplies}).
 * <li><b>파기</b>: 보유 기간이 지난 제출은 야간 작업이 지운다(답변과 링크 토큰도 함께). "계약 체결 과정" 폼의 제출은 계약이 맺어지지 않았으면 관리자가 바로 지운다(삭제). 보유 기간은 사이트가
 * 정한 대로 쓰고 30일보다 길면 경고만 한다. 파기는 다시 적용 기록에 남아 복원 뒤에도 다시 지워진다.
 * </ul>
 *
 * <p>
 * 폼마다 관리자 메뉴({@code form-<이름>})가 하나씩이라 권한 선언을 애너테이션으로 적을 수 없다. 그래서 관리자용 메소드가 받은 관리자의 권한을 직접 본다.
 */
public class FormSubmissionService implements FormSubmissions {

    private static final Logger log = LoggerFactory.getLogger(FormSubmissionService.class);

    /** 감사 기록과 다시 적용 기록의 대상 종류. */
    public static final String TARGET = "form-submission";

    /** 다시 적용 기록의 종류: 제출 파기. */
    public static final String REPLAY_PURGE = "form.submission.purge";

    /** 처리방침의 주소. */
    public static final String POLICY_URL = "/privacy";

    private static final Pattern PHONE = Pattern.compile("\\+?[0-9][0-9 ()-]{5,28}[0-9]");

    /** 날짜 값의 모양. {@code LocalDate}는 네 자리를 넘는 연도도 읽는다. */
    private static final Pattern DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");

    /** 수 값의 모양. */
    private static final Pattern NUMBER = Pattern.compile("-?[0-9]{1,15}");

    /** 목록에 보일 한 줄 글과 수의 개인정보 모양 검사. 댓글의 개인정보 경고, AI로 보내기 전의 검사와 같은 패턴이다. */
    private static final PersonalDataPatterns PERSONAL_DATA = new PersonalDataPatterns();

    private final PublicForms forms;

    private final FormSubmissionRepository repository;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final PublicFormHandlers handlers;

    private final FormMails mails;

    private final FormReplies replies;

    private final MessageSource messages;

    private final EnforcedPrivacyPolicy policies;

    private final PublicFormContacts contacts;

    private final AutoPurge autoPurge;

    private final PurgeGuard purgeGuard;

    private final Clock clock;

    /**
     * 야간 파기를 돌리는 곳. 근거가 "기타"인 자동 삭제 보류가 걸린 제출의 id를 넘겨 파기를 부르고 그 수를 돌려준다. 백업에서 복원한 뒤 며칠은 부르지 않고 0을 돌려준다.
     */
    @FunctionalInterface
    public interface AutoPurge {

        int run(ToIntFunction<Set<Long>> purge);
    }

    /**
     * 관리자가 파기하기 전에 자동 삭제 보류를 확인하는 곳. 코어의 자동 삭제 보류가 구현한다. 보류 기능이 없으면 {@link #NONE}.
     */
    public interface PurgeGuard {

        /** 막지 않는다. */
        PurgeGuard NONE = new PurgeGuard() {

            @Override
            public AdminPurgeCheck check(long submissionId, @Nullable Long memberId, Instant submittedAt) {
                return AdminPurgeCheck.FREE;
            }

            @Override
            public void confirm(long submissionId, @Nullable Long memberId, Instant submittedAt,
                    @Nullable String reason) {
                // 막지 않는다
            }
        };

        /**
         * 지금 파기할 때 까닭을 받아야 하는지. 상세 화면이 버튼을 누르기 전에 본다. 회원이 낸 제출이면, 그 회원에 걸린 보류의 기간에 낸 날이 드는 것도 보류가 걸린 것으로 본다.
         *
         * @param memberId
         *            낸 회원. 비회원이 냈거나 연결이 없으면 {@code null}
         * @param submittedAt
         *            낸 시각
         */
        AdminPurgeCheck check(long submissionId, @Nullable Long memberId, Instant submittedAt);

        /** 파기 요청을 확인한다. 까닭이 필요한데 없으면 400을 던지고, 받은 까닭은 감사 로그에 남긴다. */
        void confirm(long submissionId, @Nullable Long memberId, Instant submittedAt, @Nullable String reason);
    }

    /**
     * @param forms
     *            등록된 폼
     * @param handlers
     *            사이트가 등록한 접수 처리기
     * @param repository
     *            제출 기록 저장소
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param mails
     *            제출 알림 메일
     * @param replies
     *            답변 알림
     * @param messages
     *            문구 사전
     * @param policies
     *            지금 시행 중인 처리방침(버전 번호와 국외 이전)
     * @param contacts
     *            관리자가 저장한 연락처
     * @param autoPurge
     *            야간 파기를 자동 삭제 보류에 묻고 돌리는 곳
     * @param purgeGuard
     *            관리자의 파기를 자동 삭제 보류에 묻는 곳
     * @param clock
     *            현재 시각의 출처
     */
    public FormSubmissionService(PublicForms forms, PublicFormHandlers handlers, FormSubmissionRepository repository,
            AuditLog auditLog,
            ReplayLog replayLog, FormMails mails, FormReplies replies, MessageSource messages,
            EnforcedPrivacyPolicy policies, PublicFormContacts contacts, AutoPurge autoPurge,
            PurgeGuard purgeGuard,
            Clock clock) {
        this.contacts = contacts;
        this.autoPurge = autoPurge;
        this.purgeGuard = purgeGuard;
        this.forms = forms;
        this.handlers = handlers;
        this.repository = repository;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.mails = mails;
        this.replies = replies;
        this.messages = messages;
        this.policies = policies;
        this.clock = clock;
    }

    // ---- 공개용 ----

    @Override
    public PublicFormView describe(String key, Locale locale) {
        PublicForm form = forms.require(key);
        List<PublicFormField> fields = new ArrayList<>();
        for (FormField field : form.fields()) {
            List<PublicFormOption> options = new ArrayList<>();
            for (FormOption option : field.options()) {
                options.add(new PublicFormOption(option.value(), text(option.labelKey(), locale)));
            }
            String helpKey = field.helpKey();
            fields.add(new PublicFormField(field.name(), field.type(), text(field.labelKey(), locale),
                    field.required(), field.maxLength(), options, helpKey == null ? null : text(helpKey, locale),
                    field.min(), field.max()));
        }
        String alternativeKey = form.alternativeContactKey();
        boolean personal = form.collectsPersonalData();
        // 개인정보를 받는 폼은 처리방침을 시행하기 전에 받지 않는다(처리 항목과 근거를 공개하기 전이다, 개인정보 보호법 제30조). 화면은 양식 대신 "준비 중"을 그린다
        EnforcedPrivacyPolicy.Current policy = personal ? policies.current() : null;
        String alternative = null;
        if (form.consentRequired() && alternativeKey != null) {
            // 처리방침을 시행하기 전에는 보호책임자의 연락처를 아직 공개하지 않은 것이다: 저장한 값을 싣지 않는다
            alternative = policy == null ? text(alternativeKey, locale) : alternativeText(alternativeKey, locale);
        }
        return new PublicFormView(form.key(), text(form.labelKey(), locale), fields, purposeText(form, locale),
                retentionText(form.retention(), locale), personalItems(form, locale), form.consentRequired(),
                policy == null ? null : transfer(form, transfersOf(form, policy), locale),
                alternative, POLICY_URL,
                policy == null ? null : policy.version(), form.replyable(), personal && policy == null);
    }

    /** 다른 연락 방법의 문구. 관리자가 저장한 연락처로 안내하는 폼이면 그 연락처로 만든다. */
    private String alternativeText(String key, Locale locale) {
        PublicFormContacts.Contact contact = key.equals(PublicForm.SETTINGS_CONTACT) ? contacts.current() : null;
        if (contact == null) {
            return text(key, locale);
        }
        String phone = contact.phone();
        String email = contact.email();
        String saved = phone == null ? "email" : email == null ? "phone" : "both";
        return messages.getMessage("kasl.forms.alternative." + contact.owner()
                .code() + "." + saved, new Object[]{phone == null ? "" : phone, email == null ? "" : email}, locale);
    }

    /** 시행 중인 처리방침의 국외 이전 가운데 이 폼으로 받은 정보에 닿는 것. */
    private static List<OverseasTransfer> transfersOf(PublicForm form, EnforcedPrivacyPolicy.Current policy) {
        return policy.transfers()
                .stream()
                .filter(transfer -> transfer.appliesTo(form))
                .toList();
    }

    /** 폼의 국외 이전 안내. 닿는 이전이 없으면 {@code null}. */
    private @Nullable PublicFormTransfer transfer(PublicForm form, List<OverseasTransfer> transfers, Locale locale) {
        if (transfers.isEmpty()) {
            return null;
        }
        return new PublicFormTransfer(form.consentRequired(), transfers.stream()
                .map(transfer -> transfer.describe(sentItems(form, transfer, locale), messages, locale))
                .toList(), refusal(form, transfers, locale));
    }

    /** 이 폼에서 보내는 정보: 이메일 발송이면 답변을 알릴 주소, 아니면 입력한 내용 전부. 처리방침의 표에 적은 항목이 아니라 그 폼의 항목이다. */
    private String sentItems(PublicForm form, OverseasTransfer transfer, Locale locale) {
        if (transfer.purpose() == OverseasTransfer.Purpose.MAIL) {
            String email = form.replyEmailField();
            String label = form.fields()
                    .stream()
                    .filter(field -> field.name()
                            .equals(email))
                    .map(field -> text(field.labelKey(), locale))
                    .findFirst()
                    .orElse("");
            return messages.getMessage("kasl.forms.overseas.items.mail", new Object[]{label}, locale);
        }
        return messages.getMessage("kasl.forms.overseas.items.form", new Object[]{String.join(", ", personalItems(
                form, locale))}, locale);
    }

    /** 거부하는 방법과 거부의 효과. 동의를 받는 폼은 다른 연락 방법을, 아니면 처리방침에 직접 적은 방법이나 보내지 않는 방법을 안내한다. */
    private String refusal(PublicForm form, List<OverseasTransfer> transfers, Locale locale) {
        if (form.consentRequired()) {
            String alternative = form.alternativeContactKey();
            return messages.getMessage("kasl.forms.overseas.refusal.consent", new Object[]{alternative == null
                    ? ""
                    : alternativeText(alternative, locale)}, locale);
        }
        List<String> written = transfers.stream()
                .map(transfer -> transfer.refusal(locale))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        return written.isEmpty() ? text("kasl.forms.overseas.refusal.contract", locale) : String.join(" ", written);
    }

    /**
     * 제출을 받는다.
     *
     * @param locale
     *            제출한 화면의 언어
     * @param memberId
     *            로그인한 회원이 답변하는 폼으로 낸 제출이면 그 회원({@link FormReplies#submitter}). 아니면 {@code null}
     * @throws NotFoundException
     *             등록하지 않은 폼
     * @throws InvalidInputException
     *             값이 폼 정의에 맞지 않거나 필요한 동의가 없을 때, 또는 접수 처리기({@link PublicFormHandler})가 거절했을 때
     * @throws PrivacyPolicyRequiredException
     *             개인정보를 받는 폼인데 시행 중인 처리방침이 없을 때
     * @throws PrivacyPolicyChangedException
     *             방문자가 읽은 안내 뒤에 처리방침의 새 버전이 시행됐을 때
     */
    @Transactional
    public FormReceipt submit(String key, FormSubmissionRequest request, Locale locale, @Nullable Long memberId) {
        PublicForm form = forms.require(key);
        Instant now = clock.instant();
        String website = request.website();
        if (website != null && !website.isBlank()) {
            // 사람에게 보이지 않는 칸을 채운 자동 등록이다. 받은 것처럼 답하고 저장하지 않는다(거부하면 칸의 뜻을 알려 주게 된다).
            return new FormReceipt(now);
        }
        // 같은 중복 제출 막기 값으로 받은 제출이 있으면 다시 받지 않고 처음 결과를 준다. 응답을 받지 못한 화면이 다시 보낸 것이다
        UUID idempotencyKey = request.idempotencyKey();
        if (idempotencyKey != null) {
            Optional<Instant> received = repository.receivedAt(form.key(), idempotencyKey);
            if (received.isPresent()) {
                return new FormReceipt(received.get());
            }
        }
        // 개인정보를 받는 폼은 처리방침을 시행한 뒤에만 받는다: 보호법 제30조의 공개 전에 수집을 시작하지 않는다
        EnforcedPrivacyPolicy.Current policy = form.collectsPersonalData() ? policies.current() : null;
        String currentPolicy = form.collectsPersonalData()
                ? PrivacyPolicyRequiredException.requireVersion(policy == null ? null : policy.version())
                : null;
        FormConsentRequest consent = request.consent();
        if (form.consentRequired() && consent != null && !Objects.equals(consent.policyVersion(), currentPolicy)) {
            // 읽은 안내와 지금의 안내가 다를 수 있다: 알고 한 동의가 되게 새 안내로 다시 받는다. 동의를 받지 않는 폼은 기록할 동의가 없어 그대로 받는다
            throw new PrivacyPolicyChangedException();
        }
        List<FieldMessage> errors = new ArrayList<>();
        Map<String, Object> values = validate(form, request.values(), locale, errors);
        Instant consentedAt = null;
        String consentText = null;
        String policyVersion = null;
        if (form.consentRequired()) {
            PublicFormTransfer transfer = policy == null ? null : transfer(form, transfersOf(form, policy), locale);
            if (consent == null || !consent.fourteenOrOlder()) {
                String alternative = form.alternativeContactKey();
                errors.add(FieldMessage.of("consent.fourteenOrOlder", "kasl.forms.error.fourteen-or-older-required",
                        alternative == null ? "" : alternativeText(alternative, locale)));
            }
            if (consent == null || !consent.collection()) {
                errors.add(FieldMessage.of("consent.collection", "kasl.forms.error.collection-consent-required"));
            }
            if (transfer != null && (consent == null || !consent.transfer())) {
                // 동의하지 않으면 제출 대신 다른 연락 방법을 안내한다.
                String alternative = form.alternativeContactKey();
                errors.add(FieldMessage.of("consent.transfer", "kasl.forms.error.transfer-consent-required",
                        alternative == null ? "" : alternativeText(alternative, locale)));
            }
            consentedAt = now;
            consentText = consentText(form, transfer, locale);
            // 동의할 때 시행 중이던 처리방침의 버전 (시행 중인 처리방침이 없으면 위에서 거부했다)
            policyVersion = currentPolicy;
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        Optional<Long> inserted = repository.insert(form.key(), values, locale.toLanguageTag(), consentedAt,
                consentText, policyVersion, plus(now, form.retention()), now, form.replyable() ? memberId : null,
                idempotencyKey);
        if (inserted.isEmpty() && idempotencyKey != null) {
            // 같은 값의 요청이 동시에 와 다른 쪽이 먼저 넣었다: 그 결과를 주고 알림은 한 번만 간다
            return new FormReceipt(repository.receivedAt(form.key(), idempotencyKey)
                    .orElse(now));
        }
        PublicFormHandler handler = handlers.find(form.key());
        if (handler != null) {
            // 저장이 끝나기 전에 부른다: 처리기가 예외를 던지면 접수와 동의 기록, 알림이 모두 없던 일이 된다
            handler.handle(new PublicFormSubmission(form, inserted.orElseThrow(), locale, now, values));
        }
        mails.notifyReceived(form, now);
        return new FormReceipt(now);
    }

    // ---- 관리용 ----

    /**
     * 이 관리자가 조회 권한을 가진 폼과 상태별 제출 수.
     */
    @Transactional(readOnly = true)
    public List<FormSummary> summaries(AdminPrincipal admin) {
        List<FormSummary> summaries = new ArrayList<>();
        for (PublicForm form : forms.all()) {
            if (!admin.has(form.menu(), PermissionAction.VIEW)) {
                continue;
            }
            Map<FormSubmissionStatus, Long> counts = repository.countByStatus(form.key());
            summaries.add(new FormSummary(form.key(), text(form.labelKey(), Locale.KOREAN), form.menu(),
                    form.collectsPersonalData(), form.preContract(), retentionText(form.retention(), Locale.KOREAN),
                    counts.getOrDefault(FormSubmissionStatus.RECEIVED, 0L),
                    counts.getOrDefault(FormSubmissionStatus.IN_PROGRESS, 0L),
                    counts.getOrDefault(FormSubmissionStatus.ANSWERED, 0L),
                    counts.getOrDefault(FormSubmissionStatus.CLOSED, 0L), form.replyable(),
                    form.listColumns()
                            .stream()
                            .map(field -> new FormListColumn(field.name(), text(field.labelKey(), Locale.KOREAN),
                                    field.type()))
                            .toList()));
        }
        return summaries;
    }

    /**
     * 이 관리자가 조회 권한을 가진 폼에 그때부터 들어온 제출의 수 (대시보드의 "이번 주"). 볼 수 있는 폼이 없으면 {@code null}.
     */
    @Transactional(readOnly = true)
    public @Nullable Long receivedSince(AdminPrincipal admin, Instant since) {
        List<String> keys = forms.all()
                .stream()
                .filter(form -> admin.has(form.menu(), PermissionAction.VIEW))
                .map(PublicForm::key)
                .toList();
        return keys.isEmpty() ? null : repository.countSince(keys, since);
    }

    /**
     * 제출 목록(최근 것부터). 열람 기록은 관리자 API의 응답을 쓸 때 코어가 자동으로 남긴다.
     *
     * @throws ForbiddenException
     *             그 폼의 조회 권한이 없을 때
     */
    public PageResponse<FormSubmissionSummary> list(AdminPrincipal admin, String key,
            @Nullable FormSubmissionStatus status, PageRequestParams page) {
        PublicForm form = require(admin, key, PermissionAction.VIEW);
        List<FormSubmissionSummary> items = repository.list(form.key(), status, page.offset(), page.size())
                .stream()
                .map(row -> new FormSubmissionSummary(row.id(), row.status(), row.createdAt(), row.handledAt(),
                        row.purgeAt(), row.version(), listValues(form, row)))
                .toList();
        long total = repository.count(form.key(), status);
        return PageResponse.of(items, page, total);
    }

    /**
     * 제출 상세. 열람 기록은 관리자 API의 응답을 쓸 때 코어가 자동으로 남긴다.
     *
     * @throws ForbiddenException
     *             그 폼의 조회 권한이 없을 때
     * @throws NotFoundException
     *             없는(또는 파기된) 제출
     */
    public FormSubmissionDetail get(AdminPrincipal admin, String key, long id) {
        PublicForm form = require(admin, key, PermissionAction.VIEW);
        FormSubmissionRepository.Row row = repository.find(form.key(), id)
                .orElseThrow(NotFoundException::new);
        return detail(form, row);
    }

    /**
     * 접수 목록에서 이 접수의 제목(목록에 보이는 한 줄 글 항목)을 가리거나 다시 보인다. 목록에서만 가리고 원문은 상세에 그대로 남는다. 처리 상태를 바꾸는 권한(수정)으로 한다. 값이 바뀌었을 때만 감사
     * 로그에 남기고 제목은 남기지 않는다.
     *
     * @throws ForbiddenException
     *             그 폼의 수정 권한이 없을 때
     * @throws NotFoundException
     *             없는 제출이거나 목록에 한 줄 글 항목을 보이지 않는 폼일 때
     */
    @Transactional
    public FormSubmissionDetail hideListTitle(AdminPrincipal admin, String key, long id, boolean hidden) {
        PublicForm form = require(admin, key, PermissionAction.UPDATE);
        if (form.hideableListColumns()
                .isEmpty()
                || repository.find(form.key(), id)
                        .isEmpty()) {
            throw new NotFoundException();
        }
        if (repository.updateListTitleHidden(id, hidden) > 0) {
            auditLog.record(
                    AuditEntry.builder(hidden ? FormAuditAction.LIST_TITLE_HIDE : FormAuditAction.LIST_TITLE_SHOW)
                            .target(TARGET, id, form.key())
                            .subjectRef(subjectRef(id))
                            .detail("form", form.key())
                            .build());
        }
        return detail(form, repository.find(form.key(), id)
                .orElseThrow(NotFoundException::new));
    }

    /**
     * 처리 상태를 바꾼다. 파기 예정 시각은 받은 때부터 보유 기간 끝으로 다시 맞춘다.
     *
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 사람이 먼저 바꿨을 때
     */
    @Transactional
    public FormSubmissionDetail changeStatus(AdminPrincipal admin, String key, long id, FormStatusRequest request) {
        PublicForm form = require(admin, key, PermissionAction.UPDATE);
        FormSubmissionRepository.Row row = repository.find(form.key(), id)
                .orElseThrow(NotFoundException::new);
        if (request.status() == FormSubmissionStatus.ANSWERED && row.reply() == null) {
            // "답변 완료"는 답변을 쓰면 정해지는 상태다. 답변 없이 고를 수 없다.
            throw InvalidInputException.of("status", "kasl.forms.error.answered-without-reply");
        }
        Period retention = form.retention();
        Instant now = clock.instant();
        if (repository.updateStatus(id, request.version(), request.status(), admin.id(), now,
                plus(row.createdAt(), retention)) == 0) {
            throw new ConflictException();
        }
        auditLog.record(AuditEntry.builder(FormAuditAction.STATUS)
                .target(TARGET, id, form.key())
                .subjectRef(subjectRef(id))
                .detail("form", form.key())
                .detail("from", row.status()
                        .name())
                .detail("to", request.status()
                        .name())
                .build());
        return detail(form, repository.find(form.key(), id)
                .orElseThrow(NotFoundException::new));
    }

    /**
     * 답변을 쓰거나 고친다. 처음 쓰면 상태가 "답변 완료"가 되고 문의자에게 알린다. 고칠 때는 {@link FormReplyRequest#notifyAgain()}가 참일 때만 다시 알린다.
     *
     * @throws ForbiddenException
     *             그 폼의 수정 권한이 없을 때
     * @throws NotFoundException
     *             없는 제출이거나 답변하지 않는 폼일 때
     * @throws InvalidInputException
     *             본문이 비었거나 너무 길 때
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 사람이 먼저 바꿨을 때
     */
    @Transactional
    public FormSubmissionDetail reply(AdminPrincipal admin, String key, long id, FormReplyRequest request) {
        PublicForm form = require(admin, key, PermissionAction.UPDATE);
        if (!form.replyable()) {
            throw new NotFoundException();
        }
        FormSubmissionRepository.Row row = repository.find(form.key(), id)
                .orElseThrow(NotFoundException::new);
        String body = request.body()
                .strip();
        if (body.isEmpty()) {
            throw InvalidInputException.of("body", "kasl.forms.error.required");
        }
        if (body.length() > FormReplies.MAX_REPLY_LENGTH) {
            throw new InvalidInputException(
                    List.of(FieldMessage.of("body", "kasl.forms.error.too-long", FormReplies.MAX_REPLY_LENGTH)));
        }
        boolean first = row.reply() == null;
        if (repository.saveReply(id, request.version(), body, admin.id(), clock.instant(), first) == 0) {
            throw new ConflictException();
        }
        FormSubmissionRepository.Row saved = repository.find(form.key(), id)
                .orElseThrow(NotFoundException::new);
        boolean notified = (first || request.notifyAgain()) && replies.notifyReply(form, saved.id(), saved.createdAt(),
                saved.locale(), saved.values(), saved.memberId());
        auditLog.record(AuditEntry.builder(FormAuditAction.REPLY)
                .target(TARGET, id, form.key())
                .subjectRef(subjectRef(id))
                .detail("form", form.key())
                .detail("first", first)
                .detail("notified", notified)
                .detail("length", body.length())
                .build());
        return detail(form, saved);
    }

    /**
     * 제출을 바로 파기한다(계약 없이 끝난 상담, 정보주체의 삭제 요구). 까닭의 종류는 꼭 고르고, "기타"이거나 근거가 "기타"인 보류가 걸렸으면 까닭의 글도 꼭 있다. 감사 로그에 까닭이 남고, 파기
     * 기록에 "관리자가 직접 파기"로 들어간다.
     *
     * @throws ForbiddenException
     *             그 폼의 삭제 권한이 없을 때
     * @throws InvalidInputException
     *             까닭의 종류가 없거나, 까닭의 글이 꼭 있어야 하는데 없거나, 500자를 넘을 때(400)
     */
    @Transactional
    public void purge(AdminPrincipal admin, String key, long id, @Nullable FormPurgeCause cause,
            @Nullable String reason) {
        PublicForm form = require(admin, key, PermissionAction.DELETE);
        FormSubmissionRepository.Row row = repository.find(form.key(), id)
                .orElseThrow(NotFoundException::new);
        if (cause == null) {
            throw InvalidInputException.of("cause", "kasl.forms.error.purge-cause");
        }
        String note = reason == null || reason.isBlank() ? null : reason.strip();
        if ((note != null && note.length() > 500) || (cause == FormPurgeCause.OTHER && note == null)) {
            throw InvalidInputException.of("reason", "kasl.forms.error.purge-reason");
        }
        // 근거가 "기타"인 보류(직접, 또는 낸 회원에 걸린 보류)가 있으면 까닭을 받는다. 영장·법원 명령, 법령상 보존 의무의 보류는 걸 때 사본을 떠 두므로 막지 않는다
        purgeGuard.confirm(id, row.memberId(), row.createdAt(), note);
        repository.delete(id);
        recordPurge(id, form.key(), cause.code(), note);
    }

    /**
     * 파기 예정 시각이 지난 제출을 지운다. 야간 예약 작업이 부른다. 근거가 "기타"인 자동 삭제 보류가 걸린 제출은 건너뛰고, 백업에서 복원한 뒤 며칠은 쉰다.
     *
     * @return 지운 수
     */
    @Transactional
    public int purgeExpired() {
        return autoPurge.run(this::deleteDue);
    }

    private int deleteDue(Set<Long> held) {
        if (!held.isEmpty()) {
            log.info("자동 삭제 보류가 걸린 폼 제출 {}건은 보유 기간이 지나도 지우지 않습니다", held.size());
        }
        List<FormSubmissionRepository.Purged> purged = repository.deleteDue(clock.instant(), held);
        for (FormSubmissionRepository.Purged row : purged) {
            recordPurge(row.id(), row.formKey(), "expired", null);
        }
        return purged.size();
    }

    /**
     * 복원 뒤 다시 적용: 그 제출이 되살아나 있으면 다시 지운다.
     *
     * @return 지웠는지(이미 없으면 거짓)
     */
    public boolean purgeForReplay(long id) {
        return repository.delete(id) > 0;
    }

    private void recordPurge(long id, String formKey, String reason, @Nullable String note) {
        auditLog.record(AuditEntry.builder(FormAuditAction.PURGE)
                .target(TARGET, id, formKey)
                .subjectRef(subjectRef(id))
                .detail("form", formKey)
                .detail("reason", reason)
                .detail("note", note)
                .build());
        // 정보주체를 식별하는 값은 넣지 않는다.
        replayLog.record(REPLAY_PURGE, ReplayTarget.of(TARGET, id), Map.of("form", formKey));
    }

    /**
     * 유출 통지의 대상을 읽는다 (개인정보 보호법 제34조). 그 폼에 기간 안에 낸 제출의 id, 고른 이메일 항목의 값, 언어다. 근거가 "기타"인 보류로 파기를 건너뛴 제출도 아직 있는 개인정보라
     * 넣는다. 주소를 화면·로그에 내지 않고 통지 메일에만 쓴다.
     *
     * @param emailField
     *            이 폼의 이메일 항목(제출한 본인의 주소). 이메일 항목이 없는 폼은 {@code null}이고 모든 제출이 "연락처 모름"이다
     * @param limit
     *            최대 수. 넘으면 {@code limit + 1}개를 돌려준다
     * @throws NotFoundException
     *             등록하지 않은 폼
     */
    public List<IncidentContact> incidentContacts(String formKey, @Nullable String emailField, Instant from,
            Instant until, @Nullable List<FormSubmissionStatus> statuses, int limit) {
        forms.require(formKey);
        return repository.contacts(formKey, emailField, from, until, statuses, limit)
                .stream()
                .map(contact -> new IncidentContact(contact.id(), contact.email(), contact.locale()))
                .toList();
    }

    /**
     * 유출 통지의 대상 제출 하나.
     *
     * @param id
     *            제출 id
     * @param email
     *            고른 이메일 항목의 값(정규화된 주소). 비었으면 {@code null}
     * @param locale
     *            제출할 때의 언어
     */
    public record IncidentContact(long id, @Nullable String email, String locale) {

        @Override
        public String toString() {
            return "IncidentContact[id=" + id + "]";
        }
    }

    /**
     * 제출 한 건을 가리키는 정보주체 참조. 제출한 사람의 계정이 없으므로 제출 기록의 id로 가리킨다.
     */
    public static String subjectRef(long id) {
        return TARGET + ":" + id;
    }

    private PublicForm require(AdminPrincipal admin, String key, PermissionAction action) {
        PublicForm form = forms.require(key);
        if (!admin.has(form.menu(), action)) {
            throw new ForbiddenException();
        }
        return form;
    }

    private FormSubmissionDetail detail(PublicForm form, FormSubmissionRepository.Row row) {
        List<FormSubmissionValue> values = new ArrayList<>();
        Map<String, Object> remaining = new LinkedHashMap<>(row.values());
        for (FormField field : form.fields()) {
            Object value = remaining.remove(field.name());
            if (value != null) {
                // 선택 항목은 목록과 같게 선택지의 글로 보인다(정의에서 빠진 옛 선택지면 저장값 그대로)
                String shown = field.type() == FormFieldType.SELECT
                        ? optionLabel(field, String.valueOf(value))
                        : String.valueOf(value);
                values.add(new FormSubmissionValue(field.name(), text(field.labelKey(), Locale.KOREAN), shown,
                        field.personalData(), field.type()));
            }
        }
        // 폼 정의에서 빠진 옛 항목의 값: 무엇인지 모르므로 개인정보로 다룬다. 저장값이 예/아니요면 예/아니요 항목으로 알린다.
        for (Map.Entry<String, Object> entry : remaining.entrySet()) {
            values.add(new FormSubmissionValue(entry.getKey(), entry.getKey(), String.valueOf(entry.getValue()),
                    true, entry.getValue() instanceof Boolean ? FormFieldType.CHECKBOX : null));
        }
        FormSubmissionRepository.Reply reply = row.reply();
        FormReply shown = reply == null
                ? null
                : new FormReply(reply.body(), reply.repliedBy(), reply.repliedByName(), reply.repliedAt(),
                        reply.updatedBy(), reply.updatedByName(), reply.updatedAt());
        List<FormField> hideable = form.hideableListColumns();
        boolean autoHidden = hideable.stream()
                .anyMatch(field -> looksPersonal(row.values()
                        .get(field.name())));
        return new FormSubmissionDetail(row.id(), row.formKey(), row.status(), row.locale(), values,
                row.consentedAt(), row.consentText(), row.policyVersion(), row.createdAt(), row.handledBy(),
                row.handledByName(), row.handledAt(), row.purgeAt(), row.version(), form.replyable(),
                row.memberId() != null, shown, purgeGuard.check(row.id(), row.memberId(), row.createdAt()),
                hideable.stream()
                        .map(field -> text(field.labelKey(), Locale.KOREAN))
                        .toList(),
                row.listTitleHidden(), autoHidden);
    }

    /**
     * 목록의 한 행에 보일 항목 값들. 한 줄 글은 관리자가 가렸거나 개인정보 모양이 있으면 값을 싣지 않고 까닭만 싣는다. 선택 항목은 선택지의 글, 예/아니요 항목은
     * {@code true}/{@code false}다.
     */
    private List<FormListValue> listValues(PublicForm form, FormSubmissionRepository.Row row) {
        List<FormListValue> shown = new ArrayList<>();
        for (FormField field : form.listColumns()) {
            Object raw = row.values()
                    .get(field.name());
            String value = raw == null ? "" : String.valueOf(raw);
            if (value.isEmpty()) {
                shown.add(new FormListValue(field.name(), null, null));
            } else if (field.type() == FormFieldType.TEXT && row.listTitleHidden()) {
                shown.add(new FormListValue(field.name(), null, FormListHidden.ADMIN));
            } else if ((field.type() == FormFieldType.TEXT || field.type() == FormFieldType.NUMBER)
                    && looksPersonal(value)) {
                shown.add(new FormListValue(field.name(), null, FormListHidden.PERSONAL_DATA));
            } else if (field.type() == FormFieldType.SELECT) {
                shown.add(new FormListValue(field.name(), optionLabel(field, value), null));
            } else {
                shown.add(new FormListValue(field.name(), value, null));
            }
        }
        return shown;
    }

    /** 값에 개인정보로 보이는 모양(주민등록번호, 전화번호, 이메일 등)이 있는지. */
    private static boolean looksPersonal(@Nullable Object value) {
        return value != null && !PERSONAL_DATA.find(String.valueOf(value))
                .isEmpty();
    }

    /** 선택 항목 값의 선택지 글. 정의에서 빠진 옛 선택지면 값 그대로다. */
    private String optionLabel(FormField field, String value) {
        return field.options()
                .stream()
                .filter(option -> option.value()
                        .equals(value))
                .findFirst()
                .map(option -> text(option.labelKey(), Locale.KOREAN))
                .orElse(value);
    }

    /** 달력에 있는 날짜면 {@code 2027-03-02} 모양의 글, 아니면 {@code null}. */
    private static @Nullable String date(String text) {
        if (!DATE.matcher(text)
                .matches()) {
            return null;
        }
        try {
            return LocalDate.parse(text)
                    .toString();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * 이 항목이 받는 정수면 앞의 0을 지운 숫자 글, 아니면 {@code null}. 숫자와 맨 앞의 빼기 기호만 남으므로 표 계산 프로그램에 붙여도 수식이 되지 않는다. 음수는 범위가 음수에서 시작하는
     * 항목만 받는다.
     */
    private static @Nullable String number(FormField field, String text) {
        if (!NUMBER.matcher(text)
                .matches()) {
            return null;
        }
        long value = Long.parseLong(text);
        return value < 0 && !acceptsNegative(field) ? null : Long.toString(value);
    }

    private static boolean acceptsNegative(FormField field) {
        String min = field.min();
        return min != null && Long.parseLong(min) < 0;
    }

    /** 날짜·수 값이 항목의 범위 밖이면 그 오류, 안이면 {@code null}. */
    private static @Nullable FieldMessage outOfRange(FormField field, String path, String value,
            Locale locale) {
        String min = field.min();
        String max = field.max();
        boolean date = field.type() == FormFieldType.DATE;
        if ((min == null || compare(date, value, min) >= 0) && (max == null || compare(date, value, max) <= 0)) {
            return null;
        }
        String key = date ? "kasl.forms.error.date-range" : "kasl.forms.error.number-range";
        if (max == null) {
            return FieldMessage.of(path, key + ".min", bound(locale, date, Objects.requireNonNull(min)));
        }
        return min == null
                ? FieldMessage.of(path, key + ".max", bound(locale, date, max))
                : FieldMessage.of(path, key, bound(locale, date, min), bound(locale, date, max));
    }

    private static int compare(boolean date, String left, String right) {
        return date
                ? LocalDate.parse(left)
                        .compareTo(LocalDate.parse(right))
                : Long.compare(Long.parseLong(left), Long.parseLong(right));
    }

    /** 문구에 넣을 범위의 끝. 수는 문구를 풀 때 그 언어의 쉼표가 들어가도록 수로 넘긴다. */
    private static Object bound(Locale locale, boolean date, String value) {
        return date ? KstTime.formatDate(LocalDate.parse(value), locale) : Long.valueOf(value);
    }

    /** 폼 정의로 값을 검증한다. 정의에 없는 항목, 빠진 필수 항목, 종류에 맞지 않는 값을 모아 알린다. */
    private static Map<String, Object> validate(PublicForm form, Map<String, @Nullable Object> submitted,
            Locale locale, List<FieldMessage> errors) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (String name : submitted.keySet()) {
            if (form.fields()
                    .stream()
                    .noneMatch(field -> field.name()
                            .equals(name))) {
                errors.add(FieldMessage.of("values", "kasl.forms.error.unknown-field"));
                return values;
            }
        }
        for (FormField field : form.fields()) {
            String path = "values." + field.name();
            Object raw = submitted.get(field.name());
            if (field.type() == FormFieldType.CHECKBOX) {
                if (raw != null && !(raw instanceof Boolean)) {
                    errors.add(FieldMessage.of(path, "kasl.forms.error.invalid"));
                    continue;
                }
                boolean checked = Boolean.TRUE.equals(raw);
                if (field.required() && !checked) {
                    errors.add(FieldMessage.of(path, "kasl.forms.error.required"));
                }
                values.put(field.name(), checked);
                continue;
            }
            if (raw != null && !(raw instanceof String)) {
                errors.add(FieldMessage.of(path, "kasl.forms.error.invalid"));
                continue;
            }
            String text = raw == null ? "" : ((String) raw).strip();
            if (text.isEmpty()) {
                if (field.required()) {
                    errors.add(FieldMessage.of(path, "kasl.forms.error.required"));
                }
                continue;
            }
            if (field.type() == FormFieldType.DATE || field.type() == FormFieldType.NUMBER) {
                String normalized = field.type() == FormFieldType.DATE ? date(text) : number(field, text);
                FieldMessage problem = normalized == null
                        ? FieldMessage.of(path, field.type() == FormFieldType.DATE
                                ? "kasl.forms.error.date"
                                : acceptsNegative(field)
                                        ? "kasl.forms.error.number.negative"
                                        : "kasl.forms.error.number")
                        : outOfRange(field, path, normalized, locale);
                if (problem == null) {
                    values.put(field.name(), Objects.requireNonNull(normalized));
                } else {
                    errors.add(problem);
                }
                continue;
            }
            if (text.length() > field.maxLength()) {
                errors.add(FieldMessage.of(path, "kasl.forms.error.too-long", field.maxLength()));
                continue;
            }
            boolean controlFree = field.type() == FormFieldType.MULTILINE
                    ? TextInputs.isMultiline(text)
                    : TextInputs.isSingleLine(text);
            if (!controlFree) {
                // 제어 문자: 한 줄 항목은 받지 않고, 여러 줄 항목은 탭과 줄바꿈만 받는다
                errors.add(FieldMessage.of(path, "kasl.forms.error.invalid"));
                continue;
            }
            String problem = switch (field.type()) {
                // 받는 사람 하나의 주소만 받는다: 주석·표시 이름은 답변 메일의 받는 사람을 방문자가 꾸미게 한다
                case EMAIL -> EmailAddresses.normalize(text)
                        .isPresent() ? null : "kasl.forms.error.email";
                case PHONE -> PHONE.matcher(text)
                        .matches() ? null : "kasl.forms.error.phone";
                case SELECT -> field.options()
                        .stream()
                        .anyMatch(option -> option.value()
                                .equals(text)) ? null : "kasl.forms.error.invalid";
                default -> null;
            };
            if (problem != null) {
                errors.add(FieldMessage.of(path, problem));
                continue;
            }
            values.put(field.name(), field.type() == FormFieldType.EMAIL
                    ? EmailAddresses.normalize(text)
                            .orElse(text)
                    : text);
        }
        return values;
    }

    private List<String> personalItems(PublicForm form, Locale locale) {
        return form.fields()
                .stream()
                .filter(FormField::personalData)
                .map(field -> text(field.labelKey(), locale))
                .toList();
    }

    /**
     * 수집 목적의 글. 이메일 항목이 있는 폼은 "개인정보 유출 시 통지(개인정보 보호법 제34조)"를 늘 덧붙인다: 유출 통지에 그 주소를 쓰는 것을 수집 목적 안의 이용으로 만든다(제15조 ①의 "그 수집
     * 목적의 범위에서").
     */
    public String purposeText(PublicForm form, Locale locale) {
        String purpose = text(form.purposeKey(), locale);
        return hasEmailField(form) ? purpose + " " + text("kasl.forms.purpose.breach-notice", locale) : purpose;
    }

    /** 이메일 항목이 있는 폼인지. */
    public static boolean hasEmailField(PublicForm form) {
        return form.fields()
                .stream()
                .anyMatch(field -> field.type() == FormFieldType.EMAIL);
    }

    /** 제출 기록에 남기는 동의 문구: 만 14세 이상이라고 확인한 사실과, 그때 화면에 보여 준 내용(항목, 목적, 보유 기간). 국외 이전 동의도 받았으면 이전마다의 안내와 거부 방법을 잇는다. */
    private String consentText(PublicForm form, @Nullable PublicFormTransfer transfer, Locale locale) {
        List<String> parts = new ArrayList<>();
        parts.add(text("kasl.forms.consent.record.fourteen-or-older", locale));
        parts.add(messages.getMessage("kasl.forms.consent.record.collection", new Object[]{String.join(", ",
                personalItems(form, locale)), purposeText(form, locale), retentionText(form.retention(), locale)},
                locale));
        if (transfer != null) {
            for (PublicFormTransferItem item : transfer.items()) {
                parts.add(messages.getMessage("kasl.forms.consent.record.transfer", new Object[]{item.recipient(),
                        item.contact(), item.country(), item.sentItems(), item.whenHow(), item.purpose(),
                        item.retention()}, locale));
            }
            parts.add(transfer.refusal());
        }
        return String.join(" ", parts);
    }

    private String retentionText(Period period, Locale locale) {
        // 달은 12개월을 1년으로 올려 읽고(18개월 → 1년 6개월), 일은 적은 값 그대로 읽는다.
        Period normalized = period.normalized();
        List<String> parts = new ArrayList<>();
        addPart(parts, "kasl.forms.retention.years", normalized.getYears(), locale);
        addPart(parts, "kasl.forms.retention.months", normalized.getMonths(), locale);
        addPart(parts, "kasl.forms.retention.days", period.minusYears(period.getYears())
                .minusMonths(period.getMonths())
                .get(ChronoUnit.DAYS), locale);
        return String.join(" ", parts);
    }

    private void addPart(List<String> parts, String key, long amount, Locale locale) {
        if (amount > 0) {
            String text = messages.getMessage(key, new Object[]{amount}, "", locale);
            parts.add(text == null ? "" : text);
        }
    }

    private String text(String key, Locale locale) {
        String text = messages.getMessage(key, null, key, locale);
        return text == null ? key : text;
    }

    /** 달력 기준으로 기간을 더한다(한국 시간). */
    private static Instant plus(Instant from, Period period) {
        return from.atZone(KstTime.ZONE)
                .plus(period)
                .toInstant();
    }
}

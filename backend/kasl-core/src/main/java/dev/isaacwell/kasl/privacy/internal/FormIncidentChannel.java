package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.forms.FormField;
import dev.isaacwell.kasl.forms.FormFieldType;
import dev.isaacwell.kasl.forms.internal.FormSubmissionStatus;
import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.forms.internal.PublicForms;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.privacy.IncidentNoticeChannel;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts.LocaleCount;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts.RecipientRule;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts;
import dev.isaacwell.kasl.privacy.NoticePeople;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.privacy.PrivacyIncident;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import dev.isaacwell.kasl.privacy.PrivacyInputs;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 폼 제출자 메일 채널 ({@code form-mail}). 공개 폼의 이메일 항목({@link FormFieldType#EMAIL})에 적힌 주소로 유출 통지를 보낸다.
 *
 * <p>
 * 답변하는 폼은 답변을 알리는 이메일 항목으로 고정한다. 이메일 항목이 여럿인 폼은 어느 항목이 제출한 본인의 주소인지 고르게 한다(기본값 없음: 추천인 등 본인이 아닌 주소로 보내면 통지가 아니다). 이메일
 * 항목이 없는 폼과 빈 항목은 "연락처 모름"으로 세고 홈페이지 게시를 안내한다. 같은 주소는 한 번만 보낸다. 받은 사람은 제출 id로만 남기고 주소는 복사하지 않는다. 주소는 응답·로그·감사에 내지 않는다.
 */
public class FormIncidentChannel implements IncidentNoticeChannel {

    /** 채널 이름. */
    public static final String KEY = "form-mail";

    /** 연락처를 모를 때 홈페이지에 게시할 최소 일수(시행령 제39조 ③). 기간이 일 단위로만 정해져 있다. */
    @SuppressWarnings("JavaPeriodGetDays")
    private static final int POSTING_MIN_DAYS = ComplianceDefaults.PERSONAL_DATA_BREACH_POSTING_MIN.getDays();

    /** 보내기 API의 주소 끝. */
    public static final String PATH = "form-notices";

    private final PublicForms forms;

    private final FormSubmissionService submissions;

    private final PrivacyIncidents incidents;

    private final IncidentNoticeDrafts drafts;

    private final JdbcClient jdbcClient;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final MessageSource messages;

    /**
     * @param forms
     *            등록된 폼
     * @param submissions
     *            폼 제출
     * @param incidents
     *            유출 사고
     * @param drafts
     *            통지문
     * @param jdbcClient
     *            DB 연결(받은 사람 표)
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            트랜잭션
     * @param messages
     *            폼 이름의 문구
     */
    public FormIncidentChannel(PublicForms forms, FormSubmissionService submissions, PrivacyIncidents incidents,
            IncidentNoticeDrafts drafts, JdbcClient jdbcClient, AuditLog auditLog, TransactionTemplate transaction,
            MessageSource messages) {
        this.forms = forms;
        this.submissions = submissions;
        this.incidents = incidents;
        this.drafts = drafts;
        this.jdbcClient = jdbcClient;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.messages = messages;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public String labelKey() {
        return "kasl.privacy.channel.form-mail";
    }

    @Override
    public PrivacyIncident.Group group() {
        return PrivacyIncident.Group.FORM_SUBMITTERS;
    }

    @Override
    public String path() {
        return PATH;
    }

    @Override
    public int awaitingResult(List<Long> possibilityNotices, List<Long> resultNotices) {
        Set<String> waiting = receivedAddresses(possibilityNotices);
        waiting.removeAll(receivedAddresses(resultNotices));
        return waiting.size();
    }

    @Override
    public List<NoticeRecipient> recipients(long noticeId) {
        return jdbcClient.sql("""
                SELECT s.id, s.field_values ->> r.email_field
                  FROM kasl.privacy_incident_form_recipient r
                  JOIN kasl.form_submission s ON s.id = r.submission_id
                 WHERE r.notice_id = :notice AND s.field_values ->> r.email_field <> ''
                 ORDER BY s.id
                """)
                .param("notice", noticeId)
                .query((result, row) -> new NoticeRecipient(FormSubmissionService.TARGET, result.getLong(1), result
                        .getString(2)))
                .list();
    }

    /**
     * 고를 수 있는 폼과 그 이메일 항목.
     */
    public List<FormChoice> choices(Locale locale) {
        List<FormChoice> choices = new ArrayList<>();
        for (PublicForm form : forms.all()) {
            List<EmailField> fields = form.fields()
                    .stream()
                    .filter(field -> field.type() == FormFieldType.EMAIL)
                    .map(field -> new EmailField(field.name(), text(field.labelKey(), locale)))
                    .toList();
            choices.add(new FormChoice(form.key(), text(form.labelKey(), locale), fields, form.replyEmailField()));
        }
        return choices;
    }

    /**
     * 그 기준으로 보내면 몇 명에게 가는지 미리 본다. 주소는 내지 않는다.
     */
    public FormNoticePreview preview(long incidentId, FormNoticeTargetRequest target) {
        Selection selection = select(incidentId, target);
        return new FormNoticePreview(selection.submissions(), selection.addresses()
                .size(), selection.unknown(), POSTING_MIN_DAYS,
                drafts.channelPreview(incidentId, KEY, group(), selection
                        .locales(), selection.excluded(), selection.alreadyNoticed(), selection.withoutPrevious()));
    }

    /**
     * 통지를 보낸다: 주소마다 메일 한 통을 발송 대기에 넣고, 통지를 사고에 적고, 받은 제출을 남긴다. 감사 로그 {@code privacy.incident.form-notice.send}에 받은 제출의
     * 참조를 100건씩 남긴다.
     *
     * @throws InvalidInputException
     *             통지문이 없거나 법정 항목이 빠졌을 때, 대상이 없거나 너무 많거나 항목이 맞지 않을 때(400)
     * @throws ConflictException
     *             종결했거나 버전이 맞지 않는 사고이거나, 확인한 글이나 받는 사람의 수가 지금 보낼 것과 다를 때(409)
     */
    public PrivacyIncident send(long incidentId, FormNoticeRequest request) {
        PrivacyIncident incident = incidents.requireOpen(incidentId);
        FormNoticeTargetRequest target = PrivacyInputs.require(request.target(), "target");
        transaction.executeWithoutResult(status -> {
            Selection selection = select(incidentId, target);
            if (selection.addresses()
                    .isEmpty()) {
                throw InvalidInputException.of("target", "kasl.privacy.error.no-recipient");
            }
            IncidentNoticeDrafts.Sending sending = drafts.forSend(incidentId, group(), request.draftVersion(), request
                    .previewHash(), request.expectedCounts(), selection.locales());
            long noticeId = incidents.recordChannelNotice(incidentId,
                    new PrivacyIncidents.ChannelNotice(sending.record(), KEY,
                            audience(target), selection.addresses()
                                    .size(),
                            selection.unknown(), NoticePeople.count(incident, KEY, sending.record()
                                    .breachWording(),
                                    selection.addresses()
                                            .keySet(),
                                    this::receivedAddresses),
                            sending.mailBatchId()),
                    request.version());
            List<String> subjects = new ArrayList<>();
            for (Recipient recipient : selection.addresses()
                    .values()) {
                sending.enqueue("privacy.incident-notice.form", recipient.address(), recipient.locale());
                for (Map.Entry<Long, String> submission : recipient.submissions()
                        .entrySet()) {
                    Long submissionId = submission.getKey();
                    jdbcClient.sql("""
                            INSERT INTO kasl.privacy_incident_form_recipient (notice_id, submission_id, email_field)
                            VALUES (:notice, :submission, :field)
                            """)
                            .param("notice", noticeId)
                            .param("submission", submissionId)
                            .param("field", submission.getValue())
                            .update();
                    subjects.add(FormSubmissionService.subjectRef(submissionId));
                    if (subjects.size() == PrivacyFeature.SUBJECTS_PER_RECORD) {
                        record(incidentId, noticeId, selection, subjects);
                        subjects.clear();
                    }
                }
            }
            if (!subjects.isEmpty()) {
                record(incidentId, noticeId, selection, subjects);
            }
        });
        return incidents.find(incidentId)
                .orElseThrow();
    }

    private void record(long incidentId, long noticeId, Selection selection, List<String> subjects) {
        auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_FORM_NOTICE_SEND)
                .target(PrivacyFeature.INCIDENT_TYPE, incidentId)
                .subjectRef(String.join(",", subjects))
                .detail("notice_id", noticeId)
                .detail("submissions", selection.submissions())
                .detail("addresses", selection.addresses()
                        .size())
                .detail("unknown_contacts", selection.unknown())
                .build());
    }

    /** 통지 표에 보일 대상: 고른 폼의 이름(관리자 화면의 언어). 폼 키는 내부 값이라 보이지 않는다. 대상은 고를 때 등록된 폼인지 확인했다. */
    private String audience(FormNoticeTargetRequest target) {
        List<String> names = target.forms() == null
                ? List.of()
                : target.forms()
                        .stream()
                        .map(selection -> forms.require(selection.formKey()))
                        .map(form -> text(form.labelKey(), KaslLocales.ADMIN_LOCALE))
                        .toList();
        String text = String.join(", ", names);
        return text.length() > 200 ? text.substring(0, 200) : text;
    }

    /**
     * 이 통지를 받은 사람의 주소(소문자). 같은 사람이 낸 다른 제출로 다시 보내지 않게 주소로 비교한다. 주소는 보낼 때 쓴 이메일 항목에서 찾는다: 이번에 고른 폼이나 항목이 달라도 앞서 받은 사람을
     * 안다. 파기된 제출은 받은 행이 함께 지워져 나오지 않는다.
     */
    private Set<String> receivedAddresses(List<Long> noticeIds) {
        return noticeIds.isEmpty()
                ? new HashSet<>()
                : jdbcClient.sql("""
                        SELECT DISTINCT s.field_values ->> r.email_field
                          FROM kasl.privacy_incident_form_recipient r
                          JOIN kasl.form_submission s ON s.id = r.submission_id
                         WHERE r.notice_id IN (:notices)
                        """)
                        .param("notices", noticeIds)
                        .query((result, row) -> Objects.requireNonNullElse(result.getString(1), ""))
                        .list()
                        .stream()
                        .map(FormIncidentChannel::normalized)
                        .filter(address -> !address.isEmpty())
                        .collect(Collectors.toCollection(HashSet::new));
    }

    private static String normalized(String address) {
        return address.strip()
                .toLowerCase(Locale.ROOT);
    }

    private static List<String> emailFields(PublicForm form) {
        return form.fields()
                .stream()
                .filter(field -> field.type() == FormFieldType.EMAIL)
                .map(FormField::name)
                .toList();
    }

    private Selection select(long incidentId, FormNoticeTargetRequest target) {
        List<FormSelection> chosen = target.forms();
        if (chosen == null || chosen.isEmpty()) {
            throw InvalidInputException.of("target.forms", "kasl.privacy.error.forms");
        }
        Instant from = target.from();
        Instant until = target.until();
        if (from == null || until == null || !from.isBefore(until)) {
            throw InvalidInputException.of("target.from", "kasl.privacy.error.form-period");
        }
        RecipientRule rule = drafts.recipientRule(incidentId, KEY, target.previousNoticeOnly());
        List<Long> onlyNotices = rule.onlyNotices();
        // 같은 사람이 낸 다른 제출이 있을 수 있으므로 주소로 비교한다
        Set<String> only = onlyNotices == null ? null : receivedAddresses(onlyNotices);
        Set<String> withoutPrevious = new HashSet<>();
        int total = 0;
        int unknown = 0;
        Map<String, Recipient> addresses = new LinkedHashMap<>();
        for (int i = 0; i < chosen.size(); i++) {
            FormSelection selection = chosen.get(i);
            PublicForm form = forms.find(selection.formKey())
                    .orElseThrow(() -> InvalidInputException.of("target.forms", "kasl.privacy.error.forms"));
            String field = emailField(form, selection.emailField(), i);
            List<FormSubmissionService.IncidentContact> contacts = submissions.incidentContacts(form.key(), field, from,
                    until, target.statuses(), PrivacyFeature.MAIL_CHANNEL_MAX - total);
            total += contacts.size();
            if (total > PrivacyFeature.MAIL_CHANNEL_MAX) {
                throw InvalidInputException.of("target", "kasl.privacy.error.too-many",
                        PrivacyFeature.MAIL_CHANNEL_MAX);
            }
            for (FormSubmissionService.IncidentContact contact : contacts) {
                String address = contact.email();
                if (field == null || address == null || address.isBlank()) {
                    if (only == null) {
                        unknown++;
                    } else {
                        total--;
                    }
                    continue;
                }
                if (only != null && !only.contains(normalized(address))) {
                    total--;
                    withoutPrevious.add(normalized(address));
                    continue;
                }
                addresses.computeIfAbsent(normalized(address), key -> new Recipient(address.strip(), contact.locale(),
                        new LinkedHashMap<>()))
                        .submissions()
                        .put(contact.id(), field);
            }
        }
        Set<String> excluded = receivedAddresses(rule.excludedNotices());
        excluded.removeAll(receivedAddresses(rule.keptNotices()));
        int before = addresses.size() + withoutPrevious.size();
        addresses.keySet()
                .removeAll(excluded);
        withoutPrevious.removeAll(excluded);
        int left = addresses.size() + withoutPrevious.size();
        Set<String> already = alreadyNoticed(incidentId, addresses.keySet(), withoutPrevious);
        addresses.keySet()
                .removeAll(already);
        withoutPrevious.removeAll(already);
        return new Selection(total, unknown, addresses, before - left, already.size(), withoutPrevious.size());
    }

    /** 유출되지 않음 통지를 이미 받아 다시 보내지 않을 주소. */
    private Set<String> alreadyNoticed(long incidentId, Set<String> chosen, Set<String> withoutPrevious) {
        Map<String, String> people = new HashMap<>();
        chosen.forEach(address -> people.put(address, address));
        withoutPrevious.forEach(address -> people.put(address, address));
        return drafts.alreadyNoticed(incidentId, KEY, people, this::receivedAddresses);
    }

    /** 이 폼에서 쓸 이메일 항목. 답변 폼은 고정, 하나뿐이면 그것, 여럿이면 고른 것(기본값 없음), 없으면 {@code null}. */
    private static @Nullable String emailField(PublicForm form, @Nullable String chosen, int index) {
        String reply = form.replyEmailField();
        if (reply != null) {
            return reply;
        }
        List<String> fields = emailFields(form);
        if (fields.isEmpty()) {
            return null;
        }
        if (fields.size() == 1 && (chosen == null || chosen.equals(fields.get(0)))) {
            return fields.get(0);
        }
        if (chosen == null || !fields.contains(chosen)) {
            throw InvalidInputException.of("target.forms[" + index + "].emailField",
                    "kasl.privacy.error.email-field");
        }
        return chosen;
    }

    private String text(String key, Locale locale) {
        String value = messages.getMessage(key, null, key, locale);
        return value == null ? key : value;
    }

    /** 받는 주소 하나. {@code submissions}는 그 주소가 나온 제출의 id와 이메일 항목이다. */
    private record Recipient(String address, String locale, Map<Long, String> submissions) {

        @Override
        public String toString() {
            return "Recipient[submissions=" + submissions.size() + "]";
        }
    }

    private record Selection(int submissions, int unknown, Map<String, Recipient> addresses, int excluded,
            int alreadyNoticed, int withoutPrevious) {

        /** 받는 주소마다 제출할 때의 언어. */
        List<@Nullable String> locales() {
            List<@Nullable String> locales = new ArrayList<>();
            for (Recipient recipient : addresses.values()) {
                locales.add(recipient.locale());
            }
            return locales;
        }

        @Override
        public String toString() {
            return "Selection[submissions=" + submissions + ", unknown=" + unknown + ", addresses=" + addresses.size()
                    + "]";
        }
    }

    /**
     * 폼 하나와 쓸 이메일 항목.
     *
     * @param formKey
     *            폼 키
     * @param emailField
     *            이메일 항목(여럿인 폼에서 꼭 고른다. 답변 폼과 하나뿐인 폼은 비워도 된다)
     */
    public record FormSelection(String formKey, @Nullable String emailField) {
    }

    /**
     * 통지 대상.
     *
     * @param forms
     *            폼(하나 이상)
     * @param from
     *            제출 기간의 시작(포함)
     * @param until
     *            제출 기간의 끝(넣지 않음)
     * @param statuses
     *            이 상태의 제출만(비우면 모두)
     * @param previousNoticeOnly
     *            이 통지문이 잇는 앞선 통지를 이 경로의 이메일로 받은 사람에게만 보낼지. 비우면 좁히지 않는다
     */
    public record FormNoticeTargetRequest(@Nullable List<FormSelection> forms, @Nullable Instant from,
            @Nullable Instant until, @Nullable List<FormSubmissionStatus> statuses,
            @Nullable Boolean previousNoticeOnly) {
    }

    /**
     * 보내기 요청.
     *
     * @param target
     *            대상
     * @param draftVersion
     *            미리보기로 확인한 통지문의 버전
     * @param previewHash
     *            미리보기로 확인한 메일의 해시. 지금 보낼 글과 다르면 보내지 않는다
     * @param expectedCounts
     *            미리보기로 확인한, 언어마다 받는 사람 수. 지금 보낼 수와 다르면 보내지 않는다
     * @param version
     *            화면이 읽은 사고의 버전
     */
    public record FormNoticeRequest(@Nullable FormNoticeTargetRequest target, @Nullable Long draftVersion,
            @Nullable String previewHash, @Nullable List<LocaleCount> expectedCounts, long version) {
    }

    /**
     * 미리 보기.
     *
     * @param submissionCount
     *            대상 제출 수
     * @param mailCount
     *            메일을 보낼 주소 수(같은 주소는 하나)
     * @param unknownContactCount
     *            연락처 모름 수(항목이 비었거나 이메일 항목이 없는 폼)
     * @param postingMinimumDays
     *            연락처를 모르면 홈페이지에 게시할 최소 일수
     * @param notice
     *            나갈 메일. 통지문이 없으면 {@code null}
     */
    public record FormNoticePreview(int submissionCount, int mailCount, int unknownContactCount,
            int postingMinimumDays, IncidentNoticeDrafts.@Nullable ChannelPreview notice) {
    }

    /**
     * 고를 수 있는 폼.
     *
     * @param key
     *            폼 키
     * @param label
     *            폼 이름
     * @param emailFields
     *            이메일 항목
     * @param fixedField
     *            답변 폼이면 고정된 항목
     */
    public record FormChoice(String key, String label, List<EmailField> emailFields, @Nullable String fixedField) {
    }

    /**
     * 이메일 항목.
     *
     * @param name
     *            항목 이름
     * @param label
     *            항목의 화면 이름
     */
    public record EmailField(String name, String label) {
    }
}

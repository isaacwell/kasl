package dev.isaacwell.kasl.privacy;

import static dev.isaacwell.kasl.privacy.PrivacyInputs.require;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.internal.Sha256;
import dev.isaacwell.kasl.exposure.ExposureFinding;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.EmailAddresses;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailPreview;
import dev.isaacwell.kasl.mail.MailTestSends;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.Contact;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.IncidentType;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.LeakedItem;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.LeakedItemsAnswer;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.Measure;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraft.DraftText;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraft.LanguageChoice;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.Facts;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.OfficerContact;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.PreviousNotice;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.Request;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.Wording;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftView.KindChoice;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftView.Known;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftView.LocaleView;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftView.TextBlocks;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Answer;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Group;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IntrusionReportStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Notice;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeContent;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import dev.isaacwell.kasl.privacy.PrivacyIncident.ReportStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncidents.ManualNotice;
import dev.isaacwell.kasl.privacy.PrivacyIncidents.NoticeRecord;
import dev.isaacwell.kasl.privacy.internal.IncidentNoticeDraftRepository;
import dev.isaacwell.kasl.privacy.internal.PrivacyAuditAction;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 유출 통지문 (개인정보 보호법 제34조 ①). 사고 하나에 한 벌을 두고 메일 경로, 홈페이지 게시, 직접 알림의 기록이 함께 쓴다.
 *
 * <p>
 * 질문의 답으로 초안을 만들고({@link IncidentNoticeDraftGenerator}), 관리자가 칸마다 고친다. 직접 고친 칸은 답이 바뀌어도 그대로 둔다. 보낼 때({@link #forSend})는
 * 통지문을 잠그고, 관리자가 미리보기로 확인한 버전과 해시가 지금 것과 같은지 본다. 다르거나 법정 항목이 빠졌으면 메일이 한 통도 나가지 않는다. 통지문을 저장하는 것만으로는 메일이 나가지 않는다.
 */
@ModuleApi
public class IncidentNoticeDrafts {

    /** 보낼 수 없는 이유: 빠진 법정 항목이 있다. */
    public static final String MISSING = "missing";

    /** 보낼 수 없는 이유: 어느 통지문을 보낼지 고르지 않은 언어가 있다. */
    public static final String LANGUAGE = "language";

    /** 보낼 수 없는 이유: 고유식별정보가 유출됐는데 사고 기록에는 "아니요"다. 신고 대상을 잘못 셈하게 된다. */
    public static final String SENSITIVE = "sensitive";

    /** 보낼 수 없는 이유: 사고의 유출 대상이 바뀌어 통지문의 대상과 다르다. */
    public static final String GROUPS = "groups";

    /** 보낼 수 없는 이유: 이 경로의 유출 대상에게 보낼 통지문이 없다. */
    public static final String GROUP = "group";

    /** 보낼 수 없는 이유: 통지문을 작성한 뒤에 사고의 종류(유출·유출 가능성)가 바뀌어 통지문이 사실과 다르다. */
    public static final String KIND = "kind";

    /** 보낼 수 없는 이유: 어떤 사고인지(유출·분실·도난·위조 등) 고르지 않았다. */
    public static final String TYPE = "type";

    /** 유출을 알리는 통지. */
    private static final Set<NoticeKind> LEAK_KINDS = Set.of(NoticeKind.BREACH, NoticeKind.POSSIBILITY);

    /** 테스트 발송의 발송 대기 종류. */
    public static final String TEST_OUTBOX_KIND = "privacy.incident-notice.test";

    /** 받는 사람이 정해지기 전에 메일을 만들 때의 주소. 제목과 본문은 주소에 따라 달라지지 않는다. */
    private static final String NO_ADDRESS = "preview@example.invalid";

    private static final int SUBJECT_MAX = 120;

    private static final int BLOCK_MAX = 4000;

    private static final int OTHER_TEXT_MAX = 20_000;

    private static final int OTHERS_MAX = 10;

    private static final int OTHER_LENGTH_MAX = 100;

    /** 메일 프로그램이 링크로 바꾸는 최상위 도메인. 이 밖의 도메인은 뒤에 {@code /}가 있을 때만 주소로 본다. */
    private static final String TOP_LEVEL = "com|net|org|edu|gov|int|info|biz|io|co|ly|me|gl|gg|kr|jp|cn|tw|hk|us|uk|eu|"
            + "de|fr|ru|tv|cc|app|dev|ai|xyz|top|shop|site|online|store|link|click|page|live|cloud|club|한국|닷컴|닷넷";

    /**
     * 인터넷 주소로 보이는 글. {@code http://}가 없어도 메일 프로그램이 링크로 바꾸는 {@code example.com/login} 같은 글까지 찾는다. 이메일 주소는 먼저 빼고 본다
     * ({@link #EMAIL}).
     */
    private static final Pattern LINK = Pattern
            .compile("https?://|www\\.|(?<![A-Za-z0-9가-힣.-])(?:[A-Za-z0-9가-힣-]+\\.)+(?:(?:"
                    + TOP_LEVEL + ")(?![A-Za-z0-9-])|[A-Za-z]{2,24}/\\S)", Pattern.CASE_INSENSITIVE);

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+");

    private static final Pattern CONTACT_LIKE = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+"
            + "|(?<!\\d)(?:0\\d{1,2}[-. )]?\\d{3,4}[-. ]?\\d{4}|1[5-9]\\d{2}[-. ]?\\d{4})(?!\\d)");

    /** 초안의 문장에 든 분쟁조정위원회의 번호. 누구나 거는 공개 번호라 알리지 않는다. */
    private static final String MEDIATION_PHONE = "1833-6972";

    private final IncidentNoticeDraftRepository repository;

    private final PrivacyIncidents incidents;

    private final IncidentNoticeDraftGenerator generator;

    private final IncidentNoticeMail mail;

    private final MailTestSends testSends;

    private final KaslLocales locales;

    private final Supplier<Organization> organization;

    private final Function<Map<String, String>, List<ExposureFinding>> personalNumbers;

    private final AuditLog auditLog;

    private final AuditContextProvider contextProvider;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param repository
     *            통지문의 저장소
     * @param incidents
     *            유출 사고
     * @param generator
     *            초안 만들기
     * @param mail
     *            통지 메일
     * @param testSends
     *            미리보기와 테스트 발송
     * @param locales
     *            사이트의 언어
     * @param organization
     *            개인정보처리자의 이름과 보호책임자 연락처. 쓸 때마다 꺼낸다
     * @param personalNumbers
     *            글에서 개인의 번호를 찾는다
     * @param auditLog
     *            감사 로그
     * @param contextProvider
     *            지금 요청의 행위자
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public IncidentNoticeDrafts(IncidentNoticeDraftRepository repository, PrivacyIncidents incidents,
            IncidentNoticeDraftGenerator generator, IncidentNoticeMail mail, MailTestSends testSends,
            KaslLocales locales, Supplier<Organization> organization,
            Function<Map<String, String>, List<ExposureFinding>> personalNumbers, AuditLog auditLog,
            AuditContextProvider contextProvider, TransactionTemplate transaction, Clock clock) {
        this.repository = repository;
        this.incidents = incidents;
        this.generator = generator;
        this.mail = mail;
        this.testSends = testSends;
        this.locales = locales;
        this.organization = organization;
        this.personalNumbers = personalNumbers;
        this.auditLog = auditLog;
        this.contextProvider = contextProvider;
        this.transaction = transaction;
        this.clock = clock;
    }

    // ---- 읽기 ----

    /**
     * 통지문과, 화면이 묻지 않고 보이는 사실.
     *
     * @throws NotFoundException
     *             없는 사고(404)
     */
    public IncidentNoticeDraftView view(long incidentId) {
        PrivacyIncident incident = incidents.find(incidentId)
                .orElseThrow(NotFoundException::new);
        IncidentNoticeDraft draft = repository.find(incidentId)
                .orElse(null);
        Known known = known(incident);
        List<LocaleView> siteLocales = locales.locales()
                .stream()
                .map(locale -> new LocaleView(locale.toLanguageTag(), locale.getDisplayName(KaslLocales.ADMIN_LOCALE),
                        locale.equals(locales.defaultLocale())))
                .sorted(Comparator.comparing((LocaleView locale) -> !locale.isDefault()))
                .toList();
        if (draft == null) {
            return new IncidentNoticeDraftView(null, known, siteLocales, Map.of(), List.of(), List.of(), List.of(),
                    List.of(), false, List.of(), incidents.groupsWithoutMailNotice(incident), 0, 0);
        }
        Wording wording = wording(draft, incident);
        Map<String, Map<String, String>> headings = new LinkedHashMap<>();
        for (Locale locale : active(draft)) {
            headings.put(locale.toLanguageTag(), mail.headings(locale, wording));
        }
        List<Notice> sent = incident.notices()
                .stream()
                .filter(notice -> after(notice, draft.basisNoticeId()) && !IncidentNoticeDraft.OTHER_TEXT.equals(notice
                        .variant()))
                .toList();
        int changed = (int) sent.stream()
                .filter(notice -> !sameAsNow(notice, draft, wording))
                .count();
        return new IncidentNoticeDraftView(draft, known, siteLocales, headings, missing(draft), problems(draft,
                incident), outdated(draft, incident), contactWarnings(draft),
                draft
                        .postingBuiltFrom() != null && !mailHash(draft).equals(draft.postingBuiltFrom()),
                previousGroups(draft, incident), incidents.groupsWithoutMailNotice(incident), sent.size(), changed);
    }

    private Known known(PrivacyIncident incident) {
        Organization current = organization.get();
        Notice last = incident.notices()
                .isEmpty()
                        ? null
                        : incident.notices()
                                .getLast();
        return new Known(kindChoices(incident), incident.knownAt(), incident.breachConfirmedAt(), incident
                .affectedGroups(),
                incident
                        .kind() == IncidentKind.POSSIBILITY,
                mail.siteLabel(locales.defaultLocale()), current.processorName(),
                current.officer(), IncidentNoticeDraftGenerator.contactKnown(current.officer()), reported(incident),
                intrusionReported(incident), incident.occurredNote(), last == null
                        ? null
                        : new IncidentNoticeDraftView.PreviousNotice(last.kind(), last.sentAt()));
    }

    /**
     * 지금 고를 수 있는 통지. 처음 알릴 때는 사고의 종류를 따른다(하나뿐이라 묻지 않는다). 유출 통지는 사고의 종류가 유출일 때만 있다: 유출 가능성으로 적은 사고는 종류를 유출로 바꾸고 확인한 때를
     * 적은 뒤에 알린다. 유출되지 않았다는 통지는 유출 가능성을 알린 사람에게 하는 것이다(시행령 제39조의3 ③).
     */
    private static List<KindChoice> kindChoices(PrivacyIncident incident) {
        if (incident.notices()
                .isEmpty()) {
            return List.of(new KindChoice(kindOf(incident.kind()), null));
        }
        List<KindChoice> choices = new ArrayList<>();
        boolean breach = incident.kind() == IncidentKind.BREACH;
        if (breach) {
            choices.add(new KindChoice(NoticeKind.BREACH, null));
        }
        // 유출을 확인한 사고에서 유출 가능성이 있다고 알리면 사실과 다르다
        if (!breach) {
            choices.add(new KindChoice(NoticeKind.POSSIBILITY, null));
        }
        // 유출 가능성만 알린 사고에서 유출을 확인했으면 추가 통지가 아니라 유출 통지를 해야 한다(시행령 제39조의3 ②)
        if (!breach || incident.notices()
                .stream()
                .anyMatch(notice -> notice.kind() == NoticeKind.BREACH)) {
            choices.add(new KindChoice(NoticeKind.FOLLOW_UP, NoticePurpose.UPDATE));
        }
        choices.add(new KindChoice(NoticeKind.FOLLOW_UP, NoticePurpose.CORRECTION));
        if (incident.notices()
                .stream()
                .anyMatch(notice -> notice.kind() == NoticeKind.POSSIBILITY)) {
            choices.add(new KindChoice(NoticeKind.NOT_LEAKED, null));
        }
        return choices;
    }

    private static NoticeKind kindOf(IncidentKind kind) {
        return kind == IncidentKind.BREACH ? NoticeKind.BREACH : NoticeKind.POSSIBILITY;
    }

    // ---- 고치기 ----

    /**
     * 통지문을 새로 시작한다. 앞선 통지문의 답은 가져오고 글은 새로 만든다. 이미 알린 통지의 기록은 바뀌지 않는다. 감사 로그
     * {@code privacy.incident.notice-draft.start}.
     *
     * @param version
     *            화면이 읽은 통지문의 버전. 통지문이 없었으면 {@code null}
     * @throws InvalidInputException
     *             이 사고에서 고를 수 없는 통지(400)
     * @throws ConflictException
     *             종결한 사고이거나 다른 관리자가 통지문을 먼저 고쳤을 때(409)
     */
    public IncidentNoticeDraftView start(long incidentId, @Nullable NoticeKind kind, @Nullable NoticePurpose purpose,
            @Nullable Long version) {
        PrivacyIncident incident = incidents.requireOpen(incidentId);
        NoticeKind checkedKind = checkKind(incident, kind, purpose);
        transaction.executeWithoutResult(status -> {
            IncidentNoticeDraft before = repository.lock(incidentId)
                    .orElse(null);
            if (!Objects.equals(before == null ? null : before.version(), version)) {
                throw new ConflictException();
            }
            Instant now = clock.instant();
            IncidentNoticeAnswers answers = before == null
                    ? IncidentNoticeAnswers.EMPTY
                    : withoutOneTimeAnswers(before.answers());
            Map<String, LanguageChoice> languages = before == null ? Map.of() : before.languages();
            IncidentNoticeDraft fresh = new IncidentNoticeDraft(checkedKind, purpose, incident.kind(), answers,
                    Map.of(), languages,
                    null, lastId(incident), before == null ? 1 : before.version() + 1, now, now,
                    recorder());
            IncidentNoticeDraft draft = with(fresh, answers, build(fresh, incident), languages, null);
            if (before == null) {
                if (repository.insert(incidentId, draft, adminId()) == 0) {
                    throw new ConflictException();
                }
            } else {
                repository.update(incidentId, draft, adminId());
            }
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_NOTICE_DRAFT_START)
                    .target(PrivacyFeature.INCIDENT_TYPE, incidentId)
                    .detail("kind", checkedKind.name())
                    .detail("purpose", purpose == null ? null : purpose.name())
                    .build());
        });
        return view(incidentId);
    }

    /** 이번 통지에만 해당하는 답(더 확인된 내용, 유출이 아니라고 확인한 방법)을 비운다. */
    private static IncidentNoticeAnswers withoutOneTimeAnswers(IncidentNoticeAnswers answers) {
        return new IncidentNoticeAnswers(answers.incidentType(), answers.leakedItems(), answers.passwordState(),
                answers.whenAndHow(), answers
                        .whenAndHowUnknown(),
                answers.measures(), answers.measuresOther(), answers.remedy(), answers.contact(),
                null, null);
    }

    /**
     * 답을 저장하고, 직접 고치지 않은 칸을 다시 만든다. 감사 로그 {@code privacy.incident.notice-draft.save}에는 바뀐 질문의 이름만 남긴다.
     *
     * @throws InvalidInputException
     *             함께 고를 수 없거나 너무 길거나 개인의 번호가 든 답(400)
     */
    public IncidentNoticeDraftView saveAnswers(long incidentId, @Nullable IncidentNoticeAnswers answers,
            @Nullable Map<String, LanguageChoice> languages, long version) {
        PrivacyIncident incident = incidents.requireOpen(incidentId);
        IncidentNoticeAnswers checked = check(require(answers, "answers"), incident);
        Map<String, LanguageChoice> choices = new LinkedHashMap<>();
        for (Locale locale : locales.locales()) {
            LanguageChoice choice = languages == null ? null : languages.get(locale.toLanguageTag());
            if (choice != null && !locale.equals(locales.defaultLocale())) {
                choices.put(locale.toLanguageTag(), choice);
            }
        }
        change(incidentId, version, draft -> {
            IncidentNoticeDraft next = with(draft, checked, draft.texts(), choices, draft.postingBuiltFrom());
            return with(next, checked, build(next, incident), choices, draft.postingBuiltFrom());
        });
        return view(incidentId);
    }

    /**
     * 한 통지문의 글을 저장한다. 초안과 달라진 칸은 "직접 고침"으로 남아 답이 바뀌어도 그대로다.
     *
     * @param variant
     *            대상
     * @param localeTag
     *            언어
     * @param subject
     *            제목
     * @param blocks
     *            칸 → 글. 없는 칸은 그대로 둔다
     * @param alsoOtherGroups
     *            다른 유출 대상의 통지문에도 같은 글로 저장할 칸
     * @throws InvalidInputException
     *             너무 길거나, 개인의 번호나 (이메일 통지문에) 인터넷 주소가 든 칸(400)
     */
    public IncidentNoticeDraftView saveTexts(long incidentId, String variant, String localeTag,
            @Nullable String subject, @Nullable Map<String, String> blocks, @Nullable List<String> alsoOtherGroups,
            long version) {
        PrivacyIncident incident = incidents.requireOpen(incidentId);
        change(incidentId, version, draft -> {
            DraftText stored = text(draft, variant, localeTag);
            DraftText entered = overlay(stored, subject, blocks);
            boolean posting = IncidentNoticeDraft.POSTING.equals(variant);
            DraftText generated = generate(draft, incident, variant, localeTag);
            checkTexts(entered, generated, !posting);
            Map<String, Map<String, DraftText>> texts = copy(draft.texts());
            put(texts, variant, localeTag, edit(stored, entered, generated, null));
            if (alsoOtherGroups != null && !posting) {
                Set<String> shared = new LinkedHashSet<>(alsoOtherGroups);
                shared.removeAll(IncidentNoticeBlocks.PER_GROUP);
                for (String other : draft.mailVariants()) {
                    if (!other.equals(variant)) {
                        put(texts, other, localeTag, edit(text(draft, other, localeTag), entered, generate(draft,
                                incident, other, localeTag), shared));
                    }
                }
            }
            return with(draft, draft.answers(), texts, draft.languages(), draft.postingBuiltFrom());
        });
        return view(incidentId);
    }

    /**
     * 직접 고친 글을 버리고 답으로 다시 만든다.
     *
     * @param block
     *            그 칸만({@link IncidentNoticeDraft#SUBJECT}면 제목). {@code null}이면 그 통지문 전체
     */
    public IncidentNoticeDraftView regenerate(long incidentId, String variant, String localeTag,
            @Nullable String block, long version) {
        PrivacyIncident incident = incidents.requireOpen(incidentId);
        change(incidentId, version, draft -> {
            DraftText stored = text(draft, variant, localeTag);
            DraftText generated = generate(draft, incident, variant, localeTag);
            Map<String, Map<String, DraftText>> texts = copy(draft.texts());
            put(texts, variant, localeTag, block == null ? generated : replace(stored, generated, block));
            return with(draft, draft.answers(), texts, draft.languages(), draft.postingBuiltFrom());
        });
        return view(incidentId);
    }

    private static DraftText replace(DraftText stored, DraftText generated, String block) {
        Map<String, String> blocks = new LinkedHashMap<>(stored.blocks());
        List<String> edited = new ArrayList<>(stored.edited());
        List<String> untranslated = new ArrayList<>(stored.untranslated());
        edited.remove(block);
        untranslated.remove(block);
        if (IncidentNoticeDraft.SUBJECT.equals(block)) {
            return new DraftText(generated.subject(), blocks, edited, untranslated);
        }
        String text = generated.blocks()
                .get(block);
        if (text == null) {
            blocks.remove(block);
        } else {
            blocks.put(block, text);
        }
        if (generated.untranslated()
                .contains(block)) {
            untranslated.add(block);
        }
        return new DraftText(stored.subject(), blocks, edited, untranslated);
    }

    /** 지금의 이메일 통지문으로 홈페이지 게시문을 만든다(있으면 다시 만든다). 이메일에서 직접 고친 칸은 고친 글을 가져온다. */
    public IncidentNoticeDraftView buildPosting(long incidentId, long version) {
        PrivacyIncident incident = incidents.requireOpen(incidentId);
        change(incidentId, version, draft -> {
            if (postingBlocked(draft, incident)) {
                throw new ConflictException("kasl.privacy.error.posting-not-leaked");
            }
            Map<String, Map<String, DraftText>> texts = copy(draft.texts());
            for (Locale locale : active(draft)) {
                String tag = locale.toLanguageTag();
                put(texts, IncidentNoticeDraft.POSTING, tag, posting(draft, incident, tag));
            }
            return with(draft, draft.answers(), texts, draft.languages(), mailHash(draft));
        });
        return view(incidentId);
    }

    /**
     * 게시하면 사실과 다른 게시문이 되는지: 유출을 확인했거나 유출 통지를 받은 사람이 있는 사고에서 "유출되지 않았다"고 게시할 수 없다. 게시는 누가 읽는지 가릴 수 없다.
     */
    private static boolean postingBlocked(IncidentNoticeDraft draft, PrivacyIncident incident) {
        return draft.kind() == NoticeKind.NOT_LEAKED && (incident.kind() == IncidentKind.BREACH || incident.notices()
                .stream()
                .anyMatch(notice -> notice.kind() == NoticeKind.BREACH));
    }

    private DraftText posting(IncidentNoticeDraft draft, PrivacyIncident incident, String localeTag) {
        DraftText generated = generate(draft, incident, IncidentNoticeDraft.POSTING, localeTag);
        List<String> variants = orderedMailVariants(draft);
        Map<String, String> blocks = new LinkedHashMap<>(generated.blocks());
        List<String> edited = new ArrayList<>();
        List<String> untranslated = new ArrayList<>(generated.untranslated());
        for (String id : IncidentNoticeBlocks.ORDER) {
            // 머리말은 이메일("귀하의")과 게시문("대상: …")의 말하는 상대가 달라 가져오지 않는다
            if (IncidentNoticeBlocks.INTRO.equals(id) || variants.stream()
                    .noneMatch(variant -> text(draft, variant, localeTag).edited()
                            .contains(id))) {
                continue;
            }
            List<String> written = variants.stream()
                    .map(variant -> labelled(id, variant, text(draft, variant, localeTag), variants.size() > 1,
                            draft.answers()
                                    .type(),
                            localeTag))
                    .toList();
            blocks.put(id, IncidentNoticeBlocks.MITIGATION.equals(id)
                    ? String.join("\n", written.stream()
                            .flatMap(String::lines)
                            .distinct()
                            .toList())
                    : IncidentNoticeBlocks.LEAKED_ITEMS.equals(id) ? String.join("\n", written) : written.getFirst());
            edited.add(id);
            untranslated.remove(id);
        }
        return new DraftText(generated.subject(), blocks, edited, untranslated);
    }

    private String labelled(String block, String variant, DraftText text, boolean several, IncidentType type,
            String localeTag) {
        String value = text.blocks()
                .getOrDefault(block, "");
        return several && IncidentNoticeBlocks.LEAKED_ITEMS.equals(block)
                ? generator.groupLine(Group.valueOf(variant), type, value, Locale.forLanguageTag(localeTag))
                : value;
    }

    /** 잠그고, 버전을 보고, 고치고, 바뀐 것의 이름을 감사 로그에 남긴다. */
    private void change(long incidentId, long version, Function<IncidentNoticeDraft, IncidentNoticeDraft> edit) {
        transaction.executeWithoutResult(status -> {
            IncidentNoticeDraft before = repository.lock(incidentId)
                    .orElseThrow(() -> new ConflictException("kasl.privacy.error.draft-none"));
            if (before.version() != version) {
                throw new ConflictException();
            }
            IncidentNoticeDraft edited = edit.apply(before);
            IncidentNoticeDraft after = new IncidentNoticeDraft(edited.kind(), edited.purpose(), edited
                    .incidentKind(), edited.answers(),
                    edited.texts(), edited.languages(), edited.postingBuiltFrom(), edited.basisNoticeId(), version + 1,
                    edited.createdAt(), clock.instant(), recorder());
            repository.update(incidentId, after, adminId());
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_NOTICE_DRAFT_SAVE)
                    .target(PrivacyFeature.INCIDENT_TYPE, incidentId)
                    .detail("draft_version", after.version())
                    .detail("answers_changed", changedAnswers(before.answers(), after.answers()))
                    .detail("blocks_edited", changedBlocks(before, after))
                    .detail("languages", after.languages()
                            .entrySet()
                            .stream()
                            .map(entry -> entry.getKey() + ":" + entry.getValue())
                            .toList())
                    .build());
        });
    }

    private static List<String> changedAnswers(IncidentNoticeAnswers before, IncidentNoticeAnswers after) {
        Map<String, Function<IncidentNoticeAnswers, @Nullable Object>> parts = new LinkedHashMap<>();
        parts.put("incidentType", IncidentNoticeAnswers::incidentType);
        parts.put("leakedItems", IncidentNoticeAnswers::leakedItems);
        parts.put("passwordState", IncidentNoticeAnswers::passwordState);
        parts.put("whenAndHow", IncidentNoticeAnswers::whenAndHow);
        parts.put("whenAndHowUnknown", IncidentNoticeAnswers::whenAndHowUnknown);
        parts.put("measures", IncidentNoticeAnswers::measures);
        parts.put("measuresOther", IncidentNoticeAnswers::measuresOther);
        parts.put("remedy", IncidentNoticeAnswers::remedy);
        parts.put("contact", IncidentNoticeAnswers::contact);
        parts.put("update", IncidentNoticeAnswers::update);
        parts.put("notLeakedHow", IncidentNoticeAnswers::notLeakedHow);
        return parts.entrySet()
                .stream()
                .filter(part -> !Objects.equals(part.getValue()
                        .apply(before),
                        part.getValue()
                                .apply(after)))
                .map(Map.Entry::getKey)
                .toList();
    }

    /** 관리자가 고친 글이 바뀐 칸({@code 대상/언어/칸}). 답에서 다시 만들어진 칸은 넣지 않는다. */
    private static List<String> changedBlocks(IncidentNoticeDraft before, IncidentNoticeDraft after) {
        List<String> changed = new ArrayList<>();
        for (Map.Entry<String, Map<String, DraftText>> variant : after.texts()
                .entrySet()) {
            for (Map.Entry<String, DraftText> entry : variant.getValue()
                    .entrySet()) {
                DraftText old = before.texts()
                        .getOrDefault(variant.getKey(), Map.of())
                        .get(entry.getKey());
                DraftText now = entry.getValue();
                Set<String> ids = new LinkedHashSet<>(now.edited());
                if (old != null) {
                    ids.addAll(old.edited());
                }
                for (String id : ids) {
                    if (old == null || !Objects.equals(value(old, id), value(now, id))) {
                        changed.add(variant.getKey() + "/" + entry.getKey() + "/" + id);
                    }
                }
            }
        }
        return changed;
    }

    private static @Nullable String value(DraftText text, String id) {
        return IncidentNoticeDraft.SUBJECT.equals(id)
                ? text.subject()
                : text.blocks()
                        .get(id);
    }

    // ---- 미리보기와 테스트 발송 ----

    /**
     * 받는 사람이 보게 될 글. 저장하지 않은 글을 함께 주면 그 글로 만든다. 저장하지 않으므로 감사 로그에 남기지 않는다.
     *
     * @throws InvalidInputException
     *             없는 통지문이거나 너무 긴 칸(400)
     */
    public TextPreview preview(long incidentId, String variant, String localeTag, @Nullable String subject,
            @Nullable Map<String, String> blocks) {
        PrivacyIncident incident = incidents.find(incidentId)
                .orElseThrow(NotFoundException::new);
        IncidentNoticeDraft draft = repository.find(incidentId)
                .orElseThrow(() -> new ConflictException("kasl.privacy.error.draft-none"));
        DraftText stored = text(draft, variant, localeTag);
        DraftText entered = overlay(stored, subject, blocks);
        checkLengths(entered);
        List<String> untranslated = stored.untranslated()
                .stream()
                .filter(id -> Objects.equals(value(stored, id), value(entered, id)))
                .toList();
        Wording wording = wording(draft, incident);
        Locale locale = Locale.forLanguageTag(localeTag);
        MailPreview preview;
        if (IncidentNoticeDraft.POSTING.equals(variant)) {
            NoticeContent content = mail.plain(locale, wording, entered);
            preview = MailPreview.of(null, entered.subject(), content.text());
        } else {
            preview = testSends.preview(mail.compose(NO_ADDRESS, locale, wording, entered));
        }
        return new TextPreview(preview, IncidentNoticeBlocks.missing(draft.kind(), draft.purpose(), entered.blocks(),
                untranslated), contactLike(entered), draft.version());
    }

    /**
     * 저장된 통지문을 로그인한 관리자 자신에게 보낸다. 통지가 아니므로 통지 기록, 사고의 버전, 기한에 들어가지 않는다. 감사 로그
     * {@code privacy.incident.notice.test-send}.
     *
     * @throws ConflictException
     *             종결한 사고이거나, 화면의 통지문이 저장된 것과 다르거나, 내 계정에 확인된 이메일이 없을 때(409)
     */
    public void testSend(long incidentId, String variant, String localeTag, long version, AdminPrincipal admin) {
        PrivacyIncident incident = incidents.requireOpen(incidentId);
        if (IncidentNoticeDraft.POSTING.equals(variant)) {
            throw InvalidInputException.of("variant", "kasl.privacy.error.text-block");
        }
        transaction.executeWithoutResult(status -> {
            IncidentNoticeDraft draft = repository.lock(incidentId)
                    .orElseThrow(() -> new ConflictException("kasl.privacy.error.draft-none"));
            if (draft.version() != version) {
                throw new ConflictException();
            }
            DraftText text = text(draft, variant, localeTag);
            MailPreview sent = testSends.send(admin, TEST_OUTBOX_KIND, address -> mail.compose(address, Locale
                    .forLanguageTag(localeTag), wording(draft, incident), text));
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_NOTICE_TEST_SEND)
                    .target(PrivacyFeature.INCIDENT_TYPE, incidentId)
                    .detail("variant", variant)
                    .detail("locale", localeTag)
                    .detail("content_hash", sent.hash())
                    .build());
        });
    }

    // ---- 메일 경로 ----

    /**
     * 이 경로로 보내면 나갈 메일. 통지문이 없으면 {@code null}이다.
     *
     * @param channel
     *            경로의 이름
     * @param group
     *            경로가 닿는 유출 대상
     * @param recipientLocales
     *            받는 사람마다 그 언어(모르면 {@code null})
     * @param excluded
     *            앞선 통지와 문장이 어긋나 제외한 사람 수
     * @param alreadyNoticed
     *            같은 통지를 이미 받아 제외한 사람 수({@link #alreadyNoticed}). {@code excluded}에 든 사람은 넣지 않는다
     * @param withoutPrevious
     *            앞선 통지를 받은 사람에게만 보내기로 해서 제외한 사람 수. {@code excluded}와 {@code alreadyNoticed}에 든 사람은 넣지 않는다
     */
    public @Nullable ChannelPreview channelPreview(long incidentId, String channel, Group group,
            List<@Nullable String> recipientLocales, int excluded, int alreadyNoticed,
            int withoutPrevious) {
        PrivacyIncident incident = incidents.find(incidentId)
                .orElseThrow(NotFoundException::new);
        IncidentNoticeDraft draft = repository.find(incidentId)
                .orElse(null);
        if (draft == null) {
            return null;
        }
        String variant = variantFor(draft, incident, group);
        List<String> problems = new ArrayList<>(problems(draft, incident));
        List<LocaleCount> counts = List.of();
        List<LocaleMail> mails = List.of();
        if (variant == null) {
            problems.add(GROUP);
        } else {
            mails = mails(draft, incident, variant);
            counts = counts(draft, recipientLocales);
        }
        List<TextBlocks> outdated = variant == null
                ? List.of()
                : outdated(draft, incident).stream()
                        .filter(blocks -> variant.equals(blocks.variant()))
                        .toList();
        return new ChannelPreview(draft.kind(), draft.purpose(), draft.version(), mails, counts, excluded,
                excluded == 0 ? null : excludedReason(draft, incident), alreadyNoticed,
                alreadyNoticed == 0 ? 0 : forgottenFailures(incident, channel), withoutPrevious,
                combinedHash(mails),
                missing(draft), problems,
                outdated);
    }

    /** 이 경로의 유출되지 않음 통지 가운데, 전송하지 못했는데 누구인지 이제 알 수 없는 메일의 수. */
    private int forgottenFailures(PrivacyIncident incident, String channel) {
        int count = 0;
        for (Notice notice : incident.notices()) {
            PrivacyIncident.MailDelivery delivery = notice.mail();
            if (notice.kind() == NoticeKind.NOT_LEAKED && channel.equals(notice.channel()) && !notice.undelivered()
                    && delivery != null && delivery.failed() > 0 && repository.findMailBatch(notice.id())
                            .filter(mail::recipientsForgotten)
                            .isPresent()) {
                count += delivery.failed();
            }
        }
        return count;
    }

    /** 통지문을 쓰는 언어마다 받는 사람 수(없으면 0). */
    private List<LocaleCount> counts(IncidentNoticeDraft draft, List<@Nullable String> recipientLocales) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Locale locale : active(draft)) {
            counts.put(locale.toLanguageTag(), 0);
        }
        for (String locale : recipientLocales) {
            counts.merge(resolve(draft, locale).toLanguageTag(), 1, Integer::sum);
        }
        return counts.entrySet()
                .stream()
                .map(entry -> new LocaleCount(entry.getKey(), entry.getValue()))
                .toList();
    }

    /**
     * 보낼 통지문을 정한다. 경로가 메일을 발송 대기에 넣는 트랜잭션 안에서, 사고에 통지를 적기 전에 부른다. 통지문은 트랜잭션이 끝날 때까지 잠긴다.
     *
     * @param group
     *            경로가 닿는 유출 대상
     * @param draftVersion
     *            관리자가 확인한 통지문의 버전
     * @param previewHash
     *            관리자가 확인한 메일의 해시({@link ChannelPreview#previewHash()})
     * @param expectedCounts
     *            관리자가 확인한, 언어마다 받는 사람 수({@link ChannelPreview#byLocale()})
     * @param recipientLocales
     *            받는 사람마다 그 언어. 실제로 나가는 언어의 글만 기록한다
     * @throws NoticePreviewStaleException
     *             확인한 글과 지금 보낼 글이 다를 때(409)
     * @throws NoticeRecipientsChangedException
     *             확인한 받는 사람의 수와 지금 보낼 수가 다를 때(409)
     * @throws InvalidInputException
     *             통지문이 없거나, 법정 항목이 빠졌거나, 언어를 고르지 않았거나, 사고 기록과 맞지 않을 때(400, 칸 {@code draft})
     */
    public Sending forSend(long incidentId, Group group, @Nullable Long draftVersion, @Nullable String previewHash,
            @Nullable List<LocaleCount> expectedCounts, List<@Nullable String> recipientLocales) {
        IncidentNoticeDraft draft = repository.lock(incidentId)
                .orElseThrow(() -> InvalidInputException.of("draft", "kasl.privacy.error.draft-none"));
        if (!Objects.equals(draft.version(), draftVersion)) {
            throw new NoticePreviewStaleException();
        }
        PrivacyIncident incident = incidents.requireOpen(incidentId);
        String variant = variantFor(draft, incident, group);
        if (variant == null) {
            throw problem(GROUP);
        }
        if (!combinedHash(mails(draft, incident, variant)).equals(previewHash)) {
            throw new NoticePreviewStaleException();
        }
        List<String> problems = problems(draft, incident);
        if (!problems.isEmpty()) {
            throw problem(problems.getFirst());
        }
        if (expectedCounts == null || !Set.copyOf(counts(draft, recipientLocales))
                .equals(Set.copyOf(expectedCounts))) {
            throw new NoticeRecipientsChangedException();
        }
        Wording wording = wording(draft, incident);
        Map<String, NoticeContent> contents = new LinkedHashMap<>();
        for (String tag : recipientLocales) {
            Locale locale = resolve(draft, tag);
            contents.computeIfAbsent(locale.toLanguageTag(), key -> {
                MailMessage message = mail.compose(NO_ADDRESS, locale, wording, text(draft, variant, key));
                return new NoticeContent(message.subject(), message.text());
            });
        }
        return new Sending(new NoticeRecord(draft.kind(), draft.purpose(), variant, contents, draft.answers(), draft
                .version(), breachWording(draft.kind(), wording)), (address, tag) -> {
                    Locale locale = resolve(draft, tag);
                    return mail.compose(address, locale, wording, text(draft, variant, locale.toLanguageTag()));
                }, mail, mail.openBatch(recipientLocales.size()));
    }

    private static InvalidInputException problem(String problem) {
        return InvalidInputException.of("draft", "kasl.privacy.error.draft." + problem);
    }

    // ---- 직접 알림과 게시의 기록 ----

    /**
     * 직접 알림이나 홈페이지 게시를 적는다. 이 화면의 통지문으로 알렸으면 그 글을, 다른 글로 알렸으면 붙여 넣은 글을 통지 기록에 남긴다.
     *
     * @throws InvalidInputException
     *             글·방법·알린 때·게시 기간이 맞지 않거나, 통지문에 빠진 법정 항목이 있을 때(400)
     * @throws ConflictException
     *             종결했거나 버전이 맞지 않는 사고(409)
     */
    public PrivacyIncident recordManual(long incidentId, ManualNotice notice, ManualText text, long version) {
        PrivacyIncident incident = incidents.requireOpen(incidentId);
        TextSource source = text.source();
        if (source == null) {
            throw InvalidInputException.of("source", "kasl.privacy.error.source");
        }
        if (source == TextSource.OTHER) {
            NoticeRecord record = otherText(incident, notice.noticedAt(), text);
            return incidents.recordNotice(incidentId, notice, () -> record, version);
        }
        boolean posting = "POSTING".equals(notice.channel());
        return incidents.recordNotice(incidentId, notice, () -> fromDraft(incidentId, incident, posting, text),
                version);
    }

    /** 화면 밖에서 이미 한 통지는 사실대로 적으므로, 사고의 종류나 앞선 통지에 따라 고를 수 있는 종류를 좁히지 않는다. */
    private NoticeRecord otherText(PrivacyIncident incident, @Nullable Instant noticedAt, ManualText text) {
        NoticeKind kind = requireKind(text.kind(), text.purpose());
        String written = IncidentNoticeBlocks.clean(text.text());
        if (written == null || written.length() > OTHER_TEXT_MAX) {
            throw InvalidInputException.of("text", "kasl.privacy.error.notice-text");
        }
        checkPersonal(Map.of("text", written));
        return new NoticeRecord(kind, text.purpose(), IncidentNoticeDraft.OTHER_TEXT, Map.of("", new NoticeContent(
                null, written)), null, null, kind != NoticeKind.NOT_LEAKED
                        && !IncidentNoticeDraftGenerator.possible(
                                kind, lastLeakKind(incident.notices()
                                        .stream()
                                        .filter(notice -> noticedAt == null || !notice.sentAt()
                                                .isAfter(noticedAt))
                                        .toList()),
                                incident.kind()));
    }

    private NoticeRecord fromDraft(long incidentId, PrivacyIncident incident, boolean posting, ManualText text) {
        IncidentNoticeDraft draft = repository.lock(incidentId)
                .orElseThrow(() -> InvalidInputException.of("source", "kasl.privacy.error.draft-none"));
        if (!Objects.equals(draft.version(), text.draftVersion())) {
            throw new NoticePreviewStaleException();
        }
        // 소제목은 사고의 종류에 따라 달라진다: 통지문을 작성한 뒤에 종류가 바뀌었으면 관리자가 알린 글과 다른 글이 기록된다
        if (kindChanged(draft, incident)) {
            throw InvalidInputException.of("source", "kasl.privacy.error.draft-record-kind");
        }
        String variant = posting ? IncidentNoticeDraft.POSTING : text.variant();
        if (posting && !draft.texts()
                .containsKey(variant)) {
            throw InvalidInputException.of("source", "kasl.privacy.error.draft-posting-none");
        }
        if (variant == null || !draft.texts()
                .containsKey(variant) || (!posting && IncidentNoticeDraft.POSTING.equals(variant))) {
            throw InvalidInputException.of("variant", "kasl.privacy.error.draft.group");
        }
        if (missing(draft).stream()
                .anyMatch(blocks -> blocks.variant()
                        .equals(variant))) {
            throw InvalidInputException.of("source", "kasl.privacy.error.draft.missing");
        }
        Wording wording = wording(draft, incident);
        Map<String, NoticeContent> contents = new LinkedHashMap<>();
        for (Locale locale : active(draft)) {
            String tag = locale.toLanguageTag();
            DraftText stored = draft.texts()
                    .getOrDefault(variant, Map.of())
                    .get(tag);
            if (stored != null) {
                contents.put(tag, mail.plain(locale, wording, stored));
            }
        }
        return new NoticeRecord(draft.kind(), draft.purpose(), variant, contents, draft.answers(), draft.version(),
                breachWording(draft.kind(), wording));
    }

    // ---- 검사 ----

    private static NoticeKind checkKind(PrivacyIncident incident, @Nullable NoticeKind kind,
            @Nullable NoticePurpose purpose) {
        NoticeKind checked = requireKind(kind, purpose);
        if (!kindChoices(incident).contains(new KindChoice(checked, purpose))) {
            throw InvalidInputException.of("kind", "kasl.privacy.error.notice-kind-unavailable");
        }
        return checked;
    }

    /** 목적은 추가 통지에만, 꼭 있다. */
    private static NoticeKind requireKind(@Nullable NoticeKind kind, @Nullable NoticePurpose purpose) {
        if (kind == null || (kind == NoticeKind.FOLLOW_UP) != (purpose != null)) {
            throw InvalidInputException.of("kind", "kasl.privacy.error.notice-kind");
        }
        return kind;
    }

    private IncidentNoticeAnswers check(IncidentNoticeAnswers answers, PrivacyIncident incident) {
        List<FieldMessage> errors = new ArrayList<>();
        if (answers.incidentType() == null) {
            errors.add(FieldMessage.of("answers.incidentType", "kasl.privacy.error.incident-type"));
        }
        List<Group> groups = incident.affectedGroups();
        Map<Group, LeakedItemsAnswer> leaked = new EnumMap<>(Group.class);
        Map<String, String> written = new LinkedHashMap<>();
        for (Group group : groups) {
            LeakedItemsAnswer answer = answers.leakedItems()
                    .get(group);
            if (answer == null || (answer.sameAsFirst() && group == groups.getFirst())) {
                continue;
            }
            leaked.put(group, answer);
            String field = "answers.leakedItems." + group.name();
            if (answer.has(LeakedItem.UNKNOWN) && (answer.items()
                    .size() > 1
                    || !answer.others()
                            .isEmpty())) {
                errors.add(FieldMessage.of(field, "kasl.privacy.error.leaked-unknown"));
            } else if (answer.has(LeakedItem.MORE_UNKNOWN) && answer.unknown()) {
                errors.add(FieldMessage.of(field, "kasl.privacy.error.leaked-more"));
            }
            if (answer.others()
                    .size() > OTHERS_MAX || answer.others()
                            .stream()
                            .anyMatch(line -> line.length() > OTHER_LENGTH_MAX)) {
                errors.add(FieldMessage.of(field + ".others", "kasl.privacy.error.leaked-others"));
            }
            written.put(field + ".others", String.join("\n", answer.others()));
        }
        if (answers.measures()
                .contains(Measure.NONE_YET)
                && answers.measures()
                        .size() > 1) {
            errors.add(FieldMessage.of("answers.measures", "kasl.privacy.error.measures-none"));
        }
        Contact contact = missingContact(answers.contact());
        limit(errors, written, "answers.whenAndHow", answers.whenAndHow(), 1000);
        limit(errors, written, "answers.measuresOther", answers.measuresOther(), 500);
        limit(errors, written, "answers.remedy", answers.remedy(), 500);
        limit(errors, written, "answers.update", answers.update(), 2000);
        limit(errors, written, "answers.notLeakedHow", answers.notLeakedHow(), 500);
        if (contact != null) {
            limit(errors, written, "answers.contact.department", contact.department(), 200);
            limit(errors, written, "answers.contact.phone", contact.phone(), 50);
            limit(errors, written, "answers.contact.email", contact.email(), EmailAddresses.MAX_LENGTH);
            if (contact.email() != null && !EmailAddresses.isAddrSpec(contact.email())) {
                errors.add(FieldMessage.of("answers.contact.email", "kasl.privacy.error.contact-email"));
            }
        }
        links(errors, written);
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        checkPersonal(written);
        boolean password = groups.stream()
                .anyMatch(group -> {
                    LeakedItemsAnswer answer = leaked.get(group);
                    return answer != null && answer.has(LeakedItem.PASSWORD);
                });
        return new IncidentNoticeAnswers(answers.incidentType(), leaked, password ? answers.passwordState() : null,
                answers.whenAndHow(),
                answers.whenAndHowUnknown(), answers.measures(), answers.measuresOther(), answers.remedy(), contact,
                answers.update(), answers.notLeakedHow());
    }

    /** 저장되어 있지 않아 물은 것만 남긴 연락처의 답. 저장된 값은 답보다 앞선다. */
    private @Nullable Contact missingContact(@Nullable Contact answer) {
        OfficerContact officer = organization.get()
                .officer();
        if (answer == null || IncidentNoticeDraftGenerator.contactKnown(officer)) {
            return null;
        }
        boolean reachable = IncidentNoticeDraftGenerator.reachable(officer);
        return new Contact(IncidentNoticeDraftGenerator.whoKnown(officer) ? null : answer.department(), reachable
                ? null
                : answer.phone(), reachable ? null : answer.email());
    }

    private static void limit(List<FieldMessage> errors, Map<String, String> written, String field,
            @Nullable String value, int max) {
        if (value == null) {
            return;
        }
        if (value.length() > max) {
            errors.add(FieldMessage.of(field, "kasl.privacy.error.text-long", max));
        }
        written.put(field, value);
    }

    private void links(List<FieldMessage> errors, Map<String, String> written) {
        for (Map.Entry<String, String> entry : written.entrySet()) {
            if (hasLink(entry.getValue())) {
                errors.add(FieldMessage.of(entry.getKey(), "kasl.privacy.error.text-link"));
            }
        }
    }

    /** 이메일 주소와, 이름 대신 주소를 쓰는 사이트의 이름은 인터넷 주소로 보지 않는다. 이름 뒤에 {@code /}가 이어지면 주소다. */
    private boolean hasLink(String text) {
        String rest = EMAIL.matcher(text)
                .replaceAll(" ");
        for (Locale locale : locales.locales()) {
            rest = rest.replaceAll(Pattern.quote(mail.siteLabel(locale)) + "(?!/)", " ");
        }
        return LINK.matcher(rest)
                .find();
    }

    private void checkPersonal(Map<String, String> written) {
        List<FieldMessage> errors = personalNumbers.apply(written)
                .stream()
                .map(ExposureFinding::field)
                .distinct()
                .map(field -> FieldMessage.of(field, "kasl.privacy.error.text-personal"))
                .toList();
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
    }

    /** 자동으로 만든 문장 그대로인 칸에는 링크 검사를 하지 않는다. 사이트 이름을 정하지 않은 사이트는 문장 속 이름이 사이트의 주소라, 다른 칸을 고칠 때마다 막히게 된다. */
    private void checkTexts(DraftText text, DraftText generated, boolean mailed) {
        checkLengths(text);
        Map<String, String> written = new LinkedHashMap<>();
        written.put(IncidentNoticeDraft.SUBJECT, text.subject());
        for (Map.Entry<String, String> block : text.blocks()
                .entrySet()) {
            written.put("blocks." + block.getKey(), block.getValue());
        }
        if (mailed) {
            List<FieldMessage> errors = new ArrayList<>();
            Map<String, String> byAdmin = new LinkedHashMap<>(written);
            byAdmin.entrySet()
                    .removeIf(entry -> entry.getValue()
                            .equals(value(generated, entry.getKey()
                                    .replaceFirst("^blocks\\.", ""))));
            links(errors, byAdmin);
            if (!errors.isEmpty()) {
                throw new InvalidInputException(errors);
            }
        }
        checkPersonal(written);
    }

    private static void checkLengths(DraftText text) {
        List<FieldMessage> errors = new ArrayList<>();
        String subject = text.subject();
        if (subject.isBlank() || subject.length() > SUBJECT_MAX || subject.contains("\n")) {
            errors.add(FieldMessage.of(IncidentNoticeDraft.SUBJECT, "kasl.privacy.error.text-subject"));
        }
        for (Map.Entry<String, String> block : text.blocks()
                .entrySet()) {
            if (block.getValue()
                    .length() > BLOCK_MAX) {
                errors.add(FieldMessage.of("blocks." + block.getKey(), "kasl.privacy.error.text-long", BLOCK_MAX));
            }
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
    }

    /** 통지문마다 빠진 필수 칸. */
    private List<TextBlocks> missing(IncidentNoticeDraft draft) {
        return blocksOf(draft, true, text -> IncidentNoticeBlocks.missing(draft.kind(), draft.purpose(), text
                .blocks(), text.untranslated()));
    }

    private List<TextBlocks> contactWarnings(IncidentNoticeDraft draft) {
        return blocksOf(draft, true, IncidentNoticeDrafts::contactLike);
    }

    private static List<String> contactLike(DraftText text) {
        return text.blocks()
                .entrySet()
                .stream()
                .filter(block -> !IncidentNoticeBlocks.CONTACT.equals(block.getKey()) && CONTACT_LIKE.matcher(block
                        .getValue()
                        .replace(MEDIATION_PHONE, ""))
                        .find())
                .map(Map.Entry::getKey)
                .toList();
    }

    private List<TextBlocks> blocksOf(IncidentNoticeDraft draft, boolean withPosting,
            Function<DraftText, List<String>> blocks) {
        List<TextBlocks> found = new ArrayList<>();
        List<String> variants = new ArrayList<>(orderedMailVariants(draft));
        if (withPosting && draft.texts()
                .containsKey(IncidentNoticeDraft.POSTING)) {
            variants.add(IncidentNoticeDraft.POSTING);
        }
        for (String variant : variants) {
            for (Locale locale : active(draft)) {
                DraftText text = draft.texts()
                        .getOrDefault(variant, Map.of())
                        .get(locale.toLanguageTag());
                List<String> ids = text == null ? List.of() : blocks.apply(text);
                if (!ids.isEmpty()) {
                    found.add(new TextBlocks(variant, locale.toLanguageTag(), ids));
                }
            }
        }
        return found;
    }

    /** 통지문을 작성한 뒤에 사고의 종류가 바뀌어 통지문이 사실과 다른지. 예: 법적 권리 칸이 없는 유출 가능성 통지문을 유출이 확인된 사람에게 보내지 않는다. */
    private static boolean kindChanged(IncidentNoticeDraft draft, PrivacyIncident incident) {
        if (draft.incidentKind() == incident.kind()) {
            return false;
        }
        return switch (draft.kind()) {
            case BREACH, POSSIBILITY -> draft.kind() != kindOf(incident.kind());
            case NOT_LEAKED -> incident.kind() == IncidentKind.BREACH;
            case FOLLOW_UP -> incident.kind() == IncidentKind.BREACH && wording(draft, incident).possible();
        };
    }

    /** 메일을 보낼 수 없는 이유. 먼저 풀어야 할 것부터. */
    private List<String> problems(IncidentNoticeDraft draft, PrivacyIncident incident) {
        List<String> problems = new ArrayList<>();
        if (kindChanged(draft, incident)) {
            problems.add(KIND);
        }
        if (draft.answers()
                .incidentType() == null) {
            problems.add(TYPE);
        }
        if (groupsChanged(draft, incident)) {
            problems.add(GROUPS);
        }
        if (draft.kind() != NoticeKind.NOT_LEAKED && incident.sensitiveOrUnique() == Answer.NO && draft.answers()
                .uniqueIdentifierLeaked()) {
            problems.add(SENSITIVE);
        }
        if (locales.locales()
                .stream()
                .anyMatch(locale -> !locale.equals(locales.defaultLocale()) && !draft.languages()
                        .containsKey(locale.toLanguageTag()))) {
            problems.add(LANGUAGE);
        }
        // 게시문은 메일로 나가지 않는다
        if (missing(draft).stream()
                .anyMatch(blocks -> !IncidentNoticeDraft.POSTING.equals(blocks.variant()))) {
            problems.add(MISSING);
        }
        return problems;
    }

    private static boolean groupsChanged(IncidentNoticeDraft draft, PrivacyIncident incident) {
        return !Set.copyOf(variants(draft, incident))
                .equals(Set.copyOf(draft.mailVariants()));
    }

    /** 사고 기록이나 처리방침이 바뀌어 다시 만들면 달라지는, 직접 고치지 않은 칸. */
    private List<TextBlocks> outdated(IncidentNoticeDraft draft, PrivacyIncident incident) {
        if (groupsChanged(draft, incident)) {
            return List.of();
        }
        List<TextBlocks> found = new ArrayList<>();
        for (String variant : orderedMailVariants(draft)) {
            for (Locale locale : active(draft)) {
                String tag = locale.toLanguageTag();
                DraftText stored = text(draft, variant, tag);
                DraftText generated = generate(draft, incident, variant, tag);
                List<String> ids = new ArrayList<>(List.of(IncidentNoticeDraft.SUBJECT));
                ids.addAll(IncidentNoticeBlocks.ORDER);
                ids.removeIf(id -> stored.edited()
                        .contains(id) || Objects.equals(value(stored, id), value(generated, id)));
                if (!ids.isEmpty()) {
                    found.add(new TextBlocks(variant, tag, ids));
                }
            }
        }
        return found;
    }

    // ---- 글 만들기 ----

    private static List<String> variants(IncidentNoticeDraft draft, PrivacyIncident incident) {
        return draft.kind() == NoticeKind.NOT_LEAKED
                ? List.of(IncidentNoticeDraft.ALL)
                : IncidentNoticeDraftGenerator.variants(draft.answers(), incident.affectedGroups());
    }

    /** 답으로 이메일 통지문을 다시 만들고, 직접 고친 칸은 남긴다. 게시문과 지금 쓰지 않는 언어의 글은 그대로 둔다. */
    private Map<String, Map<String, DraftText>> build(IncidentNoticeDraft draft, PrivacyIncident incident) {
        Map<String, Map<String, DraftText>> texts = new LinkedHashMap<>();
        for (String variant : variants(draft, incident)) {
            boolean moved = !draft.texts()
                    .containsKey(variant);
            Map<String, DraftText> before = draft.texts()
                    .getOrDefault(moved ? source(draft, variant) : variant, Map.of());
            Map<String, DraftText> byLocale = moved ? new LinkedHashMap<>() : new LinkedHashMap<>(before);
            for (Locale locale : active(draft)) {
                String tag = locale.toLanguageTag();
                byLocale.put(tag, merge(before.get(tag), generate(draft, incident, variant, tag), moved));
            }
            texts.put(variant, byLocale);
        }
        Map<String, DraftText> posting = draft.texts()
                .get(IncidentNoticeDraft.POSTING);
        if (posting != null) {
            texts.put(IncidentNoticeDraft.POSTING, posting);
        }
        return texts;
    }

    /** 통지문이 하나에서 여럿으로, 여럿에서 하나로 바뀔 때 고친 칸을 가져올 통지문. */
    private static String source(IncidentNoticeDraft draft, String variant) {
        List<String> before = orderedMailVariants(draft);
        return before.isEmpty() ? variant : before.getFirst();
    }

    private static DraftText merge(@Nullable DraftText before, DraftText generated, boolean moved) {
        if (before == null) {
            return generated;
        }
        List<String> kept = before.edited()
                .stream()
                .filter(id -> !moved || !IncidentNoticeBlocks.PER_GROUP.contains(id))
                .toList();
        Map<String, String> blocks = new LinkedHashMap<>(generated.blocks());
        for (String id : kept) {
            String text = before.blocks()
                    .get(id);
            if (text != null) {
                blocks.put(id, text);
            }
        }
        return new DraftText(kept.contains(IncidentNoticeDraft.SUBJECT) ? before.subject() : generated.subject(),
                blocks, kept, generated.untranslated()
                        .stream()
                        .filter(id -> !kept.contains(id))
                        .toList());
    }

    /**
     * 입력한 글을 저장할 글로: 저장된 것과 다르면 "직접 고침"이고, 초안과 같게 되돌렸으면 아니다.
     *
     * @param only
     *            이 칸만. {@code null}이면 모두
     */
    private static DraftText edit(DraftText stored, DraftText entered, DraftText generated,
            @Nullable Set<String> only) {
        Map<String, String> blocks = new LinkedHashMap<>(stored.blocks());
        String subject = stored.subject();
        Set<String> edited = new LinkedHashSet<>(stored.edited());
        Set<String> untranslated = new LinkedHashSet<>(stored.untranslated());
        List<String> ids = new ArrayList<>(List.of(IncidentNoticeDraft.SUBJECT));
        ids.addAll(stored.blocks()
                .keySet());
        for (String id : ids) {
            String now = value(entered, id);
            if (now == null || (only != null && !only.contains(id)) || now.equals(value(stored, id))) {
                continue;
            }
            if (IncidentNoticeDraft.SUBJECT.equals(id)) {
                subject = now;
            } else {
                blocks.put(id, now);
            }
            edited.remove(id);
            untranslated.remove(id);
            if (!now.equals(value(generated, id))) {
                edited.add(id);
            } else if (generated.untranslated()
                    .contains(id)) {
                untranslated.add(id);
            }
        }
        return new DraftText(subject, blocks, List.copyOf(edited), List.copyOf(untranslated));
    }

    private static DraftText overlay(DraftText stored, @Nullable String subject,
            @Nullable Map<String, String> blocks) {
        Map<String, String> merged = new LinkedHashMap<>(stored.blocks());
        if (blocks != null) {
            for (Map.Entry<String, String> block : blocks.entrySet()) {
                if (!merged.containsKey(block.getKey())) {
                    throw InvalidInputException.of("blocks." + block.getKey(), "kasl.privacy.error.text-block");
                }
                String text = IncidentNoticeBlocks.clean(block.getValue());
                merged.put(block.getKey(), text == null ? "" : text);
            }
        }
        String cleaned = IncidentNoticeBlocks.clean(subject);
        return new DraftText(subject == null ? stored.subject() : cleaned == null ? "" : cleaned, merged, stored
                .edited(), stored.untranslated());
    }

    private DraftText generate(IncidentNoticeDraft draft, PrivacyIncident incident, String variant,
            String localeTag) {
        Locale locale = Locale.forLanguageTag(localeTag);
        return generator.generate(facts(draft, incident, variant),
                new Request(draft.kind(), draft.purpose(), draft.answers(),
                        variant, locale, mail.siteLabel(locale), !locale.equals(locales.defaultLocale())));
    }

    private Facts facts(IncidentNoticeDraft draft, PrivacyIncident incident, String variant) {
        Organization current = organization.get();
        List<Notice> earlier = earlier(draft, incident);
        return new Facts(incident.kind(), incident.knownAt(), incident.breachConfirmedAt(), incident.affectedGroups(),
                reported(incident), intrusionReported(incident), current.processorName(), current.officer(), earlier
                        .isEmpty()
                                ? null
                                : new PreviousNotice(lastLeakKind(draft, incident), noticedAt(draft, incident, variant),
                                        repository.noticeAnswers(earlier.getLast()
                                                .id())
                                                .orElse(null)));
    }

    // ---- 도우미 ----

    private static boolean reported(PrivacyIncident incident) {
        return incident.reportStatus() == ReportStatus.REPORTED;
    }

    private static boolean intrusionReported(PrivacyIncident incident) {
        return incident.intrusionReportStatus() == IntrusionReportStatus.REPORTED;
    }

    /** 칸의 제목과 문장이 유출 가능성을 말하는지와 사고의 유형. */
    private static Wording wording(IncidentNoticeDraft draft, PrivacyIncident incident) {
        return new Wording(IncidentNoticeDraftGenerator.possible(draft.kind(), lastLeakKind(draft, incident), incident
                .kind()), draft.answers()
                        .type());
    }

    /** 개인정보가 유출됐다고 알리는 글인지. 추가 통지는 문장이 유출 가능성을 말하면 아니다. */
    private static boolean breachWording(NoticeKind kind, Wording wording) {
        return kind != NoticeKind.NOT_LEAKED && !wording.possible();
    }

    /** 이 통지문을 시작하기 전에 한 마지막 유출 통지나 유출 가능성 통지의 종류. */
    private static @Nullable NoticeKind lastLeakKind(IncidentNoticeDraft draft, PrivacyIncident incident) {
        return lastLeakKind(earlier(draft, incident));
    }

    private static @Nullable NoticeKind lastLeakKind(List<Notice> notices) {
        return notices.stream()
                .map(Notice::kind)
                .filter(LEAK_KINDS::contains)
                .reduce((first, second) -> second)
                .orElse(null);
    }

    /** 이 통지문을 시작하기 전에 한 통지(알린 때의 순서). 한 통도 전송되지 못한 이메일 통지는 받은 사람이 없으므로 뺀다. */
    private static List<Notice> earlier(IncidentNoticeDraft draft, PrivacyIncident incident) {
        Long basis = draft.basisNoticeId();
        return basis == null
                ? List.of()
                : incident.notices()
                        .stream()
                        .filter(notice -> !after(notice, basis) && !notice.undelivered())
                        .toList();
    }

    /**
     * 이 통지문이 잇는 앞선 통지의 종류. 유출이 아니라는 통지와 유출이 확인됐다는 통지는 유출 가능성을 알린 통지를 잇는다. 추가 통지는 문장이 말하는 것과 같은 통지를 잇는다: "유출"이라고 쓴 통지문은
     * 유출 통지를, "유출 가능성"이라고 쓴 통지문은 유출 가능성 통지를 잇는다.
     */
    private static Set<NoticeKind> followedKinds(IncidentNoticeDraft draft, PrivacyIncident incident) {
        return switch (draft.kind()) {
            case BREACH, NOT_LEAKED -> Set.of(NoticeKind.POSSIBILITY);
            case POSSIBILITY -> Set.of();
            case FOLLOW_UP -> {
                boolean possible = wording(draft, incident).possible();
                if (draft.purpose() == NoticePurpose.UPDATE) {
                    yield Set.of(possible ? NoticeKind.POSSIBILITY : NoticeKind.BREACH);
                }
                yield possible
                        ? Set.of(NoticeKind.POSSIBILITY, NoticeKind.NOT_LEAKED, NoticeKind.FOLLOW_UP)
                        : Set.of(NoticeKind.BREACH, NoticeKind.FOLLOW_UP);
            }
        };
    }

    /**
     * 이 통지문을 받는 사람에게 앞서 알린 때. 그 유출 대상에게 닿는 경로의 통지와 직접 알림·게시(누구에게 닿았는지 기록이 없어 모두에게 닿았다고 본다)의 날짜가 하나뿐일 때만 준다. 날짜가 여럿이면 받는
     * 사람에게 맞는 날짜를 알 수 없으므로 {@code null}이고 통지문에 날짜를 적지 않는다.
     */
    private @Nullable Instant noticedAt(IncidentNoticeDraft draft, PrivacyIncident incident, String variant) {
        Map<String, Group> channelGroups = incidents.channelGroups();
        Set<NoticeKind> kinds = followedKinds(draft, incident);
        List<Instant> times = earlier(draft, incident).stream()
                .filter(notice -> kinds.contains(notice.kind()))
                .filter(notice -> {
                    Group group = channelGroups.get(notice.channel());
                    return group == null || IncidentNoticeDraft.ALL.equals(variant) || IncidentNoticeDraft.POSTING
                            .equals(variant) || group.name()
                                    .equals(variant);
                })
                .map(Notice::sentAt)
                .toList();
        return times.stream()
                .map(KstTime::toDate)
                .distinct()
                .count() == 1 ? times.getFirst() : null;
    }

    /**
     * 이 경로로 보낼 때 앞선 통지로 받는 사람을 좁히는 규칙. 받은 사람은 경로의 표에 남은 기록으로만 가린다(직접 알림과 게시로 알린 사람은 기록이 없어 가릴 수 없다).
     *
     * @param incidentId
     *            사고
     * @param channel
     *            경로의 이름
     * @param previousNoticeOnly
     *            앞선 통지를 받은 사람에게만 보낼지. 요청에 없으면 {@code null}이고 좁히지 않는다
     */
    public RecipientRule recipientRule(long incidentId, String channel, @Nullable Boolean previousNoticeOnly) {
        PrivacyIncident incident = incidents.find(incidentId)
                .orElseThrow(NotFoundException::new);
        IncidentNoticeDraft draft = repository.find(incidentId)
                .orElse(null);
        if (draft == null) {
            return RecipientRule.NONE;
        }
        Set<NoticeKind> kinds = followedKinds(draft, incident);
        List<Long> only = Boolean.TRUE.equals(previousNoticeOnly)
                ? earlier(draft, incident).stream()
                        .filter(notice -> channel.equals(notice.channel()) && follows(notice, kinds))
                        .map(Notice::id)
                        .toList()
                : null;
        ExcludedReason reason = excludedReason(draft, incident);
        if (reason == null) {
            return new RecipientRule(only, List.of(), List.of());
        }
        Predicate<Notice> onChannel = notice -> channel.equals(notice.channel());
        return switch (reason) {
            // 유출됐다고 알린 사람에게 유출되지 않았다고 알리지 않는다
            case BREACH_NOTICED -> new RecipientRule(only, noticeIds(incident, onChannel.and(Notice::breachWording)),
                    List.of());
            // 유출 가능성만 알린 사람에게 "유출 건"의 추가 통지를 보내지 않는다. 유출 통지를 받은 적이 있는 사람은 받는다
            case BREACH_NOT_NOTICED -> new RecipientRule(only,
                    noticeIds(incident, onChannel.and(notice -> !notice.breachWording())), noticeIds(incident,
                            onChannel.and(notice -> notice.breachWording() && !notice.undelivered())));
            // 결과를 이미 알린 사람에게 "유출 가능성 건"의 추가 통지를 보내지 않는다. 유출되지 않음 통지를 바로잡는 것은 받는다
            case RESULT_NOTICED -> new RecipientRule(only, noticeIds(incident, onChannel.and(notice -> notice
                    .breachWording()
                    || (notice.kind() == NoticeKind.NOT_LEAKED && draft
                            .purpose() == NoticePurpose.UPDATE))),
                    List.of());
        };
    }

    /**
     * 유출되지 않음 통지를 다시 보낼 때, 이 경로의 이메일로 그 통지를 이미 받아 제외할 사람. 다른 통지문이면 비어 있다: 추가 통지와 정정은 앞서 받은 사람이 다시 받아야 한다.
     *
     * <p>
     * 유출되지 않음 통지를 받은 뒤에 유출 가능성을 다시 알린 사람은 그 결과를 아직 받지 못했으므로 제외하지 않는다. 그 통지의 이메일이 전송되지 못한 사람도 제외하지 않는다.
     *
     * @param incidentId
     *            사고
     * @param channel
     *            경로의 이름
     * @param people
     *            이번에 보낼 사람 → 지금 이메일 주소
     * @param received
     *            통지의 id들 → 그 가운데 하나라도 받은 사람. {@code people}과 같은 값으로 가리킨다
     * @param <K>
     *            사람을 가리키는 값
     */
    public <K> Set<K> alreadyNoticed(long incidentId, String channel, Map<K, String> people,
            Function<List<Long>, Set<K>> received) {
        PrivacyIncident incident = incidents.find(incidentId)
                .orElseThrow(NotFoundException::new);
        IncidentNoticeDraft draft = repository.find(incidentId)
                .orElse(null);
        if (draft == null || draft.kind() != NoticeKind.NOT_LEAKED) {
            return Set.of();
        }
        Predicate<Notice> reached = notice -> channel.equals(notice.channel()) && !notice.undelivered();
        Set<K> already = new HashSet<>();
        for (long noticeId : noticeIds(incident, reached.and(notice -> notice.kind() == NoticeKind.NOT_LEAKED))) {
            Map<K, String> told = new HashMap<>(people);
            told.keySet()
                    .retainAll(received.apply(List.of(noticeId)));
            told.keySet()
                    .removeAll(received.apply(noticeIds(incident, reached.and(notice -> after(notice, noticeId)
                            && notice.possibilityWording()))));
            Long batchId = repository.findMailBatch(noticeId)
                    .orElse(null);
            if (batchId != null) {
                told.values()
                        .retainAll(mail.reachedInBatch(batchId, told.values()));
            }
            already.addAll(told.keySet());
        }
        return already;
    }

    /** 이어지는 앞선 통지인지. 추가 통지로 유출이나 유출 가능성을 처음 알린 사람도 그 통지를 받은 사람과 같다. */
    private static boolean follows(Notice notice, Set<NoticeKind> kinds) {
        return kinds.contains(notice.kind()) || (kinds.contains(NoticeKind.BREACH) && notice
                .breachWording()) || (kinds.contains(NoticeKind.POSSIBILITY) && notice.possibilityWording());
    }

    private static List<Long> noticeIds(PrivacyIncident incident, Predicate<Notice> condition) {
        return incident.notices()
                .stream()
                .filter(condition)
                .map(Notice::id)
                .toList();
    }

    /** 통지문의 문장과 어긋나는 통지를 받은 사람을 제외하는 이유. 제외할 사람이 없는 통지문이면 {@code null}. */
    private static @Nullable ExcludedReason excludedReason(IncidentNoticeDraft draft, PrivacyIncident incident) {
        return switch (draft.kind()) {
            case NOT_LEAKED -> ExcludedReason.BREACH_NOTICED;
            case BREACH, POSSIBILITY -> null;
            case FOLLOW_UP -> wording(draft, incident).possible()
                    ? ExcludedReason.RESULT_NOTICED
                    : ExcludedReason.BREACH_NOT_NOTICED;
        };
    }

    /** 이 통지문이 잇는 통지를 이메일로 받은 사람이 있는 유출 대상. */
    private List<Group> previousGroups(IncidentNoticeDraft draft, PrivacyIncident incident) {
        Map<String, Group> channelGroups = incidents.channelGroups();
        Set<NoticeKind> kinds = followedKinds(draft, incident);
        return earlier(draft, incident).stream()
                .filter(notice -> follows(notice, kinds))
                .map(notice -> channelGroups.get(notice.channel()))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private static boolean after(Notice notice, @Nullable Long basis) {
        return basis == null || notice.id() > basis;
    }

    private static @Nullable Long lastId(PrivacyIncident incident) {
        return incident.notices()
                .stream()
                .map(Notice::id)
                .max(Comparator.naturalOrder())
                .orElse(null);
    }

    private boolean sameAsNow(Notice notice, IncidentNoticeDraft draft, Wording wording) {
        boolean plain = "MANUAL".equals(notice.channel()) || "POSTING".equals(notice.channel());
        for (Map.Entry<String, NoticeContent> entry : notice.contents()
                .entrySet()) {
            DraftText text = draft.texts()
                    .getOrDefault(notice.variant(), Map.of())
                    .get(entry.getKey());
            if (text == null) {
                return false;
            }
            Locale locale = Locale.forLanguageTag(entry.getKey());
            NoticeContent now;
            if (plain) {
                now = mail.plain(locale, wording, text);
            } else {
                MailMessage message = mail.compose(NO_ADDRESS, locale, wording, text);
                now = new NoticeContent(message.subject(), message.text());
            }
            if (!now.equals(entry.getValue())) {
                return false;
            }
        }
        return true;
    }

    /** 통지문을 쓰는 언어: 기본 언어와, 그 언어의 통지문을 쓰겠다고 고른 언어. */
    private List<Locale> active(IncidentNoticeDraft draft) {
        List<Locale> active = new ArrayList<>(List.of(locales.defaultLocale()));
        for (Locale locale : locales.locales()) {
            if (!locale.equals(locales.defaultLocale()) && draft.languages()
                    .get(locale.toLanguageTag()) == LanguageChoice.WRITE) {
                active.add(locale);
            }
        }
        return active;
    }

    /** 받는 사람에게 보낼 통지문의 언어. */
    private Locale resolve(IncidentNoticeDraft draft, @Nullable String tag) {
        return locales.find(tag)
                .filter(locale -> active(draft).contains(locale))
                .orElse(locales.defaultLocale());
    }

    /** 이 경로의 사람에게 보낼 통지문. 사고의 유출 대상이 아닌 경로면 {@code null}이다: 유출되지 않은 사람에게 유출됐다고 알리지 않는다. */
    private static @Nullable String variantFor(IncidentNoticeDraft draft, PrivacyIncident incident, Group group) {
        if (!incident.affectedGroups()
                .contains(group)) {
            return null;
        }
        if (draft.texts()
                .containsKey(group.name())) {
            return group.name();
        }
        return draft.texts()
                .containsKey(IncidentNoticeDraft.ALL) ? IncidentNoticeDraft.ALL : null;
    }

    /** 유출 대상의 순서로 맞춘 이메일 통지문의 대상(jsonb는 키의 순서를 지키지 않는다). */
    private static List<String> orderedMailVariants(IncidentNoticeDraft draft) {
        List<String> order = new ArrayList<>(List.of(IncidentNoticeDraft.ALL));
        for (Group group : Group.values()) {
            order.add(group.name());
        }
        return draft.mailVariants()
                .stream()
                .sorted(Comparator.comparingInt(order::indexOf))
                .toList();
    }

    private List<LocaleMail> mails(IncidentNoticeDraft draft, PrivacyIncident incident, String variant) {
        Wording wording = wording(draft, incident);
        return active(draft).stream()
                .map(locale -> new LocaleMail(locale.toLanguageTag(), testSends.preview(mail.compose(NO_ADDRESS,
                        locale, wording, text(draft, variant, locale.toLanguageTag())))))
                .toList();
    }

    private static String combinedHash(List<LocaleMail> mails) {
        return MailPreview.combinedHash(mails.stream()
                .map(LocaleMail::preview)
                .toList());
    }

    /** 게시문이 뒤처졌는지 가리는, 지금 이메일 통지문 전체의 해시. */
    private String mailHash(IncidentNoticeDraft draft) {
        StringBuilder all = new StringBuilder();
        for (String variant : orderedMailVariants(draft)) {
            for (Locale locale : active(draft)) {
                DraftText text = text(draft, variant, locale.toLanguageTag());
                all.append(variant)
                        .append('/')
                        .append(locale.toLanguageTag())
                        .append('\n')
                        .append(text.subject())
                        .append('\n')
                        .append(text.blocks())
                        .append('\n');
            }
        }
        return Sha256.hex(all.toString());
    }

    private DraftText text(IncidentNoticeDraft draft, String variant, String localeTag) {
        DraftText text = draft.texts()
                .getOrDefault(variant, Map.of())
                .get(localeTag);
        if (text == null || active(draft).stream()
                .noneMatch(locale -> locale.toLanguageTag()
                        .equals(localeTag))) {
            throw InvalidInputException.of("variant", "kasl.privacy.error.draft.group");
        }
        return text;
    }

    private static Map<String, Map<String, DraftText>> copy(Map<String, Map<String, DraftText>> texts) {
        Map<String, Map<String, DraftText>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, DraftText>> entry : texts.entrySet()) {
            copy.put(entry.getKey(), new LinkedHashMap<>(entry.getValue()));
        }
        return copy;
    }

    private static void put(Map<String, Map<String, DraftText>> texts, String variant, String localeTag,
            DraftText text) {
        texts.computeIfAbsent(variant, key -> new LinkedHashMap<>())
                .put(localeTag, text);
    }

    private static IncidentNoticeDraft with(IncidentNoticeDraft draft, IncidentNoticeAnswers answers,
            Map<String, Map<String, DraftText>> texts, Map<String, LanguageChoice> languages,
            @Nullable String postingBuiltFrom) {
        return new IncidentNoticeDraft(draft.kind(), draft.purpose(), draft.incidentKind(), answers, texts, languages,
                postingBuiltFrom,
                draft.basisNoticeId(), draft.version(), draft.createdAt(), draft.updatedAt(), draft.updatedByName());
    }

    private AuditActor actor() {
        return contextProvider.current()
                .actor();
    }

    private String recorder() {
        return repository.recorderName(actor());
    }

    private @Nullable Long adminId() {
        return PrivacyInputs.adminId(actor());
    }

    /**
     * 개인정보처리자.
     *
     * @param processorName
     *            이름. 적지 않았으면 {@code null}
     * @param officer
     *            처리방침의 보호책임자 연락처
     */
    public record Organization(@Nullable String processorName, OfficerContact officer) {
    }

    /** 알린 글이 무엇인지. */
    public enum TextSource {

        /** 이 화면의 통지문. */
        DRAFT,

        /** 다른 글. */
        OTHER
    }

    /**
     * 직접 알림·게시에 쓴 글.
     *
     * @param source
     *            이 화면의 통지문인지 다른 글인지
     * @param variant
     *            통지문이면 그 대상. 게시 기록은 늘 홈페이지 게시문이라 보지 않는다
     * @param draftVersion
     *            통지문이면 화면이 읽은 버전
     * @param kind
     *            다른 글이면 통지의 종류
     * @param purpose
     *            다른 글이고 추가 통지면 그 목적
     * @param text
     *            다른 글이면 알린 글 전체
     */
    public record ManualText(@Nullable TextSource source, @Nullable String variant, @Nullable Long draftVersion,
            @Nullable NoticeKind kind, @Nullable NoticePurpose purpose, @Nullable String text) {
    }

    /**
     * 통지문 하나의 미리보기.
     *
     * @param preview
     *            받는 사람이 보게 될 글
     * @param missing
     *            빠진 필수 칸
     * @param contactWarnings
     *            연락처 칸이 아닌데 이메일 주소나 전화번호가 보이는 칸
     * @param draftVersion
     *            저장된 통지문의 버전
     */
    public record TextPreview(MailPreview preview, List<String> missing, List<String> contactWarnings,
            long draftVersion) {
    }

    /**
     * 메일 경로 화면의 미리보기.
     *
     * @param kind
     *            통지의 종류
     * @param purpose
     *            추가 통지의 목적
     * @param draftVersion
     *            통지문의 버전. 보내는 요청에 담는다
     * @param mail
     *            언어마다 나갈 메일
     * @param byLocale
     *            언어마다 받는 사람 수
     * @param excludedCount
     *            앞선 통지와 문장이 어긋나 제외한 사람 수
     * @param excludedReason
     *            제외한 이유. 제외한 사람이 없으면 {@code null}
     * @param alreadyNoticedCount
     *            유출되지 않음 통지를 이미 받아 다시 보내지 않고 제외한 사람 수
     * @param forgottenFailureCount
     *            앞서 보낸 유출되지 않음 통지 가운데 전송하지 못했는데 누구에게 가지 못했는지 이제 알 수 없는 메일의 수. 그 사람도 {@code alreadyNoticedCount}에 들어 있다
     * @param withoutPreviousCount
     *            앞선 통지를 받은 사람에게만 보내기로 해서 제외한 사람 수. 그 선택을 해제하면 받는다
     * @param previewHash
     *            이 메일들의 해시. 보내는 요청에 담는다
     * @param missing
     *            빠진 필수 칸
     * @param problems
     *            보낼 수 없는 이유
     * @param outdated
     *            통지문을 작성한 뒤에 사고 기록이나 처리방침이 바뀌어, 지금 다시 만들면 달라지는 칸. 막지 않고 확인 창에 보인다
     */
    public record ChannelPreview(NoticeKind kind, @Nullable NoticePurpose purpose, long draftVersion,
            List<LocaleMail> mail, List<LocaleCount> byLocale, int excludedCount,
            @Nullable ExcludedReason excludedReason, int alreadyNoticedCount, int forgottenFailureCount,
            int withoutPreviousCount,
            String previewHash,
            List<TextBlocks> missing, List<String> problems, List<TextBlocks> outdated) {
    }

    /**
     * 한 언어의 메일.
     *
     * @param locale
     *            언어
     * @param preview
     *            메일
     */
    public record LocaleMail(String locale, MailPreview preview) {
    }

    /**
     * 한 언어로 받는 사람 수.
     *
     * @param locale
     *            통지문의 언어
     * @param count
     *            사람 수
     */
    public record LocaleCount(String locale, int count) {
    }

    /**
     * 앞선 통지로 받는 사람을 좁히는 규칙. 경로는 자기 받은 사람 표에서 이 통지들을 찾는다.
     *
     * @param onlyNotices
     *            이 통지 가운데 하나를 받은 사람에게만 보낸다. {@code null}이면 좁히지 않고, 비어 있으면 받을 사람이 없다
     * @param excludedNotices
     *            이 통지를 받은 사람은 제외한다
     * @param keptNotices
     *            이 통지를 받은 사람은 {@code excludedNotices}를 받았어도 제외하지 않는다
     */
    public record RecipientRule(@Nullable List<Long> onlyNotices, List<Long> excludedNotices,
            List<Long> keptNotices) {

        /** 좁히지 않는다. */
        public static final RecipientRule NONE = new RecipientRule(null, List.of(), List.of());

        /** 앞선 통지를 받은 사람으로 좁히지 않는 규칙. 좁혀서 제외한 사람 수를 셀 때 비교한다. */
        public RecipientRule withoutNarrowing() {
            return new RecipientRule(null, excludedNotices, keptNotices);
        }
    }

    /** 앞선 통지와 문장이 어긋나 받는 사람에서 제외한 이유. */
    public enum ExcludedReason {

        /** 유출 통지를 이미 받았다. 유출되지 않았다고 알릴 수 없다. */
        BREACH_NOTICED,

        /** 유출 가능성이나 유출되지 않았다는 통지만 받고 유출 통지는 받지 않았다. */
        BREACH_NOT_NOTICED,

        /** 유출 통지나 유출되지 않았다는 통지를 이미 받았다. */
        RESULT_NOTICED
    }

    /** 보내기로 정한 통지문. 기록할 글과 받는 사람마다의 메일이 같은 통지문에서 나온다. */
    public static final class Sending {

        private final NoticeRecord record;

        private final Composer composer;

        private final IncidentNoticeMail mail;

        private final long mailBatchId;

        private Sending(NoticeRecord record, Composer composer, IncidentNoticeMail mail, long mailBatchId) {
            this.record = record;
            this.composer = composer;
            this.mail = mail;
            this.mailBatchId = mailBatchId;
        }

        /** 통지 기록에 남길 글. */
        public NoticeRecord record() {
            return record;
        }

        /** 이 메일들의 묶음. 통지 기록({@link PrivacyIncidents.ChannelNotice})에 적어 전송 결과를 보인다. */
        public long mailBatchId() {
            return mailBatchId;
        }

        /**
         * 받는 사람 한 명의 메일을 발송 대기에 넣는다.
         *
         * @param outboxKind
         *            발송 대기의 종류
         * @param address
         *            받는 주소
         * @param locale
         *            받는 사람의 언어. 모르면 {@code null}
         */
        public void enqueue(String outboxKind, String address, @Nullable String locale) {
            mail.enqueue(mailBatchId, outboxKind, composer.compose(address, locale));
        }
    }

    /** 받는 주소와 언어로 메일을 만든다. */
    @FunctionalInterface
    private interface Composer {

        MailMessage compose(String address, @Nullable String locale);
    }
}

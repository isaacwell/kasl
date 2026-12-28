package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.Contact;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.IncidentType;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.LeakedItem;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.LeakedItemsAnswer;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.Measure;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers.PasswordState;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraft.DraftText;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Group;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 유출 통지문의 초안을 만든다. DB와 시계를 읽지 않으므로 같은 입력에는 늘 같은 글이 나온다.
 *
 * <p>
 * 사실은 사고 기록, 관리자의 답, 법 조문 세 곳에서만 온다. 답이 없으면 "아직 확인하지 못했다, 확인되는 즉시 다시 알리겠다"고 적고(시행령 제39조 ②), 지어내지 않는다. 한 조치를 답하지 않은 것은
 * "조치가 없다"가 아니므로 {@code [작성 필요: …]}로 남겨 관리자가 채우게 한다. 문장은 메시지 키({@code kasl.incident-notice.*})다.
 */
@ModuleApi
public class IncidentNoticeDraftGenerator {

    /** 문장이 유출을 사실로 말하는 조치. 가능성을 알릴 때는 다른 문장을 쓴다. */
    private static final Set<Measure> ABOUT_LEAK = Set.of(Measure.BLOCKED, Measure.PATCHED, Measure.RETRIEVED,
            Measure.DELETED_CONFIRMED, Measure.NONE_YET);

    private static final String KEY = "kasl.incident-notice.";

    private static final Set<LeakedItem> PHONES = Set.of(LeakedItem.MOBILE, LeakedItem.HOME_PHONE,
            LeakedItem.WORK_PHONE);

    /** 이 사이트에 비밀번호를 바꿀 계정이 있는 유출 대상. */
    private static final Set<Group> WITH_ACCOUNT = Set.of(Group.MEMBERS, Group.ADMINS);

    /** 문장에서 사고의 유형에 따라 달라지는 말({@code kasl.incident-notice.type.<유형>.<말>}). */
    private static final List<String> TYPE_WORDS = List.of("noun", "past", "stem", "neg");

    private final MessageSource messages;

    /**
     * @param messages
     *            초안의 문장
     */
    public IncidentNoticeDraftGenerator(MessageSource messages) {
        this.messages = messages;
    }

    /**
     * 이 답으로 나눠야 하는 대상: 유출된 항목이 유출 대상마다 같으면 {@link IncidentNoticeDraft#ALL} 하나, 하나라도 다르면 유출 대상마다 하나다. 받는 사람이 자기 정보 가운데
     * 무엇이 유출됐는지 알 수 있어야 한다.
     */
    public static List<String> variants(IncidentNoticeAnswers answers, List<Group> groups) {
        long distinct = groups.stream()
                .map(group -> answers.items(group, groups))
                .distinct()
                .count();
        return distinct <= 1
                ? List.of(IncidentNoticeDraft.ALL)
                : groups.stream()
                        .map(Enum::name)
                        .toList();
    }

    /**
     * 문장이 "유출된"이 아니라 "유출되었을 가능성이 있는"인지. 추가 통지는 받는 사람이 앞서 받은 통지를 따른다: 유출을 확인해 알린 사람에게 다시 가능성이라고 적지 않는다.
     *
     * @param kind
     *            통지의 종류
     * @param previousKind
     *            앞서 한 마지막 유출 통지나 유출 가능성 통지의 종류. 없으면 {@code null}이고 사고의 종류를 따른다
     * @param incidentKind
     *            사고의 종류
     */
    public static boolean possible(NoticeKind kind, @Nullable NoticeKind previousKind, IncidentKind incidentKind) {
        if (kind != NoticeKind.FOLLOW_UP) {
            return kind == NoticeKind.POSSIBILITY;
        }
        return previousKind == null
                ? incidentKind == IncidentKind.POSSIBILITY
                : previousKind == NoticeKind.POSSIBILITY;
    }

    /** 처리방침의 연락처만으로 "담당 부서와 연락처" 칸을 채울 수 있는지. 아니면 화면이 없는 것만 묻는다. */
    public static boolean contactKnown(OfficerContact officer) {
        return whoKnown(officer) && reachable(officer);
    }

    /** 담당 부서를 알거나, 부서가 따로 없다고 골랐고 보호책임자의 성명을 아는지. 법이 "담당 부서 및 연락처"를 알리라고 하므로(제34조 ① 5호) 성명만으로는 채우지 않는다. */
    static boolean whoKnown(OfficerContact officer) {
        return officer.department() != null || (officer.noDepartment() && officer.officerName() != null);
    }

    /** 전화번호나 이메일 주소가 저장되어 있는지. */
    static boolean reachable(OfficerContact officer) {
        return officer.phone() != null || officer.email() != null;
    }

    /**
     * 초안 하나를 만든다.
     *
     * @param facts
     *            사고 기록과 처리방침의 사실
     * @param request
     *            무엇을 만드는지
     */
    public DraftText generate(Facts facts, Request request) {
        return new Writer(facts, request).write();
    }

    /** 게시문에서 관리자가 고친 항목의 글 앞에 유출 대상의 이름을 붙인다. */
    public String groupLine(Group group, IncidentType type, String text, Locale locale) {
        String label = typed(messages, messages.getMessage(KEY + "group." + group.name(), null, group.name(), locale),
                type, locale);
        String line = messages.getMessage(KEY + "items.group-text", new Object[]{label, text}, text, locale);
        return line == null ? text : line;
    }

    /** 그 유형의 말. 예: {@code past}는 "유출된", "도난당한". */
    static String typeWord(MessageSource messages, IncidentType type, String word, Locale locale) {
        String key = KEY + "type." + type.name() + "." + word;
        String found = messages.getMessage(key, null, key, locale);
        return found == null ? key : found;
    }

    /** 문장의 {@code %말%}을 그 유형의 말로 바꾼다. */
    private static String typed(MessageSource messages, @Nullable String text, IncidentType type, Locale locale) {
        String typed = text == null ? "" : text;
        for (String word : TYPE_WORDS) {
            String token = "%" + word + "%";
            if (typed.contains(token)) {
                typed = typed.replace(token, typeWord(messages, type, word, locale));
            }
        }
        return typed;
    }

    /**
     * 칸의 제목과 문장에서 달라지는 것.
     *
     * @param possible
     *            유출 가능성을 말하는지
     * @param type
     *            사고의 유형
     */
    public record Wording(boolean possible, IncidentType type) {
    }

    /**
     * 사고 기록과 처리방침에서 온 사실.
     *
     * @param incidentKind
     *            사고의 종류
     * @param knownAt
     *            유출을 알게 된 때
     * @param breachConfirmedAt
     *            유출 가능성으로 적은 사고에서 유출을 확인한 때. 처음부터 유출이면 {@code null}
     * @param groups
     *            유출 대상
     * @param reported
     *            보호위원회(또는 한국인터넷진흥원)에 신고했는지
     * @param intrusionReported
     *            침해사고를 신고했는지
     * @param processorName
     *            개인정보처리자의 이름. 없으면 사이트 이름을 쓴다
     * @param officer
     *            처리방침의 보호책임자 연락처
     * @param previous
     *            이 통지문을 시작하기 전에 한 통지
     */
    public record Facts(IncidentKind incidentKind, Instant knownAt, @Nullable Instant breachConfirmedAt,
            List<Group> groups, boolean reported, boolean intrusionReported, @Nullable String processorName,
            OfficerContact officer, @Nullable PreviousNotice previous) {
    }

    /**
     * 처리방침의 보호책임자 연락처. 적지 않은 값은 {@code null}이다.
     *
     * @param department
     *            담당 부서
     * @param officerName
     *            보호책임자의 성명
     * @param noDepartment
     *            담당 부서가 따로 없다고 골랐는지
     * @param phone
     *            전화번호
     * @param email
     *            이메일
     */
    public record OfficerContact(@Nullable String department, @Nullable String officerName, boolean noDepartment,
            @Nullable String phone, @Nullable String email) {
    }

    /**
     * 앞선 통지.
     *
     * @param leakKind
     *            마지막 유출 통지나 유출 가능성 통지의 종류. 그런 통지가 없으면 {@code null}
     * @param noticedAt
     *            이 통지문을 받는 사람에게 앞서 알린 때. 경로마다 날짜가 달라 하나로 적을 수 없으면 {@code null}이고, 통지문에 날짜를 적지 않는다
     * @param answers
     *            마지막 통지문을 만든 답. 다른 글로 알렸으면 {@code null}
     */
    public record PreviousNotice(@Nullable NoticeKind leakKind, @Nullable Instant noticedAt,
            @Nullable IncidentNoticeAnswers answers) {
    }

    /**
     * 만들 통지문.
     *
     * @param kind
     *            통지의 종류
     * @param purpose
     *            추가 통지의 목적
     * @param answers
     *            질문의 답
     * @param variant
     *            대상({@link IncidentNoticeDraft#ALL}, 유출 대상의 이름, {@link IncidentNoticeDraft#POSTING})
     * @param locale
     *            언어
     * @param siteLabel
     *            그 언어의 사이트 이름
     * @param translated
     *            기본 언어가 아닌지. 참이면 관리자가 쓴 글이 든 칸을 "번역하지 않음"으로 표시한다
     */
    public record Request(NoticeKind kind, @Nullable NoticePurpose purpose, IncidentNoticeAnswers answers,
            String variant, Locale locale, String siteLabel, boolean translated) {
    }

    /** 통지문 하나를 쓰는 동안의 상태. */
    private final class Writer {

        private final Facts facts;

        private final Request request;

        private final IncidentNoticeAnswers answers;

        private final boolean possible;

        private final boolean posting;

        private final List<String> untranslated = new ArrayList<>();

        private Writer(Facts facts, Request request) {
            this.facts = facts;
            this.request = request;
            this.answers = request.answers();
            PreviousNotice previous = facts.previous();
            this.possible = possible(request.kind(), previous == null ? null : previous.leakKind(), facts
                    .incidentKind());
            this.posting = IncidentNoticeDraft.POSTING.equals(request.variant());
        }

        private DraftText write() {
            Map<String, String> blocks = new LinkedHashMap<>();
            blocks.put(IncidentNoticeBlocks.INTRO, intro());
            switch (request.kind()) {
                case BREACH -> {
                    body(blocks, answers);
                    blocks.put(IncidentNoticeBlocks.RIGHTS, rights());
                }
                case POSSIBILITY -> {
                    body(blocks, answers);
                    blocks.put(IncidentNoticeBlocks.FOLLOW_UP, text(posting ? "follow-up.posting" : "follow-up"));
                }
                case FOLLOW_UP -> {
                    boolean correction = request.purpose() == NoticePurpose.CORRECTION;
                    String id = correction ? IncidentNoticeBlocks.CORRECTION : IncidentNoticeBlocks.UPDATE;
                    blocks.put(id, own(id, answers.update(), correction ? "correction.missing" : "update.missing"));
                    changedBody(blocks);
                }
                case NOT_LEAKED -> {
                    String result = text(posting ? "result.posting" : "result");
                    String how = answers.notLeakedHow();
                    if (how != null) {
                        written(IncidentNoticeBlocks.RESULT);
                        result = result + "\n" + how;
                    }
                    blocks.put(IncidentNoticeBlocks.RESULT, result);
                }
            }
            blocks.put(IncidentNoticeBlocks.CONTACT, contact());
            blocks.put(IncidentNoticeBlocks.CLOSING, closing());
            return new DraftText(subject(), blocks, List.of(), request.translated()
                    ? untranslated.stream()
                            .distinct()
                            .filter(blocks::containsKey)
                            .toList()
                    : List.of());
        }

        /** 법정 항목 1~4호. */
        private void body(Map<String, String> blocks, IncidentNoticeAnswers from) {
            blocks.put(IncidentNoticeBlocks.LEAKED_ITEMS, leakedItems(from));
            blocks.put(IncidentNoticeBlocks.WHEN_AND_HOW, whenAndHow(from));
            blocks.put(IncidentNoticeBlocks.MITIGATION, mitigation(from));
            blocks.put(IncidentNoticeBlocks.RESPONSE, response(from));
        }

        /** 추가 통지: 앞선 통지를 만든 답과 지금 답의 문장이 다른 칸만 넣는다. */
        private void changedBody(Map<String, String> blocks) {
            PreviousNotice previous = facts.previous();
            IncidentNoticeAnswers before = previous == null || previous.answers() == null
                    ? IncidentNoticeAnswers.EMPTY
                    : previous.answers();
            List<String> kept = List.copyOf(untranslated);
            Map<String, String> old = new LinkedHashMap<>();
            body(old, before);
            untranslated.clear();
            untranslated.addAll(kept);
            Map<String, String> now = new LinkedHashMap<>();
            body(now, answers);
            for (Map.Entry<String, String> entry : now.entrySet()) {
                if (!entry.getValue()
                        .equals(old.get(entry.getKey()))) {
                    blocks.put(entry.getKey(), entry.getValue());
                }
            }
        }

        // ---- 제목과 머리말 ----

        private boolean confirmed() {
            PreviousNotice previous = facts.previous();
            return request.kind() == NoticeKind.BREACH && previous != null
                    && previous.leakKind() == NoticeKind.POSSIBILITY;
        }

        private String subject() {
            return switch (request.kind()) {
                case BREACH -> text(posting
                        ? "subject.posting.breach"
                        : confirmed() ? "subject.breach-confirmed" : "subject.breach");
                case POSSIBILITY -> text(posting ? "subject.posting.possibility" : "subject.possibility");
                case FOLLOW_UP -> text((request.purpose() == NoticePurpose.CORRECTION
                        ? posting ? "subject.posting.correction" : "subject.correction"
                        : "subject.update") + (possible ? ".possibility" : ""));
                case NOT_LEAKED -> text("subject.not-leaked");
            };
        }

        private String intro() {
            String site = request.siteLabel();
            String first = switch (request.kind()) {
                case BREACH -> posting
                        ? text("intro.posting.breach", site)
                        : confirmed() ? dated("intro.breach-confirmed") : text("intro.breach", site);
                case POSSIBILITY -> text(posting ? "intro.posting.possibility" : "intro.possibility", site);
                case FOLLOW_UP -> dated(request.purpose() == NoticePurpose.CORRECTION
                        ? possible ? "intro.correction.possibility" : "intro.correction"
                        : possible
                                ? posting ? "intro.posting.update.possibility" : "intro.update.possibility"
                                : "intro.update");
                case NOT_LEAKED -> dated("intro.not-leaked");
            };
            StringBuilder intro = new StringBuilder(first);
            if (request.kind() == NoticeKind.BREACH && unconfirmed()) {
                intro.append(' ')
                        .append(text("intro.first"));
            }
            if (posting) {
                intro.append(' ')
                        .append(text("intro.posting.instead"))
                        .append('\n')
                        .append(text("intro.posting.audience", String.join(", ", facts.groups()
                                .stream()
                                .map(group -> text("group." + group.name()))
                                .toList())));
            }
            return intro.toString();
        }

        /** 앞서 알린 날짜를 적는 문장. 받는 사람마다 날짜가 다르면 날짜가 없는 문장을 쓴다. */
        private String dated(String key) {
            PreviousNotice previous = facts.previous();
            Instant noticedAt = previous == null ? null : previous.noticedAt();
            return noticedAt == null
                    ? text(key + ".undated", request.siteLabel())
                    : text(key, request.siteLabel(), date(noticedAt));
        }

        /** 1호·2호의 구체적인 내용 가운데 확인하지 못한 것이 있는지(시행령 제39조 ②). */
        private boolean unconfirmed() {
            return answers.whenAndHow() == null || targets(answers).stream()
                    .anyMatch(answer -> answer.unknown() || answer.has(LeakedItem.MORE_UNKNOWN));
        }

        // ---- 유출된 항목 ----

        /** 이 통지문이 다루는 유출 대상의 답. 게시문은 모든 대상이다. */
        private List<LeakedItemsAnswer> targets(IncidentNoticeAnswers from) {
            List<Group> groups = facts.groups();
            if (posting || IncidentNoticeDraft.ALL.equals(request.variant())) {
                return groups.stream()
                        .map(group -> from.items(group, groups))
                        .distinct()
                        .toList();
            }
            return List.of(from.items(Group.valueOf(request.variant()), groups));
        }

        private String leakedItems(IncidentNoticeAnswers from) {
            List<LeakedItemsAnswer> targets = targets(from);
            List<String> lines = new ArrayList<>();
            if (targets.size() > 1) {
                // 게시문: 대상마다 한 줄. 읽는 사람이 자기 정보 가운데 무엇이 유출됐는지 안다
                List<Group> groups = facts.groups();
                for (Group group : groups) {
                    LeakedItemsAnswer answer = from.items(group, groups);
                    List<String> names = names(answer);
                    String label = text("group." + group.name());
                    lines.add(switch (names.size()) {
                        case 0 -> text("items.group-unknown", label);
                        case 1 -> text("items.group-text", label, names.getFirst());
                        default -> text("items.group", label, String.join(", ", names), String.valueOf(names.size()));
                    });
                }
                if (possible) {
                    lines.add(text("items.possibility-note"));
                }
            } else {
                List<String> names = targets.isEmpty() ? List.of() : names(targets.getFirst());
                String kind = possible ? "possibility" : "breach";
                lines.add(switch (names.size()) {
                    case 0 -> text("items.unknown." + kind);
                    case 1 -> text("items." + kind + ".one", names.getFirst());
                    default -> text("items." + kind, String.join(", ", names), String.valueOf(names.size()));
                });
            }
            if (targets.stream()
                    .anyMatch(answer -> !answer.others()
                            .isEmpty())) {
                written(IncidentNoticeBlocks.LEAKED_ITEMS);
            }
            if (targets.stream()
                    .anyMatch(answer -> answer.has(LeakedItem.PASSWORD))) {
                lines.add(text((possible ? "items.password.possibility." : "items.password.") + passwordState(from)
                        .name()));
            }
            if (targets.stream()
                    .anyMatch(answer -> !answer.unknown() && answer.has(LeakedItem.MORE_UNKNOWN))) {
                lines.add(text(possible ? "items.more-unknown.possibility" : "items.more-unknown"));
            }
            return String.join("\n", lines);
        }

        private List<String> names(LeakedItemsAnswer answer) {
            List<String> names = new ArrayList<>(answer.items()
                    .stream()
                    .filter(LeakedItem::listed)
                    .map(item -> text("item." + item.name()))
                    .toList());
            names.addAll(answer.others());
            return names;
        }

        private static PasswordState passwordState(IncidentNoticeAnswers from) {
            PasswordState state = from.passwordState();
            return state == null ? PasswordState.UNKNOWN : state;
        }

        // ---- 시점과 경위, 할 수 있는 일, 대응조치 ----

        private String whenAndHow(IncidentNoticeAnswers from) {
            Instant confirmedAt = facts.breachConfirmedAt();
            String known = possible
                    ? text("when.known.possibility", date(facts.knownAt()))
                    : confirmedAt == null
                            ? text("when.known", date(facts.knownAt()))
                            : text("when.known.confirmed", date(facts.knownAt()), date(confirmedAt));
            String how = from.whenAndHow();
            if (how == null) {
                return known + "\n" + text(possible ? "when.unknown.possibility" : "when.unknown.breach");
            }
            written(IncidentNoticeBlocks.WHEN_AND_HOW);
            return known + "\n" + how;
        }

        private String mitigation(IncidentNoticeAnswers from) {
            List<LeakedItemsAnswer> targets = targets(from);
            Set<String> keys = new LinkedHashSet<>();
            keys.add("phishing");
            if (any(targets, LeakedItem.PASSWORD)) {
                keys.add(passwordAdvice(from));
                if (any(targets, LeakedItem.EMAIL) || any(targets, LeakedItem.LOGIN_ID)) {
                    keys.add("account-check");
                }
            }
            if (any(targets, LeakedItem.EMAIL)) {
                keys.add("email");
            }
            if (PHONES.stream()
                    .anyMatch(item -> any(targets, item))) {
                keys.add("phone");
            }
            boolean unique = targets.stream()
                    .anyMatch(answer -> answer.items()
                            .stream()
                            .anyMatch(LeakedItem::uniqueIdentifier));
            boolean identity = targets.stream()
                    .anyMatch(answer -> answer.has(LeakedItem.NAME) && answer.has(LeakedItem.BIRTH_DATE) && answer.has(
                            LeakedItem.MOBILE));
            if (unique || identity) {
                keys.add("identity");
            }
            if (unique) {
                keys.add("finance");
            }
            if (any(targets, LeakedItem.RRN)) {
                keys.add("rrn");
            }
            if (any(targets, LeakedItem.BANK_ACCOUNT)) {
                keys.add("bank");
            }
            if (any(targets, LeakedItem.CARD)) {
                keys.add("card");
            }
            if (any(targets, LeakedItem.BIRTH_DATE) || any(targets, LeakedItem.ADDRESS)) {
                keys.add("birth-address");
            }
            if (any(targets, LeakedItem.INQUIRY) || any(targets, LeakedItem.ATTACHMENT) || any(targets,
                    LeakedItem.COMMENT)) {
                keys.add("content");
            }
            if (targets.stream()
                    .anyMatch(LeakedItemsAnswer::unknown)) {
                keys.add("unknown");
            }
            keys.add("report");
            List<String> lines = new ArrayList<>();
            if (possible) {
                lines.add(text("mitigation.possibility"));
            }
            for (String key : keys) {
                lines.add("- " + text("mitigation." + key));
            }
            return String.join("\n", lines);
        }

        /** 비밀번호를 바꾸라는 안내. 이 사이트에 계정이 없는 사람에게 이 사이트의 비밀번호를 바꾸라고 하지 않는다. */
        private String passwordAdvice(IncidentNoticeAnswers from) {
            List<Group> groups = posting || IncidentNoticeDraft.ALL.equals(request.variant())
                    ? facts.groups()
                    : List.of(Group.valueOf(request.variant()));
            List<Group> leaked = groups.stream()
                    .filter(group -> from.items(group, facts.groups())
                            .has(LeakedItem.PASSWORD))
                    .toList();
            if (leaked.stream()
                    .noneMatch(WITH_ACCOUNT::contains)) {
                return "password-elsewhere";
            }
            if (!WITH_ACCOUNT.containsAll(leaked)) {
                return "password-mixed";
            }
            if (passwordState(from) != PasswordState.HASHED) {
                return "password";
            }
            return possible ? "password-hashed.possibility" : "password-hashed";
        }

        private static boolean any(List<LeakedItemsAnswer> targets, LeakedItem item) {
            return targets.stream()
                    .anyMatch(answer -> answer.has(item));
        }

        private String response(IncidentNoticeAnswers from) {
            List<String> lines = new ArrayList<>();
            for (Measure measure : from.measures()) {
                lines.add(text("measure." + measure.name() + (possible && ABOUT_LEAK.contains(measure)
                        ? ".possibility"
                        : "")));
            }
            String other = from.measuresOther();
            if (other != null) {
                written(IncidentNoticeBlocks.RESPONSE);
                lines.add(other);
            }
            if (lines.isEmpty()) {
                lines.add(text("response.missing"));
            }
            if (facts.reported()) {
                lines.add(text(possible ? "response.reported.possibility" : "response.reported"));
            }
            if (facts.intrusionReported()) {
                lines.add(text("response.intrusion-reported"));
            }
            String remedy = from.remedy();
            if (remedy != null) {
                written(IncidentNoticeBlocks.RESPONSE);
                lines.add(remedy);
            }
            // 유출 통지에만 "법적 권리" 칸이 있다
            lines.add(request.kind() == NoticeKind.BREACH
                    ? text("response.remedy") + " " + text("response.remedy.rights")
                    : text("response.remedy"));
            return String.join("\n", lines);
        }

        // ---- 연락처, 권리, 맺음말 ----

        private String contact() {
            OfficerContact officer = facts.officer();
            List<String> lines = new ArrayList<>();
            // 저장된 값은 그대로 쓰고, 없는 것만 답에서 가져온다
            Contact answer = answers.contact();
            String department = officer.department();
            String phone = officer.phone();
            String email = officer.email();
            if (department != null) {
                lines.add(text("contact.department", department));
            } else if (whoKnown(officer) && officer.officerName() != null) {
                lines.add(text("contact.officer", officer.officerName()));
            } else if (answer != null && answer.department() != null) {
                lines.add(text("contact.department", answer.department()));
            } else {
                return text("contact.missing");
            }
            if (phone == null && email == null && answer != null) {
                phone = answer.phone();
                email = answer.email();
            }
            if (phone == null && email == null) {
                return text("contact.missing");
            }
            if (phone != null) {
                lines.add(text("contact.phone", phone));
            }
            if (email != null) {
                lines.add(text("contact.email", email));
            }
            return String.join("\n", lines);
        }

        private String rights() {
            return text("rights.intro") + "\n- " + text("rights.damages") + "\n- " + text("rights.statutory") + "\n- "
                    + text("rights.mediation");
        }

        private String closing() {
            String processor = facts.processorName() == null ? request.siteLabel() : facts.processorName();
            return request.kind() == NoticeKind.BREACH ? text("closing.breach") + "\n" + processor : processor;
        }

        // ---- 도우미 ----

        private String own(String block, @Nullable String value, String missingKey) {
            if (value == null) {
                return text(missingKey);
            }
            written(block);
            return value;
        }

        /** 이 칸에 관리자가 쓴 글이 들었다. */
        private void written(String block) {
            untranslated.add(block);
        }

        private String date(Instant at) {
            return DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
                    .withLocale(request.locale())
                    .format(KstTime.toDate(at));
        }

        private String text(String key, Object... arguments) {
            String found = messages.getMessage(KEY + key, arguments, KEY + key, request.locale());
            return found == null ? KEY + key : typed(messages, found, answers.type(), request.locale());
        }
    }
}

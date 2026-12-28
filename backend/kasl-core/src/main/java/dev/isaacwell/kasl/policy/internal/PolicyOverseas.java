package dev.isaacwell.kasl.policy.internal;

import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHILD;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHOICE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.NONE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.OTHER;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.PRIVACY;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.ROWS;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.choice;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.rows;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.select;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.text;

import dev.isaacwell.kasl.forms.OverseasTransfer.English;
import dev.isaacwell.kasl.forms.OverseasTransfer.Purpose;
import dev.isaacwell.kasl.forms.OverseasTransfer.Scope;
import dev.isaacwell.kasl.forms.OverseasTransfer;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.PolicyOverseasView.PolicyOverseasForm;
import dev.isaacwell.kasl.policy.PolicyOverseasView.PolicyOverseasTransfer;
import dev.isaacwell.kasl.policy.PolicyOverseasView;
import dev.isaacwell.kasl.policy.internal.PolicyAnswerWriter.Input;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions.Field;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates.Fill;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 국외 이전을 용도별로 묻는 다섯 질문: 칸, 처리방침의 표에 적는 행, 아동용 안내의 쉬운 문장, 시행할 때 버전에 고정하는 목록.
 *
 * <p>
 * 관리자는 업체의 이름·연락처·국가·보유 기간만 적는다. 항목, 목적, 시기와 방법, 거부 방법은 용도마다 정해 둔 문장이고, 비워 두면 그 문장을 쓴다. 답에 문장을 복사해 저장하지 않아 문구를 고치면 다음
 * 초안에 그대로 반영된다. 목적과 시기·방법의 문장은 공개 폼의 안내와 같은 문구 키다({@link OverseasTransfer}).
 */
public final class PolicyOverseas {

    public static final String BACKUP = "overseas-backup";

    static final String HOSTING = "overseas-hosting";

    public static final String RELAY = "overseas-relay";

    public static final String MAIL = "overseas-mail";

    public static final String OTHERS = "overseas-other";

    /** 접속기록을 해외에 보관하는지 고르는 칸. 백업과 다른 저장소일 수 있어 백업의 답과 관계없이 묻는다. */
    public static final String RECORDS = "records";

    /** 접속기록을 보관하는 곳들. */
    static final String RECORD_ROWS = "record-rows";

    /** 다섯 질문의 이름(화면의 차례). */
    public static final List<String> QUESTIONS = List.of(BACKUP, HOSTING, RELAY, MAIL, OTHERS);

    /** 서버가 있는 국가를 개인정보가 수집·처리되는 국가로 적는 문단의 자리(시행령 제31조 ① 4호). */
    public static final String HOSTING_COUNTRIES = PRIVACY + "overseas.hosting-countries";

    /** 문장이 들어가는 칸의 최대 길이. */
    private static final int MAX_SENTENCE = 300;

    private static final String RECIPIENT = "recipient";

    private static final String CONTACT = "contact";

    private static final String COUNTRY = "country";

    private static final String COUNTRY_TEXT = "country-text";

    private static final String RETENTION = "retention";

    private static final String ITEMS = "items";

    private static final String PURPOSE = "purpose";

    private static final String WHEN_HOW = "when-how";

    private static final String REFUSAL = "refusal";

    private static final String SCOPE = "scope";

    private static final String BASIS = "basis";

    private static final String EN = "-en";

    /** 양식으로 받은 정보가 들어 있는 범위. 이 범위의 행만 양식의 안내에 쓰므로 영어 글도 이때만 묻는다. */
    private static final String[] FORM_SCOPES = {Scope.ALL.id(), Scope.FORMS.id()};

    private static final String TEMPLATE = "kasl.policy.template.";

    private static final String FORM_TEXT = "kasl.forms.overseas.";

    private static final String SUMMARY = "kasl.policy.overseas.summary.";

    /**
     * 용도 하나가 답의 어디에 있는지. 백업과 접속기록은 한 질문의 두 선택이다.
     *
     * @param question
     *            질문 이름
     * @param choice
     *            있는지 고르는 칸
     * @param rows
     *            받는 곳의 목록
     * @param purpose
     *            용도
     */
    private record Part(String question, String choice, String rows, Purpose purpose) {
    }

    private static final List<Part> PARTS = List.of(new Part(BACKUP, CHOICE, ROWS, Purpose.BACKUP),
            new Part(BACKUP, RECORDS, RECORD_ROWS, Purpose.RECORDS), new Part(HOSTING, CHOICE, ROWS, Purpose.HOSTING),
            new Part(RELAY, CHOICE, ROWS, Purpose.RELAY), new Part(MAIL, CHOICE, ROWS, Purpose.MAIL),
            new Part(OTHERS, CHOICE, ROWS, Purpose.OTHER));

    private PolicyOverseas() {
    }

    // ---- 칸 ----

    /** 백업과 접속기록의 칸. */
    static List<Field> backupFields() {
        return List.of(choice(CHOICE, NONE, ROWS), rows(ROWS, columns()).when(CHOICE, ROWS),
                choice(RECORDS, NONE, ROWS), rows(RECORD_ROWS, columns()).withoutEnglish()
                        .when(RECORDS, ROWS));
    }

    /** 서버와 데이터베이스, 접속 중계, 이메일 발송의 칸. */
    static List<Field> fields() {
        return List.of(choice(CHOICE, NONE, ROWS), rows(ROWS, columns()).when(CHOICE, ROWS));
    }

    /** 그 밖의 국외 이전의 칸: 보내는 정보의 범위와 목적, 근거를 함께 묻는다(제3자 제공일 수 있다). */
    static List<Field> otherFields() {
        return List.of(choice(CHOICE, NONE, ROWS),
                rows(ROWS, text(RECIPIENT), text(CONTACT),
                        choice(SCOPE, Stream.of(Scope.values())
                                .map(Scope::id)
                                .toArray(String[]::new)),
                        text(ITEMS, MAX_SENTENCE).when(SCOPE, Scope.OTHER.id()), text(PURPOSE),
                        text(PURPOSE + EN).asEnglish()
                                .when(SCOPE, FORM_SCOPES),
                        country(), text(COUNTRY_TEXT, MAX_SENTENCE).when(COUNTRY, OTHER),
                        text(COUNTRY_TEXT + EN, MAX_SENTENCE).asEnglish()
                                .when(COUNTRY, OTHER)
                                .alsoWhen(SCOPE, FORM_SCOPES),
                        text(RETENTION), text(RETENTION + EN).asEnglish()
                                .when(SCOPE, FORM_SCOPES),
                        choice(BASIS, "contract", "consent", "law", "certification", "adequacy"),
                        text(WHEN_HOW, MAX_SENTENCE).automatic(), text(WHEN_HOW + EN, MAX_SENTENCE).asEnglish()
                                .whenFilled(WHEN_HOW)
                                .alsoWhen(SCOPE, FORM_SCOPES),
                        text(REFUSAL, MAX_SENTENCE).automatic(), text(REFUSAL + EN, MAX_SENTENCE).asEnglish()
                                .whenFilled(REFUSAL)
                                .alsoWhen(SCOPE, FORM_SCOPES))
                        .when(CHOICE, ROWS));
    }

    private static Field country() {
        return select(COUNTRY, Stream.concat(OverseasTransfer.COUNTRIES.stream(), Stream.of(OTHER))
                .toArray(String[]::new));
    }

    private static Field[] columns() {
        return new Field[]{text(RECIPIENT), text(CONTACT), country(),
                text(COUNTRY_TEXT, MAX_SENTENCE).when(COUNTRY, OTHER),
                text(COUNTRY_TEXT + EN, MAX_SENTENCE).asEnglish()
                        .when(COUNTRY, OTHER),
                text(RETENTION), text(RETENTION + EN).asEnglish(), text(ITEMS, MAX_SENTENCE).automatic(),
                text(PURPOSE, MAX_SENTENCE).automatic(), text(PURPOSE + EN, MAX_SENTENCE).asEnglish()
                        .whenFilled(PURPOSE),
                text(WHEN_HOW, MAX_SENTENCE).automatic(), text(WHEN_HOW + EN, MAX_SENTENCE).asEnglish()
                        .whenFilled(WHEN_HOW),
                text(REFUSAL, MAX_SENTENCE).automatic(), text(REFUSAL + EN, MAX_SENTENCE).asEnglish()
                        .whenFilled(REFUSAL)};
    }

    /** 비워 둔 칸 대신 처리방침에 적는 문장. 도우미가 그 칸에 보인다. */
    static String autoText(String question, String rowsField, String column, Map<String, String> facts,
            MessageSource messages) {
        return auto(part(question, rowsField).purpose(), column, facts, messages);
    }

    private static String auto(Purpose purpose, String column, Map<String, String> facts, MessageSource messages) {
        return switch (column) {
            case ITEMS -> message(messages, TEMPLATE + PRIVACY + "overseas.items." + purpose.id());
            case PURPOSE, WHEN_HOW -> message(messages, FORM_TEXT + column + "." + purpose.id());
            case REFUSAL -> refusal(purpose, facts, messages);
            default -> throw new IllegalArgumentException("자동 문장이 없는 칸입니다: " + column);
        };
    }

    /** 거부 방법: 사이트를 쓰면 이전되므로 이용을 멈추고 삭제를 요청하는 길을 안내한다(작성지침 47쪽). 연락처를 적지 않았으면 보호책임자 항목을 따른다. */
    private static String refusal(Purpose purpose, Map<String, String> facts, MessageSource messages) {
        String base = TEMPLATE + PRIVACY + "overseas.refusal";
        if (purpose == Purpose.RECORDS) {
            return message(messages, base + ".records");
        }
        List<String> contacts = Stream.of(facts.get(PolicyContacts.DRAFT_OFFICER_PHONE), facts.get(
                PolicyContacts.DRAFT_OFFICER_EMAIL))
                .filter(Objects::nonNull)
                .toList();
        String text = message(messages, base, contacts.isEmpty() ? "" : "(" + String.join(", ", contacts) + ")");
        return facts.containsKey("module.member") ? text + " " + message(messages, base + ".member") : text;
    }

    // ---- 처리방침 ----

    /** 국외 이전 표의 행이 아닌 답: 고르지 않았으면 그 자리, "아니요"면 적을 것이 없다. */
    public static List<String> paragraphs(Input in) {
        Part part = partOf(in);
        return in.string(part.choice()) == null ? List.of(in.missing(part.choice())) : List.of();
    }

    /** 국외 이전 표의 행들(법 제28조의8 ②의 사항과 ①의 근거). "아니요"면 그 행을 지운다. 서버의 국가는 표와 따로 한 문단으로도 적는다. */
    public static @Nullable Fill fill(Input in) {
        Part part = partOf(in);
        String choice = in.string(part.choice());
        if (in.key()
                .equals(HOSTING_COUNTRIES)) {
            return ROWS.equals(choice)
                    ? Fill.paragraphs(List.of(in.text(HOSTING_COUNTRIES + ".text", String.join(", ", in.rows(ROWS)
                            .stream()
                            .map(row -> country(in, part, row))
                            .distinct()
                            .toList()))))
                    : Fill.dropParagraph();
        }
        if (choice == null) {
            return null;
        }
        if (NONE.equals(choice)) {
            return Fill.dropRow();
        }
        List<Map<String, String>> rows = in.rows(part.rows());
        if (rows.isEmpty()) {
            return Fill.rows(List.of(List.of(in.missing(part.rows()), "", "", "", "", "")));
        }
        return Fill.rows(rows.stream()
                .map(row -> row(in, part, row))
                .toList());
    }

    private static List<String> row(Input in, Part part, Map<String, String> row) {
        boolean other = part.purpose() == Purpose.OTHER;
        return List.of(
                in.text(PRIVACY + "overseas.ai.recipient-value", cell(in, part, row, RECIPIENT),
                        cell(in, part, row, CONTACT)),
                in.text(PRIVACY + "overseas.ai.where-value", country(in, part, row), written(in, part, row, WHEN_HOW)),
                other ? scope(in, part, row) : written(in, part, row, ITEMS),
                in.text(PRIVACY + "overseas.recipient.purpose",
                        other ? cell(in, part, row, PURPOSE) : written(in, part, row, PURPOSE),
                        cell(in, part, row, RETENTION)),
                basis(in, part, row), written(in, part, row, REFUSAL));
    }

    private static String cell(Input in, Part part, Map<String, String> row, String column) {
        String value = filled(row, column);
        return value == null ? in.missing(part.rows()) : value;
    }

    /** 적은 글, 비었으면 자동 문장. */
    private static String written(Input in, Part part, Map<String, String> row, String column) {
        String value = filled(row, column);
        return value == null ? auto(part.purpose(), column, in.facts(), in.messages()) : value;
    }

    private static String country(Input in, Part part, Map<String, String> row) {
        String country = filled(row, COUNTRY);
        if (country == null) {
            return in.missing(part.rows());
        }
        return OTHER.equals(country)
                ? cell(in, part, row, COUNTRY_TEXT)
                : message(in.messages(), FORM_TEXT + "country." + country);
    }

    private static String scope(Input in, Part part, Map<String, String> row) {
        String scope = filled(row, SCOPE);
        if (scope == null) {
            return in.missing(part.rows());
        }
        return Scope.OTHER.id()
                .equals(scope) ? cell(in, part, row, ITEMS) : in.text(PRIVACY + "overseas.scope." + scope);
    }

    /**
     * 근거. 서버·백업·접속 중계·이메일은 계약의 이행을 위한 처리위탁·보관(제28조의8 ① 3호)이고, 별도 동의를 받는 양식으로 받은 정보만 1호다. 사이트를 이용하지 않은 사람과는 계약도 동의도 없으므로
     * 그 사람의 정보에는 이 근거를 적용하지 않는다고 덧붙인다. 그 밖의 이전은 관리자가 고른 근거를 적는다.
     */
    private static String basis(Input in, Part part, Map<String, String> row) {
        String basis = part.purpose() == Purpose.OTHER ? filled(row, BASIS) : "contract";
        if (basis == null) {
            return in.missing(part.rows());
        }
        String text = in.text("answer.overseas-other.basis." + basis);
        boolean consentForm = !basis.equals("consent") && PolicyTemplates.personalDataForms(in.facts())
                .stream()
                .anyMatch(form -> consentForm(form, in.facts()) && reaches(part.purpose(), scopeOf(row), replyable(
                        form, in.facts())));
        List<String> parts = new ArrayList<>(List.of(text));
        if (consentForm) {
            parts.add(in.text(PRIVACY + "overseas.basis.consent-forms"));
        }
        String others = othersReach(part.purpose(), scopeOf(row), basis);
        if (others != null) {
            boolean all = "all".equals(others);
            List<String> people = new ArrayList<>();
            PolicyTemplates.otherPeople(in.facts(), all)
                    .forEach(person -> people.add(message(in.messages(), PolicyTemplates.OTHER_PEOPLE + person
                            + ".name")));
            PolicyTemplates.otherPeopleFeatures(in.facts(), all)
                    .forEach(name -> people.add(message(in.messages(), PolicyTemplates.OTHER_PEOPLE + "feature.name",
                            name)));
            if (!people.isEmpty()) {
                parts.add(in.text(PRIVACY + "overseas.basis.others", String.join(", ", people)));
            }
        }
        return String.join(". ", parts);
    }

    // ---- 아동용 안내 ----

    /** 처리방침의 국외 이전 답이 모두 있는지. */
    static boolean answered(Map<String, PolicyAnswer> answers) {
        return PARTS.stream()
                .allMatch(part -> value(answers, part.question(), part.choice()) != null);
    }

    /** 다른 나라로 가는 어린이의 정보를 쉬운 말로 적은 줄들. 접속기록은 관리자의 기록이라 적지 않고, 그 밖의 이전은 관리자가 쉬운 말로 고친 줄을 쓴다. */
    static List<String> childItems(Input in) {
        List<String> items = new ArrayList<>();
        for (Part part : PARTS) {
            if (part.purpose() == Purpose.RECORDS || part.purpose() == Purpose.OTHER) {
                continue;
            }
            for (Map<String, String> row : rowsOf(in.answers(), part)) {
                items.add(in.text(CHILD + "s.overseas-" + part.purpose()
                        .id(), cell(in, part, row, RECIPIENT), country(in, part, row)));
            }
        }
        return items;
    }

    /** 그 밖의 국외 이전의 답을 아동용 안내에서 쉬운 말로 고칠 처음 값으로 바꾼다: 나라와 보내는 정보를 글로 푼다. */
    static PolicyAnswer childAnswer(PolicyAnswer answer, MessageSource messages) {
        List<Map<String, String>> rows = new ArrayList<>();
        for (Map<String, String> row : rowsOf(Map.of(OTHERS, answer), part(OTHERS, ROWS))) {
            String country = Objects.requireNonNullElse(filled(row, COUNTRY), "");
            String scope = Objects.requireNonNullElse(filled(row, SCOPE), "");
            rows.add(Map.of(COUNTRY, OTHER.equals(country)
                    ? Objects.requireNonNullElse(filled(row, COUNTRY_TEXT), "")
                    : message(messages, FORM_TEXT + "country." + country), RECIPIENT,
                    Objects.requireNonNullElse(filled(row, RECIPIENT), ""), ITEMS, Scope.OTHER.id()
                            .equals(scope)
                                    ? Objects.requireNonNullElse(filled(row, ITEMS), "")
                                    : message(messages, TEMPLATE + PRIVACY + "overseas.scope." + scope)));
        }
        return new PolicyAnswer(Map.of(ROWS, rows), null);
    }

    // ---- 이전이 닿는 곳 ----

    /** 그 질문의 이전이 닿는 공개 폼이 있는지(이메일은 답변하는 폼만). 국외 이전 질문이 아니면 거짓이다. */
    static boolean reachesForm(String question, Map<String, String> facts) {
        return QUESTIONS.contains(question) && PolicyTemplates.personalDataForms(facts)
                .stream()
                .anyMatch(form -> !MAIL.equals(question) || replyable(form, facts));
    }

    /** 템플릿이 "정보별 이전 근거"를 적을 때 보는 답: 이전이 회원 정보, 모든 양식, 답변하는 양식, 비회원 댓글과 신고·요청, 방문자의 접속 정보에 닿는지. */
    public static Map<String, String> reach(Map<String, PolicyAnswer> answers) {
        Map<String, String> reach = new LinkedHashMap<>();
        for (Part part : PARTS) {
            for (Map<String, String> row : rowsOf(answers, part)) {
                Scope scope = scopeOf(row);
                if (reaches(part.purpose(), scope, false)) {
                    reach.put(PolicyTemplates.ANSWER_OVERSEAS_FORMS, "all");
                } else if (reaches(part.purpose(), scope, true)) {
                    reach.putIfAbsent(PolicyTemplates.ANSWER_OVERSEAS_FORMS, "replyable");
                }
                String others = othersReach(part.purpose(), scope, filled(row, BASIS));
                if ("all".equals(others)) {
                    reach.put(PolicyTemplates.ANSWER_OVERSEAS_OTHERS, others);
                } else if (others != null) {
                    reach.putIfAbsent(PolicyTemplates.ANSWER_OVERSEAS_OTHERS, others);
                }
                contractReach(reach, part.purpose(), scope, filled(row, BASIS));
            }
        }
        return reach;
    }

    /**
     * 처리위탁·보관(제28조의8 ① 3호)의 이전이 회원 정보, 비회원 댓글과 신고·요청, 방문자의 접속 정보에 닿는지. 이메일은 보내는 이메일에 든 것만 이전하고, 접속기록에는 관리자의 기록만 있다. 그
     * 밖의 이전은 관리자가 그 근거를 고른 것만 센다: 다른 근거의 이전을 계약의 이행이라고 적지 않고, 그런 이전이 있다고만 알린다.
     */
    private static void contractReach(Map<String, String> reach, Purpose purpose, @Nullable Scope scope,
            @Nullable String basis) {
        switch (purpose) {
            case RECORDS -> {
            }
            case MAIL -> {
                reach.put(PolicyTemplates.ANSWER_OVERSEAS_MEMBERS, "true");
                reach.putIfAbsent(PolicyTemplates.ANSWER_OVERSEAS_POSTS, "email");
            }
            case OTHER -> {
                if (!"contract".equals(basis)) {
                    if (basis != null) {
                        reach.put(PolicyTemplates.ANSWER_OVERSEAS_OTHER_BASIS, "true");
                    }
                    return;
                }
                if (scope == Scope.ALL || scope == Scope.MEMBERS) {
                    reach.put(PolicyTemplates.ANSWER_OVERSEAS_MEMBERS, "true");
                }
                if (scope == Scope.ALL) {
                    reach.put(PolicyTemplates.ANSWER_OVERSEAS_POSTS, "all");
                }
                if (scope == Scope.ALL || scope == Scope.VISITORS) {
                    reach.put(PolicyTemplates.ANSWER_OVERSEAS_VISITORS, "true");
                }
            }
            case BACKUP, HOSTING, RELAY -> {
                reach.put(PolicyTemplates.ANSWER_OVERSEAS_MEMBERS, "true");
                reach.put(PolicyTemplates.ANSWER_OVERSEAS_POSTS, "all");
                reach.put(PolicyTemplates.ANSWER_OVERSEAS_VISITORS, "true");
            }
        }
    }

    /**
     * 계약이나 동의를 근거로 적은 이전이 사이트를 이용하지 않은 사람의 정보(기관이 보낸 서류, 상품을 받는 사람, 초대받은 사람)에 닿는 범위. 이메일은 초대처럼 그 사람에게 보내는 것만 이전한다. 그 밖의
     * 이전은 모든 개인정보를 보낼 때만 닿고, 관리자가 계약도 동의도 아닌 근거(법률, 인증, 동등성 인정)를 골랐으면 그 근거를 그대로 둔다. 닿지 않으면 {@code null}이다.
     */
    private static @Nullable String othersReach(Purpose purpose, @Nullable Scope scope, @Nullable String basis) {
        return switch (purpose) {
            case BACKUP, HOSTING, RELAY -> "all";
            case MAIL -> "email";
            case RECORDS -> null;
            case OTHER -> scope == Scope.ALL && ("contract".equals(basis) || "consent".equals(basis)) ? "all" : null;
        };
    }

    private static boolean reaches(Purpose purpose, @Nullable Scope scope, boolean replyable) {
        return new OverseasTransfer(purpose, scope, "", "", "", null, "", null, null, null, null, null)
                .appliesTo(replyable);
    }

    private static boolean consentForm(String form, Map<String, String> facts) {
        return "consent".equals(facts.get("form." + form + ".transfer-basis"));
    }

    private static boolean replyable(String form, Map<String, String> facts) {
        return "true".equals(facts.get("form." + form + ".replyable"));
    }

    // ---- 버전에 고정하는 목록 ----

    /**
     * 답으로 만든 국외 이전 목록. 필수 칸을 모두 적은 답에만 쓴다.
     *
     * @param english
     *            영어 글도 담을지
     */
    public static List<OverseasTransfer> transfers(Map<String, PolicyAnswer> answers, boolean english) {
        List<OverseasTransfer> transfers = new ArrayList<>();
        for (Part part : PARTS) {
            for (Map<String, String> row : rowsOf(answers, part)) {
                transfers.add(new OverseasTransfer(part.purpose(), scopeOf(row), required(row, RECIPIENT),
                        required(row, CONTACT), required(row, COUNTRY), filled(row, COUNTRY_TEXT),
                        required(row, RETENTION), filled(row, ITEMS), filled(row, PURPOSE), filled(row, WHEN_HOW),
                        filled(row, REFUSAL), english ? english(row) : null));
            }
        }
        return List.copyOf(transfers);
    }

    private static @Nullable English english(Map<String, String> row) {
        English english = new English(filled(row, COUNTRY_TEXT + EN), filled(row, RETENTION + EN), filled(row, PURPOSE
                + EN), filled(row, WHEN_HOW + EN), filled(row, REFUSAL + EN));
        return english.equals(new English(null, null, null, null, null)) ? null : english;
    }

    /** 버전의 시행 기록에 적는 모양. */
    public static List<Map<String, @Nullable Object>> toJson(List<OverseasTransfer> transfers) {
        List<Map<String, @Nullable Object>> list = new ArrayList<>();
        for (OverseasTransfer transfer : transfers) {
            Map<String, @Nullable Object> item = new LinkedHashMap<>();
            Scope scope = transfer.scope();
            English english = transfer.english();
            item.put(PURPOSE, transfer.purpose()
                    .id());
            item.put(SCOPE, scope == null ? null : scope.id());
            item.put(RECIPIENT, transfer.recipient());
            item.put(CONTACT, transfer.contact());
            item.put(COUNTRY, transfer.country());
            item.put("countryText", transfer.countryText());
            item.put(RETENTION, transfer.retention());
            item.put(ITEMS, transfer.items());
            item.put("purposeText", transfer.purposeText());
            item.put("whenHow", transfer.whenHow());
            item.put(REFUSAL, transfer.refusal());
            if (english != null) {
                Map<String, @Nullable Object> texts = new LinkedHashMap<>();
                texts.put("countryText", english.countryText());
                texts.put(RETENTION, english.retention());
                texts.put("purposeText", english.purposeText());
                texts.put("whenHow", english.whenHow());
                texts.put(REFUSAL, english.refusal());
                item.put("en", texts);
            }
            list.add(item);
        }
        return list;
    }

    /** {@link #toJson}으로 적은 목록을 읽는다. */
    public static List<OverseasTransfer> fromJson(List<?> json) {
        List<OverseasTransfer> transfers = new ArrayList<>();
        for (Object element : json) {
            if (!(element instanceof Map<?, ?> item)) {
                throw new IllegalArgumentException("국외 이전 목록의 항목은 JSON 객체여야 합니다");
            }
            String scope = string(item, SCOPE);
            transfers.add(new OverseasTransfer(Purpose.valueOf(stored(item, PURPOSE).toUpperCase(Locale.ROOT)),
                    scope == null ? null : Scope.valueOf(scope.toUpperCase(Locale.ROOT)), stored(item, RECIPIENT),
                    stored(item, CONTACT), stored(item, COUNTRY), string(item, "countryText"),
                    stored(item, RETENTION), string(item, ITEMS), string(item, "purposeText"), string(item,
                            "whenHow"),
                    string(item, REFUSAL), item.get("en") instanceof Map<?, ?> english
                            ? new English(string(english, "countryText"), string(english, RETENTION), string(english,
                                    "purposeText"), string(english, "whenHow"), string(english, REFUSAL))
                            : null));
        }
        return List.copyOf(transfers);
    }

    /** 서버와 데이터베이스가 있는 해외 국가의 이름들. 직접 적은 칸은 쉼표로 나눈다. 국내에 있으면 빈 목록, 답하지 않았으면 {@code null}이다. */
    static @Nullable List<String> hostingCountries(Map<String, PolicyAnswer> answers, MessageSource messages) {
        if (value(answers, HOSTING, CHOICE) == null) {
            return null;
        }
        return rowsOf(answers, part(HOSTING, ROWS)).stream()
                .flatMap(row -> {
                    String country = Objects.requireNonNullElse(filled(row, COUNTRY), "");
                    return OTHER.equals(country)
                            ? Stream.of(Objects.requireNonNullElse(filled(row, COUNTRY_TEXT), "")
                                    .split(","))
                            : Stream.of(country.isEmpty() ? "" : message(messages, FORM_TEXT + "country." + country));
                })
                .map(String::strip)
                .filter(name -> !name.isEmpty())
                .distinct()
                .toList();
    }

    // ---- 관리자에게 보이는 글 ----

    /** 시행 화면에 보일 목록과, 그 목록으로 안내할 폼. */
    public static PolicyOverseasView view(@Nullable List<OverseasTransfer> transfers, Map<String, String> facts,
            MessageSource messages) {
        if (transfers == null) {
            return new PolicyOverseasView(false, List.of(), List.of());
        }
        Locale locale = KaslLocales.ADMIN_LOCALE;
        List<PolicyOverseasForm> forms = PolicyTemplates.personalDataForms(facts)
                .stream()
                .filter(form -> transfers.stream()
                        .anyMatch(transfer -> transfer.appliesTo(replyable(form, facts))))
                .map(form -> {
                    String labelKey = facts.get("form." + form + ".label-key");
                    String name = labelKey == null ? null : messages.getMessage(labelKey, null, null, locale);
                    return new PolicyOverseasForm(name == null ? form : name, consentForm(form, facts));
                })
                .toList();
        return new PolicyOverseasView(true, transfers.stream()
                .map(transfer -> new PolicyOverseasTransfer(transfer.purpose()
                        .id(), transfer.recipient(), transfer.contact(), transfer.country(messages, locale),
                        transfer.whenHow(messages, locale), transfer.purpose(messages, locale), transfer.retention(
                                locale)))
                .toList(), forms);
    }

    /** 답을 관리자가 읽는 글로 정리한 것. 답이 바뀌면 이 글도 바뀐다. */
    public static String summary(Map<String, PolicyAnswer> answers, boolean english, MessageSource messages) {
        List<String> parts = new ArrayList<>();
        boolean any = false;
        for (Part part : PARTS) {
            String choice = value(answers, part.question(), part.choice());
            any |= choice != null;
            String text = choice == null
                    ? message(messages, SUMMARY + "unanswered")
                    : NONE.equals(choice)
                            ? message(messages, SUMMARY + "none")
                            : String.join(" / ", rowsOf(answers,
                                    part).stream()
                                    .map(row -> summary(row, messages))
                                    .toList());
            parts.add(message(messages, SUMMARY + part.purpose()
                    .id(), text));
        }
        if (!any) {
            return message(messages, SUMMARY + "unanswered");
        }
        if (english) {
            parts.add(message(messages, SUMMARY + "english"));
        }
        return String.join(" · ", parts);
    }

    /** 행 하나의 글: 적은 칸을 차례대로 잇는다. */
    private static String summary(Map<String, String> row, MessageSource messages) {
        List<String> cells = new ArrayList<>();
        for (String column : List.of(RECIPIENT, CONTACT, SCOPE, ITEMS, PURPOSE, PURPOSE + EN, COUNTRY, COUNTRY_TEXT,
                COUNTRY_TEXT + EN, RETENTION, RETENTION + EN, BASIS, WHEN_HOW, WHEN_HOW + EN, REFUSAL, REFUSAL
                        + EN)) {
            String value = filled(row, column);
            if (value == null) {
                continue;
            }
            cells.add(switch (column) {
                case COUNTRY -> OTHER.equals(value) ? "" : message(messages, FORM_TEXT + "country." + value);
                case SCOPE -> OTHER.equals(value)
                        ? ""
                        : message(messages, TEMPLATE + PRIVACY + "overseas.scope." + value);
                case BASIS -> message(messages, TEMPLATE + "answer.overseas-other.basis." + value);
                default -> value;
            });
        }
        return String.join(", ", cells.stream()
                .filter(cell -> !cell.isEmpty())
                .toList());
    }

    // ---- 답 읽기 ----

    private static Part part(String question, String rowsField) {
        return PARTS.stream()
                .filter(part -> part.question()
                        .equals(question)
                        && part.rows()
                                .equals(rowsField))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("국외 이전의 목록이 아닙니다: " + question + "." + rowsField));
    }

    /** 채울 자리의 용도. 자리를 모르면 그 질문의 첫 용도다. */
    private static Part partOf(Input in) {
        String records = PRIVACY + "overseas." + Purpose.RECORDS.id();
        return part(in.question(), in.key()
                .equals(records) ? RECORD_ROWS : ROWS);
    }

    private static @Nullable String value(Map<String, PolicyAnswer> answers, String question, String field) {
        PolicyAnswer answer = answers.get(question);
        return answer != null && answer.fields()
                .get(field) instanceof String value ? value : null;
    }

    /** 이전이 있다고 답한 용도의 행들. */
    private static List<Map<String, String>> rowsOf(Map<String, PolicyAnswer> answers, Part part) {
        List<Map<String, String>> rows = new ArrayList<>();
        PolicyAnswer answer = answers.get(part.question());
        if (answer != null && ROWS.equals(answer.fields()
                .get(part.choice()))
                && answer.fields()
                        .get(part.rows()) instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> cells) {
                    Map<String, String> row = new LinkedHashMap<>();
                    cells.forEach((name, value) -> row.put(String.valueOf(name), String.valueOf(value)));
                    rows.add(row);
                }
            }
        }
        return rows;
    }

    private static @Nullable Scope scopeOf(Map<String, String> row) {
        String scope = filled(row, SCOPE);
        return scope == null ? null : Scope.valueOf(scope.toUpperCase(Locale.ROOT));
    }

    private static @Nullable String filled(Map<String, String> row, String column) {
        String value = row.get(column);
        return value == null || value.isBlank() ? null : value;
    }

    private static String required(Map<String, String> row, String column) {
        return Objects.requireNonNull(filled(row, column), () -> "국외 이전의 필수 칸이 비었습니다: " + column);
    }

    private static @Nullable String string(Map<?, ?> item, String name) {
        return item.get(name) instanceof String value ? value : null;
    }

    private static String stored(Map<?, ?> item, String name) {
        return Objects.requireNonNull(string(item, name), () -> "시행 기록의 국외 이전에 값이 없습니다: " + name);
    }

    private static String message(MessageSource messages, String key, Object... arguments) {
        return messages.getMessage(key, arguments, KaslLocales.ADMIN_LOCALE);
    }
}

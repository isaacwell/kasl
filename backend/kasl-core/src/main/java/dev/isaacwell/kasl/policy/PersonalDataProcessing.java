package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.retention.RetentionSchedule;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 사이트 기능 하나가 개인정보를 처리하는 내용의 선언. 빈으로 등록하면 개인정보 처리방침의 처리 목적·항목 표, 아동용 개인정보 안내, 국외 이전 근거에 자동으로 들어간다. 그 내용은 기능을 만든 개발자만 알고
 * 관리자는 알 수 없으므로 관리자에게 묻지 않는다: <b>이 선언이 곧 처리방침의 내용</b>이다.
 *
 * <p>
 * 공개 폼({@code PublicForm}), 회원 가입에서 더 받는 항목({@code MemberExtension})·선택 동의({@code MemberConsentItem}), 거래 기록
 * ({@code TradeRecordSource})은 자기 정의에서 들어가므로 선언하지 않는다. 기능이 자기 테이블에 개인정보나 글을 저장하면 선언한다. 사이트가
 * {@code RetentionTables.heldBy(…)}로 선언한 테이블과 등록한 {@link DataSubjectKind}마다 그것을 가리키는 선언이 없으면 앱이 시작하지 않는다.
 *
 * <p>
 * 글은 사이트의 문구 사전에 한국어로 둔다(처리방침은 한국어다). 빠진 문구가 있으면 앱이 시작하지 않고 없는 키를 알린다.
 * <ul>
 * <li>{@code <접두어>.name}: 기능의 이름. {@code <접두어>.purpose}: 처리 목적. {@code <접두어>.items}: 처리하는 항목 전부.
 * {@code <접두어>.retention}: 언제 지우는지. 기한 삭제 선언을 연결하면({@link #withRetention}) {@code {0}}에 기간이 들어간다
 * <li>{@code <접두어>.law}: 근거 법령과 조문({@link ProcessingBasis#LEGAL_OBLIGATION}일 때)
 * <li>{@code <접두어>.nickname.audience}·{@code <접두어>.nickname.shown}: 닉네임을 볼 수 있는 사람, 함께 보이는
 * 정보({@link MemberNickname#SHOWN_TO_OTHERS}일 때)
 * <li>{@code <접두어>.child.purpose}·{@code .child.items}·{@code .child.retention}: 어린이가 읽는 쉬운 말(만 14세 미만의 가입을 받는 사이트)
 * </ul>
 *
 * <pre>
 * &#64;Bean
 * PersonalDataProcessing counselProcessing(&#64;Qualifier("counselDataSubjectKind") DataSubjectKind counsel) {
 *     return PersonalDataProcessing
 *             .of("counsel", ProcessingBasis.CONSENT, ProcessingSubjects.SITE_USERS, MemberNickname.NOT_SHOWN,
 *                     "site.counsel.policy")
 *             .withTables("site.counsel", "site.counsel_reply")
 *             .withSubjects(counsel);
 * }
 * </pre>
 */
public final class PersonalDataProcessing {

    private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    /** 스키마를 붙인 테이블 이름. */
    private static final Pattern TABLE = Pattern.compile("[a-z_][a-z0-9_]{0,62}\\.[a-z_][a-z0-9_]{0,62}");

    private static final Pattern PREFIX = Pattern.compile("[A-Za-z0-9_-]+(?:\\.[A-Za-z0-9_-]+)+");

    private final String key;

    private final ProcessingBasis basis;

    private final ProcessingSubjects subjects;

    private final MemberNickname nickname;

    private final String messagePrefix;

    private final List<String> tables;

    private final List<String> subjectTypes;

    private final boolean emails;

    private final List<RetentionSchedule> schedules;

    private PersonalDataProcessing(String key, ProcessingBasis basis, ProcessingSubjects subjects,
            MemberNickname nickname, String messagePrefix, List<String> tables, List<String> subjectTypes,
            boolean emails, List<RetentionSchedule> schedules) {
        this.key = key;
        this.basis = basis;
        this.subjects = subjects;
        this.nickname = nickname;
        this.messagePrefix = messagePrefix;
        this.tables = List.copyOf(tables);
        this.subjectTypes = List.copyOf(subjectTypes);
        this.emails = emails;
        this.schedules = List.copyOf(schedules);
    }

    /**
     * 선언을 만든다. 돌려받은 것에 {@link #withTables}·{@link #withSubjects}로 자료를 이어 빈으로 등록한다.
     *
     * @param key
     *            처리의 이름. 소문자로 시작하고 소문자, 숫자, 붙임표만 쓴다(50자까지). 보통 기능의 이름이다
     * @param basis
     *            수집·이용의 법적 근거
     * @param subjects
     *            어떤 사람의 정보인지
     * @param nickname
     *            회원의 닉네임을 다른 사람에게 보이는지
     * @param messagePrefix
     *            문구 키의 접두어(예: {@code site.counsel.policy})
     */
    public static PersonalDataProcessing of(String key, ProcessingBasis basis, ProcessingSubjects subjects,
            MemberNickname nickname, String messagePrefix) {
        if (!KEY.matcher(key)
                .matches()) {
            throw new IllegalArgumentException(
                    "개인정보 처리 선언의 이름은 소문자로 시작하고 소문자, 숫자, 붙임표만 50자까지 사용할 수 있습니다(예: counsel): " + key);
        }
        if (!PREFIX.matcher(messagePrefix)
                .matches()) {
            throw new IllegalArgumentException(
                    "개인정보 처리 선언의 문구 접두어는 점으로 나눈 이름이고 점으로 끝나지 않아야 합니다(예: site.counsel.policy): " + messagePrefix);
        }
        return new PersonalDataProcessing(key, basis, subjects, nickname, messagePrefix, List.of(), List.of(), false,
                List.of());
    }

    /**
     * 이 처리의 개인정보나 글을 담은 테이블을 더한다.
     *
     * @param table
     *            스키마를 붙인 테이블 이름(예: {@code site.counsel})
     * @param more
     *            다른 테이블(딸린 표)
     */
    public PersonalDataProcessing withTables(String table, String... more) {
        List<String> all = new ArrayList<>(tables);
        all.add(table);
        all.addAll(List.of(more));
        for (String name : all) {
            if (!TABLE.matcher(name)
                    .matches()) {
                throw new IllegalArgumentException("테이블은 스키마를 붙여 소문자로 지정하세요(예: site.counsel): " + name);
            }
        }
        return new PersonalDataProcessing(key, basis, subjects, nickname, messagePrefix, all, subjectTypes, emails,
                schedules);
    }

    /**
     * 이 처리의 사람들을 등록한 정보주체의 종류를 더한다.
     *
     * @param kind
     *            빈으로 등록한 종류(그 빈을 받아 넘긴다)
     * @param more
     *            다른 종류
     */
    public PersonalDataProcessing withSubjects(DataSubjectKind kind, DataSubjectKind... more) {
        List<String> all = new ArrayList<>(subjectTypes);
        all.add(kind.type());
        for (DataSubjectKind other : more) {
            all.add(other.type());
        }
        return new PersonalDataProcessing(key, basis, subjects, nickname, messagePrefix, tables, all, emails,
                schedules);
    }

    /**
     * 이 기능이 정보주체에게 이메일을 보낸다(답변, 결과 안내). 이메일만 해외 업체를 통해 보내는 사이트의 처리방침에도 이 기능의 국외 이전 근거가 들어간다.
     */
    public PersonalDataProcessing withEmails() {
        return new PersonalDataProcessing(key, basis, subjects, nickname, messagePrefix, tables, subjectTypes, true,
                schedules);
    }

    /**
     * 이 처리의 자료를 삭제하는 기한을 연결한다. 보유 기간의 문구({@code <접두어>.retention})에서 {@code {0}}, {@code {1}}…에 연결한 순서대로 지금 보관 기간("1년",
     * "90일")이 들어가고, 선언에 적은 보관 이유가 뒤에 붙는다. 삭제하는 작업과 처리방침이 같은 선언을 읽으므로 기간이 서로 달라지지 않는다. 쉬운
     * 말({@code <접두어>.child.retention})에도 같은 자리를 사용할 수 있다.
     *
     * <pre>
     * site.counsel.policy.retention=상담이 끝난 날부터 {0}
     * site.counsel.policy.retention-reason=같은 문제로 다시 상담할 때 앞선 상담을 확인하기 위해
     * </pre>
     *
     * @param schedule
     *            빈으로 등록한 기한 삭제 선언(그 빈을 받아 넘긴다)
     * @param more
     *            다른 선언
     */
    public PersonalDataProcessing withRetention(RetentionSchedule schedule, RetentionSchedule... more) {
        List<RetentionSchedule> all = new ArrayList<>(schedules);
        all.add(schedule);
        all.addAll(List.of(more));
        return new PersonalDataProcessing(key, basis, subjects, nickname, messagePrefix, tables, subjectTypes, emails,
                all);
    }

    /** 처리의 이름. */
    @ModuleApi
    public String key() {
        return key;
    }

    /** 수집·이용의 법적 근거. */
    @ModuleApi
    public ProcessingBasis basis() {
        return basis;
    }

    /** 회원의 닉네임을 다른 사람에게 보이는지. */
    @ModuleApi
    public MemberNickname nickname() {
        return nickname;
    }

    /** 문구 키의 접두어. */
    @ModuleApi
    public String messagePrefix() {
        return messagePrefix;
    }

    /** 개인정보나 글을 담은 테이블. */
    @ModuleApi
    public List<String> tables() {
        return tables;
    }

    /** 정보주체의 종류의 이름. */
    @ModuleApi
    public List<String> subjectTypes() {
        return subjectTypes;
    }

    /** 어떤 사람의 정보인지. */
    @ModuleApi
    public ProcessingSubjects subjects() {
        return subjects;
    }

    /** 연결한 기한 삭제 선언(연결한 순서). */
    @ModuleApi
    public List<RetentionSchedule> schedules() {
        return schedules;
    }

    /** 정보주체에게 이메일을 보내는지. */
    @ModuleApi
    public boolean emails() {
        return emails;
    }

    @Override
    public String toString() {
        return "PersonalDataProcessing[" + key + "]";
    }
}

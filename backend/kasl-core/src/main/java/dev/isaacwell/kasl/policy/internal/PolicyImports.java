package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.privacy.ProvisionRecipients;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 초안에 적는 다른 설정의 값(접근통제 설정, 근무 시간, 운영 주체의 법적 성격). 이미 사이트에 있는 값은 묻지 않고 "이미 정한 항목"에 보인다: 답으로 다르게 적을 수 있으면 문서가 실제 동작과 어긋난다.
 *
 * <p>
 * 값은 사실({@link PolicyFact})에서 읽는다: 원래 설정이 바뀌면 시행 중인 문서에 "갱신 필요"도 함께 뜬다.
 */
public final class PolicyImports {

    /**
     * 사실: 정보보호 최고책임자의 지정·신고(설정 파일 {@code kasl.legal.ciso}의 값, {@code CisoDesignation}의 소문자). 제공자가 아니라는 답이 다른 답과 어긋나
     * 정보통신서비스 제공자로 다루면 {@link #PROVIDER}다.
     */
    public static final String FACT_CISO = "legal.ciso";

    /** 사실: "관리자 접속은 국내 IP만" 설정({@code true}·{@code false}). */
    public static final String FACT_ADMIN_DOMESTIC_ONLY = "access.admin-domestic-only";

    /** 사실: 관리자 화면에 적용 중인 전용 허용 IP 규칙이 있는지({@code true}·{@code false}). */
    public static final String FACT_ADMIN_ALLOW_ONLY = "access.admin-allow-only";

    /**
     * 사실: 지금 적용 중인 근무 시간. 판정하지 않으면 {@code off}, 아니면 {@code <요일>=HH:mm-HH:mm}을 쉼표로 잇고(쉬는 요일은 빠진다) 끝에
     * {@code ;holidays-off} 또는 {@code ;holidays-on}.
     */
    public static final String FACT_WORK_HOURS = "review.work-hours";

    /** 사실: 개인정보취급자의 정기 교육 주기({@code YEARLY}·{@code HALF_YEARLY}). */
    public static final String FACT_TRAINING_INTERVAL = "review.training-interval";

    /** 사실: 새 관리자의 첫 교육 시기({@code BEFORE_ACCESS}·{@code WITHIN_7_DAYS}·{@code WITHIN_30_DAYS}). */
    public static final String FACT_TRAINING_START = "review.training-start";

    /** 사실: 교육 방법({@code ONLINE}·{@code HANDOUT}·{@code IN_PERSON}·{@code EXTERNAL}). 여럿이면 정한 차례로 쉼표로 잇는다. */
    public static final String FACT_TRAINING_METHODS = "review.training-methods";

    /**
     * 내부 관리계획에만 적히는 사실. 바뀌어도 처리방침·아동용 안내에는 "갱신 필요"를 띄우지 않는다(정보보호 최고책임자 답은 처리방침의 내용을 바꾸지 않는다).
     */
    private static final Set<String> PLAN_ONLY_FACTS = Set.of(FACT_CISO, FACT_ADMIN_DOMESTIC_ONLY,
            FACT_ADMIN_ALLOW_ONLY, FACT_WORK_HOURS, FACT_TRAINING_INTERVAL, FACT_TRAINING_START,
            FACT_TRAINING_METHODS);

    /** 14호 침해사고 신고 대상인지: 정보통신서비스 제공자, 제공자가 아님. */
    public static final String PROVIDER = "provider";

    public static final String NOT_PROVIDER = "not-provider";

    private static final String OFF = "off";

    private static final String HOLIDAYS_OFF = "holidays-off";

    private static final String ANSWER = "kasl.policy.template.answer.";

    private PolicyImports() {
    }

    /** 내부 관리계획에 적지 않는 사실: 담당부서, 열람 청구 접수 부서. 처리방침에 적는다. */
    private static final Set<String> NOT_IN_PLAN = Set.of(PolicyContacts.FACT_OFFICER_DEPARTMENT,
            PolicyContacts.FACT_ACCESS_REQUEST);

    /** 아동용 안내에 적지 않는 사실: 보호책임자의 성명과 담당부서. 물어볼 곳으로 연락처만 적는다. */
    private static final Set<String> NOT_IN_CHILD_NOTICE = Set.of(PolicyContacts.FACT_OFFICER,
            PolicyContacts.FACT_OFFICER_DEPARTMENT);

    /** 이 사실이 그 종류의 문서에 적히는지(아니면 바뀌어도 그 문서에 "갱신 필요"를 띄우지 않는다). */
    public static boolean concerns(String fact, PolicyKind kind) {
        if (PolicyOverseasFacts.FACT_ANSWERS.equals(fact)) {
            // 국외 이전을 적는 두 문서에만 쓴다
            return kind == PolicyKind.PRIVACY_POLICY || kind == PolicyKind.CHILD_PRIVACY;
        }
        if (kind == PolicyKind.TERMS) {
            return PolicyTemplates.TERMS_FACTS.contains(fact);
        }
        if (PolicyTemplates.TERMS_ONLY_FACTS.contains(fact)) {
            return false;
        }
        if (kind == PolicyKind.INTERNAL_PLAN) {
            // 제3자 제공은 처리방침과 아동용 안내에 적는다
            return !NOT_IN_PLAN.contains(fact) && !fact.startsWith(ProvisionRecipients.FACT_PREFIX);
        }
        return !PLAN_ONLY_FACTS.contains(fact)
                && !(kind == PolicyKind.CHILD_PRIVACY && NOT_IN_CHILD_NOTICE.contains(fact));
    }

    /** "관리자 접속은 국내 IP만" 설정을 켰는지. 사실이 없으면 {@code null}. */
    static @Nullable Boolean domesticOnly(Map<String, String> facts) {
        return flag(facts.get(FACT_ADMIN_DOMESTIC_ONLY));
    }

    /** 관리자 화면에 전용 허용 IP 규칙을 쓰는지. 사실이 없으면 {@code null}. */
    static @Nullable Boolean allowOnly(Map<String, String> facts) {
        return flag(facts.get(FACT_ADMIN_ALLOW_ONLY));
    }

    /** 교육 방법의 목록. 사실이 없으면 빈 목록. */
    static List<String> trainingMethods(Map<String, String> facts) {
        String value = facts.get(FACT_TRAINING_METHODS);
        return value == null || value.isEmpty() ? List.of() : List.of(value.split(",", -1));
    }

    private static @Nullable Boolean flag(@Nullable String value) {
        return value == null ? null : Boolean.valueOf(value);
    }

    /**
     * 14호 침해사고 신고 대상인지: 정보통신서비스 제공자가 아니라고 답했으면 {@code not-provider}, 아니면 {@code provider}. 사실이 없으면 {@code null}.
     */
    public static @Nullable String intrusion(Map<String, String> facts) {
        String ciso = facts.get(FACT_CISO);
        if (ciso == null) {
            return null;
        }
        return NOT_PROVIDER.equals(ciso) ? NOT_PROVIDER : PROVIDER;
    }

    /**
     * 근무 시간의 글: 같은 시간인 이어진 요일을 묶는다(예: "월~금 09:00~18:00, 토·일은 쉬는 날, 공휴일과 자체 휴무일은 근무 시간 외").
     */
    static @Nullable String workHours(@Nullable String fact, MessageSource messages) {
        if (fact == null) {
            return null;
        }
        if (fact.equals(OFF)) {
            return text(messages, ANSWER + "work-hours.off");
        }
        String[] parts = fact.split(";", 2);
        Map<String, String> days = new LinkedHashMap<>();
        if (!parts[0].isEmpty()) {
            for (String day : parts[0].split(",", -1)) {
                String[] pair = day.split("=", 2);
                if (pair.length == 2) {
                    days.put(pair[0], pair[1]);
                }
            }
        }
        List<String> order = List.of("mon", "tue", "wed", "thu", "fri", "sat", "sun");
        List<String> pieces = new ArrayList<>();
        List<String> rest = new ArrayList<>();
        int i = 0;
        while (i < order.size()) {
            String time = days.get(order.get(i));
            if (time == null) {
                rest.add(dayName(messages, order.get(i)));
                i++;
                continue;
            }
            int end = i;
            while (end + 1 < order.size() && time.equals(days.get(order.get(end + 1)))) {
                end++;
            }
            String range = end == i
                    ? dayName(messages, order.get(i))
                    : text(messages, ANSWER + "work-hours.range", dayName(messages, order.get(i)), dayName(messages,
                            order.get(end)));
            String[] times = time.split("-", 2);
            pieces.add(text(messages, ANSWER + "work-hours.day", range, times[0], times.length > 1 ? times[1] : ""));
            i = end + 1;
        }
        if (!rest.isEmpty()) {
            pieces.add(text(messages, ANSWER + "work-hours.rest", String.join("·", rest)));
        }
        boolean holidaysOff = parts.length < 2 || parts[1].equals(HOLIDAYS_OFF);
        pieces.add(text(messages, ANSWER + (holidaysOff ? "work-hours.holidays-off" : "work-hours.holidays-on")));
        return String.join(", ", pieces);
    }

    private static String dayName(MessageSource messages, String day) {
        return text(messages, ANSWER + "work-hours.name." + day);
    }

    private static String text(MessageSource messages, String key, Object... arguments) {
        return Objects.requireNonNull(messages.getMessage(key, arguments, KaslLocales.ADMIN_LOCALE));
    }
}

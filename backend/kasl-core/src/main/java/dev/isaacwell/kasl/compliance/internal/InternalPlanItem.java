package dev.isaacwell.kasl.compliance.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import java.util.Arrays;
import java.util.Optional;

/**
 * 내부 관리계획에 넣을 사항: 개인정보의 안전성 확보조치 기준(고시 제2026-9호) 제4조 ① 1호~18호.
 *
 * <p>
 * 내부 관리계획 초안의 절({@code PolicyTemplates})과 이행 점검의 체크리스트가 이 정의를 함께 쓴다. 그래서 체크리스트의 항목 번호는 시행 중인 계획의 절 번호와 같다. 항목 이름은 계획
 * 초안의 절 제목({@link #titleKey()})을 그대로 쓴다.
 *
 * <p>
 * 고시 제4조 ①이 바뀌면 이 목록과 {@link ComplianceDefaults#INTERNAL_PLAN_ITEMS_REVISION}, 계획 초안의 절, 화면 문구를 한 변경으로 고친다. 없어진 호의 키는
 * 다시 쓰지 않는다(옛 점검 기록은 행에 적힌 이름·근거로 읽힌다).
 */
public enum InternalPlanItem {

    /** 1호: 개인정보 보호 조직의 구성·운영. */
    ORGANIZATION(1, "organization", false),

    /** 2호: 개인정보 보호책임자의 자격 요건과 지정. */
    OFFICER(2, "officer", false),

    /** 3호: 보호책임자와 개인정보취급자의 역할·책임. */
    ROLES(3, "roles", false),

    /** 4호: 개인정보취급자의 관리·감독과 교육. */
    SUPERVISION_TRAINING(4, "supervision-training", false),

    /** 5호: 접근 권한 관리 (제5조). */
    ACCESS_RIGHTS(5, "access-rights", false),

    /** 6호: 접근통제 (제6조). */
    ACCESS_CONTROL(6, "access-control", false),

    /** 7호: 개인정보의 암호화 (제7조). */
    ENCRYPTION(7, "encryption", false),

    /** 8호: 접속기록 보관·점검 (제8조). */
    ACCESS_LOGS(8, "access-logs", false),

    /** 9호: 악성프로그램 등 방지 (제9조). */
    MALWARE(9, "malware", false),

    /** 10호: 개인정보처리시스템 등의 취약점 점검. */
    VULNERABILITY(10, "vulnerability", false),

    /** 11호: 물리적 안전조치 (제10조). */
    PHYSICAL(11, "physical", false),

    /** 12호: 출력·복사 시 안전조치 (제12조). */
    OUTPUT_COPY(12, "output-copy", false),

    /** 13호: 개인정보의 파기 (제13조). */
    DESTRUCTION(13, "destruction", false),

    /** 14호: 유출사고 대응 계획. */
    BREACH_RESPONSE(14, "breach-response", false),

    /** 15호: 위험 분석·관리. */
    RISK(15, "risk", false),

    /** 16호: 처리업무를 위탁하는 경우 수탁자에 대한 관리·감독. 조문이 "위탁하는 경우"로 조건을 두어 "해당 없음"이 있다. */
    TRUSTEES(16, "trustees", true),

    /** 17호: 내부 관리계획의 수립·변경·승인. */
    PLAN_UPKEEP(17, "plan-upkeep", false),

    /** 18호: 그 밖에 개인정보 보호를 위해 필요한 사항. 운영 주체가 스스로 정하는 칸이라 "해당 없음"이 있다. */
    OTHERS(18, "others", true);

    private final int number;

    private final String key;

    private final boolean notApplicableAllowed;

    InternalPlanItem(int number, String key, boolean notApplicableAllowed) {
        this.number = number;
        this.key = key;
        this.notApplicableAllowed = notApplicableAllowed;
    }

    /** 고시 제4조 ①의 호 번호(1부터). 계획 초안의 절 번호와 같다. */
    public int number() {
        return number;
    }

    /** 고정된 이름. API와 점검 기록의 {@code item_key}에 쓴다. 없어진 호의 키는 다시 쓰지 않는다. */
    public String key() {
        return key;
    }

    /**
     * "해당 없음"을 고를 수 있는지. 조문 스스로 조건을 둔 16호(위탁하는 경우)와 18호(그 밖에)만 참이다. 운영 주체의 종류·규모는 사유가 되지 않는다({@code README.md} "KASL의
     * 핵심 가치"의 2).
     */
    public boolean notApplicableAllowed() {
        return notApplicableAllowed;
    }

    /** 항목 이름의 메시지 키: 계획 초안의 절 제목과 같은 키다. */
    public String titleKey() {
        return "kasl.policy.template.plan." + number + ".title";
    }

    /** 근거 조문의 메시지 키. 점검 기록에 그때의 글로 함께 적는다. */
    public String basisKey() {
        return "kasl.review.plan.item." + key + ".basis";
    }

    /** 키로 찾는다. */
    public static Optional<InternalPlanItem> byKey(String key) {
        return Arrays.stream(values())
                .filter(item -> item.key.equals(key))
                .findFirst();
    }
}

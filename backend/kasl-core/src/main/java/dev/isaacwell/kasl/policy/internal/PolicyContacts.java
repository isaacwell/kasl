package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.forms.PublicFormContacts;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.legal.OrganizationType;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import dev.isaacwell.kasl.settings.SettingValue;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * 처리방침·내부 관리계획·아동용 안내가 함께 쓰는 사이트의 값: 개인정보처리자의 이름, 개인정보 보호책임자, 열람 청구 접수 부서.
 *
 * <p>
 * 문서마다 따로 받지 않고 이 서비스 한 곳이 실제 값을 정한다.
 *
 * <ul>
 * <li><b>처리자 이름</b>: 처음 값은 새 사이트 생성기의 질문({@code legal_processor_name})이 쓴 설정 파일의 {@code kasl.legal.processor-name}이다. 그
 * 뒤에는 최고관리자가 사이트 설정의 "개인정보 처리방침에 적는 정보"에서 바꾼다(설정 저장소, 같은 이름의 키). 관리자가 저장한 값이 있으면 그것이 우선이다. 운영 환경에서 설정 파일에 값이 없으면 앱이
 * 시작하지 않는다(기록 보관 기간 등 법적 프로필의 값과 같다). 사이트 이름은 법적 주체의 이름과 다를 수 있어 대신 쓰지 않는다.
 * <li><b>보호책임자와 열람 청구 접수 부서</b>: 최고관리자가 같은 구역에서만 적는다. 생성기는 묻지 않는다: 사람의 이름과 연락처라 저장소의 설정 파일에 남기지 않고, 담당자가 바뀌면 개발자를 거치지
 * 않고 바로 고쳐야 한다.
 * <li><b>법정 최소와 권장</b>: 법 제30조 ① 6호가 요구하는 것은 처리자 이름, 보호책임자의 성명이나 담당부서 이름 가운데 하나, 그리고 연락처(전화번호나 이메일 가운데
 * 하나)다({@link #missingRequired()}). 이것이 비면 초안에 작성할 자리가 남고 사이트 공개 준비의 미룰 수 없는 단계가 열린다. 성명과 부서 둘 다, 전화번호와 이메일 둘 다는 개인정보
 * 처리방침 작성지침(72쪽)의 권장이라({@link #missingRecommended()}) 연락처 화면의 상태 줄이 선택이라고 알리고, 비면 초안에서 그 줄만 빠진다. 직위와 열람 청구 접수 부서는 어느
 * 판정에도 넣지 않는다: 열람 청구 부서가 비면 처리방침이 보호책임자의 연락처로 안내한다(표준 개인정보 보호지침 제19조 16호, 작성지침 65쪽).
 * <li><b>담당부서가 따로 없음</b>: 부서가 나뉘어 있지 않은 곳(혼자 운영하는 소상공인 등)은 "담당부서가 따로 없습니다"를 고른다. 고르면 담당부서 칸의 값을 지우고(처리방침의 보호책임자 항목에는
 * 보호책임자만 적힌다), 고른 것을 설정 키 {@value #NO_DEPARTMENT_NAME}에 남긴다(설정 저장소의 감사 기록에 고른 사람과 때가 남는다). 권장 판정은 부서 이름을 보지 않는다. 법은
 * "보호책임자의 성명 또는 부서"를 요구하고(법 제30조 ① 6호), 부서가 없을 때 무엇을 적는지는 정하지 않았다(법의 빈틈). 열람 청구 접수 부서는 이 선택과 상관없이 적은 대로 둔다: 담당부서(법 제30조
 * ① 6호)와 열람청구를 접수·처리하는 부서(표준 개인정보 보호지침 제19조 16호)는 다른 기재 사항이고, 담당부서가 없어도 고객지원 부서 등이 열람 청구를 받을 수 있다.
 * <li><b>열람 청구를 받는 곳</b>: 접수 부서가 비어 있으면 보호책임자(담당부서)의 연락처로 함께 받는 것이다({@link PolicyContactsView#accessByOfficer()}). 설정
 * 키를 따로 두지 않는다: 부서 이름과 선택이 어긋날 수 없다. 화면은 체크박스로 고르고, 풀면 부서 이름을 꼭 받는다. 부서의 연락처는 비워도 된다: 지침이 요구하는 것은 부서이고 초안은 이름만으로 문장을
 * 쓴다.
 * </ul>
 *
 * <p>
 * 바꾸면 설정 저장소가 변경 전후 값을 감사 로그에 남긴다(다른 사이트 설정과 같다). 값은 처리방침 사실로도 나가 시행 중인 문서에 "갱신 필요"가 뜬다: 처리자 이름은 그대로({@code
 * legal.processor-name}), 보호책임자와 접수 부서는 개인정보라 값 대신 요약값(SHA-256 앞 16자리)으로 낸다(사실에는 개인정보를 넣지 않는다, {@link PolicyFact}).
 */
public class PolicyContacts implements PolicyFactProvider {

    /** 처리자 이름의 최대 길이. */
    public static final int MAX_NAME = 100;

    /** 짧은 칸(성명, 직위, 전화번호)의 최대 길이. */
    public static final int MAX_SHORT = 50;

    /** 이메일 주소의 최대 길이. */
    public static final int MAX_EMAIL = 254;

    /** 부서 이름·연락처의 최대 길이. */
    public static final int MAX_LONG = 200;

    /** 처리방침 사실: 처리자 이름. 처리방침의 제목("〈이름〉 개인정보 처리방침")도 버전에 저장된 이 사실에서 온다. */
    public static final String FACT_PROCESSOR_NAME = "legal.processor-name";

    /** 이용약관 사실: 사이트 이름(한국어). 이용약관에만 적으므로 바뀌어도 다른 문서에는 "갱신 필요"가 뜨지 않는다. */
    public static final String FACT_SITE_NAME = "legal.site-name";

    /** 처리방침 사실: 보호책임자 성명·직위의 요약값. 적은 칸이 없으면 내지 않는다. */
    public static final String FACT_OFFICER = "contact.privacy-officer";

    /** 처리방침 사실: 보호책임자 연락처(전화번호, 이메일)의 요약값. 문서마다 적는 칸이 달라 성명과 나눈다. */
    public static final String FACT_OFFICER_CONTACT = "contact.privacy-officer-contact";

    /** 처리방침 사실: 개인정보 보호 담당부서의 요약값. */
    public static final String FACT_OFFICER_DEPARTMENT = "contact.privacy-officer-department";

    /** 처리방침 사실: 열람 청구 접수 부서 칸들의 요약값. */
    public static final String FACT_ACCESS_REQUEST = "contact.access-request";

    /** 초안 템플릿에만 넘기는 값(저장하는 사실이 아니다): 보호책임자 성명. */
    public static final String DRAFT_OFFICER_NAME = "draft.officer.name";

    /** 초안 템플릿에만 넘기는 값: 보호책임자 직위. */
    public static final String DRAFT_OFFICER_TITLE = "draft.officer.title";

    /** 초안 템플릿에만 넘기는 값: 보호책임자 전화번호. */
    public static final String DRAFT_OFFICER_PHONE = "draft.officer.phone";

    /** 초안 템플릿에만 넘기는 값: 보호책임자 이메일. */
    public static final String DRAFT_OFFICER_EMAIL = "draft.officer.email";

    /** 초안 템플릿에만 넘기는 값: 개인정보 보호 담당부서(고충 처리). */
    public static final String DRAFT_OFFICER_DEPARTMENT = "draft.officer.department";

    /** 초안 템플릿에만 넘기는 값: 열람 청구 접수 부서. */
    public static final String DRAFT_ACCESS_DEPARTMENT = "draft.access-request.department";

    /** 초안 템플릿에만 넘기는 값: 열람 청구 접수 부서의 연락처. */
    public static final String DRAFT_ACCESS_CONTACT = "draft.access-request.contact";

    /** 초안 템플릿에만 넘기는 값: 사이트 이름(한국어). 이용약관이 쓴다. */
    public static final String DRAFT_SITE_NAME = "draft.site-name";

    /** 제어 문자와 대괄호·꺾쇠는 받지 않는다: 대괄호는 작성할 자리의 표시와, 꺾쇠는 HTML과 헷갈린다. */
    private static final Pattern FORBIDDEN = Pattern.compile("[\\p{Cntrl}\\[\\]<>]");

    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    /** 개인정보처리자의 이름(관리자가 저장한 값). 비어 있으면 설정 파일의 처음 값을 쓴다. */
    public static final SettingKey<String> PROCESSOR_NAME = key("kasl.legal.processor-name", MAX_NAME);

    /** 개인정보 보호책임자의 성명(법 제30조 ① 6호, 제31조). */
    public static final SettingKey<String> OFFICER_NAME = key("kasl.legal.privacy-officer.name", MAX_SHORT);

    /** 보호책임자의 직위. */
    public static final SettingKey<String> OFFICER_TITLE = key("kasl.legal.privacy-officer.title", MAX_SHORT);

    /** 보호책임자의 전화번호. */
    public static final SettingKey<String> OFFICER_PHONE = key("kasl.legal.privacy-officer.phone", MAX_SHORT);

    /** 보호책임자의 이메일. */
    public static final SettingKey<String> OFFICER_EMAIL = key("kasl.legal.privacy-officer.email", MAX_EMAIL);

    /** 개인정보 보호 담당부서(고충 처리)의 이름. */
    public static final SettingKey<String> OFFICER_DEPARTMENT = key("kasl.legal.privacy-officer.department",
            MAX_LONG);

    /** 열람 청구를 접수·처리하는 부서의 이름(표준 개인정보 보호지침 제19조 16호). */
    public static final SettingKey<String> ACCESS_DEPARTMENT = key("kasl.legal.access-request.department", MAX_LONG);

    /** 그 부서의 연락처. */
    public static final SettingKey<String> ACCESS_CONTACT = key("kasl.legal.access-request.contact", MAX_LONG);

    /** 부서 없음 설정 키의 이름. */
    public static final String NO_DEPARTMENT_NAME = "kasl.legal.no-department";

    /** 담당부서가 따로 없다고 고른 것. 참이면 담당부서 칸을 비운다(열람 청구 접수 부서는 그대로 둔다). */
    public static final SettingKey<Boolean> NO_DEPARTMENT = SettingKey
            .builder(NO_DEPARTMENT_NAME, SettingTypes.BOOLEAN, false)
            .group(SettingGroup.PRIVACY)
            .access(SettingAccess.superAdmin())
            .readOnly()
            .build();

    /** 법정 최소의 빈 값: 개인정보처리자 이름. */
    public static final String MISSING_PROCESSOR_NAME = "processorName";

    /** 법정 최소의 빈 값: 보호책임자의 성명과 담당부서 이름이 모두 비었다. */
    public static final String MISSING_OFFICER_IDENTITY = "officerIdentity";

    /** 법정 최소의 빈 값: 전화번호와 이메일이 모두 비었다. */
    public static final String MISSING_OFFICER_CONTACT = "officerContact";

    /** 이 서비스의 키를 바꿀 때의 순서(화면의 칸 순서와 같다). */
    private static final List<SettingKey<String>> KEYS = List.of(PROCESSOR_NAME, OFFICER_NAME, OFFICER_TITLE,
            OFFICER_PHONE, OFFICER_EMAIL, OFFICER_DEPARTMENT, ACCESS_DEPARTMENT, ACCESS_CONTACT);

    private final Settings settings;

    private final @Nullable String configuredProcessorName;

    private final OrganizationType organizationType;

    private final AuditLog auditLog;

    private final BooleanSupplier inEffectOrScheduled;

    /** 이름을 바꾼 까닭: 상호(명칭)만 바뀜. 처리자는 같다. */
    public static final String NAME_CHANGE_RENAME = "rename";

    /** 이름을 바꾼 까닭: 영업양도·합병 등으로 처리자가 바뀜(「개인정보 보호법」 제27조의 통지 대상). */
    public static final String NAME_CHANGE_TRANSFER = "transfer";

    /**
     * @param settings
     *            설정 저장소
     * @param configuredProcessorName
     *            설정 파일의 처리자 이름({@link #configuredProcessorName(String, boolean)}로 확인한 값)
     * @param organizationType
     *            운영 주체의 종류. 화면이 칸 이름(상호, 법인·단체 이름)을 고른다
     * @param auditLog
     *            감사 로그(처리자 이름을 바꾼 까닭을 남긴다)
     * @param inEffectOrScheduled
     *            시행하거나 시행을 예약한 문서가 하나라도 있는지(사이트가 문서로 운영을 시작했는지). 있을 때만 이름을 바꾼 까닭을 묻는다
     */
    public PolicyContacts(Settings settings, @Nullable String configuredProcessorName,
            OrganizationType organizationType, AuditLog auditLog, BooleanSupplier inEffectOrScheduled) {
        this.settings = settings;
        this.configuredProcessorName = configuredProcessorName;
        this.organizationType = organizationType;
        this.auditLog = auditLog;
        this.inEffectOrScheduled = inEffectOrScheduled;
    }

    /** 설정 저장소에 등록할 키. 사이트 설정 API로는 볼 수만 있고 이 서비스의 전용 API로 바꾼다. */
    public static List<SettingKey<?>> settingKeys() {
        List<SettingKey<?>> keys = new ArrayList<>(KEYS);
        keys.add(NO_DEPARTMENT);
        return List.copyOf(keys);
    }

    /**
     * 설정 파일의 처리자 이름을 확인한다.
     *
     * @param value
     *            {@code kasl.legal.processor-name}
     * @param production
     *            운영 환경인지. 운영 환경이면 꼭 있어야 한다
     * @return 앞뒤 공백을 뗀 이름. 없으면 {@code null}(개발·테스트)
     * @throws IllegalStateException
     *             운영 환경인데 없을 때, 길거나 쓸 수 없는 글자가 있을 때
     */
    public static @Nullable String configuredProcessorName(@Nullable String value, boolean production) {
        String name = value == null || value.isBlank() ? null : value.strip();
        if (name == null) {
            if (production) {
                throw new IllegalStateException("kasl.legal.processor-name이 없습니다. 개인정보 처리방침에 개인정보처리자로 기재되는 이름(법인이면 "
                        + "등기된 이름, 영리면 상호)을 지정하세요. 새 사이트 생성기의 질문 legal_processor_name과 같은 값입니다. 운영 중에는 최고관리자가 사이트 "
                        + "설정에서 변경할 수 있습니다");
            }
            return null;
        }
        if (name.length() > MAX_NAME || FORBIDDEN.matcher(name)
                .find()) {
            throw new IllegalStateException("kasl.legal.processor-name은 " + MAX_NAME
                    + "자까지이고 제어 문자와 [ ] < >를 사용할 수 없습니다: " + name);
        }
        return name;
    }

    /** 지금 적용되는 처리자 이름: 관리자가 저장한 값, 없으면 설정 파일의 값. 둘 다 없으면 {@code null}. */
    public @Nullable String processorName() {
        String stored = settings.get(PROCESSOR_NAME);
        return stored.isBlank() ? configuredProcessorName : stored;
    }

    /** 공개 폼이 다른 연락 방법으로 안내할 보호책임자의 연락처. 성명은 넣지 않는다. 둘 다 비어 있으면 {@code null}. */
    public PublicFormContacts.@Nullable Contact formContact() {
        return PublicFormContacts.Contact.of(PublicFormContacts.Owner.PRIVACY_OFFICER, settings.get(OFFICER_PHONE),
                settings.get(OFFICER_EMAIL));
    }

    /**
     * 처리방침에 꼭 적어야 하는데 비어 있는 값 (법 제30조 ① 6호): {@value #MISSING_PROCESSOR_NAME}(처리자 이름),
     * {@value #MISSING_OFFICER_IDENTITY}(보호책임자의 성명과 담당부서 이름이 모두 빔), {@value #MISSING_OFFICER_CONTACT}(전화번호와 이메일이 모두 빔).
     * 이것만 초안에 작성할 자리로 남는다. 초안 화면의 안내와 사이트 공개 준비의 "처리방침에 적는 연락처" 단계가 같은 판정을 쓴다. 비었으면 법정 최소를 채운 것이다.
     */
    @Transactional(readOnly = true)
    public List<String> missingRequired() {
        return view().missingRequired();
    }

    /**
     * 작성지침(72쪽)이 권장하는데 비어 있는 값: {@code officerName}·{@code officerDepartment}(성명과 부서 둘 다. 담당부서가 따로 없다고 골랐으면 부서는 보지
     * 않는다), {@code officerPhone}·{@code officerEmail}(전화번호와 이메일 둘 다). 연락처 화면의 상태 줄이 쓴다.
     */
    @Transactional(readOnly = true)
    public List<String> missingRecommended() {
        return view().missingRecommended();
    }

    private static List<String> required(@Nullable String processorName, String officerName, String officerPhone,
            String officerEmail, String officerDepartment) {
        List<String> missing = new ArrayList<>();
        if (processorName == null) {
            missing.add(MISSING_PROCESSOR_NAME);
        }
        if (officerName.isBlank() && officerDepartment.isBlank()) {
            missing.add(MISSING_OFFICER_IDENTITY);
        }
        if (officerPhone.isBlank() && officerEmail.isBlank()) {
            missing.add(MISSING_OFFICER_CONTACT);
        }
        return missing;
    }

    private static List<String> recommended(String officerName, String officerPhone, String officerEmail,
            String officerDepartment, boolean noDepartment) {
        List<String> missing = new ArrayList<>();
        if (officerName.isBlank()) {
            missing.add("officerName");
        }
        if (!noDepartment && officerDepartment.isBlank()) {
            missing.add("officerDepartment");
        }
        if (officerPhone.isBlank()) {
            missing.add("officerPhone");
        }
        if (officerEmail.isBlank()) {
            missing.add("officerEmail");
        }
        return missing;
    }

    /** 화면과 API가 쓰는 지금 값. */
    @Transactional(readOnly = true)
    public PolicyContactsView view() {
        SettingValue<String> name = settings.find(PROCESSOR_NAME, null);
        boolean stored = name.stored() && !name.value()
                .isBlank();
        String processorName = processorName();
        String officerName = settings.get(OFFICER_NAME);
        String officerPhone = settings.get(OFFICER_PHONE);
        String officerEmail = settings.get(OFFICER_EMAIL);
        String officerDepartment = settings.get(OFFICER_DEPARTMENT);
        boolean noDepartment = settings.get(NO_DEPARTMENT);
        return new PolicyContactsView(organizationType.code(), processorName, stored, configuredProcessorName,
                inEffectOrScheduled.getAsBoolean(), officerName, settings.get(OFFICER_TITLE), officerPhone,
                officerEmail, officerDepartment, settings.get(ACCESS_DEPARTMENT), settings.get(ACCESS_CONTACT),
                noDepartment, required(processorName, officerName, officerPhone, officerEmail, officerDepartment),
                recommended(officerName, officerPhone, officerEmail, officerDepartment, noDepartment), version());
    }

    /**
     * 값을 바꾼다. 빈 칸은 저장한 값을 지운다(처리자 이름은 설정 파일의 처음 값으로 돌아간다). 바뀐 키마다 설정 저장소가 감사 로그를 남긴다.
     *
     * @throws InvalidInputException
     *             길거나 쓸 수 없는 글자가 있거나 이메일 모양이 아닐 때, 처리자 이름이 설정 파일에도 없는데 비웠을 때, 열람 청구 접수 부서를 따로 둔다고 하거나 그 연락처만 적고 이름이 없을
     *             때
     * @throws ConflictException
     *             화면이 읽은 뒤 다른 사람이 먼저 바꿨을 때
     */
    @Transactional
    public PolicyContactsView update(PolicyContactsUpdateRequest request) {
        boolean noDepartment = Boolean.TRUE.equals(request.noDepartment());
        boolean accessByOfficer = Boolean.TRUE.equals(request.accessByOfficer());
        // 담당부서가 따로 없으면 화면이 보낸 담당부서의 값은 버리고 지운다. 열람 청구 접수 부서는 다른 기재 사항이라 자기 선택(accessByOfficer)만 따른다.
        // 고른 것은 아래에서 설정 키로 남긴다(빈칸에 뜻을 싣지 않는다)
        Map<SettingKey<String>, String> values = new LinkedHashMap<>();
        values.put(PROCESSOR_NAME, strip(request.processorName()));
        values.put(OFFICER_NAME, strip(request.officerName()));
        values.put(OFFICER_TITLE, strip(request.officerTitle()));
        values.put(OFFICER_PHONE, strip(request.officerPhone()));
        values.put(OFFICER_EMAIL, strip(request.officerEmail()));
        values.put(OFFICER_DEPARTMENT, noDepartment ? "" : strip(request.officerDepartment()));
        values.put(ACCESS_DEPARTMENT, accessByOfficer ? "" : strip(request.accessDepartment()));
        values.put(ACCESS_CONTACT, accessByOfficer ? "" : strip(request.accessContact()));
        List<FieldMessage> errors = new ArrayList<>();
        for (Map.Entry<SettingKey<String>, String> entry : values.entrySet()) {
            String field = field(entry.getKey());
            String message = entry.getKey()
                    .validate(entry.getValue());
            if (message != null) {
                errors.add(FieldMessage.of(field, message, maxLength(entry.getKey())));
            }
        }
        String email = values.get(OFFICER_EMAIL);
        if (email != null && !email.isEmpty() && !EMAIL.matcher(email)
                .matches()) {
            errors.add(FieldMessage.of("officerEmail", "kasl.policy.contacts.error.email"));
        }
        if (values.get(PROCESSOR_NAME)
                .isEmpty() && configuredProcessorName == null) {
            errors.add(FieldMessage.of("processorName", "kasl.policy.contacts.error.name-required"));
        }
        // 부서를 따로 둔다고 했으면 이름이 있어야 한다. 연락처만 있어도 거부한다: 어느 부서의 연락처인지 모르면 초안이 접수 부서를 적지 못해 조용히 버려진다
        if (values.get(ACCESS_DEPARTMENT)
                .isEmpty()
                && (Boolean.FALSE.equals(request.accessByOfficer()) || !values.get(ACCESS_CONTACT)
                        .isEmpty())) {
            errors.add(FieldMessage.of("accessDepartment", "kasl.policy.contacts.error.access-department-required"));
        }
        // 문서를 시행·예약한(운영을 시작한) 사이트에서 이름이 바뀌면 상호만 바뀐 것인지, 영업양도·합병 등으로 처리자가 바뀐 것인지 고른다.
        // 후자는 법 제27조의 통지 대상이라 화면이 안내한다. 시행하거나 예약한 문서가 없으면 아직 운영 전이라 처음 정하는 것이므로 묻지 않는다
        // (설정 파일의 값을 처음 고칠 때도)
        String previousName = processorName();
        String after = values.get(PROCESSOR_NAME)
                .isEmpty() ? configuredProcessorName : values.get(PROCESSOR_NAME);
        boolean renamed = previousName != null && after != null && !previousName.equals(after);
        boolean asked = renamed && inEffectOrScheduled.getAsBoolean();
        String nameChange = asked ? request.nameChange() : null;
        if (asked && !NAME_CHANGE_RENAME.equals(nameChange) && !NAME_CHANGE_TRANSFER.equals(nameChange)) {
            errors.add(FieldMessage.of("nameChange", "kasl.policy.contacts.error.name-change-required"));
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        if (!version().equals(request.version())) {
            throw new ConflictException();
        }
        for (Map.Entry<SettingKey<String>, String> entry : values.entrySet()) {
            SettingKey<String> key = entry.getKey();
            SettingValue<String> before = settings.find(key, null);
            SettingChange change = SettingChange.withoutReason()
                    .expectingVersion(before.version());
            if (entry.getValue()
                    .isEmpty()) {
                if (before.stored()) {
                    settings.reset(key, null, change);
                }
            } else {
                settings.set(key, null, entry.getValue(), change);
            }
        }
        // 부서 없음의 선택은 바뀔 때만 쓴다(설정 저장소가 고른 사람과 때를 감사 기록에 남긴다)
        SettingValue<Boolean> noDepartmentBefore = settings.find(NO_DEPARTMENT, null);
        if (noDepartmentBefore.value() != noDepartment) {
            SettingChange change = SettingChange.withoutReason()
                    .expectingVersion(noDepartmentBefore.version());
            if (noDepartment) {
                settings.set(NO_DEPARTMENT, null, true, change);
            } else {
                settings.reset(NO_DEPARTMENT, null, change);
            }
        }
        if (asked) {
            auditLog.record(AuditEntry.builder(PolicyAuditAction.PROCESSOR_NAME_CHANGE)
                    .target(PolicyDocuments.TARGET, null, after)
                    .detail("from", previousName)
                    .detail("to", after)
                    .detail("change", nameChange)
                    .build());
        }
        return view();
    }

    /**
     * 초안 템플릿에 넘기는 값(보호책임자, 접수 부서, 사이트 이름). 적은 칸만 담는다. 버전에 저장하는 사실이 아니다: 사실에는 요약값만 남는다.
     */
    public Map<String, String> draftValues() {
        Map<String, String> values = new LinkedHashMap<>();
        put(values, DRAFT_OFFICER_NAME, settings.get(OFFICER_NAME));
        put(values, DRAFT_OFFICER_TITLE, settings.get(OFFICER_TITLE));
        put(values, DRAFT_OFFICER_PHONE, settings.get(OFFICER_PHONE));
        put(values, DRAFT_OFFICER_EMAIL, settings.get(OFFICER_EMAIL));
        put(values, DRAFT_OFFICER_DEPARTMENT, settings.get(OFFICER_DEPARTMENT));
        put(values, DRAFT_ACCESS_DEPARTMENT, settings.get(ACCESS_DEPARTMENT));
        put(values, DRAFT_ACCESS_CONTACT, settings.get(ACCESS_CONTACT));
        String site = siteName();
        if (site != null) {
            values.put(DRAFT_SITE_NAME, site);
        }
        return values;
    }

    /** 사이트 이름(한국어. 초안은 한국어로 쓴다). 정하지 않았으면 {@code null}. */
    @Nullable
    String siteName() {
        String name = settings.get(SiteSettings.SITE_NAME, KaslLocales.ADMIN_LOCALE.toLanguageTag())
                .strip();
        return name.isEmpty() ? null : name;
    }

    @Override
    public List<PolicyFact> facts() {
        List<PolicyFact> facts = new ArrayList<>();
        String name = processorName();
        if (name != null) {
            facts.add(PolicyFact.of(FACT_PROCESSOR_NAME, name));
        }
        String site = siteName();
        if (site != null) {
            facts.add(PolicyFact.of(FACT_SITE_NAME, site));
        }
        String officer = digest(settings.get(OFFICER_NAME), settings.get(OFFICER_TITLE));
        if (officer != null) {
            facts.add(PolicyFact.of(FACT_OFFICER, officer));
        }
        String contact = digest(settings.get(OFFICER_PHONE), settings.get(OFFICER_EMAIL));
        if (contact != null) {
            facts.add(PolicyFact.of(FACT_OFFICER_CONTACT, contact));
        }
        String department = digest(settings.get(OFFICER_DEPARTMENT));
        if (department != null) {
            facts.add(PolicyFact.of(FACT_OFFICER_DEPARTMENT, department));
        }
        String access = digest(settings.get(ACCESS_DEPARTMENT), settings.get(ACCESS_CONTACT));
        if (access != null) {
            facts.add(PolicyFact.of(FACT_ACCESS_REQUEST, access));
        }
        return facts;
    }

    /** 화면이 읽은 값의 표시: 키마다 저장 버전을 이은 글. 화면이 읽은 뒤 누가 바꾸면 달라진다. */
    private String version() {
        StringBuilder version = new StringBuilder();
        for (SettingKey<String> key : KEYS) {
            if (!version.isEmpty()) {
                version.append('.');
            }
            version.append(settings.find(key, null)
                    .version());
        }
        version.append('.')
                .append(settings.find(NO_DEPARTMENT, null)
                        .version());
        return version.toString();
    }

    private static SettingKey<String> key(String name, int max) {
        return SettingKey.builder(name, SettingTypes.STRING, "")
                .group(SettingGroup.PRIVACY)
                .access(SettingAccess.superAdmin())
                .readOnly()
                .validator(value -> value.length() > max
                        ? "kasl.policy.contacts.error.too-long"
                        : FORBIDDEN.matcher(value)
                                .find() ? "kasl.policy.contacts.error.characters" : null)
                .build();
    }

    private static int maxLength(SettingKey<String> key) {
        if (key == PROCESSOR_NAME) {
            return MAX_NAME;
        }
        if (key == OFFICER_EMAIL) {
            return MAX_EMAIL;
        }
        if (key == OFFICER_DEPARTMENT || key == ACCESS_DEPARTMENT || key == ACCESS_CONTACT) {
            return MAX_LONG;
        }
        return MAX_SHORT;
    }

    private static String field(SettingKey<String> key) {
        if (key == PROCESSOR_NAME) {
            return "processorName";
        }
        if (key == OFFICER_NAME) {
            return "officerName";
        }
        if (key == OFFICER_TITLE) {
            return "officerTitle";
        }
        if (key == OFFICER_PHONE) {
            return "officerPhone";
        }
        if (key == OFFICER_EMAIL) {
            return "officerEmail";
        }
        if (key == OFFICER_DEPARTMENT) {
            return "officerDepartment";
        }
        if (key == ACCESS_DEPARTMENT) {
            return "accessDepartment";
        }
        return "accessContact";
    }

    private static String strip(@Nullable String value) {
        return value == null ? "" : value.strip();
    }

    private static void put(Map<String, String> values, String key, String value) {
        if (!value.isBlank()) {
            values.put(key, value.strip());
        }
    }

    /** 칸들의 요약값. 모두 비었으면 {@code null}. */
    private static @Nullable String digest(String... values) {
        boolean any = false;
        for (String value : values) {
            any = any || !value.isBlank();
        }
        if (!any) {
            return null;
        }
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] hash = sha.digest(String.join("\u001f", values)
                    .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of()
                    .formatHex(hash)
                    .substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }
}

package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.forms.PublicFormContacts;
import dev.isaacwell.kasl.legal.SiteSales;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.sales.BusinessInfoLookup;
import dev.isaacwell.kasl.sales.PublicBusinessInfo;
import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import dev.isaacwell.kasl.settings.SettingValue;
import dev.isaacwell.kasl.settings.Settings;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * 판매하는 사이트의 사업자 정보: 방문자가 판매자를 알 수 있게 모든 공개 화면의 아래쪽에 표시하는 값.
 *
 * <ul>
 * <li><b>표시 의무</b>: 전자상거래법 제10조 ①(사이버몰 운영자의 표시, 시행령 제11조의4의 호스팅서비스 제공자 포함), 제13조 ①(통신판매업 신고번호와 신고를 받은 기관), 제13조 ②
 * 10호(구매안전서비스).
 * <li><b>상호</b>는 받지 않는다. 처리방침의 개인정보처리자 이름을 그대로 쓴다.
 * <li><b>호스팅서비스 제공자</b>의 처음 값은 개발자가 설정 파일({@code kasl.legal.sales.hosting-provider})에 적는다. 운영 환경에서 없으면 앱이 시작하지 않는다.
 * <li><b>저장</b>은 설정 저장소에 한다. 바뀐 키마다 변경 전후가 감사 로그에 남는다. 공개 정보라 비밀 값이 아니다.
 * <li>통신판매업 신고를 아직 하지 않았어도 저장한다: 막으면 다른 칸도 표시하지 못한다. 그 동안은 공개 준비 단계와 점검 알림이 남는다.
 * </ul>
 */
public class BusinessInfo implements BusinessInfoLookup {

    /** 이름(대표자, 신고를 받은 기관, 제공 사업자)의 최대 길이. */
    public static final int MAX_NAME = 100;

    /** 짧은 칸(전화번호, 신고번호, 등록번호)의 최대 길이. */
    public static final int MAX_SHORT = 50;

    /** 주소의 최대 길이. */
    public static final int MAX_ADDRESS = 200;

    /** 전자우편주소의 최대 길이. */
    public static final int MAX_EMAIL = 254;

    /** 가입 사실을 확인하는 주소의 최대 길이. */
    public static final int MAX_URL = 500;

    private static final String PREFIX = "kasl.sales.business.";

    private static final String ERROR = "kasl.sales.business.error.";

    /** 제어 문자와 꺾쇠는 받지 않는다. */
    private static final Pattern FORBIDDEN = Pattern.compile("[\\p{Cntrl}<>]");

    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private static final Pattern PHONE = Pattern.compile("[0-9+() -]*[0-9][0-9+() -]{2,}");

    private static final Pattern REGISTRATION_NUMBER = Pattern.compile("[0-9]{3}-?[0-9]{2}-?[0-9]{5}");

    /** 사업자등록번호의 검증 숫자를 계산하는 자리마다의 곱. */
    private static final int[] CHECK_WEIGHTS = {1, 3, 7, 1, 3, 7, 1, 3, 5};

    /** 대표자 성명(제10조 ① 1호). */
    static final SettingKey<String> REPRESENTATIVE = key("representative", MAX_NAME);

    /** 영업소 주소(같은 항 2호). */
    static final SettingKey<String> ADDRESS = key("address", MAX_ADDRESS);

    /** 소비자의 불만을 처리하는 곳의 주소(2호 괄호). */
    static final SettingKey<String> COMPLAINT_ADDRESS = key("complaint-address", MAX_ADDRESS);

    /** 전화번호(3호). */
    static final SettingKey<String> PHONE_NUMBER = key("phone", MAX_SHORT);

    /** 전자우편주소(3호). */
    static final SettingKey<String> EMAIL_ADDRESS = key("email", MAX_EMAIL);

    /** 사업자등록번호(4호). 숫자 10자리로 둔다. */
    static final SettingKey<String> REGISTRATION = key("registration-number", MAX_SHORT);

    /** 통신판매업 신고({@link MailOrderReport}의 이름). */
    static final SettingKey<String> MAIL_ORDER = key("mail-order-report", MAX_SHORT);

    /** 통신판매업 신고번호(제13조 ① 3호). */
    static final SettingKey<String> MAIL_ORDER_NUMBER = key("mail-order-number", MAX_SHORT);

    /** 신고를 받은 기관(제13조 ① 3호). */
    static final SettingKey<String> MAIL_ORDER_AGENCY = key("mail-order-agency", MAX_NAME);

    /** 호스팅서비스 제공자의 상호(시행령 제11조의4). */
    static final SettingKey<String> HOSTING_PROVIDER = key("hosting-provider", MAX_NAME);

    /** 구매안전서비스의 가입 상태({@link PurchaseSafety}의 이름). */
    static final SettingKey<String> SAFETY = key("purchase-safety", MAX_SHORT);

    /** 구매안전서비스를 제공하는 사업자의 이름. */
    static final SettingKey<String> SAFETY_PROVIDER = key("purchase-safety-provider", MAX_NAME);

    /** 결제대금예치 제공 사업자의 전자금융업 등록번호. */
    static final SettingKey<String> SAFETY_REGISTRATION = key("purchase-safety-registration", MAX_SHORT);

    /** 가입 사실을 확인하는 주소. */
    static final SettingKey<String> SAFETY_URL = key("purchase-safety-url", MAX_URL);

    private static final List<Field> FIELDS = List.of(new Field(REPRESENTATIVE, "representative", MAX_NAME),
            new Field(ADDRESS, "address", MAX_ADDRESS), new Field(COMPLAINT_ADDRESS, "complaintAddress", MAX_ADDRESS),
            new Field(PHONE_NUMBER, "phone", MAX_SHORT), new Field(EMAIL_ADDRESS, "email", MAX_EMAIL),
            new Field(REGISTRATION, "registrationNumber", MAX_SHORT),
            new Field(MAIL_ORDER, "mailOrderReport", MAX_SHORT),
            new Field(MAIL_ORDER_NUMBER, "mailOrderNumber", MAX_SHORT),
            new Field(MAIL_ORDER_AGENCY, "mailOrderAgency", MAX_NAME),
            new Field(HOSTING_PROVIDER, "hostingProvider", MAX_NAME),
            new Field(SAFETY, "purchaseSafety", MAX_SHORT),
            new Field(SAFETY_PROVIDER, "purchaseSafetyProvider", MAX_NAME),
            new Field(SAFETY_REGISTRATION, "purchaseSafetyRegistration", MAX_SHORT),
            new Field(SAFETY_URL, "purchaseSafetyUrl", MAX_URL));

    private final Settings settings;

    private final Supplier<@Nullable String> tradeName;

    private final @Nullable String configuredHostingProvider;

    private final boolean sellsGoods;

    /**
     * @param settings
     *            설정 저장소
     * @param tradeName
     *            상호: 처리방침의 개인정보처리자 이름
     * @param configuredHostingProvider
     *            설정 파일의 호스팅서비스 제공자({@link #configuredHostingProvider(String, boolean)}로 확인한 값)
     * @param sales
     *            판매 선언
     */
    public BusinessInfo(Settings settings, Supplier<@Nullable String> tradeName,
            @Nullable String configuredHostingProvider, SiteSales sales) {
        this.settings = settings;
        this.tradeName = tradeName;
        this.configuredHostingProvider = configuredHostingProvider;
        this.sellsGoods = sales.sellsGoods();
    }

    /** 설정 저장소에 등록할 키. 사이트 설정 API로는 볼 수만 있고 이 서비스의 전용 API로 바꾼다. */
    public static List<SettingKey<?>> settingKeys() {
        List<SettingKey<?>> keys = new ArrayList<>();
        for (Field field : FIELDS) {
            keys.add(field.key());
        }
        return List.copyOf(keys);
    }

    /**
     * 설정 파일의 호스팅서비스 제공자를 확인한다.
     *
     * @param value
     *            {@code kasl.legal.sales.hosting-provider}
     * @param production
     *            운영 환경인지. 운영 환경이면 꼭 있어야 한다
     * @return 앞뒤 공백을 뗀 이름. 없으면 {@code null}(개발·테스트)
     * @throws IllegalStateException
     *             운영 환경인데 없을 때, 길거나 쓸 수 없는 글자가 있을 때
     */
    public static @Nullable String configuredHostingProvider(@Nullable String value, boolean production) {
        String name = value == null || value.isBlank() ? null : value.strip();
        if (name == null) {
            if (production) {
                throw new IllegalStateException(
                        "kasl.legal.sales.hosting-provider가 없습니다. 물건이나 유료 서비스를 파는 사이트는 호스팅서비스 제공자의 "
                                + "상호를 표시해야 합니다(전자상거래법 시행령 제11조의4). 서버를 빌려주거나 사이트의 구축과 서버 관리를 맡은 업체의 상호를 지정하세요. 새 사이트 "
                                + "생성기의 질문 legal_sales_hosting_provider와 같은 값입니다. 운영 중에는 최고관리자가 관리자 화면 \"사업자 정보\"에서 변경할 수 있습니다");
            }
            return null;
        }
        if (name.length() > MAX_NAME || FORBIDDEN.matcher(name)
                .find()) {
            throw new IllegalStateException(
                    "kasl.legal.sales.hosting-provider는 " + MAX_NAME + "자까지이고 제어 문자와 < >를 사용할 수 없습니다: " + name);
        }
        return name;
    }

    /** 화면과 API가 쓰는 지금 값. */
    @Transactional(readOnly = true)
    public BusinessInfoView view() {
        return new BusinessInfoView(tradeName.get(), settings.get(REPRESENTATIVE), settings.get(ADDRESS),
                settings.get(COMPLAINT_ADDRESS), settings.get(PHONE_NUMBER), settings.get(EMAIL_ADDRESS),
                dashed(settings.get(REGISTRATION)), mailOrderReport(), settings.get(MAIL_ORDER_NUMBER),
                settings.get(MAIL_ORDER_AGENCY), hostingProvider(), sellsGoods, purchaseSafety(),
                settings.get(SAFETY_PROVIDER), settings.get(SAFETY_REGISTRATION), settings.get(SAFETY_URL),
                ComplianceDefaults.MAIL_ORDER_CHANGE_REPORT_DAYS, state(), version());
    }

    /** 얼마나 채웠는지. */
    @Transactional(readOnly = true)
    public BusinessInfoState state() {
        MailOrderReport report = mailOrderReport();
        boolean missing = settings.get(REPRESENTATIVE)
                .isEmpty()
                || settings.get(ADDRESS)
                        .isEmpty()
                || settings.get(PHONE_NUMBER)
                        .isEmpty()
                || settings.get(EMAIL_ADDRESS)
                        .isEmpty()
                || settings.get(REGISTRATION)
                        .isEmpty()
                || report == null || hostingProvider().isEmpty() || (sellsGoods && purchaseSafety() == null);
        if (missing) {
            return BusinessInfoState.MISSING;
        }
        return report == MailOrderReport.NOT_YET ? BusinessInfoState.NOT_REPORTED : BusinessInfoState.COMPLETE;
    }

    /**
     * 방문자에게 표시하는 정보. 한 번도 저장하지 않았으면 비어 있다. 저장할 때 필수 칸을 모두 확인하므로 저장한 뒤에는 빈 칸이 없다.
     */
    @Transactional(readOnly = true)
    public Optional<PublicBusinessInfo> notice() {
        String representative = settings.get(REPRESENTATIVE);
        if (representative.isEmpty()) {
            return Optional.empty();
        }
        String complaintAddress = settings.get(COMPLAINT_ADDRESS);
        return Optional.of(new PublicBusinessInfo(tradeName.get(), representative, settings.get(ADDRESS),
                complaintAddress.isEmpty() ? null : complaintAddress, settings.get(PHONE_NUMBER),
                settings.get(EMAIL_ADDRESS), dashed(settings.get(REGISTRATION)), mailOrder(), hostingProvider(),
                safePurchase()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PublicBusinessInfo> find() {
        return notice();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean complete() {
        return state() == BusinessInfoState.COMPLETE;
    }

    /** 공개 폼이 다른 연락 방법으로 안내할 연락처. 아직 입력하지 않았으면 {@code null}. */
    public PublicFormContacts.@Nullable Contact formContact() {
        return PublicFormContacts.Contact.of(PublicFormContacts.Owner.BUSINESS, settings.get(PHONE_NUMBER),
                settings.get(EMAIL_ADDRESS));
    }

    /**
     * 값을 저장한다. 꼭 표시해야 하는 칸은 모두 있어야 한다. 바뀐 키마다 설정 저장소가 감사 로그를 남긴다.
     *
     * @throws InvalidInputException
     *             꼭 있어야 하는 칸이 비었거나, 길거나, 모양이 맞지 않을 때
     * @throws ConflictException
     *             화면이 읽은 뒤 다른 사람이 먼저 바꿨을 때
     */
    @Transactional
    public BusinessInfoView update(BusinessInfoUpdateRequest request) {
        MailOrderReport report = request.mailOrderReport();
        PurchaseSafety safety = sellsGoods ? request.purchaseSafety() : null;
        boolean reported = report == MailOrderReport.REPORTED;
        boolean joined = safety != null && safety != PurchaseSafety.NOT_APPLICABLE;
        boolean deposit = safety == PurchaseSafety.DEPOSIT;
        Map<SettingKey<String>, String> values = new LinkedHashMap<>();
        values.put(REPRESENTATIVE, strip(request.representative()));
        values.put(ADDRESS, strip(request.address()));
        values.put(COMPLAINT_ADDRESS, strip(request.complaintAddress()));
        values.put(PHONE_NUMBER, strip(request.phone()));
        values.put(EMAIL_ADDRESS, strip(request.email()));
        values.put(REGISTRATION, strip(request.registrationNumber()));
        values.put(MAIL_ORDER, report == null ? "" : report.name());
        // 고른 것에 딸리지 않는 칸의 값은 버린다: 면제인데 신고번호가 남아 있으면 나중에 틀린 번호가 표시된다
        values.put(MAIL_ORDER_NUMBER, reported ? strip(request.mailOrderNumber()) : "");
        values.put(MAIL_ORDER_AGENCY, reported ? strip(request.mailOrderAgency()) : "");
        values.put(HOSTING_PROVIDER, strip(request.hostingProvider()));
        values.put(SAFETY, safety == null ? "" : safety.name());
        values.put(SAFETY_PROVIDER, joined ? strip(request.purchaseSafetyProvider()) : "");
        values.put(SAFETY_REGISTRATION, deposit ? strip(request.purchaseSafetyRegistration()) : "");
        values.put(SAFETY_URL, joined ? strip(request.purchaseSafetyUrl()) : "");

        List<FieldMessage> errors = new ArrayList<>();
        for (Field field : FIELDS) {
            String value = values.getOrDefault(field.key(), "");
            String problem = value.isEmpty()
                    ? required(field.key(), reported, joined, deposit) ? "required" : null
                    : problem(field, value);
            if (problem != null) {
                errors.add(FieldMessage.of(field.name(), ERROR + problem, field.max()));
            }
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        if (!version().equals(request.version())) {
            throw new ConflictException();
        }
        values.computeIfPresent(REGISTRATION, (key, value) -> value.replace("-", ""));
        for (Map.Entry<SettingKey<String>, String> entry : values.entrySet()) {
            store(entry.getKey(), entry.getValue());
        }
        return view();
    }

    /** 점검 알림: 비어 있는 칸이 있거나({@code missing}) 통신판매업 신고를 아직 하지 않았으면({@code not-reported}) 하나. */
    @Transactional(readOnly = true)
    public List<ReviewAlert> reviewAlerts() {
        return switch (state()) {
            case MISSING -> List.of(ReviewAlert.of(SalesReviewAlertType.BUSINESS_INFO_MISSING, "missing"));
            case NOT_REPORTED -> List.of(ReviewAlert.of(SalesReviewAlertType.BUSINESS_INFO_MISSING, "not-reported"));
            case COMPLETE -> List.of();
        };
    }

    /** 지금 적용되는 호스팅서비스 제공자: 관리자가 저장한 값, 없으면 설정 파일의 값. 둘 다 없으면 빈 글. */
    String hostingProvider() {
        String stored = settings.get(HOSTING_PROVIDER);
        if (!stored.isEmpty()) {
            return stored;
        }
        return configuredHostingProvider == null ? "" : configuredHostingProvider;
    }

    /** 통신판매업 신고. 선택하지 않았으면 {@code null}. */
    @Nullable
    MailOrderReport mailOrderReport() {
        String name = settings.get(MAIL_ORDER);
        return name.isEmpty() ? null : MailOrderReport.valueOf(name);
    }

    /** 구매안전서비스의 가입 상태. 배송하는 물건을 팔지 않거나 선택하지 않았으면 {@code null}. */
    public @Nullable PurchaseSafety purchaseSafety() {
        String name = settings.get(SAFETY);
        return !sellsGoods || name.isEmpty() ? null : PurchaseSafety.valueOf(name);
    }

    private PublicBusinessInfo.@Nullable MailOrder mailOrder() {
        MailOrderReport report = mailOrderReport();
        if (report == MailOrderReport.REPORTED) {
            return new PublicBusinessInfo.MailOrder(false, settings.get(MAIL_ORDER_NUMBER),
                    settings.get(MAIL_ORDER_AGENCY));
        }
        return report == MailOrderReport.EXEMPT ? new PublicBusinessInfo.MailOrder(true, null, null) : null;
    }

    private PublicBusinessInfo.@Nullable SafePurchase safePurchase() {
        PurchaseSafety safety = purchaseSafety();
        if (safety == null || safety == PurchaseSafety.NOT_APPLICABLE) {
            return null;
        }
        return new PublicBusinessInfo.SafePurchase(settings.get(SAFETY_PROVIDER),
                safety == PurchaseSafety.DEPOSIT ? settings.get(SAFETY_REGISTRATION) : null, settings.get(SAFETY_URL));
    }

    private void store(SettingKey<String> key, String value) {
        SettingValue<String> before = settings.find(key, null);
        SettingChange change = SettingChange.withoutReason()
                .expectingVersion(before.version());
        if (!value.isEmpty()) {
            settings.set(key, null, value, change);
        } else if (before.stored()) {
            settings.reset(key, null, change);
        }
    }

    private boolean required(SettingKey<String> key, boolean reported, boolean joined, boolean deposit) {
        if (key == COMPLAINT_ADDRESS) {
            return false;
        }
        if (key == MAIL_ORDER_NUMBER || key == MAIL_ORDER_AGENCY) {
            return reported;
        }
        if (key == SAFETY) {
            return sellsGoods;
        }
        if (key == SAFETY_PROVIDER || key == SAFETY_URL) {
            return joined;
        }
        return key != SAFETY_REGISTRATION || deposit;
    }

    /** 값의 잘못({@code kasl.sales.business.error.*}의 끝 이름). 맞으면 {@code null}. */
    private static @Nullable String problem(Field field, String value) {
        SettingKey<String> key = field.key();
        if (value.length() > field.max()) {
            return "too-long";
        }
        if (FORBIDDEN.matcher(value)
                .find()) {
            return "characters";
        }
        if (key == PHONE_NUMBER && !PHONE.matcher(value)
                .matches()) {
            return "phone";
        }
        if (key == EMAIL_ADDRESS && !EMAIL.matcher(value)
                .matches()) {
            return "email";
        }
        if (key == REGISTRATION && !validRegistrationNumber(value)) {
            return "registration-number";
        }
        return key == SAFETY_URL && !validUrl(value) ? "url" : null;
    }

    /** 사업자등록번호의 모양과 검증 숫자. 붙임표는 있어도 없어도 된다. */
    public static boolean validRegistrationNumber(String value) {
        if (!REGISTRATION_NUMBER.matcher(value)
                .matches()) {
            return false;
        }
        String digits = value.replace("-", "");
        int sum = 0;
        for (int index = 0; index < CHECK_WEIGHTS.length; index++) {
            sum += (digits.charAt(index) - '0') * CHECK_WEIGHTS[index];
        }
        sum += (digits.charAt(8) - '0') * 5 / 10;
        return (10 - sum % 10) % 10 == digits.charAt(9) - '0';
    }

    private static boolean validUrl(String value) {
        try {
            URI uri = new URI(value);
            return uri.getHost() != null
                    && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()));
        } catch (URISyntaxException e) {
            return false;
        }
    }

    private static String dashed(String digits) {
        return digits.length() == 10
                ? digits.substring(0, 3) + '-' + digits.substring(3, 5) + '-' + digits.substring(5)
                : digits;
    }

    /** 화면이 읽은 값의 표시: 키마다 저장 버전을 이은 글. 화면이 읽은 뒤 누가 바꾸면 달라진다. */
    private String version() {
        StringBuilder version = new StringBuilder();
        for (Field field : FIELDS) {
            if (!version.isEmpty()) {
                version.append('.');
            }
            version.append(settings.find(field.key(), null)
                    .version());
        }
        return version.toString();
    }

    private static SettingKey<String> key(String name, int max) {
        return SettingKey.builder(PREFIX + name, SettingTypes.STRING, "")
                .group(SettingGroup.BASIC)
                .access(SettingAccess.superAdmin())
                .readOnly()
                .validator(value -> value.length() > max ? ERROR + "too-long" : null)
                .build();
    }

    private static String strip(@Nullable String value) {
        return value == null ? "" : value.strip();
    }

    /**
     * 저장하는 칸.
     *
     * @param key
     *            설정 키
     * @param name
     *            요청과 화면의 칸 이름
     * @param max
     *            최대 길이
     */
    private record Field(SettingKey<String> key, String name, int max) {
    }
}

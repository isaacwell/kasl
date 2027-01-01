package dev.isaacwell.kasl.forms;

import java.time.Period;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 사이트가 등록하는 공개 폼 하나 ({@code docs/recipes/public-screen.md} "공개 폼"). 사이트는 화면과 항목만 정하고 동의·국외 이전 근거·보관·파기·열람 기록은 코어가 맡는다.
 *
 * <pre>
 * &#64;Bean
 * PublicForm inquiryForm() {
 *     return PublicForm.builder("inquiry", "site.form.inquiry.label")
 *             .field(FormField.text("name", "site.form.inquiry.name").asRequired().asPersonalData())
 *             .field(FormField.email("email", "site.form.inquiry.email").asRequired())
 *             .field(FormField.text("title", "site.form.inquiry.title").asRequired().withMaxLength(100).asListColumn())
 *             .field(FormField.multiline("message", "site.form.inquiry.message").asRequired())
 *             .purpose("site.form.inquiry.purpose")
 *             .retention(Period.ofYears(1))
 *             .alternativeContact("site.form.inquiry.alternative")
 *             .notify("office@example.org")
 *             .replyable()
 *             .page("/inquiry")
 *             .build();
 * }
 * </pre>
 *
 * @param key
 *            폼 이름. 공개 API의 주소({@code /api/public/forms/<key>})와 관리자 메뉴 키({@code form-<key>})에 쓴다
 * @param labelKey
 *            폼의 이름(관리자 메뉴와 화면의 제목)의 메시지 키
 * @param fields
 *            항목들(화면에 그리는 순서)
 * @param purposeKey
 *            수집·이용 목적의 메시지 키
 * @param retention
 *            보유 기간. 받은 때부터 이 기간이 지나면 야간 작업이 파기한다
 * @param transferBasis
 *            이 폼의 정보를 받는 근거이자, 국외로 이전될 때의 근거. 국외로 이전하는지와 그 안내는 시행 중인 처리방침이 정하므로 폼에 적지 않는다
 * @param contractCategory
 *            근거가 계약일 때의 분류. 동의면 {@code null}
 * @param contractReason
 *            근거를 계약으로 둔 사유(개발자와 점검자가 읽는 글). 동의면 {@code null}
 * @param alternativeContactKey
 *            동의하지 않는 방문자에게 안내할 다른 연락 방법(전화, 이메일)의 메시지 키. 개인정보를 받고 근거가 동의면 꼭 있어야 한다. 국외 이전은 운영 중에 처리방침으로 정해지므로 이전이 없는
 *            사이트도 적어 둔다. 관리자가 저장한 연락처로 안내하는 폼은 {@link #SETTINGS_CONTACT}다
 * @param preContract
 *            "계약 체결 과정"의 폼인지(상담·견적 등). 계약이 맺어지지 않으면 관리자가 바로 지운다. 처리하지 않은 제출도 보유 기간이 지나면 파기하고, 보유 기간이 권장 값
 *            {@link #PRE_CONTRACT_RETENTION_RECOMMENDED}(30일)보다 길면 시작 로그와 점검 알림으로 경고한다
 * @param notifyRecipients
 *            제출을 알릴 이메일 주소. 알림 메일에는 제출 내용을 넣지 않는다(관리자 화면에서 보게 한다)
 * @param replyable
 *            관리자가 답변을 쓰는 폼(1:1 문의)인지. 답변을 쓰면 상태가 "답변 완료"가 되고 문의자에게 알림 메일이 간다. 로그인한 회원이 낸 문의는 내 정보의 "내 문의"에서, 비회원의 문의는
 *            알림 메일의 기한 있는 링크로 본다. 비회원에게 알릴 주소는 필수 이메일 항목({@link #replyEmailField()})이다
 * @param page
 *            이 폼이 있는 공개 화면의 경로(언어 접두어 없이 {@code /contact}처럼). 코어는 사이트의 화면 주소를 모르므로 사이트가 알려 준다. 답변 보기 화면이 "다시 문의하기" 링크를
 *            이 경로로 그린다. 없으면 그 링크를 그리지 않는다
 */
public record PublicForm(String key, String labelKey, List<FormField> fields, String purposeKey, Period retention,
        TransferBasis transferBasis, @Nullable ContractCategory contractCategory, @Nullable String contractReason,
        @Nullable String alternativeContactKey, boolean preContract,
        List<String> notifyRecipients, boolean replyable, @Nullable String page) {

    /** 공개 API의 주소 앞부분. 폼 정의는 {@code /api/public/forms/<key>}다. */
    public static final String PUBLIC_API_PREFIX = "/api/public/forms/";

    /** 관리자 메뉴 키의 접두어. */
    public static final String MENU_PREFIX = "form-";

    /**
     * 비회원이 답변을 보는 공개 화면의 경로. 메일의 링크는 {@code <사이트><언어 접두어>/form-reply#<토큰>}이고, 토큰 없이 열면 링크를 다시 받는 화면이다.
     */
    public static final String REPLY_PAGE = "/form-reply";

    /**
     * "계약 체결 과정" 폼의 보유 기간의 권장 값. 개인정보 보호법 제15조 ① 4호 해설은 계약이 맺어지지 않으면 받은 정보를 파기하라고 하고 일수는 정하지 않는다. 30일은 KASL의 권장 값이라 더
     * 길게 두어도 등록을 막지 않고 경고만 한다.
     */
    public static final Period PRE_CONTRACT_RETENTION_RECOMMENDED = Period.ofDays(30);

    /** 접수 목록에 보일 항목({@link FormField#asListColumn()})의 최대 수. 목록은 접수를 가려 고르는 데 필요한 항목만 싣는다. */
    public static final int MAX_LIST_COLUMNS = 2;

    /**
     * 관리자가 저장한 연락처로 안내한다는 뜻의 메시지 키({@link Builder#alternativeContactFromSettings()}). 이 키의 문구는 저장한 연락처가 없을 때의 안내다.
     */
    public static final String SETTINGS_CONTACT = "kasl.forms.alternative.settings";

    private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9-]{0,39}");

    private static final Pattern EMAIL = Pattern.compile("[^@\\s<>]+@[^@\\s<>]+");

    /** 공개 화면의 경로: {@code /}로 시작하고 소문자·숫자·붙임표·밑줄의 세그먼트를 {@code /}로 잇는다(주소 바깥이나 다른 사이트로 가지 않는다). */
    private static final Pattern PAGE = Pattern.compile("(/[a-z0-9][a-z0-9_-]*)+");

    /**
     * 정의를 검증한다. 어긋나면 앱이 시작하지 않는다.
     */
    public PublicForm {
        if (!KEY.matcher(key)
                .matches()) {
            throw new IllegalArgumentException("폼 이름은 소문자로 시작하고 소문자, 숫자, 붙임표만 사용할 수 있습니다: " + key);
        }
        fields = List.copyOf(fields);
        notifyRecipients = List.copyOf(notifyRecipients);
        if (fields.isEmpty()) {
            throw new IllegalArgumentException("폼에는 항목이 하나 이상 있어야 합니다: " + key);
        }
        Set<String> names = new HashSet<>();
        for (FormField field : fields) {
            if (!names.add(field.name())) {
                throw new IllegalArgumentException("폼 " + key + "에 같은 이름의 항목이 둘 있습니다: " + field.name());
            }
        }
        if (fields.stream()
                .filter(FormField::listColumn)
                .count() > MAX_LIST_COLUMNS) {
            throw new IllegalArgumentException(
                    "폼 " + key + ": 접수 목록에 표시할 항목(asListColumn)은 " + MAX_LIST_COLUMNS + "개까지입니다");
        }
        if (retention.isNegative() || retention.isZero()) {
            throw new IllegalArgumentException("폼 " + key + "의 보유 기간이 없습니다");
        }
        if (transferBasis == TransferBasis.CONTRACT) {
            if (contractCategory == null || contractReason == null || contractReason.isBlank()) {
                throw new IllegalArgumentException(
                        "폼 " + key + ": 근거를 계약(contract)으로 두려면 분류와 사유를 작성해야 합니다");
            }
        } else {
            if (contractCategory != null || contractReason != null) {
                throw new IllegalArgumentException("폼 " + key + ": 근거가 동의인 폼에는 계약 분류와 사유를 작성하지 않습니다");
            }
        }
        boolean personal = fields.stream()
                .anyMatch(FormField::personalData);
        if (personal && transferBasis == TransferBasis.CONSENT
                && (alternativeContactKey == null || alternativeContactKey.isBlank())) {
            throw new IllegalArgumentException(
                    "폼 " + key + ": 동의를 받는 폼에는 동의하지 않는 방문자에게 안내할 다른 연락 방법이 있어야 합니다");
        }
        for (String recipient : notifyRecipients) {
            if (!EMAIL.matcher(recipient)
                    .matches()) {
                throw new IllegalArgumentException("폼 " + key + "의 알림 받는 주소가 이메일 주소가 아닙니다");
            }
        }
        if (page != null && !PAGE.matcher(page)
                .matches()) {
            throw new IllegalArgumentException(
                    "폼 " + key + "의 화면 경로는 /로 시작하는 사이트 안의 경로(소문자, 숫자, 붙임표, 밑줄)여야 합니다: " + page);
        }
        if (replyable) {
            long emails = fields.stream()
                    .filter(field -> field.type() == FormFieldType.EMAIL && field.required())
                    .count();
            if (emails != 1) {
                throw new IllegalArgumentException(
                        "폼 " + key + ": 답변하는 폼(replyable)에는 답변을 알릴 필수 이메일 항목이 꼭 하나 있어야 합니다");
            }
        }
    }

    /**
     * 답변을 알릴 이메일 항목의 이름: 답변하는 폼의 하나뿐인 필수 이메일 항목. 답변하지 않는 폼이면 {@code null}.
     */
    public @Nullable String replyEmailField() {
        if (!replyable) {
            return null;
        }
        return fields.stream()
                .filter(field -> field.type() == FormFieldType.EMAIL && field.required())
                .map(FormField::name)
                .findFirst()
                .orElse(null);
    }

    /**
     * 관리자의 접수 목록에 값을 보이는 항목들(정의한 순서).
     */
    public List<FormField> listColumns() {
        return fields.stream()
                .filter(FormField::listColumn)
                .toList();
    }

    /**
     * 목록에서 관리자가 가릴 수 있는 항목들: 접수 목록에 보이는 한 줄 글 항목(방문자가 자유롭게 쓴 글). 선택·예/아니요 항목은 정해진 선택지라 가리지 않는다.
     */
    public List<FormField> hideableListColumns() {
        return fields.stream()
                .filter(field -> field.listColumn() && field.type() == FormFieldType.TEXT)
                .toList();
    }

    /**
     * 정의를 만들기 시작한다.
     */
    public static Builder builder(String key, String labelKey) {
        return new Builder(key, labelKey);
    }

    /**
     * 개인정보를 받는 폼인지.
     */
    public boolean collectsPersonalData() {
        return fields.stream()
                .anyMatch(FormField::personalData);
    }

    /**
     * 제출할 때 동의를 받아야 하는지. 개인정보를 받고 근거가 동의인 폼이다. 국외 이전 동의는 시행 중인 처리방침에 이 폼에 닿는 국외 이전이 있을 때만 함께 받는다.
     */
    public boolean consentRequired() {
        return collectsPersonalData() && transferBasis == TransferBasis.CONSENT;
    }

    /**
     * 폼 정의를 내주는 공개 API의 주소({@code /api/public/forms/<key>}). 폼이 든 화면의 {@code PublicPageProvider}가 초기 데이터의 주소를 만들 때 쓴다:
     * {@code request.apiUrl(PublicForm.publicApiPath("contact"))}.
     */
    public static String publicApiPath(String key) {
        return PUBLIC_API_PREFIX + key;
    }

    /**
     * 이 폼의 관리자 메뉴 키.
     */
    public String menu() {
        return MENU_PREFIX + key;
    }

    /**
     * 폼 정의를 만드는 빌더.
     */
    public static final class Builder {

        private final String key;

        private final String labelKey;

        private final List<FormField> fields = new ArrayList<>();

        private @Nullable String purposeKey;

        private @Nullable Period retention;

        private TransferBasis transferBasis = TransferBasis.CONSENT;

        private @Nullable ContractCategory contractCategory;

        private @Nullable String contractReason;

        private @Nullable String alternativeContactKey;

        private boolean preContract;

        private final List<String> notifyRecipients = new ArrayList<>();

        private boolean replyable;

        private @Nullable String page;

        private Builder(String key, String labelKey) {
            this.key = key;
            this.labelKey = labelKey;
        }

        /** 항목 하나를 더한다(더한 순서가 화면의 순서다). */
        public Builder field(FormField field) {
            fields.add(field);
            return this;
        }

        /** 수집·이용 목적의 메시지 키. */
        public Builder purpose(String messageKey) {
            this.purposeKey = messageKey;
            return this;
        }

        /** 보유 기간. */
        public Builder retention(Period period) {
            this.retention = period;
            return this;
        }

        /**
         * 정보를 받는 근거와 국외 이전의 근거를 계약으로 둔다. 계약 체결·이행에 해당하는 폼만 쓸 수 있다.
         *
         * @param reason
         *            그렇게 본 사유
         */
        public Builder contractBasis(ContractCategory category, String reason) {
            this.transferBasis = TransferBasis.CONTRACT;
            this.contractCategory = category;
            this.contractReason = reason;
            return this;
        }

        /** 동의하지 않는 방문자에게 안내할 다른 연락 방법의 메시지 키. 관리자가 저장한 연락처를 쓰려면 {@link #alternativeContactFromSettings()}. */
        public Builder alternativeContact(String messageKey) {
            this.alternativeContactKey = messageKey;
            return this;
        }

        /**
         * 동의하지 않는 방문자에게 관리자가 사이트에 저장한 연락처를 안내한다. 같은 연락처를 문구 파일에 다시 작성하지 않고, 관리자가 변경하면 폼의 안내도 바로 변경된다.
         *
         * <p>
         * 판매하는 사이트는 사업자 정보의 전화번호와 이메일이다. 판매하지 않거나 사업자 정보를 아직 입력하지 않았으면 처리방침에 적는 개인정보 보호책임자의 전화번호와 이메일이다. 둘 다 없으면 처리방침에
         * 기재된 연락처를 이용하라고 안내한다.
         */
        public Builder alternativeContactFromSettings() {
            this.alternativeContactKey = SETTINGS_CONTACT;
            return this;
        }

        /** "계약 체결 과정"의 폼으로 표시한다. */
        public Builder preContract() {
            this.preContract = true;
            return this;
        }

        /** 제출을 알릴 이메일 주소를 더한다. */
        public Builder notify(String... recipients) {
            notifyRecipients.addAll(List.of(recipients));
            return this;
        }

        /**
         * 관리자가 답변을 쓰는 폼(1:1 문의)으로 둔다. 필수 이메일 항목이 꼭 하나 있어야 한다: 비회원에게 답변을 알릴 주소다.
         */
        public Builder replyable() {
            this.replyable = true;
            return this;
        }

        /**
         * 이 폼이 있는 공개 화면의 경로(언어 접두어 없이, {@code /contact}). 답변 보기 화면의 "다시 문의하기" 링크가 이리로 간다.
         */
        public Builder page(String path) {
            this.page = path;
            return this;
        }

        /**
         * 정의를 만든다.
         *
         * @throws IllegalArgumentException
         *             목적이나 보유 기간이 없거나 규칙에 어긋날 때
         */
        public PublicForm build() {
            String purpose = purposeKey;
            Period period = retention;
            if (purpose == null || period == null) {
                throw new IllegalArgumentException("폼 " + key + "에 목적과 보유 기간이 있어야 합니다");
            }
            return new PublicForm(key, labelKey, fields, purpose, period, transferBasis, contractCategory,
                    contractReason, alternativeContactKey, preContract, notifyRecipients,
                    replyable, page);
        }
    }
}

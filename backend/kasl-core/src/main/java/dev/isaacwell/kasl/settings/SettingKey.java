package dev.isaacwell.kasl.settings;

import dev.isaacwell.kasl.compliance.ComplianceCheck;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.bind.Binder;

/**
 * 설정 저장소의 키 정의.
 *
 * <p>
 * 키는 코드에 상수로 두고 {@link SettingDefinitions} 빈으로 등록한다. 등록하지 않은 키는 읽을 수도 저장할 수도 없다. 값의 형식, 검증, 기본값, 권한, 감사 규칙이 정의 한 곳에
 * 모인다.
 *
 * <pre>
 * public static final SettingKey&lt;Period&gt; ACCESS_REVIEW_INTERVAL = SettingKey
 *         .builder("kasl.review.access-interval", SettingTypes.PERIOD, ComplianceDefaults.ACCESS_REVIEW_INTERVAL)
 *         .access(SettingAccess.superAdmin())
 *         .group(SettingGroup.REVIEW)
 *         .requiresReason()
 *         .compliance(value -&gt; List.of(ComplianceCheck.atMost("kasl.review.access-interval", "R-SAFE 제8조 ②", value,
 *                 ComplianceDefaults.ACCESS_REVIEW_INTERVAL)))
 *         .build();
 * </pre>
 *
 * <p>
 * 비밀 값(토큰, 비밀번호)은 설정 저장소에 두지 않는다. 변경 전후 값이 감사 로그에 남는다.
 *
 * @param <T>
 *            값의 타입
 */
public final class SettingKey<T> {

    /** 키 이름으로 쓸 수 있는 모양(예: {@code kasl.review.access-interval}). */
    public static final Pattern NAME_PATTERN = Pattern.compile("[a-z][a-z0-9]*([.-][a-z0-9]+)*");

    private static final String TOO_LONG = "kasl.settings.error.too-long";

    private final String name;

    private final SettingType<T> type;

    private final T defaultValue;

    private final boolean localized;

    private final SettingAccess access;

    private final boolean requiresReauthentication;

    private final boolean requiresReason;

    private final boolean internal;

    private final boolean readOnly;

    private final boolean required;

    private final @Nullable Integer maxLength;

    private final SettingValidator<T> validator;

    private final Function<T, List<ComplianceCheck>> compliance;

    private final SettingGroup group;

    private final @Nullable Function<Binder, T> defaultSource;

    private final @Nullable Long min;

    private final @Nullable Long max;

    private final @Nullable String screen;

    private final @Nullable Function<T, @Nullable SettingSummary> summary;

    private final @Nullable SettingForm form;

    private SettingKey(Builder<T> builder) {
        this.name = builder.name;
        this.type = builder.type;
        this.defaultValue = builder.defaultValue;
        this.localized = builder.localized;
        this.access = builder.access;
        this.requiresReauthentication = builder.requiresReauthentication;
        this.requiresReason = builder.requiresReason;
        this.internal = builder.internal;
        this.readOnly = builder.readOnly;
        this.required = builder.required;
        this.maxLength = builder.maxLength;
        this.validator = builder.validator;
        this.compliance = builder.compliance;
        this.group = builder.group;
        this.defaultSource = builder.defaultSource;
        this.min = builder.min;
        this.max = builder.max;
        this.screen = builder.screen;
        this.summary = builder.summary;
        this.form = builder.form;
    }

    /**
     * 키 정의를 만들기 시작한다.
     *
     * @param name
     *            키 이름. 코어는 {@code kasl.}로, 사이트는 자기 기능 이름으로 시작한다
     * @param type
     *            값의 형식
     * @param defaultValue
     *            저장된 값이 없을 때의 값
     */
    public static <T> Builder<T> builder(String name, SettingType<T> type, T defaultValue) {
        if (!NAME_PATTERN.matcher(name)
                .matches()) {
            throw new IllegalArgumentException("설정 키 이름은 소문자·숫자와 점·붙임표만 사용할 수 있습니다: " + name);
        }
        return new Builder<>(name, type, defaultValue);
    }

    /**
     * 키 이름. DB의 {@code key} 열에 그대로 들어간다.
     */
    public String name() {
        return name;
    }

    /**
     * 값의 형식.
     */
    public SettingType<T> type() {
        return type;
    }

    /**
     * 코드에 적은 기본값. 설정 파일에서 기본값을 읽는 키({@link #defaultSource()})는 실제로 쓰는 기본값이 다를 수 있다: 저장된 값이 없을 때 실제로 쓰는 값은
     * {@link Settings#defaultValue(SettingKey)}다.
     */
    public T defaultValue() {
        return defaultValue;
    }

    /**
     * 기본값을 설정 파일(yaml 등)에서 읽는 함수. 없으면 {@code null}이고 코드의 기본값({@link #defaultValue()})을 쓴다.
     */
    public @Nullable Function<Binder, T> defaultSource() {
        return defaultSource;
    }

    /**
     * 받는 가장 작은 값(정수 형식). 화면이 입력 칸 옆에 범위를 보인다. 없으면 {@code null}.
     */
    public @Nullable Long min() {
        return min;
    }

    /**
     * 받는 가장 큰 값(정수 형식). 없으면 {@code null}.
     */
    public @Nullable Long max() {
        return max;
    }

    /**
     * 이 키를 바꾸는 전용 화면의 관리자 주소(관리자 주소 아래, 예: {@code /ai/glossary}). 사이트 설정 화면이 그 화면으로 가는 링크를 둔다. 없으면 {@code null}.
     */
    public @Nullable String screen() {
        return screen;
    }

    /**
     * 값을 화면에 한 줄로 보이는 글. 없으면 {@code null}이고 화면은 값을 그대로 보인다.
     */
    public @Nullable SettingSummary summarize(T value) {
        return summary == null ? null : summary.apply(value);
    }

    /**
     * 여러 키를 한 번에 저장하는 묶음 폼. 없으면 {@code null}.
     */
    public @Nullable SettingForm form() {
        return form;
    }

    /**
     * 언어별로 값을 따로 갖는지(화면에 보이는 문구).
     */
    public boolean localized() {
        return localized;
    }

    /**
     * 바꿀 수 있는 권한.
     */
    public SettingAccess access() {
        return access;
    }

    /**
     * 바꾸기 전에 재인증이 필요한지. 관리자 API 계층이 검사한다.
     */
    public boolean requiresReauthentication() {
        return requiresReauthentication;
    }

    /**
     * 바꿀 때 사유가 필요한지. {@link Settings}가 검사한다.
     */
    public boolean requiresReason() {
        return requiresReason;
    }

    /**
     * 코드만 읽고 쓰는 내부 상태인지. 사이트 설정 API({@code /api/admin/settings})는 이런 키를 목록에 내놓지 않고 바꾸지도 못하게 한다.
     */
    public boolean internal() {
        return internal;
    }

    /**
     * 사이트 설정 API({@code /api/admin/settings})로는 볼 수만 있고 바꿀 수 없는지. 바꾸기 전에 그 값만의 검사가 필요해 전용 API를 둔 키다(예: "관리자 접속은 국내
     * IP만"은 지금 접속한 IP가 막히지 않는지 먼저 본다). 묶음 폼({@link #form()})의 키도 그렇다: 폼의 저장 API로만 바꾼다. 코드의 {@link Settings#set}은 막지
     * 않는다.
     */
    public boolean readOnly() {
        return readOnly || form != null;
    }

    /**
     * 꼭 채워야 하는 값인지. 사이트 설정 화면이 값이 비어 있을 때 경고("입력하지 않음 (필수)")로 보인다. 아니면 비어 있어도 중립 표시("입력하지 않음")다. 한 번 정한 값은 비울 수 없다:
     * {@link Settings}가 빈 글의 저장과, 기본값이 빈 키의 되돌리기를 거부한다(언어별 값이면 기본 언어의 값만 그렇다).
     */
    public boolean required() {
        return required;
    }

    /**
     * 글 값의 최대 길이(글자 수). 없으면 {@code null}.
     */
    public @Nullable Integer maxLength() {
        return maxLength;
    }

    /**
     * 값을 검사한다.
     *
     * @return 받아들일 수 없는 값이면 이유의 메시지 키, 괜찮으면 {@code null}
     */
    public @Nullable String validate(T value) {
        SettingProblem problem = problem(value);
        return problem == null ? null : problem.messageKey();
    }

    /**
     * 값을 검사한다. 길이 한도를 먼저 보고 {@link Builder#validator}의 검사를 돌린다.
     *
     * @return 받아들일 수 없는 값이면 이유(메시지 키와 자리 값), 괜찮으면 {@code null}
     */
    public @Nullable SettingProblem problem(T value) {
        if (maxLength != null && value instanceof String text && text.length() > maxLength) {
            return new SettingProblem(TOO_LONG, List.of(maxLength));
        }
        String messageKey = validator.validate(value);
        return messageKey == null ? null : new SettingProblem(messageKey, List.of());
    }

    /**
     * 이 값으로 했을 때의 법정 기준 검사. 기준이 없는 키는 빈 목록.
     */
    public List<ComplianceCheck> complianceChecks(T value) {
        return compliance.apply(value);
    }

    /**
     * 사이트 설정 화면에서 이 키가 들어가는 묶음(탭). 붙이지 않았으면 {@link SettingGroup#OTHER}다.
     */
    public SettingGroup group() {
        return group;
    }

    @Override
    public String toString() {
        return "SettingKey[" + name + "]";
    }

    /**
     * {@link SettingKey}를 만든다.
     *
     * @param <T>
     *            값의 타입
     */
    public static final class Builder<T> {

        private final String name;

        private final SettingType<T> type;

        private final T defaultValue;

        private boolean localized;

        private SettingAccess access = SettingAccess.superAdmin();

        private boolean requiresReauthentication;

        private boolean requiresReason;

        private boolean internal;

        private boolean readOnly;

        private boolean required;

        private @Nullable Integer maxLength;

        private SettingValidator<T> validator = value -> null;

        private Function<T, List<ComplianceCheck>> compliance = value -> List.of();

        private SettingGroup group = SettingGroup.OTHER;

        private @Nullable Function<Binder, T> defaultSource;

        private @Nullable Long min;

        private @Nullable Long max;

        private @Nullable String screen;

        private @Nullable Function<T, @Nullable SettingSummary> summary;

        private @Nullable SettingForm form;

        private Builder(String name, SettingType<T> type, T defaultValue) {
            this.name = name;
            this.type = type;
            this.defaultValue = defaultValue;
        }

        /**
         * 언어별로 값을 따로 갖는다. 값이 없는 언어는 기본 언어의 값을 쓴다.
         */
        public Builder<T> localized() {
            this.localized = true;
            return this;
        }

        /**
         * 바꿀 수 있는 권한. 적지 않으면 최고관리자 전용이다(빠뜨렸을 때 더 닫힌 쪽).
         */
        public Builder<T> access(SettingAccess access) {
            this.access = access;
            return this;
        }

        /**
         * 바꾸기 전에 재인증을 요구한다(보안 설정).
         */
        public Builder<T> requiresReauthentication() {
            this.requiresReauthentication = true;
            return this;
        }

        /**
         * 바꿀 때 사유를 요구한다.
         */
        public Builder<T> requiresReason() {
            this.requiresReason = true;
            return this;
        }

        /**
         * 코드만 읽고 쓰는 내부 상태로 표시한다(예: "앞단 설정 반영 대기"). 사이트 설정 API에 나오지 않는다.
         */
        public Builder<T> internal() {
            this.internal = true;
            return this;
        }

        /**
         * 사이트 설정 API로는 볼 수만 있게 한다. 전용 API가 따로 검사하고 바꾸는 키에 붙인다.
         */
        public Builder<T> readOnly() {
            this.readOnly = true;
            return this;
        }

        /**
         * 꼭 채워야 하는 값으로 표시한다. 비어 있으면 사이트 설정 화면이 경고로 보이고, 한 번 정한 값은 비울 수 없다({@link SettingKey#required()}).
         */
        public Builder<T> required() {
            this.required = true;
            return this;
        }

        /**
         * 글 값의 최대 길이(글자 수). 넘으면 몇 자까지인지 알리며 거부한다.
         */
        public Builder<T> maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /**
         * 값 검증을 정한다.
         */
        public Builder<T> validator(SettingValidator<T> validator) {
            this.validator = validator;
            return this;
        }

        /**
         * 법정 기준 검사를 정한다. {@code ComplianceDefaults}의 하한보다 느슨한 값은 저장할 수 없다.
         */
        public Builder<T> compliance(Function<T, List<ComplianceCheck>> compliance) {
            this.compliance = compliance;
            return this;
        }

        /**
         * 사이트 설정 화면에서 이 키가 들어갈 묶음(탭). 적지 않으면 "기타"({@link SettingGroup#OTHER})에 들어간다.
         */
        public Builder<T> group(SettingGroup group) {
            this.group = group;
            return this;
        }

        /**
         * 저장된 값이 없을 때 쓸 값을 설정 파일(yaml 등)에서 읽는다. 앱이 시작할 때 한 번 부르고, 그 값을 서버의 판정·사이트 설정 API의 기본값·[기본값으로] 확인창이 모두
         * 쓴다({@link Settings#defaultValue(SettingKey)}). 그 값이 검증이나 법정 기준을 지키지 못하면 앱이 시작하지 않는다.
         *
         * <pre>
         * .defaultFrom(binder -&gt; binder.bindOrCreate("kasl.seo", KaslProperties.Seo.class).aiCrawlers())
         * </pre>
         */
        public Builder<T> defaultFrom(Function<Binder, T> source) {
            this.defaultSource = source;
            return this;
        }

        /**
         * 정수 값의 범위를 화면에 알린다(입력 칸의 범위 안내). 검사는 {@link #validator}가 한다. 단위는 문구 사전의 {@code kasl.settings.key.<키>.unit}에
         * 둔다.
         */
        public Builder<T> range(long min, long max) {
            if (min > max) {
                throw new IllegalArgumentException("설정 키의 범위가 뒤집혔습니다: " + name);
            }
            this.min = min;
            this.max = max;
            return this;
        }

        /**
         * 이 키를 바꾸는 전용 화면의 관리자 주소(예: {@code /ai/glossary}). 보통 {@link #readOnly()}와 함께 쓴다.
         */
        public Builder<T> screen(String path) {
            if (!path.startsWith("/")) {
                throw new IllegalArgumentException("전용 화면 주소는 /로 시작해야 합니다: " + path);
            }
            this.screen = path;
            return this;
        }

        /**
         * 값을 화면에 한 줄로 보이는 글을 정한다(읽기 전용 키의 요약).
         */
        public Builder<T> summary(Function<T, @Nullable SettingSummary> summary) {
            this.summary = summary;
            return this;
        }

        /**
         * 여러 키를 한 번에 저장하는 묶음 폼에 넣는다. 범용 단일 키 API로는 볼 수만 있게 된다.
         */
        public Builder<T> form(SettingForm form) {
            this.form = form;
            return this;
        }

        /**
         * 키 정의를 만든다. 기본값도 검증과 법정 기준을 지켜야 한다.
         *
         * @throws IllegalArgumentException
         *             기본값이 틀렸거나, 화면이 입력 칸을 그릴 수 없는 형식({@code json})인데 고칠 곳을 정하지 않았을 때
         */
        public SettingKey<T> build() {
            SettingKey<T> key = new SettingKey<>(this);
            if (SettingType.JSON_FORMAT.equals(type.format()) && screen == null && form == null && !internal) {
                // 사이트 설정 화면은 json 형식의 입력 칸을 그리지 않는다. 그대로 두면 관리자가 고칠 곳이 없다
                throw new IllegalArgumentException("설정 키의 형식을 사이트 설정 화면이 그릴 수 없습니다: " + name
                        + ". 수정하는 화면이 있으면 screen(\"/화면 주소\"), 코드만 사용하는 값이면 internal()을 지정하세요. "
                        + "SettingTypes의 형식을 사용하면 입력란이 자동으로 생깁니다.");
            }
            if (key.validate(defaultValue) != null) {
                throw new IllegalArgumentException("설정 키의 기본값이 자기 검증을 통과하지 못합니다: " + name);
            }
            for (ComplianceCheck check : key.complianceChecks(defaultValue)) {
                if (!check.satisfied()) {
                    throw new IllegalArgumentException("설정 키의 기본값이 법정 기준보다 느슨합니다: " + check.describe());
                }
            }
            return key;
        }
    }
}

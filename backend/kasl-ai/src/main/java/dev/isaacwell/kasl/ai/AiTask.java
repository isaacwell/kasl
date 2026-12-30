package dev.isaacwell.kasl.ai;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 작업 정의: 단발 호출 하나의 프롬프트, 출력 형식, 권한, 개인정보 규칙. 코어 작업과 사이트 고유 작업이 같은 모양이다: 사이트는 이 타입의 빈을 등록하고 {@code kasl.ai.tasks.<이름>}으로
 * 켠다.
 *
 * <pre>
 * &#64;Bean
 * AiTask sermonSummary() {
 *     return AiTask.builder("sermon-summary", "1", "site.ai.task.sermon-summary")
 *             .system("설교 원고를 세 문장으로 요약한다. …")
 *             .inputs("text")
 *             .permission(AiTaskPermission.of("sermon", PermissionAction.UPDATE))
 *             .build();
 * }
 * </pre>
 *
 * <p>
 * 프롬프트는 DB가 아니라 코드에 두고 버전을 붙인다. 프롬프트를 고치면 버전을 올린다: 감사 기록과 사용량에 버전이 남는다. 모델 이름은 여기 적지 않고 설정에 둔다.
 */
public final class AiTask {

    private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    private static final Pattern INPUT = Pattern.compile("[a-z][A-Za-z0-9]{0,29}");

    private final String key;

    private final String promptVersion;

    private final String labelKey;

    private final String system;

    private final List<String> inputs;

    private final @Nullable String outputSchema;

    private final boolean htmlOutput;

    private final Set<String> htmlFields;

    private final AiTaskPermission permission;

    private final AiPersonalDataRule personalDataRule;

    private final int maxInputChars;

    private final int maxOutputTokens;

    private final boolean images;

    private final boolean adminApi;

    private AiTask(Builder builder) {
        this.key = builder.key;
        this.promptVersion = builder.promptVersion;
        this.labelKey = builder.labelKey;
        this.system = builder.system;
        this.inputs = List.copyOf(builder.inputs);
        this.outputSchema = builder.outputSchema;
        this.htmlOutput = builder.htmlOutput;
        this.htmlFields = Set.copyOf(builder.htmlFields);
        this.permission = builder.permission;
        this.personalDataRule = builder.personalDataRule;
        this.maxInputChars = builder.maxInputChars;
        this.maxOutputTokens = builder.maxOutputTokens;
        this.images = builder.images;
        this.adminApi = builder.adminApi;
    }

    /**
     * 만든다.
     *
     * @param key
     *            작업의 이름(소문자, 숫자, 붙임표). 설정 {@code kasl.ai.tasks.<이름>}과 API 주소에 쓰인다
     * @param promptVersion
     *            프롬프트의 버전
     * @param labelKey
     *            화면에 보일 이름의 메시지 키
     */
    public static Builder builder(String key, String promptVersion, String labelKey) {
        if (!KEY.matcher(key)
                .matches()) {
            throw new IllegalArgumentException("작업 이름은 소문자로 시작하고 소문자, 숫자, 붙임표만 사용할 수 있습니다: " + key);
        }
        if (promptVersion.isBlank() || promptVersion.length() > 20) {
            throw new IllegalArgumentException("프롬프트 버전은 1~20자여야 합니다: " + key);
        }
        return new Builder(key, promptVersion, labelKey);
    }

    /** 작업의 이름. */
    public String key() {
        return key;
    }

    /** 프롬프트의 버전. */
    public String promptVersion() {
        return promptVersion;
    }

    /** 화면에 보일 이름의 메시지 키. */
    public String labelKey() {
        return labelKey;
    }

    /** 시스템 프롬프트. */
    public String system() {
        return system;
    }

    /** 받는 입력의 이름(순서대로). 첫 번째는 꼭 있어야 하고 나머지는 없어도 된다. */
    public List<String> inputs() {
        return inputs;
    }

    /** 구조화 출력의 JSON 스키마(JSON 글자). 없으면 글로 답하는 작업이다. */
    public @Nullable String outputSchema() {
        return outputSchema;
    }

    /** 글로 답하는 작업의 결과가 HTML인지. HTML이면 {@code HtmlSanitizer}를 거친 것만 돌려준다. */
    public boolean htmlOutput() {
        return htmlOutput;
    }

    /** 구조화 출력에서 HTML로 다루는 최상위 항목의 이름. 그 밖의 글은 꾸밈 없는 글이다(화면이 글자로만 보인다). */
    public Set<String> htmlFields() {
        return htmlFields;
    }

    /** 부를 수 있는 관리자. */
    public AiTaskPermission permission() {
        return permission;
    }

    /** 개인정보 규칙. */
    public AiPersonalDataRule personalDataRule() {
        return personalDataRule;
    }

    /** 입력 글자 수의 상한(모든 입력의 합). */
    public int maxInputChars() {
        return maxInputChars;
    }

    /** 출력 토큰 상한의 기본값(설정으로 낮추거나 올릴 수 있다). */
    public int maxOutputTokens() {
        return maxOutputTokens;
    }

    /** 이미지 입력을 받는 작업인지. */
    public boolean images() {
        return images;
    }

    /** 범용 관리자 API({@code POST /api/admin/ai/tasks/{key}/run})로 부를 수 있는지. 전용 API가 있는 작업은 거짓이다. */
    public boolean adminApi() {
        return adminApi;
    }

    /** {@link AiTask}를 만든다. */
    public static final class Builder {

        private final String key;

        private final String promptVersion;

        private final String labelKey;

        private String system = "";

        private final Set<String> inputs = new LinkedHashSet<>();

        private @Nullable String outputSchema;

        private boolean htmlOutput;

        private final Set<String> htmlFields = new LinkedHashSet<>();

        private AiTaskPermission permission = AiTaskPermission.superAdmin();

        private AiPersonalDataRule personalDataRule = AiPersonalDataRule.CONFIRM;

        private int maxInputChars = 20_000;

        private int maxOutputTokens = 4_000;

        private boolean images;

        private boolean adminApi = true;

        private Builder(String key, String promptVersion, String labelKey) {
            this.key = key;
            this.promptVersion = promptVersion;
            this.labelKey = labelKey;
        }

        /** 시스템 프롬프트(꼭 있어야 한다). */
        public Builder system(String system) {
            this.system = system;
            return this;
        }

        /** 받는 입력의 이름. 첫 번째는 꼭 있어야 하는 입력이다. */
        public Builder inputs(String... names) {
            for (String name : names) {
                if (!INPUT.matcher(name)
                        .matches()) {
                    throw new IllegalArgumentException("입력 이름은 영문 소문자로 시작하고 영문과 숫자만 사용할 수 있습니다: " + name);
                }
                inputs.add(name);
            }
            return this;
        }

        /** 구조화 출력의 JSON 스키마. 최상위는 객체여야 한다. 응답을 이 스키마로 검증한다. */
        public Builder outputSchema(String jsonSchema) {
            this.outputSchema = jsonSchema;
            return this;
        }

        /** 글로 답하는 작업의 결과를 HTML로 다룬다(정화를 거친다). */
        public Builder htmlOutput() {
            this.htmlOutput = true;
            return this;
        }

        /** 구조화 출력에서 HTML로 다룰 최상위 항목. */
        public Builder htmlFields(String... names) {
            htmlFields.addAll(List.of(names));
            return this;
        }

        /** 부를 수 있는 관리자. 기본은 최고관리자만이다. */
        public Builder permission(AiTaskPermission permission) {
            this.permission = permission;
            return this;
        }

        /** 개인정보 규칙. 기본은 {@link AiPersonalDataRule#CONFIRM}. */
        public Builder personalDataRule(AiPersonalDataRule rule) {
            this.personalDataRule = rule;
            return this;
        }

        /** 입력 글자 수의 상한. */
        public Builder maxInputChars(int maxInputChars) {
            this.maxInputChars = maxInputChars;
            return this;
        }

        /** 출력 토큰 상한의 기본값. */
        public Builder maxOutputTokens(int maxOutputTokens) {
            this.maxOutputTokens = maxOutputTokens;
            return this;
        }

        /** 이미지 입력을 받는다. 범용 관리자 API로는 부를 수 없게 된다(이미지는 서버가 파일에서 읽어 넣는다). */
        public Builder images() {
            this.images = true;
            this.adminApi = false;
            return this;
        }

        /** 범용 관리자 API에 내놓지 않는다(서버 코드만 부른다). */
        public Builder internalOnly() {
            this.adminApi = false;
            return this;
        }

        /** 정의를 만든다. 빠진 것이 있으면 예외다(앱이 시작하지 않는다). */
        public AiTask build() {
            if (system.isBlank()) {
                throw new IllegalArgumentException("시스템 프롬프트가 없습니다: " + key);
            }
            if (inputs.isEmpty()) {
                throw new IllegalArgumentException("입력이 없습니다: " + key);
            }
            if (maxInputChars < 1 || maxOutputTokens < 1) {
                throw new IllegalArgumentException("입력·출력 상한은 1 이상이어야 합니다: " + key);
            }
            if (outputSchema == null && !htmlFields.isEmpty()) {
                throw new IllegalArgumentException("HTML 항목(htmlFields)은 구조화 출력에만 사용할 수 있습니다: " + key);
            }
            if (outputSchema != null && htmlOutput) {
                throw new IllegalArgumentException("구조화 출력의 HTML 항목은 htmlFields로 지정하세요: " + key);
            }
            return new AiTask(this);
        }
    }
}

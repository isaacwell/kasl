package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberConsentItem;
import dev.isaacwell.kasl.member.MemberExtension;
import dev.isaacwell.kasl.member.MemberField;
import dev.isaacwell.kasl.member.MemberFieldClass;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberExtensionField;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberExtensionOption;
import dev.isaacwell.kasl.policy.PolicyFact;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 사이트 부가 정보({@link MemberExtension})의 등록과 처리.
 *
 * <p>
 * 만들 때 모든 부가 정보의 모든 칸이 분류됐는지 검사한다. 하나라도 빠지면 예외를 던져 앱이 시작하지 않는다(사이트의 통합 테스트가 앱을 띄우므로 빌드가 실패한다). 민감정보 칸이 있는 부가 정보마다 동의 항목
 * {@code sensitive-<key>}를 만들고, 동의 없이 민감정보 칸에 값이 오면 저장을 거부한다.
 */
public class MemberExtensions {

    /** 민감정보 동의 항목 이름의 앞부분. */
    public static final String SENSITIVE_CONSENT_PREFIX = "sensitive-";

    /** 민감정보 동의 문구의 메시지 키. {0}은 민감정보 칸의 이름들이다. */
    static final String SENSITIVE_CONSENT_LABEL = "kasl.member.consent.sensitive";

    /** 민감정보 동의 항목의 짧은 이름의 메시지 키. {0}은 칸 이름들이다. */
    static final String SENSITIVE_CONSENT_NAME = "kasl.member.consent.sensitive.name";

    /**
     * 처리방침의 사실: 회원 가입에 더한 일반 항목. {@code <이름의 문구 키>:required|optional}을 쉼표로 잇는다. 처리방침 초안의 회원 행이 이 값으로 항목을 적는다.
     */
    static final String FACT_ITEMS = "member.extension.items";

    /** 처리방침의 사실: 회원 가입에 더한 민감정보 항목(이름의 문구 키를 쉼표로 잇는다). 초안의 별도 동의 행에 적는다. */
    static final String FACT_SENSITIVE_ITEMS = "member.extension.sensitive-items";

    private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9-]{0,39}");

    private final Map<String, Registered> registered;

    private final Validator validator;

    private final JsonMapper mapper;

    private final MessageSource messages;

    /**
     * @param extensions
     *            사이트가 등록한 부가 정보
     * @param validator
     *            입력 검증기
     * @param mapper
     *            요청의 JSON을 값으로 바꾸는 변환기
     * @param messages
     *            문구
     * @throws IllegalStateException
     *             분류하지 않은 칸이 있거나 등록이 규칙을 어길 때
     */
    public MemberExtensions(List<MemberExtension<?>> extensions, Validator validator, JsonMapper mapper,
            MessageSource messages) {
        Map<String, Registered> byKey = new LinkedHashMap<>();
        for (MemberExtension<?> extension : extensions) {
            Registered entry = register(extension, validator);
            if (byKey.put(extension.key(), entry) != null) {
                throw new IllegalStateException("같은 이름의 회원 부가 정보가 두 번 등록됐습니다: " + extension.key());
            }
        }
        this.registered = byKey;
        this.validator = validator;
        this.mapper = mapper;
        this.messages = messages;
    }

    @SuppressWarnings("unchecked")
    private static Registered register(MemberExtension<?> extension, Validator validator) {
        String key = extension.key();
        if (!KEY.matcher(key)
                .matches()) {
            throw new IllegalStateException("회원 부가 정보의 이름은 소문자로 시작하고 소문자, 숫자, 붙임표만 쓸 수 있습니다: " + key);
        }
        Class<?> type = extension.type();
        if (!type.isRecord()) {
            throw new IllegalStateException("회원 부가 정보의 값은 record여야 합니다: " + type.getName());
        }
        List<Field> fields = new ArrayList<>();
        for (RecordComponent component : type.getRecordComponents()) {
            MemberField field = component.getAnnotation(MemberField.class);
            if (field == null) {
                throw new IllegalStateException(
                        "회원 부가 정보의 항목을 분류하지 않았습니다: " + type.getName() + "." + component.getName()
                                + " (@MemberField로 일반·민감정보 가운데 하나를 지정하세요)");
            }
            boolean sensitive = field.value() == MemberFieldClass.SENSITIVE;
            if (sensitive && component.getType()
                    .isPrimitive()) {
                throw new IllegalStateException(
                        "민감정보 항목은 null을 담을 수 있는 타입이어야 합니다(동의를 철회하면 비웁니다. int 대신 Integer를 쓰세요): " + type.getName() + "."
                                + component.getName());
            }
            if (field.label()
                    .isBlank()) {
                throw new IllegalStateException(
                        "회원 부가 정보의 항목에 이름(@MemberField의 label)이 없습니다: " + type.getName() + "." + component
                                .getName());
            }
            boolean rejectsNull = !validator.validateValue(type, component.getName(), null)
                    .isEmpty();
            if (sensitive && rejectsNull) {
                throw new IllegalStateException(
                        "민감정보 항목에는 @NotNull이나 @NotBlank처럼 빈 값을 거부하는 검증을 붙일 수 없습니다(동의하지 않으면 비워 두고, 철회하면 비웁니다): " + type
                                .getName() + "." + component.getName());
            }
            fields.add(new Field(component.getName(), field.label(), sensitive,
                    !sensitive && (rejectsNull || !nullable(component)), component));
        }
        if (fields.isEmpty()) {
            throw new IllegalStateException("회원 부가 정보의 record에 항목이 없습니다: " + type.getName());
        }
        boolean anySensitive = fields.stream()
                .anyMatch(Field::sensitive);
        MemberConsentItem consent = anySensitive
                ? new MemberConsentItem(SENSITIVE_CONSENT_PREFIX + key, SENSITIVE_CONSENT_NAME,
                        SENSITIVE_CONSENT_LABEL, null, extension
                                .sensitiveConsentVersion())
                : null;
        return new Registered((MemberExtension<Record>) extension, List.copyOf(fields), consent);
    }

    private static boolean nullable(RecordComponent component) {
        return component.getAnnotatedType()
                .isAnnotationPresent(Nullable.class);
    }

    /**
     * 처리방침에 적히는 사실: 회원 가입에 더한 항목의 이름과 필수·선택, 민감정보인지. 더한 항목이 없으면 비어 있다. 항목을 더하거나 빼거나 분류나 필수 여부를 바꾸면 처리방침이 "갱신 필요"가 된다.
     */
    public List<PolicyFact> policyFacts() {
        List<String> items = new ArrayList<>();
        List<String> sensitive = new ArrayList<>();
        for (Registered entry : registered.values()) {
            for (Field field : entry.fields()) {
                if (field.sensitive()) {
                    sensitive.add(field.labelKey());
                } else {
                    items.add(field.labelKey() + ":" + (requiredAtSignup(entry, field) ? "required" : "optional"));
                }
            }
        }
        List<PolicyFact> facts = new ArrayList<>();
        if (!items.isEmpty()) {
            facts.add(PolicyFact.of(FACT_ITEMS, String.join(",", items)));
        }
        if (!sensitive.isEmpty()) {
            facts.add(PolicyFact.of(FACT_SENSITIVE_ITEMS, String.join(",", sensitive)));
        }
        return facts;
    }

    /** 비워 두면 가입할 수 없는 칸인지. 가입 화면의 필수 표시와 처리방침의 필수·선택이 함께 쓴다. */
    private static boolean requiredAtSignup(Registered entry, Field field) {
        return entry.extension()
                .requiredAtSignup() && field.mandatory();
    }

    /**
     * 민감정보 칸 때문에 모듈이 만든 동의 항목. 사이트가 등록한 선택 항목과 함께 동의 기록에 쓴다.
     */
    public List<MemberConsentItem> consentItems() {
        List<MemberConsentItem> items = new ArrayList<>();
        for (Registered entry : registered.values()) {
            if (entry.consent() != null) {
                items.add(entry.consent());
            }
        }
        return items;
    }

    /**
     * 모듈이 만든 동의 항목의 문구에 넣을 칸 이름의 메시지 키(동의 항목 이름 → 민감정보 칸의 이름들).
     */
    public Map<String, List<String>> consentLabelArguments() {
        Map<String, List<String>> arguments = new LinkedHashMap<>();
        for (Registered entry : registered.values()) {
            MemberConsentItem consent = entry.consent();
            if (consent != null) {
                arguments.put(consent.key(), entry.fields()
                        .stream()
                        .filter(Field::sensitive)
                        .map(Field::labelKey)
                        .toList());
            }
        }
        return arguments;
    }

    /**
     * 가입 화면과 내 정보 화면이 알아야 할 것.
     */
    public List<MemberExtensionOption> options(Locale locale) {
        List<MemberExtensionOption> options = new ArrayList<>();
        for (Map.Entry<String, Registered> entry : registered.entrySet()) {
            Registered value = entry.getValue();
            List<MemberExtensionField> fields = value.fields()
                    .stream()
                    .map(field -> new MemberExtensionField(field.name(), label(field.labelKey(), locale), field
                            .sensitive(), requiredAtSignup(value, field)))
                    .toList();
            MemberConsentItem consent = value.consent();
            options.add(new MemberExtensionOption(entry.getKey(), value.extension()
                    .requiredAtSignup(), consent == null ? null : consent.key(), fields));
        }
        return options;
    }

    /**
     * 요청의 부가 정보를 값으로 바꾸고 검증한다. 저장은 하지 않는다.
     *
     * @param raw
     *            요청의 {@code extensions}(이름 → JSON). 없어도 된다
     * @param consentAgreed
     *            그 동의 항목에 동의했는지(가입 요청이면 요청의 {@code consents}, 내 정보면 동의 기록)
     * @param signup
     *            가입 요청인지. 참이면 가입 때 꼭 받는 부가 정보가 빠졌는지도 본다
     * @return 이름 → 값. 요청에 없던 부가 정보는 들어 있지 않다
     * @throws InvalidInputException
     *             모르는 이름, 모양이 다른 값, 검증 실패, 동의 없는 민감정보
     */
    public Map<String, Record> parse(@Nullable Map<String, JsonNode> raw, Predicate<String> consentAgreed,
            boolean signup) {
        Map<String, JsonNode> given = raw == null ? Map.of() : raw;
        List<FieldMessage> errors = new ArrayList<>();
        for (String key : given.keySet()) {
            if (!registered.containsKey(key)) {
                errors.add(FieldMessage.of("extensions." + key, "kasl.member.error.extension-unknown"));
            }
        }
        Map<String, Record> parsed = new LinkedHashMap<>();
        for (Map.Entry<String, Registered> entry : registered.entrySet()) {
            String key = entry.getKey();
            Registered target = entry.getValue();
            JsonNode node = given.get(key);
            if (node == null || node.isNull()) {
                if (signup && target.extension()
                        .requiredAtSignup()) {
                    errors.add(FieldMessage.of("extensions." + key, "kasl.member.error.extension-required"));
                }
                continue;
            }
            Record value = convert(target, node);
            if (value == null) {
                errors.add(FieldMessage.of("extensions." + key, "kasl.member.error.extension-shape"));
                continue;
            }
            errors.addAll(missing(key, target, value));
            for (ConstraintViolation<Record> violation : validator.validate(value)) {
                errors.add(FieldMessage.of("extensions." + key + "." + violation.getPropertyPath(),
                        "kasl.member.error.extension-invalid", violation.getMessage()));
            }
            MemberConsentItem consent = target.consent();
            if (consent != null && !sensitiveFieldsPresent(target, value).isEmpty() && !consentAgreed.test(consent
                    .key())) {
                errors.add(FieldMessage.of("consents", "kasl.member.error.sensitive-consent-required"));
            }
            parsed.put(key, value);
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        return parsed;
    }

    /**
     * 부가 정보 하나의 JSON을 값으로 바꾸고 검증한다(내 정보 수정).
     *
     * @throws NotFoundException
     *             그런 이름의 부가 정보가 없을 때
     */
    public Record parseOne(String key, JsonNode node, Predicate<String> consentAgreed) {
        if (!registered.containsKey(key)) {
            throw new NotFoundException();
        }
        Record value = parse(Map.of(key, node), consentAgreed, false).get(key);
        if (value == null) {
            throw InvalidInputException.of("extensions." + key, "kasl.member.error.extension-shape");
        }
        return value;
    }

    /**
     * 검증한 값을 저장한다. 부른 쪽의 트랜잭션 안에서 쓴다.
     */
    public void store(long memberId, Map<String, Record> values) {
        for (Map.Entry<String, Record> entry : values.entrySet()) {
            Registered target = registered.get(entry.getKey());
            if (target != null) {
                target.extension()
                        .save(memberId, entry.getValue());
            }
        }
    }

    /**
     * 그 회원의 부가 정보를 모두 지운다. 회원을 파기하는 트랜잭션 안에서 부른다. 사이트의 테이블에 외래 키가 없어도 개인정보가 남지 않게, 지운 뒤에 다시 읽어 본다.
     *
     * @throws IllegalStateException
     *             사이트의 {@code delete}가 값을 지우지 않았을 때. 파기가 되돌아간다
     */
    public void deleteAll(long memberId) {
        for (Map.Entry<String, Registered> entry : registered.entrySet()) {
            MemberExtension<Record> extension = entry.getValue()
                    .extension();
            extension.delete(memberId);
            if (extension.find(memberId) != null) {
                throw new IllegalStateException("회원 부가 정보 " + entry.getKey()
                        + "의 delete가 값을 지우지 않았습니다. 이대로 회원을 파기하면 개인정보가 남으니 delete가 그 회원의 값을 모두 지우게 고치세요");
            }
        }
    }

    /**
     * 그 회원의 부가 정보(이름 → 값, 없으면 {@code null}). 등록한 순서대로다.
     */
    public Map<String, @Nullable Object> read(long memberId) {
        Map<String, @Nullable Object> values = new LinkedHashMap<>();
        for (Map.Entry<String, Registered> entry : registered.entrySet()) {
            values.put(entry.getKey(), entry.getValue()
                    .extension()
                    .find(memberId));
        }
        return values;
    }

    /**
     * 읽은 부가 정보에서 값이 들어 있는 민감정보 칸의 이름({@code <부가 정보>.<칸>}). 관리자의 열람 기록에 쓴다(값은 넣지 않는다).
     */
    public List<String> sensitiveFields(Map<String, @Nullable Object> values) {
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, @Nullable Object> entry : values.entrySet()) {
            Registered target = registered.get(entry.getKey());
            if (target != null && entry.getValue() instanceof Record value) {
                for (String field : sensitiveFieldsPresent(target, value)) {
                    names.add(entry.getKey() + "." + field);
                }
            }
        }
        return names;
    }

    /**
     * 민감정보 동의를 철회했을 때 그 부가 정보의 민감정보 칸을 비운다. 모듈이 만든 동의 항목이 아니면 아무것도 하지 않는다.
     *
     * @return 비운 칸이 있으면 참
     */
    public boolean clearSensitive(long memberId, String consentKey) {
        for (Registered target : registered.values()) {
            MemberConsentItem consent = target.consent();
            if (consent == null || !consent.key()
                    .equals(consentKey)) {
                continue;
            }
            Record value = target.extension()
                    .find(memberId);
            if (value == null || sensitiveFieldsPresent(target, value).isEmpty()) {
                return false;
            }
            target.extension()
                    .save(memberId, withoutSensitive(target, value));
            return true;
        }
        return false;
    }

    private @Nullable Record convert(Registered target, JsonNode node) {
        if (!node.isObject()) {
            return null;
        }
        try {
            return mapper.treeToValue(node, target.extension()
                    .type());
        } catch (JacksonException e) {
            return null;
        }
    }

    /** 비울 수 없는 칸(@Nullable이 아닌 칸)이 빈 것. 검증 애너테이션이 거부하는 칸은 검증이 알리므로 넣지 않는다. */
    private List<FieldMessage> missing(String key, Registered target, Record value) {
        List<FieldMessage> errors = new ArrayList<>();
        for (Field field : target.fields()) {
            if (field.mandatory() && get(field.component(), value) == null && validator.validateProperty(value, field
                    .name())
                    .isEmpty()) {
                errors.add(FieldMessage.of("extensions." + key + "." + field.name(),
                        "kasl.member.error.extension-required"));
            }
        }
        return errors;
    }

    private static List<String> sensitiveFieldsPresent(Registered target, Record value) {
        List<String> present = new ArrayList<>();
        for (Field field : target.fields()) {
            if (!field.sensitive()) {
                continue;
            }
            Object fieldValue = get(field.component(), value);
            if (fieldValue != null && !(fieldValue instanceof String text && text.isBlank())) {
                present.add(field.name());
            }
        }
        return present;
    }

    private static Record withoutSensitive(Registered target, Record value) {
        List<Field> fields = target.fields();
        Class<?>[] types = new Class<?>[fields.size()];
        @Nullable
        Object[] arguments = new Object[fields.size()];
        for (int i = 0; i < fields.size(); i++) {
            Field field = fields.get(i);
            types[i] = field.component()
                    .getType();
            arguments[i] = field.sensitive() ? null : get(field.component(), value);
        }
        try {
            Constructor<?> constructor = value.getClass()
                    .getDeclaredConstructor(types);
            constructor.setAccessible(true);
            return (Record) constructor.newInstance(arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("회원 부가 정보의 값을 다시 만들 수 없습니다: " + value.getClass()
                    .getName(), e);
        }
    }

    private static @Nullable Object get(RecordComponent component, Record value) {
        try {
            Method accessor = component.getAccessor();
            accessor.setAccessible(true);
            return accessor.invoke(value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("회원 부가 정보의 항목을 읽을 수 없습니다: " + component.getName(), e);
        }
    }

    private String label(String key, Locale locale) {
        String label = messages.getMessage(key, null, key, locale);
        return label == null ? key : label;
    }

    private record Registered(MemberExtension<Record> extension, List<Field> fields,
            @Nullable MemberConsentItem consent) {
    }

    /**
     * @param mandatory
     *            부가 정보를 보내면 비울 수 없는 칸인지(@Nullable이 아니거나 검증이 빈 값을 거부한다)
     */
    private record Field(String name, String labelKey, boolean sensitive, boolean mandatory,
            RecordComponent component) {
    }
}

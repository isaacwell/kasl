package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ConstraintMessages;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberConsentItem;
import dev.isaacwell.kasl.member.MemberExtension;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberExtensionChoice;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberExtensionField;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberExtensionOption;
import dev.isaacwell.kasl.member.internal.MemberExtensionFields.Converted;
import dev.isaacwell.kasl.member.internal.MemberExtensionFields.Field;
import dev.isaacwell.kasl.policy.PolicyFact;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import tools.jackson.databind.JsonNode;

/**
 * 사이트 부가 정보({@link MemberExtension})의 등록과 처리.
 *
 * <p>
 * 만들 때 모든 부가 정보의 모든 칸이 분류됐는지 검사한다. 하나라도 빠지면 예외를 던져 앱이 시작하지 않는다(사이트의 통합 테스트가 앱을 띄우므로 빌드가 실패한다). 민감정보 칸이 있는 부가 정보마다 동의 항목
 * {@code sensitive-<key>}를 만들고, 동의 없이 민감정보 칸에 값이 오면 저장을 거부한다.
 */
public class MemberExtensions {

    private static final Logger log = LoggerFactory.getLogger(MemberExtensions.class);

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

    private final MessageSource messages;

    /**
     * @param extensions
     *            사이트가 등록한 부가 정보
     * @param validator
     *            입력 검증기
     * @param messages
     *            문구
     * @param defaultLocale
     *            기본 언어. 선택지의 문구가 이 언어의 사전에 있는지 확인한다
     * @throws IllegalStateException
     *             분류하지 않은 칸이나 지원하지 않는 타입의 칸이 있거나 등록이 규칙을 어길 때
     */
    public MemberExtensions(List<MemberExtension<?>> extensions, Validator validator,
            MessageSource messages, Locale defaultLocale) {
        Map<String, Registered> byKey = new LinkedHashMap<>();
        for (MemberExtension<?> extension : extensions) {
            Registered entry = register(extension, validator);
            if (byKey.put(extension.key(), entry) != null) {
                throw new IllegalStateException("같은 이름의 회원 부가 정보가 두 번 등록됐습니다: " + extension.key());
            }
        }
        requireChoiceLabels(byKey.values(), messages, defaultLocale);
        this.registered = byKey;
        this.validator = validator;
        this.messages = messages;
    }

    @SuppressWarnings("unchecked")
    private static Registered register(MemberExtension<?> extension, Validator validator) {
        String key = extension.key();
        if (!KEY.matcher(key)
                .matches()) {
            throw new IllegalStateException("회원 부가 정보의 이름은 소문자로 시작하고 소문자, 숫자, 붙임표만 사용할 수 있습니다: " + key);
        }
        Class<?> type = extension.type();
        if (!type.isRecord()) {
            throw new IllegalStateException("회원 부가 정보의 값은 record여야 합니다: " + type.getName());
        }
        List<Field> fields = new ArrayList<>();
        for (RecordComponent component : type.getRecordComponents()) {
            fields.add(MemberExtensionFields.read(type, component, validator));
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

    /** 선택지의 문구가 없으면 화면에 상수의 이름이 그대로 나온다. 시작할 때 막는다. */
    private static void requireChoiceLabels(Collection<Registered> entries, MessageSource messages,
            Locale defaultLocale) {
        List<String> missing = new ArrayList<>();
        for (Registered entry : entries) {
            for (Field field : entry.fields()) {
                for (String choice : field.choices()) {
                    String key = field.choiceLabelKey(choice);
                    if (messages.getMessage(key, null, null, defaultLocale) == null) {
                        missing.add(key);
                    }
                }
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException(
                    "회원 부가 정보의 선택지 문구가 문구 사전에 없습니다. 사이트 사전(messages/site…)에 <항목의 label>.<상수 이름> 키로 두세요: "
                            + String.join(", ", missing));
        }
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
                            .sensitive(), requiredAtSignup(value, field), field.mandatory(), field.type(),
                            field
                                    .choices()
                                    .stream()
                                    .map(choice -> new MemberExtensionChoice(choice, label(field.choiceLabelKey(
                                            choice), locale)))
                                    .toList(),
                            field.maxLength(), field.min(), field.max()))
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
            Record value = convert(key, target, node, errors);
            if (value == null) {
                continue;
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
     * 그 회원의 부가 정보. 등록한 순서대로다.
     *
     * <p>
     * 사이트의 {@code find}가 저장된 값을 읽지 못하면(없앤 enum 상수가 저장돼 있을 때 등) 그 부가 정보만 {@link Stored#unreadable()}에 넣고 나머지를 돌려준다. 값이
     * 없는 것으로 다루지 않는다: 화면이 빈칸으로 보여 주면 회원이 다른 칸을 저장할 때 남아 있던 값이 말없이 지워진다.
     */
    public Stored read(long memberId) {
        Map<String, @Nullable Object> values = new LinkedHashMap<>();
        List<String> unreadable = new ArrayList<>();
        List<String> sensitive = new ArrayList<>();
        for (Map.Entry<String, Registered> entry : registered.entrySet()) {
            String key = entry.getKey();
            Registered target = entry.getValue();
            Record value;
            try {
                value = target.extension()
                        .find(memberId);
            } catch (RuntimeException e) {
                reportUnreadable(key, memberId, e);
                unreadable.add(key);
                values.put(key, null);
                continue;
            }
            values.put(key, value == null ? null : json(target, value));
            if (value != null) {
                sensitiveFieldsPresent(target, value).forEach(field -> sensitive.add(key + "." + field));
            }
        }
        return new Stored(values, unreadable, sensitive);
    }

    /**
     * 읽을 수 없는 값을 덮어쓰지 않게, 고치기 전에 저장된 값을 읽어 본다.
     *
     * @throws ConflictException
     *             사이트의 {@code find}가 저장된 값을 읽지 못할 때
     */
    public void requireReadable(long memberId, String key) {
        Registered target = registered.get(key);
        if (target == null) {
            return;
        }
        try {
            target.extension()
                    .find(memberId);
        } catch (RuntimeException e) {
            reportUnreadable(key, memberId, e);
            throw new ConflictException("kasl.member.error.extension-unreadable");
        }
    }

    /** 예외의 글에는 저장된 값이 들어 있을 수 있어(enum의 valueOf 등) 종류와 자리만 남긴다. */
    private static void reportUnreadable(String key, long memberId, RuntimeException e) {
        StackTraceElement[] trace = e.getStackTrace();
        String place = Arrays.stream(trace)
                .filter(frame -> !frame.getClassName()
                        .startsWith("java."))
                .findFirst()
                .map(StackTraceElement::toString)
                .orElse("-");
        log.error("회원 부가 정보 {}의 find가 저장된 값을 읽지 못했습니다. 회원 번호 {}, 예외 {}, 자리 {}. 저장된 값을 지금의 타입에 맞게 옮기세요", key,
                memberId, e.getClass()
                        .getName(),
                place);
    }

    private static Map<String, @Nullable Object> json(Registered target, Record value) {
        Map<String, @Nullable Object> fields = new LinkedHashMap<>();
        for (Field field : target.fields()) {
            fields.put(field.name(), field.toJson(value));
        }
        return fields;
    }

    /**
     * 읽은 부가 정보.
     *
     * @param values
     *            이름 → 칸 이름과 값. 아직 적지 않았거나 읽지 못했으면 {@code null}
     * @param unreadable
     *            저장된 값을 읽지 못한 부가 정보의 이름
     * @param sensitive
     *            값이 들어 있는 민감정보 칸의 이름({@code <부가 정보>.<칸>}). 관리자의 열람 기록에 쓴다(값은 넣지 않는다)
     */
    public record Stored(Map<String, @Nullable Object> values, List<String> unreadable, List<String> sensitive) {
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

    /**
     * JSON을 값으로 바꾸고 검증한다. 문제는 칸마다 {@code errors}에 더한다.
     *
     * @return 문제가 있으면 {@code null}
     */
    private @Nullable Record convert(String key, Registered target, JsonNode node, List<FieldMessage> errors) {
        String prefix = "extensions." + key;
        if (!node.isObject()) {
            errors.add(FieldMessage.of(prefix, "kasl.member.error.extension-shape"));
            return null;
        }
        Class<Record> type = target.extension()
                .type();
        List<FieldMessage> found = new ArrayList<>();
        @Nullable
        Object[] arguments = new Object[target.fields()
                .size()];
        for (int i = 0; i < arguments.length; i++) {
            Field field = target.fields()
                    .get(i);
            String path = prefix + "." + field.name();
            Converted converted = MemberExtensionFields.convert(field, node.get(field.name()), path);
            arguments[i] = converted.value();
            if (converted.error() != null) {
                found.add(converted.error());
                continue;
            }
            Set<ConstraintViolation<Record>> violations = validator.validateValue(type, field.name(), converted
                    .value());
            for (ConstraintViolation<Record> violation : violations) {
                found.add(invalid(path, violation));
            }
            if (field.mandatory() && converted.value() == null && violations.isEmpty()) {
                found.add(FieldMessage.of(path, "kasl.member.error.extension-required"));
            }
        }
        if (!found.isEmpty()) {
            errors.addAll(found);
            return null;
        }
        Record value;
        try {
            value = create(type, target.fields(), arguments);
        } catch (InvocationTargetException e) {
            // record의 생성자가 값을 거부했다. 어느 칸인지는 알 수 없다
            errors.add(FieldMessage.of(prefix, "kasl.member.error.extension-shape"));
            return null;
        }
        // 칸의 검증은 위에서 했다. 여기서 더 나오는 것은 여러 칸을 함께 보는 검증이다
        for (ConstraintViolation<Record> violation : validator.validate(value)) {
            String path = violation.getPropertyPath()
                    .toString();
            errors.add(invalid(path.isEmpty() ? prefix : prefix + "." + path, violation));
        }
        return value;
    }

    private static FieldMessage invalid(String path, ConstraintViolation<Record> violation) {
        return ConstraintMessages.fieldMessage(path, violation, "kasl.member.error.extension-invalid");
    }

    private static List<String> sensitiveFieldsPresent(Registered target, Record value) {
        List<String> present = new ArrayList<>();
        for (Field field : target.fields()) {
            if (field.sensitive() && field.filled(value)) {
                present.add(field.name());
            }
        }
        return present;
    }

    private static Record withoutSensitive(Registered target, Record value) {
        @Nullable
        Object[] arguments = target.fields()
                .stream()
                .map(field -> field.sensitive() ? null : field.get(value))
                .toArray();
        try {
            return create(target.extension()
                    .type(), target.fields(), arguments);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("회원 부가 정보의 값을 다시 만들 수 없습니다: " + value.getClass()
                    .getName(), e);
        }
    }

    private static Record create(Class<Record> type, List<Field> fields, @Nullable Object[] arguments)
            throws InvocationTargetException {
        Class<?>[] types = fields.stream()
                .map(field -> field.component()
                        .getType())
                .toArray(Class<?>[]::new);
        try {
            Constructor<Record> constructor = type.getDeclaredConstructor(types);
            constructor.setAccessible(true);
            return constructor.newInstance(arguments);
        } catch (InvocationTargetException e) {
            throw e;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("회원 부가 정보의 값을 만들 수 없습니다: " + type.getName(), e);
        }
    }

    private String label(String key, Locale locale) {
        String label = messages.getMessage(key, null, key, locale);
        return label == null ? key : label;
    }

    private record Registered(MemberExtension<Record> extension, List<Field> fields,
            @Nullable MemberConsentItem consent) {
    }
}

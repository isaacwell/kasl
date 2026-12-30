package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.TextInputs;
import dev.isaacwell.kasl.member.MemberField;
import dev.isaacwell.kasl.member.MemberFieldClass;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import jakarta.validation.metadata.ConstraintDescriptor;
import jakarta.validation.metadata.PropertyDescriptor;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * 사이트 부가 정보의 칸: record 항목의 타입과 검증 애너테이션에서 입력 형식을 정하고, 요청의 JSON 값을 그 타입으로 바꾼다. 가입 화면, 내 정보, 관리자의 회원 상세가 모두 이 정의를 쓴다.
 *
 * <p>
 * 값은 칸마다 따로 바꾼다. record를 통째로 바꾸면 한 칸의 형식이 틀렸을 때 어느 칸인지 회원에게 알릴 수 없다.
 */
final class MemberExtensionFields {

    /** JavaScript의 수가 정확히 담는 가장 큰 정수. 넘으면 화면이 읽고 다시 저장할 때 다른 수가 된다. */
    private static final long MAX_SAFE_INTEGER = 9_007_199_254_740_991L;

    private static final Pattern INTEGER = Pattern.compile("-?\\d{1,30}");

    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    private MemberExtensionFields() {
    }

    /**
     * 칸 하나.
     *
     * @param mandatory
     *            부가 정보를 보내면 비울 수 없는 칸인지({@code @Nullable}이 아니거나 검증이 빈 값을 거부한다). 체크 칸은 체크하지 않은 것도 답이라 늘 거짓이다
     * @param maxLength
     *            글의 길이 한도({@code @Size})
     * @param min
     *            받는 가장 작은 수
     * @param max
     *            받는 가장 큰 수
     */
    record Field(String name, String labelKey, boolean sensitive, boolean mandatory, RecordComponent component,
            MemberFieldType type, @Nullable Integer maxLength, @Nullable Long min, @Nullable Long max) {

        /** 고르는 값(enum 상수의 이름). 선택 칸이 아니면 비어 있다. */
        List<String> choices() {
            if (type != MemberFieldType.SELECT) {
                return List.of();
            }
            List<String> names = new ArrayList<>();
            for (Object constant : component.getType()
                    .getEnumConstants()) {
                names.add(((Enum<?>) constant).name());
            }
            return names;
        }

        /** 고르는 값의 문구 키. */
        String choiceLabelKey(String choice) {
            return labelKey + "." + choice;
        }

        @Nullable
        Object get(Record value) {
            try {
                Method accessor = component.getAccessor();
                accessor.setAccessible(true);
                return accessor.invoke(value);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("회원 부가 정보의 항목을 읽을 수 없습니다: " + component.getName(), e);
            }
        }

        /** 화면에 보내는 값. 사이트가 enum이나 record에 붙인 Jackson 설정과 관계없이 화면이 아는 모양(선택지의 이름, 연-월-일)으로 보낸다. */
        @Nullable
        Object toJson(Record value) {
            Object found = get(value);
            if (found instanceof Enum<?> constant) {
                return constant.name();
            }
            return found instanceof LocalDate date ? date.toString() : found;
        }

        /** 값이 들어 있는지. 빈 글은 없는 것으로 본다. */
        boolean filled(Record value) {
            Object found = get(value);
            return found != null && !(found instanceof String text && text.isBlank());
        }
    }

    /** 바꾼 결과: 값(없으면 {@code null})이거나 그 칸의 오류. */
    record Converted(@Nullable Object value, @Nullable FieldMessage error) {
    }

    /**
     * record 항목 하나를 읽는다.
     *
     * @throws IllegalStateException
     *             분류가 없거나, 지원하지 않는 타입이거나, 쓸 수 없는 검증이 붙었을 때
     */
    static Field read(Class<?> owner, RecordComponent component, Validator validator) {
        String where = owner.getName() + "." + component.getName();
        MemberField field = component.getAnnotation(MemberField.class);
        if (field == null) {
            throw new IllegalStateException("회원 부가 정보의 항목을 분류하지 않았습니다: " + where
                    + " (@MemberField로 일반·민감정보 가운데 하나를 지정하세요)");
        }
        boolean sensitive = field.value() == MemberFieldClass.SENSITIVE;
        if (field.label()
                .isBlank()) {
            throw new IllegalStateException("회원 부가 정보의 항목에 이름(@MemberField의 label)이 없습니다: " + where);
        }
        MemberFieldType type = typeOf(component, field.multiline(), where);
        if (sensitive && component.getType()
                .isPrimitive()) {
            throw new IllegalStateException(
                    "민감정보 항목은 null을 담을 수 있는 타입이어야 합니다(동의를 철회하면 비웁니다. boolean 대신 Boolean을 사용하세요): " + where);
        }
        boolean rejectsNull = !validator.validateValue(owner, component.getName(), null)
                .isEmpty();
        if (sensitive && rejectsNull) {
            throw new IllegalStateException(
                    "민감정보 항목에는 @NotNull이나 @NotBlank처럼 빈 값을 거부하는 검증을 붙일 수 없습니다(동의하지 않으면 비워 두고, 철회하면 비웁니다): "
                            + where);
        }
        if (type == MemberFieldType.CHECKBOX && !validator.validateValue(owner, component.getName(), false)
                .isEmpty()) {
            // 꼭 체크해야 하는 칸은 동의다. 여기서 받으면 문구의 버전과 동의한 시각이 남지 않고 철회할 수도 없다
            throw new IllegalStateException(
                    "회원 부가 정보의 체크 항목은 체크하지 않아도 저장할 수 있어야 합니다(@AssertTrue를 삭제하세요. 동의는 MemberConsentItem으로 받습니다): "
                            + where);
        }
        boolean nullable = component.getAnnotatedType()
                .isAnnotationPresent(Nullable.class);
        boolean mandatory = !sensitive && type != MemberFieldType.CHECKBOX && (rejectsNull || !nullable);
        List<ConstraintDescriptor<?>> constraints = constraintsOf(owner, component, validator);
        boolean number = type == MemberFieldType.NUMBER;
        return new Field(component.getName(), field.label(), sensitive, mandatory, component, type,
                type == MemberFieldType.TEXT || type == MemberFieldType.MULTILINE ? maxLength(constraints) : null,
                number ? min(constraints) : null, number ? max(constraints) : null);
    }

    private static MemberFieldType typeOf(RecordComponent component, boolean multiline, String where) {
        Class<?> type = component.getType();
        if (multiline && type != String.class) {
            throw new IllegalStateException("@MemberField(multiline = true)는 String 항목에만 사용할 수 있습니다: " + where);
        }
        if (type == String.class) {
            return multiline ? MemberFieldType.MULTILINE : MemberFieldType.TEXT;
        }
        if (type.isEnum()) {
            if (type.getEnumConstants().length == 0) {
                throw new IllegalStateException("회원 부가 정보의 선택 항목에 선택할 값이 없습니다: " + where);
            }
            return MemberFieldType.SELECT;
        }
        if (type == LocalDate.class) {
            return MemberFieldType.DATE;
        }
        if (type == boolean.class || type == Boolean.class) {
            return MemberFieldType.CHECKBOX;
        }
        if (type == Integer.class || type == Long.class) {
            return MemberFieldType.NUMBER;
        }
        if (type == int.class || type == long.class) {
            throw new IllegalStateException("회원 부가 정보의 수 항목은 비워 둔 것과 0을 구분할 수 있게 " + (type == int.class
                    ? "Integer"
                    : "Long") + "로 선언하세요: " + where);
        }
        throw new IllegalStateException("회원 부가 정보의 항목에 사용할 수 없는 타입입니다: " + where + " (" + component.getGenericType()
                .getTypeName() + "). String, enum, LocalDate, boolean·Boolean, Integer, Long만 사용할 수 있습니다");
    }

    /** 칸에 붙은 검증 전부. 다른 애너테이션으로 묶은 검증도 펼친다. */
    private static List<ConstraintDescriptor<?>> constraintsOf(Class<?> owner, RecordComponent component,
            Validator validator) {
        List<ConstraintDescriptor<?>> found = new ArrayList<>();
        PropertyDescriptor property = validator.getConstraintsForClass(owner)
                .getConstraintsForProperty(component.getName());
        if (property != null) {
            collect(property.getConstraintDescriptors(), found);
        }
        return found;
    }

    private static void collect(Collection<ConstraintDescriptor<?>> from, List<ConstraintDescriptor<?>> into) {
        for (ConstraintDescriptor<?> each : from) {
            into.add(each);
            collect(each.getComposingConstraints(), into);
        }
    }

    private static @Nullable Integer maxLength(List<ConstraintDescriptor<?>> constraints) {
        Integer smallest = null;
        for (ConstraintDescriptor<?> each : constraints) {
            if (each.getAnnotation() instanceof Size size && size.max() != Integer.MAX_VALUE
                    && (smallest == null || size.max() < smallest)) {
                smallest = size.max();
            }
        }
        return smallest;
    }

    private static @Nullable Long min(List<ConstraintDescriptor<?>> constraints) {
        Long largest = null;
        for (ConstraintDescriptor<?> each : constraints) {
            Long bound = switch (each.getAnnotation()) {
                case Min min -> min.value();
                case Positive positive -> 1L;
                case PositiveOrZero positive -> 0L;
                default -> null;
            };
            if (bound != null && (largest == null || bound > largest)) {
                largest = bound;
            }
        }
        return largest;
    }

    private static @Nullable Long max(List<ConstraintDescriptor<?>> constraints) {
        Long smallest = null;
        for (ConstraintDescriptor<?> each : constraints) {
            if (each.getAnnotation() instanceof Max max && (smallest == null || max.value() < smallest)) {
                smallest = max.value();
            }
        }
        return smallest;
    }

    /**
     * 요청의 값을 칸의 타입으로 바꾼다. 바꾸지 못하면 값을 버리지 않고 그 칸의 오류로 돌려준다.
     *
     * @param path
     *            오류에 적을 칸의 이름
     */
    static Converted convert(Field field, @Nullable JsonNode node, String path) {
        String text = node == null || node.isNull() ? null : text(node);
        boolean textField = field.type() == MemberFieldType.TEXT || field.type() == MemberFieldType.MULTILINE;
        if (node == null || node.isNull() || (!textField && text != null && text.isBlank())) {
            // 체크하지 않은 것도 답이다. 비울 수 있는 칸(@Nullable Boolean)만 "답하지 않음"을 남긴다
            boolean answered = field.type() == MemberFieldType.CHECKBOX && !isNullable(field);
            return new Converted(answered ? false : null, null);
        }
        if (text == null) {
            return failed(path, "kasl.member.error.extension-shape");
        }
        return switch (field.type()) {
            case TEXT -> TextInputs.isSingleLine(text)
                    ? new Converted(text, null)
                    : failed(path, "kasl.member.error.extension-single-line");
            case MULTILINE -> TextInputs.isMultiline(text)
                    ? new Converted(text, null)
                    : failed(path, "kasl.member.error.extension-multiline");
            case SELECT -> choice(field, text, path);
            case DATE -> date(text, path);
            case CHECKBOX -> switch (text) {
                case "true" -> new Converted(true, null);
                case "false" -> new Converted(false, null);
                default -> failed(path, "kasl.member.error.extension-shape");
            };
            case NUMBER -> number(field, text, path);
        };
    }

    /** 글·수·참거짓 하나를 글로 읽는다. 목록이나 객체이면 {@code null}. */
    private static @Nullable String text(JsonNode node) {
        if (node.isString()) {
            return node.stringValue();
        }
        return node.isNumber() || node.isBoolean() ? node.asString() : null;
    }

    private static boolean isNullable(Field field) {
        return field.component()
                .getAnnotatedType()
                .isAnnotationPresent(Nullable.class);
    }

    private static Converted choice(Field field, String text, String path) {
        for (Object constant : field.component()
                .getType()
                .getEnumConstants()) {
            if (((Enum<?>) constant).name()
                    .equals(text)) {
                return new Converted(constant, null);
            }
        }
        return failed(path, "kasl.member.error.extension-choice");
    }

    private static Converted date(String text, String path) {
        try {
            if (DATE.matcher(text)
                    .matches()) {
                LocalDate date = LocalDate.parse(text);
                if (date.getYear() > 0) {
                    return new Converted(date, null);
                }
            }
        } catch (DateTimeParseException e) {
            // 달력에 없는 날짜(2월 30일). 아래의 칸 오류로 알린다
        }
        return failed(path, "kasl.member.error.extension-date");
    }

    private static Converted number(Field field, String text, String path) {
        if (!INTEGER.matcher(text)
                .matches()) {
            return failed(path, "kasl.member.error.extension-number");
        }
        boolean integer = field.component()
                .getType() == Integer.class;
        long largest = integer ? Integer.MAX_VALUE : MAX_SAFE_INTEGER;
        long smallest = integer ? Integer.MIN_VALUE : -MAX_SAFE_INTEGER;
        BigInteger value = new BigInteger(text);
        if (value.compareTo(BigInteger.valueOf(largest)) > 0 || value.compareTo(BigInteger.valueOf(smallest)) < 0) {
            return failed(path, "kasl.member.error.extension-number-size");
        }
        // 삼항 연산자로 적으면 두 타입이 long으로 합쳐져 Integer 항목에 Long이 들어간다
        if (integer) {
            return new Converted(value.intValue(), null);
        }
        return new Converted(value.longValue(), null);
    }

    private static Converted failed(String path, String messageKey) {
        return new Converted(null, FieldMessage.of(path, messageKey));
    }
}

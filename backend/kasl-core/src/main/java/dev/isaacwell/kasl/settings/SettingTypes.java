package dev.isaacwell.kasl.settings;

import java.time.Duration;
import java.time.Period;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * 흔히 쓰는 설정 값 형식.
 */
public final class SettingTypes {

    /** 글자. */
    public static final SettingType<String> STRING = new SettingType<>() {

        @Override
        public Object toJson(String value) {
            return value;
        }

        @Override
        public String fromJson(Object json) {
            if (json instanceof String text) {
                return text;
            }
            throw mismatch("글자", json);
        }

        @Override
        public String format() {
            return "string";
        }
    };

    /** 켬·끔. */
    public static final SettingType<Boolean> BOOLEAN = new SettingType<>() {

        @Override
        public Object toJson(Boolean value) {
            return value;
        }

        @Override
        public Boolean fromJson(Object json) {
            if (json instanceof Boolean flag) {
                return flag;
            }
            throw mismatch("불리언", json);
        }

        @Override
        public String format() {
            return "boolean";
        }
    };

    /** 정수. */
    public static final SettingType<Long> LONG = new SettingType<>() {

        @Override
        public Object toJson(Long value) {
            return value;
        }

        @Override
        public Long fromJson(Object json) {
            if (json instanceof Integer || json instanceof Long) {
                return ((Number) json).longValue();
            }
            throw mismatch("정수", json);
        }

        @Override
        public String format() {
            return "integer";
        }
    };

    /** 시간(예: 15분). ISO 8601 글자({@code PT15M})로 저장한다. */
    public static final SettingType<Duration> DURATION = text("시간", "duration", List.of(), Duration::toString,
            Duration::parse);

    /** 달력 기간(예: 1개월). ISO 8601 글자({@code P1M})로 저장한다. */
    public static final SettingType<Period> PERIOD = text("기간", "period", List.of(), Period::toString, Period::parse);

    private SettingTypes() {
    }

    /**
     * enum 값. 이름으로 저장한다.
     */
    public static <E extends Enum<E>> SettingType<E> enumOf(Class<E> type) {
        List<String> names = new ArrayList<>();
        for (E constant : type.getEnumConstants()) {
            names.add(constant.name());
        }
        return text(type.getSimpleName(), "enum", List.copyOf(names), Enum::name, name -> Enum.valueOf(type, name));
    }

    /**
     * 목록. 항목마다 주어진 형식으로 저장한다.
     */
    public static <T> SettingType<List<T>> listOf(SettingType<T> element) {
        return new SettingType<>() {

            @Override
            public Object toJson(List<T> value) {
                List<Object> items = new ArrayList<>();
                for (T item : value) {
                    items.add(element.toJson(item));
                }
                return items;
            }

            @Override
            public List<T> fromJson(Object json) {
                if (!(json instanceof List<?> items)) {
                    throw mismatch("목록", json);
                }
                List<T> values = new ArrayList<>();
                for (Object item : items) {
                    if (item == null) {
                        throw new IllegalArgumentException("목록에 빈 항목(null)이 있습니다");
                    }
                    values.add(element.fromJson(item));
                }
                return List.copyOf(values);
            }

            @Override
            public String format() {
                return "list";
            }
        };
    }

    private static <T> SettingType<T> text(String name, String format, List<String> options,
            Function<T, String> writer, Function<String, T> reader) {
        return new SettingType<>() {

            @Override
            public Object toJson(T value) {
                return writer.apply(value);
            }

            @Override
            public T fromJson(Object json) {
                if (!(json instanceof String text)) {
                    throw mismatch(name, json);
                }
                try {
                    return reader.apply(text);
                } catch (DateTimeParseException | IllegalArgumentException e) {
                    throw new IllegalArgumentException(name + " 형식으로 읽을 수 없는 값입니다", e);
                }
            }

            @Override
            public String format() {
                return format;
            }

            @Override
            public List<String> options() {
                return options;
            }
        };
    }

    private static IllegalArgumentException mismatch(String expected, Object json) {
        return new IllegalArgumentException(expected + " 형식이 아닙니다: " + json.getClass()
                .getSimpleName());
    }
}

package dev.isaacwell.kasl.repotools.checklaws;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/** KASL이 반영한 법령·고시·안내서·표준의 버전과 원문을 대조한 날({@value #FILE}). 형식은 그 파일의 머리말에 있다. */
public final class LawList {

    /** 기준 자료의 파일(저장소 루트에 대한 경로). */
    public static final String FILE = "scripts/laws.txt";

    /** 원문 대조가 유효한 달 수. 매년 1월과 7월에 다시 대조한다. */
    static final int VALID_MONTHS = 6;

    /** 값이 없음을 적는 표시. */
    private static final String NONE = "-";

    private static final Pattern ID = Pattern.compile("[RT]-[A-Z0-9]+(?:-[A-Z0-9]+)*");

    private static final Pattern NUMBER = Pattern.compile("[1-9]\\d*(?:-\\d+)?");

    private static final Set<String> ROW_KEYS = Set.of("id", "no", "ef", "checked", "also", "cite", "at", "name");

    private static final Set<String> NEXT_KEYS = Set.of("ef", "no", "todo");

    /** 자료의 종류. */
    public enum Kind {
        /** 법률. */
        LAW(true),
        /** 대통령령. */
        DECREE(true),
        /** 부령·위원회규칙. */
        RULE(true),
        /** 고시 등 행정규칙. */
        ADMRUL(true),
        /** 안내서·지침. */
        GUIDE(false),
        /** 표준·권고. */
        STANDARD(false),
        /** 약관. */
        TERMS(false);

        private final boolean official;

        Kind(boolean official) {
            this.official = official;
        }

        /** 국가법령정보센터에서 조회하는 종류인가. 아니면 사람이 본다. */
        public boolean official() {
            return official;
        }

        /** 파일에 적는 이름. */
        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * 이미 아는 시행 예정.
     *
     * @param effective
     *            시행일
     * @param number
     *            공포번호(모르면 null)
     * @param todo
     *            그날 할 일
     */
    public record Next(LocalDate effective, @Nullable String number, String todo) {
    }

    /**
     * 자료 하나.
     *
     * @param key
     *            식별자(법과 시행령이 나눠 쓴다)
     * @param kind
     *            종류
     * @param id
     *            법령ID나 행정규칙ID(사람이 보는 종류는 null)
     * @param number
     *            대조한 버전의 공포(발령)번호나 발행 버전(적어 두지 않았으면 null)
     * @param effective
     *            대조한 버전의 시행일(사람이 보는 종류는 null)
     * @param checked
     *            원문을 대조한 날(기록이 없으면 null)
     * @param also
     *            인용이 남아 있어야 하는 다른 번호
     * @param cites
     *            번호가 없는 자료의 인용 머리말
     * @param files
     *            이 자료를 반영한 파일
     * @param name
     *            이름
     * @param nexts
     *            이미 아는 시행 예정
     */
    public record Row(String key, Kind kind, @Nullable String id, @Nullable String number,
            @Nullable LocalDate effective, @Nullable LocalDate checked, List<String> also, List<String> cites,
            List<String> files, String name, List<Next> nexts) {

        /** 결과에 적는 이름. */
        public String label() {
            return key + " " + kind.label() + " " + name;
        }

        /** 원문을 다시 대조할 기한(이날까지 유효하다). 대조한 기록이 없으면 null. */
        public @Nullable LocalDate deadline() {
            return checked == null ? null : checked.plusMonths(VALID_MONTHS);
        }
    }

    private LawList() {
    }

    /**
     * 저장소의 기준 자료를 읽는다.
     *
     * @throws IllegalArgumentException
     *             형식이 다름
     */
    public static List<Row> read(Path root) {
        try {
            return parse(Files.readAllLines(root.resolve(FILE), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 줄을 읽는다.
     *
     * @throws IllegalArgumentException
     *             형식이 다름(줄 번호와 이유)
     */
    static List<Row> parse(List<String> lines) {
        List<Row> rows = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index)
                    .strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            try {
                String[] words = line.split("\\s+", 3);
                if (words[0].equals("next")) {
                    if (rows.isEmpty()) {
                        throw new IllegalArgumentException("next 앞에 자료 줄이 없습니다");
                    }
                    rows.set(rows.size() - 1, withNext(rows.getLast(), next(line.substring("next".length())
                            .strip())));
                    continue;
                }
                if (words.length < 3) {
                    throw new IllegalArgumentException("<식별자> <종류> <키=값…>이 아닙니다");
                }
                Row row = row(words[0], words[1], words[2]);
                if (!keys.add(row.key() + " " + row.kind())) {
                    throw new IllegalArgumentException(row.key() + " " + row.kind()
                            .label() + "이 두 번 나옵니다");
                }
                rows.add(row);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(FILE + ":" + (index + 1) + ": " + e.getMessage());
            }
        }
        if (rows.isEmpty()) {
            throw new IllegalArgumentException(FILE + "에 자료가 없습니다");
        }
        return List.copyOf(rows);
    }

    private static Row row(String key, String kindName, String rest) {
        if (!ID.matcher(key)
                .matches()) {
            throw new IllegalArgumentException("식별자의 모양이 다릅니다: " + key);
        }
        Kind kind = kind(kindName);
        Map<String, String> values = values(rest, "name", ROW_KEYS);
        String id = value(values, "id");
        String number = value(values, "no");
        LocalDate effective = date(values, "ef");
        LocalDate checked = date(values, "checked");
        List<String> also = list(values, "also");
        if (kind.official()) {
            if (id == null || number == null || effective == null) {
                throw new IllegalArgumentException(kind.label() + "에는 id, no, ef의 값이 있어야 합니다");
            }
            for (String each : also) {
                number(each);
            }
            number(number);
        } else if (id != null || effective != null) {
            throw new IllegalArgumentException(kind.label() + "의 id와 ef는 -입니다");
        }
        List<String> cites = list(values, "cite");
        if (!cites.isEmpty() && number == null) {
            throw new IllegalArgumentException("cite를 쓰려면 no에 버전을 적어야 합니다");
        }
        List<String> files = list(values, "at");
        if (files.isEmpty()) {
            throw new IllegalArgumentException("at에 반영한 파일이 없습니다");
        }
        return new Row(key, kind, id, number, effective, checked, also, cites, files, required(values, "name"), List
                .of());
    }

    private static Next next(String rest) {
        Map<String, String> values = values(rest, "todo", NEXT_KEYS);
        LocalDate effective = date(values, "ef");
        if (effective == null) {
            throw new IllegalArgumentException("next에는 ef의 값이 있어야 합니다");
        }
        String number = value(values, "no");
        return new Next(effective, number == null ? null : number(number), required(values, "todo"));
    }

    private static Row withNext(Row row, Next next) {
        if (!row.kind()
                .official()) {
            throw new IllegalArgumentException(row.kind()
                    .label() + "에는 next를 적지 않습니다");
        }
        List<Next> nexts = new ArrayList<>(row.nexts());
        nexts.add(next);
        return new Row(row.key(), row.kind(), row.id(), row.number(), row.effective(), row.checked(), row.also(), row
                .cites(), row.files(), row.name(), List.copyOf(nexts));
    }

    private static Kind kind(String name) {
        for (Kind kind : Kind.values()) {
            if (kind.label()
                    .equals(name)) {
                return kind;
            }
        }
        throw new IllegalArgumentException("모르는 종류입니다: " + name);
    }

    /** {@code 키=값}을 빈칸으로 나눈다. {@code last}의 값은 빈칸이 들 수 있어 줄 끝까지다. */
    private static Map<String, String> values(String text, String last, Set<String> known) {
        Map<String, String> values = new LinkedHashMap<>();
        String rest = text;
        while (!rest.isEmpty()) {
            int equals = rest.indexOf('=');
            String key = equals < 0 ? rest : rest.substring(0, equals);
            if (equals < 0 || !known.contains(key)) {
                throw new IllegalArgumentException("모르는 값입니다: " + key);
            }
            rest = rest.substring(equals + 1);
            String value = rest;
            if (key.equals(last)) {
                rest = "";
            } else {
                String[] split = rest.split("\\s+", 2);
                value = split[0];
                rest = split.length > 1 ? split[1] : "";
            }
            if (values.put(key, value.strip()) != null) {
                throw new IllegalArgumentException(key + "가 두 번 나옵니다");
            }
        }
        return values;
    }

    private static String required(Map<String, String> values, String key) {
        String value = values.get(key);
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException(key + "의 값이 없습니다");
        }
        return value;
    }

    private static @Nullable String value(Map<String, String> values, String key) {
        String value = required(values, key);
        return value.equals(NONE) ? null : value;
    }

    private static @Nullable LocalDate date(Map<String, String> values, String key) {
        String value = value(values, key);
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(key + "의 날짜가 yyyy-MM-dd가 아닙니다: " + value);
        }
    }

    private static List<String> list(Map<String, String> values, String key) {
        return values.containsKey(key) ? List.of(required(values, key).split(",")) : List.of();
    }

    private static String number(String number) {
        if (!NUMBER.matcher(Objects.requireNonNull(number))
                .matches()) {
            throw new IllegalArgumentException("번호는 앞의 0 없이 21445나 2026-9처럼 적습니다: " + number);
        }
        return number;
    }
}

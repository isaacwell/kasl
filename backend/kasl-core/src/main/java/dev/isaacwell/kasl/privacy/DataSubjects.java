package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.privacy.DataSubjectGroups.GroupCondition;
import dev.isaacwell.kasl.privacy.DataSubjectGroups.GroupField;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 등록된 정보주체 종류({@link DataSubjectKind} 빈)를 모으고, 참조를 읽고, 묶음 조건을 검사해 요약을 만든다. 제공 대장, 정보주체 요구, 찾기 API가 함께 쓴다.
 */
@ModuleApi
public class DataSubjects {

    /** 정보주체 참조의 모양({@code member:42}). */
    public static final Pattern REF = Pattern.compile("([a-z][a-z0-9-]{0,49}):([0-9]{1,18})");

    private static final int VALUE_MAX = 200;

    /** 어떤 기록과도 맞지 않는 번호. 시작할 때의 검사가 묻는다. */
    private static final long NO_ID = 0;

    private final Supplier<List<DataSubjectKind>> kinds;

    private final MessageSource messages;

    /**
     * @param kinds
     *            등록된 종류. 쓸 때마다 꺼낸다
     * @param messages
     *            종류·조건 칸의 이름표
     */
    public DataSubjects(Supplier<List<DataSubjectKind>> kinds, MessageSource messages) {
        this.kinds = kinds;
        this.messages = messages;
    }

    /** 등록된 종류(등록한 순서). */
    public List<DataSubjectKind> kinds() {
        return kinds.get();
    }

    /** 그 이름의 종류. */
    public Optional<DataSubjectKind> find(String type) {
        return kinds().stream()
                .filter(kind -> kind.type()
                        .equals(type))
                .findFirst();
    }

    /**
     * 그 이름의 종류. 없으면 400.
     *
     * @param field
     *            오류를 붙일 칸
     */
    public DataSubjectKind require(@Nullable String type, String field) {
        if (type == null) {
            throw InvalidInputException.of(field, "kasl.privacy.error.subject-type");
        }
        return find(type).orElseThrow(() -> InvalidInputException.of(field, "kasl.privacy.error.subject-type"));
    }

    /**
     * 등록된 종류를 쓸 수 있는지 본다. 웹 앱이 시작할 때 부른다: 이름이 겹치지 않는지, 표시 이름이 문구 사전에 있는지, 찾기·다시 보이기·파기 확인·세기가 실제 DB에서 도는지. 파기 확인이 틀리면 밤
     * 작업이 제공 기록과 정보주체 요구의 연결을 지울 수 있고 되돌릴 수 없으므로, 그 전에 멈춘다.
     *
     * @throws IllegalStateException
     *             쓸 수 없는 종류가 있을 때
     */
    public void verify() {
        Set<String> types = new HashSet<>();
        for (DataSubjectKind kind : kinds()) {
            if (!types.add(kind.type())) {
                throw new IllegalStateException("같은 이름의 정보주체 종류가 두 번 등록됐습니다: " + kind.type()
                        + ". DataSubjectKind 빈마다 다른 이름을 사용하세요. member, form-submission, comment는 KASL이 사용하는 이름입니다");
            }
            if (messages.getMessage(kind.labelKey(), null, null, KaslLocales.ADMIN_LOCALE) == null) {
                throw new IllegalStateException("정보주체의 종류 " + kind.type() + "의 표시 이름이 문구 사전에 없습니다. "
                        + "사이트 사전(messages/site…)에 문구를 두세요: " + kind.labelKey());
            }
            verify(kind, "찾기(DataSubjectSearch)", () -> kind.search()
                    .verify());
            verify(kind, "다시 표시(DataSubjectSearch.describe)", () -> requireNone(kind.search()
                    .describe(List.of(NO_ID))));
            verify(kind, "파기 확인(SubjectExistence)", () -> requireMissing(kind.existence()
                    .missing(List.of(NO_ID))));
            verify(kind, "세기(SubjectCount)", () -> kind.count()
                    .current());
            kind.groups()
                    .ifPresent(groups -> verify(kind, "묶음(DataSubjectGroups)", () -> requireDistinct(groups.fields())));
        }
    }

    private static void verify(DataSubjectKind kind, String part, Runnable check) {
        try {
            check.run();
        } catch (RuntimeException e) {
            throw new IllegalStateException(
                    "정보주체의 종류 " + kind.type() + "의 " + part + "를 사용할 수 없습니다. DataSubjectKind를 만들 때 "
                            + "넘긴 SQL이나 구현을 수정하세요. " + e.getMessage(),
                    e);
        }
    }

    private static void requireNone(List<DataSubjectCandidate> found) {
        if (!found.isEmpty()) {
            throw new IllegalStateException("없는 번호(" + NO_ID + ")를 물었는데 기록을 돌려줬습니다. :ids에 든 번호의 기록만 돌려줘야 합니다");
        }
    }

    private static void requireMissing(Set<Long> missing) {
        if (!missing.equals(Set.of(NO_ID))) {
            throw new IllegalStateException("없는 번호(" + NO_ID + ")를 물었는데 파기됐다고 답하지 않았습니다. SubjectExistence.sql의 SQL은 "
                    + "아직 있는 기록의 id만 돌려줘야 합니다(예: SELECT id FROM site.counsel WHERE id IN (:ids))");
        }
    }

    private static void requireDistinct(List<GroupField> fields) {
        Set<String> names = new HashSet<>();
        for (GroupField field : fields) {
            if (!names.add(field.name())) {
                throw new IllegalStateException("조건 입력란의 이름이 겹칩니다: " + field.name());
            }
        }
    }

    /** 표시 이름(관리자 언어). */
    public String label(DataSubjectKind kind) {
        return text(kind.labelKey());
    }

    /** 메시지 키의 글(관리자 언어). 없으면 키 그대로. */
    public String text(String key) {
        return Objects.requireNonNullElse(messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE), key);
    }

    /** 값을 넣은 메시지 키의 글(관리자 언어). 없으면 키 그대로. */
    public String text(String key, Object... arguments) {
        return Objects.requireNonNullElse(messages.getMessage(key, arguments, key, KaslLocales.ADMIN_LOCALE), key);
    }

    /** 등록된 종류마다 지금 보관하는 수(등록한 순서). 부를 때마다 DB에서 센다. */
    public List<KindCount> counts() {
        return kinds().stream()
                .map(kind -> new KindCount(kind.type(), label(kind), kind.count()
                        .unit(),
                        kind.count()
                                .current()))
                .toList();
    }

    /**
     * 참조를 읽는다.
     *
     * @throws InvalidInputException
     *             모양이 맞지 않을 때(400)
     */
    public static Ref parse(@Nullable String ref, String field) {
        if (ref == null) {
            throw InvalidInputException.of(field, "kasl.privacy.error.subject-ref");
        }
        var matcher = REF.matcher(ref);
        if (!matcher.matches()) {
            throw InvalidInputException.of(field, "kasl.privacy.error.subject-ref");
        }
        return new Ref(matcher.group(1), Long.parseLong(matcher.group(2)));
    }

    /**
     * 참조들을 읽어 종류마다 모은다. 등록되지 않은 종류이거나 없는(파기된) 기록이면 400.
     *
     * @param field
     *            오류를 붙일 칸
     * @return 종류의 이름과 id(적은 순서, 겹친 것은 하나)
     */
    public Map<String, List<Long>> requireExisting(Collection<String> refs, String field) {
        Map<String, Set<Long>> grouped = new LinkedHashMap<>();
        for (String ref : refs) {
            Ref parsed = parse(ref, field);
            require(parsed.type(), field);
            grouped.computeIfAbsent(parsed.type(), key -> new java.util.LinkedHashSet<>())
                    .add(parsed.id());
        }
        Map<String, List<Long>> result = new LinkedHashMap<>();
        for (Map.Entry<String, Set<Long>> entry : grouped.entrySet()) {
            DataSubjectKind kind = require(entry.getKey(), field);
            Set<Long> found = existing(kind, entry.getValue());
            if (!found.containsAll(entry.getValue())) {
                throw InvalidInputException.of(field, "kasl.privacy.error.subject-missing");
            }
            result.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return result;
    }

    /** 그 id들 가운데 지금 있는 것. */
    public Set<Long> existing(DataSubjectKind kind, Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Set.of();
        }
        Set<Long> missing = kind.existence()
                .missing(ids);
        return ids.stream()
                .filter(id -> !missing.contains(id))
                .collect(Collectors.toSet());
    }

    /** 고른 기록을 다시 보인다(없는 것은 빠진다). */
    public List<DataSubjectCandidate> describe(DataSubjectKind kind, Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return kind.search()
                .describe(ids);
    }

    /**
     * 묶음 조건을 검사한다. 모르는 칸, 날짜가 아닌 값, 목록에 없는 값은 400. 빈 값은 뺀다.
     *
     * @param field
     *            오류를 붙일 칸
     */
    public GroupCondition checkCondition(DataSubjectGroups groups, @Nullable Map<String, String> raw, String field) {
        Map<String, String> values = new LinkedHashMap<>();
        if (raw == null) {
            return new GroupCondition(values);
        }
        Map<String, GroupField> fields = groups.fields()
                .stream()
                .collect(Collectors.toMap(GroupField::name, f -> f, (a, b) -> a, LinkedHashMap::new));
        for (Map.Entry<String, String> entry : raw.entrySet()) {
            String value = entry.getValue();
            if (value == null || value.isBlank()) {
                continue;
            }
            GroupField known = fields.get(entry.getKey());
            String stripped = value.strip();
            if (known == null || stripped.length() > VALUE_MAX) {
                throw InvalidInputException.of(field, "kasl.privacy.error.group-condition");
            }
            switch (known.kind()) {
                case DATE -> {
                    try {
                        LocalDate.parse(stripped);
                    } catch (DateTimeParseException e) {
                        throw InvalidInputException.of(field, "kasl.privacy.error.group-condition");
                    }
                }
                case SELECT -> {
                    if (known.options()
                            .stream()
                            .noneMatch(option -> option.value()
                                    .equals(stripped))) {
                        throw InvalidInputException.of(field, "kasl.privacy.error.group-condition");
                    }
                }
                case TEXT -> {
                    // 글은 그대로 둔다
                }
            }
            values.put(known.name(), stripped);
        }
        return new GroupCondition(values);
    }

    /**
     * 사람이 읽는 조건의 요약(관리자 언어). 종류가 나중에 사라져도 읽히도록 대장 행에 함께 둔다. 예: "회원 · 상태: 활성 · 가입일 시작: 2026-01-01".
     */
    public String summary(DataSubjectKind kind, DataSubjectGroups groups, GroupCondition condition) {
        List<String> parts = new ArrayList<>();
        parts.add(label(kind));
        if (condition.values()
                .isEmpty()) {
            parts.add(text("kasl.privacy.subjects.group.all"));
        }
        for (GroupField known : groups.fields()) {
            String value = condition.textOrNull(known.name());
            if (value == null) {
                continue;
            }
            String shown = known.options()
                    .stream()
                    .filter(option -> option.value()
                            .equals(value))
                    .findFirst()
                    .map(option -> text(option.labelKey()))
                    .orElse(value);
            parts.add(text(known.labelKey()) + ": " + shown);
        }
        String joined = String.join(" · ", parts);
        return joined.length() > 1000 ? joined.substring(0, 1000) : joined;
    }

    /**
     * 종류 하나가 지금 보관하는 수.
     *
     * @param type
     *            종류의 이름
     * @param label
     *            표시 이름(관리자 언어)
     * @param unit
     *            세는 단위
     * @param count
     *            수
     */
    public record KindCount(String type, String label, SubjectCount.Unit unit, long count) {
    }

    /**
     * 정보주체 참조 하나.
     *
     * @param type
     *            종류
     * @param id
     *            기록 id
     */
    public record Ref(String type, long id) {

        @Override
        public String toString() {
            return type + ":" + id;
        }
    }
}

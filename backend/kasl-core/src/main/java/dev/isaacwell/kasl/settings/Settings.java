package dev.isaacwell.kasl.settings;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.audit.internal.CoreAuditAction;
import dev.isaacwell.kasl.compliance.ComplianceCheck;
import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.core.internal.ShortCache;
import dev.isaacwell.kasl.settings.internal.SettingRepository.Row;
import dev.isaacwell.kasl.settings.internal.SettingRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 설정 저장소. 관리자가 화면에서 바꾸는 값을 타입에 맞게 읽고 쓴다.
 *
 * <ul>
 * <li>키는 {@link SettingKey}로 코드에 정의하고 {@link SettingDefinitions} 빈으로 등록한다. 등록하지 않은 키는 읽기도 저장도 거부한다.
 * <li>저장된 값이 없으면 키의 기본값이다. 언어별 값은 그 언어 → 기본 언어 → 기본값 순서로 찾는다.
 * <li>변경은 감사 로그에 변경 전후 값과 사유로 남는다(같은 트랜잭션).
 * <li>법정 기준보다 느슨한 값은 저장하지 않는다.
 * </ul>
 *
 * <p>
 * 권한과 재인증은 여기서 검사하지 않는다. 관리자 API 계층이 {@link SettingKey#access()}와 {@link SettingKey#requiresReauthentication()}를 읽어
 * 검사한다.
 *
 * <p>
 * <b>캐시</b>: 전체 설정을 한 번에 읽어 짧은 시간({@code kasl.settings.cache-ttl}, 기본 5초) 동안 쓴다. 이 인스턴스에서 바꾸면 바로 비운다. 다른 인스턴스나 서버 명령(별도
 * JVM)이 바꾼 값은 늦어도 그 시간 뒤에 보인다. 알림 통로를 따로 두지 않고 단순하게 했다. 설정을 쓴 트랜잭션 안에서는 캐시를 거치지 않고 DB에서 읽어, 커밋 전의 값이 다른 요청에 새지 않는다. 그때
 * 읽은 값은 그 트랜잭션만 다음에 쓸 때까지 다시 쓴다: 저장한 뒤 화면에 돌려줄 값을 만들며 수십 번 읽어도 DB에는 한 번만 묻는다.
 */
public class Settings {

    private static final String NO_LOCALE = "";

    private final SettingRepository repository;

    private final AuditLog auditLog;

    private final AuditContextProvider contextProvider;

    private final Clock clock;

    private final String defaultLocale;

    private final Map<String, SettingKey<?>> keys;

    /** 키를 내놓은 등록. 지금 쓰는 키인지 여기에 묻는다. */
    private final Map<String, SettingDefinitions> owners;

    private final TransactionTemplate transaction;

    private final List<SettingChangeListener> listeners = new CopyOnWriteArrayList<>();

    private final Map<String, Object> defaults;

    private final ShortCache<Map<String, Row>> cache;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     * @param transactionManager
     *            앱의 트랜잭션 관리자
     * @param auditLog
     *            변경을 기록할 감사 로그
     * @param contextProvider
     *            지금의 행위자({@code updated_by}에 쓴다)
     * @param clock
     *            현재 시각의 출처
     * @param definitions
     *            등록된 키
     * @param defaultLocale
     *            기본 언어({@code kasl.i18n.default-locale})
     * @param cacheTtl
     *            캐시를 쓰는 시간. 0이면 캐시하지 않는다
     * @param binder
     *            설정 파일의 값. 기본값을 설정 파일에서 읽는 키({@link SettingKey#defaultSource()})가 쓴다
     * @throws IllegalStateException
     *             설정 파일에서 읽은 기본값이 키의 검증이나 법정 기준을 지키지 못할 때
     */
    public Settings(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, AuditLog auditLog,
            AuditContextProvider contextProvider, Clock clock, List<SettingDefinitions> definitions,
            String defaultLocale, Duration cacheTtl, Binder binder) {
        this.repository = new SettingRepository(jdbcClient);
        this.auditLog = auditLog;
        this.contextProvider = contextProvider;
        this.clock = clock;
        this.defaultLocale = defaultLocale;
        this.cache = new ShortCache<>(cacheTtl);
        this.keys = register(definitions);
        this.owners = owners(definitions);
        this.defaults = resolveDefaults(keys.values(), binder);
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * 이 사이트가 지금 쓰는 키(등록한 순서). 꺼진 기능의 키는 빠진다({@link SettingDefinitions#used(SettingKey)}). 사이트 설정 API가 목록을 만드는 데 쓴다.
     */
    public List<SettingKey<?>> keys() {
        List<SettingKey<?>> found = new ArrayList<>();
        for (SettingKey<?> key : keys.values()) {
            if (used(key)) {
                found.add(key);
            }
        }
        return List.copyOf(found);
    }

    /**
     * 이름으로 이 사이트가 지금 쓰는 키를 찾는다. 꺼진 기능의 키는 없는 키로 다룬다.
     */
    public Optional<SettingKey<?>> findKey(String name) {
        SettingKey<?> key = keys.get(name);
        return key == null || !used(key) ? Optional.empty() : Optional.of(key);
    }

    private boolean used(SettingKey<?> key) {
        SettingDefinitions owner = owners.get(key.name());
        return owner == null || owner.used(key);
    }

    private static Map<String, SettingDefinitions> owners(List<SettingDefinitions> definitions) {
        Map<String, SettingDefinitions> found = new HashMap<>();
        for (SettingDefinitions definition : definitions) {
            for (SettingKey<?> key : definition.settingKeys()) {
                found.put(key.name(), definition);
            }
        }
        return Map.copyOf(found);
    }

    /**
     * 저장된 값이 없을 때 실제로 쓰는 값: 설정 파일에서 기본값을 읽는 키는 그 값, 아니면 코드의 기본값이다. 서버의 판정, 사이트 설정 API의 기본값과 [기본값으로] 확인창이 모두 이 값을 쓴다.
     *
     * @throws UnknownSettingKeyException
     *             등록하지 않은 키일 때
     */
    @SuppressWarnings("unchecked")
    public <T> T defaultValue(SettingKey<T> key) {
        requireRegistered(key);
        Object resolved = defaults.get(key.name());
        return resolved == null ? key.defaultValue() : (T) resolved;
    }

    /**
     * 여러 키의 값을 한 트랜잭션에서 저장한다(묶음 폼). 하나라도 거부되면 아무것도 바뀌지 않는다. 감사 기록은 키마다 남고 사유는 모두 같다. 값이 그대로인 키는 쓰지 않는다.
     *
     * @param values
     *            키와 새 값, 화면이 읽었던 버전(확인하지 않으려면 {@code null})
     * @param reason
     *            바꾸는 사유
     * @throws InvalidSettingValueException
     *             값 하나라도 검증·법정 기준·사유를 지키지 못했을 때
     * @throws SettingConflictException
     *             읽었던 버전과 지금 버전이 다를 때
     */
    public void setAll(List<Assignment<?>> values, @Nullable String reason) {
        transaction.executeWithoutResult(status -> {
            for (Assignment<?> assignment : values) {
                assign(assignment, reason);
            }
        });
    }

    private <T> void assign(Assignment<T> assignment, @Nullable String reason) {
        Long version = assignment.expectedVersion();
        set(assignment.key(), null, assignment.value(), new SettingChange(reason, version));
    }

    /**
     * 묶음 저장의 한 칸.
     *
     * @param <T>
     *            값의 타입
     * @param key
     *            키(언어별 값을 갖지 않는 키)
     * @param value
     *            새 값
     * @param expectedVersion
     *            화면이 읽었던 버전. 확인하지 않으려면 {@code null}
     */
    public record Assignment<T>(SettingKey<T> key, T value, @Nullable Long expectedVersion) {
    }

    /**
     * 값이 바뀔 때 부를 곳을 더한다. 바꾼 트랜잭션 안에서 감사 기록 다음에 불린다: 여기서 예외가 나면 변경도 되돌려진다.
     */
    public void addChangeListener(SettingChangeListener listener) {
        listeners.add(listener);
    }

    /**
     * 값을 읽는다. 언어별 값을 갖는 키면 기본 언어의 값이다.
     *
     * @throws UnknownSettingKeyException
     *             등록하지 않은 키일 때
     */
    public <T> T get(SettingKey<T> key) {
        return get(key, defaultLocale);
    }

    /**
     * 주어진 언어의 값을 읽는다. 그 언어의 값이 없으면 기본 언어의 값, 그것도 없으면 키의 기본값이다. 언어별 값을 갖지 않는 키는 언어와 관계없이 같은 값이다.
     *
     * @param locale
     *            언어 코드(BCP 47, 예: {@code en})
     * @throws UnknownSettingKeyException
     *             등록하지 않은 키일 때
     */
    public <T> T get(SettingKey<T> key, String locale) {
        requireRegistered(key);
        Map<String, Row> rows = rows();
        Row row;
        if (key.localized()) {
            row = rows.get(cell(key.name(), locale));
            if (row == null) {
                row = rows.get(cell(key.name(), defaultLocale));
            }
        } else {
            row = rows.get(cell(key.name(), NO_LOCALE));
        }
        if (row == null) {
            return defaultValue(key);
        }
        return decode(key, row.json());
    }

    /**
     * 한 칸(키와 언어)의 저장 상태를 읽는다. 다른 언어로 넘어가지 않는다. 편집 화면이 쓴다.
     *
     * @param locale
     *            언어 코드. 언어별 값을 갖지 않는 키는 {@code null}
     */
    public <T> SettingValue<T> find(SettingKey<T> key, @Nullable String locale) {
        requireRegistered(key);
        Row row = rows().get(cell(key.name(), storedLocale(key, locale)));
        if (row == null) {
            return new SettingValue<>(defaultValue(key), false, 0, null, null);
        }
        return new SettingValue<>(decode(key, row.json()), true, row.version(), row.updatedAt(), row.updatedBy());
    }

    /**
     * 값을 저장한다. 언어별 값을 갖는 키면 기본 언어의 값을 바꾼다.
     *
     * @throws UnknownSettingKeyException
     *             등록하지 않은 키일 때
     * @throws InvalidSettingValueException
     *             검증을 통과하지 못했거나, 꼭 채울 값을 비우려 하거나, 법정 기준보다 느슨하거나, 필요한 사유가 없을 때
     * @throws SettingConflictException
     *             읽었던 버전과 지금 버전이 다를 때
     */
    public <T> void set(SettingKey<T> key, T value, SettingChange change) {
        set(key, key.localized() ? defaultLocale : null, value, change);
    }

    /**
     * 주어진 언어의 값을 저장한다. 변경 전후 값과 사유를 같은 트랜잭션에서 감사 로그에 남긴다. 값이 그대로면 아무것도 하지 않는다. 글 값은 앞뒤 공백을 빼고 저장한다. 꼭 채울
     * 키({@link SettingKey#required()})는 기본 언어의 값을 비울 수 없고, 다른 언어의 값을 비우면 그 언어의 값을 지운다(기본 언어의 값을 쓴다).
     *
     * @param locale
     *            언어 코드. 언어별 값을 갖지 않는 키는 {@code null}
     */
    public <T> void set(SettingKey<T> key, @Nullable String locale, T given, SettingChange change) {
        requireRegistered(key);
        String storedLocale = storedLocale(key, locale);
        T value = strip(given);
        if (key.required() && "".equals(value)) {
            if (isMainCell(storedLocale)) {
                throw new InvalidSettingValueException(key.name(), InvalidSettingValueException.REQUIRED, List.of());
            }
            reset(key, locale, change);
            return;
        }
        SettingProblem invalid = key.problem(value);
        if (invalid != null) {
            throw new InvalidSettingValueException(key.name(), invalid);
        }
        List<ComplianceCheck> violations = ComplianceValidator.violations(key.complianceChecks(value));
        if (!violations.isEmpty()) {
            throw new InvalidSettingValueException(key.name(), InvalidSettingValueException.COMPLIANCE, violations);
        }
        requireReason(key, change);
        Object after = key.type()
                .toJson(value);
        String afterJson = Json.write(after);
        transaction.executeWithoutResult(status -> {
            Row before = lock(key.name(), storedLocale);
            checkVersion(key, change, before);
            if (before != null && Objects.equals(Json.read(before.json()), Json.read(afterJson))) {
                return;
            }
            markWriting();
            repository.upsert(key.name(), storedLocale, afterJson, currentAdminId(), clock.instant());
            forgetWritingRows();
            recordChange(key, storedLocale, before == null ? null : Json.read(before.json()), after, change);
        });
    }

    /**
     * 저장된 값을 지워 키의 기본값으로 되돌린다. 언어별 값을 갖는 키면 기본 언어의 값을 지운다({@link #set(SettingKey, Object, SettingChange)}의 짝).
     */
    public <T> void reset(SettingKey<T> key, SettingChange change) {
        reset(key, key.localized() ? defaultLocale : null, change);
    }

    /**
     * 저장된 값을 지워 키의 기본값(언어별 값이면 기본 언어의 값)으로 되돌린다. 감사 로그에 남는다. 저장된 값이 없으면 아무것도 하지 않는다.
     *
     * @param locale
     *            언어 코드. 언어별 값을 갖지 않는 키는 {@code null}
     * @throws InvalidSettingValueException
     *             꼭 채울 값인데 기본값이 비어 있어, 되돌리면 값이 비게 될 때
     */
    public <T> void reset(SettingKey<T> key, @Nullable String locale, SettingChange change) {
        requireRegistered(key);
        String storedLocale = storedLocale(key, locale);
        if (key.required() && isMainCell(storedLocale) && "".equals(defaultValue(key))) {
            throw new InvalidSettingValueException(key.name(), InvalidSettingValueException.REQUIRED, List.of());
        }
        requireReason(key, change);
        transaction.executeWithoutResult(status -> {
            Row before = lock(key.name(), storedLocale);
            checkVersion(key, change, before);
            if (before == null) {
                return;
            }
            markWriting();
            repository.delete(key.name(), storedLocale);
            forgetWritingRows();
            recordChange(key, storedLocale, Json.read(before.json()), null, change);
        });
    }

    /** 키를 등록한다. 같은 이름의 키나, 같은 id인데 제목·순서가 다른 묶음이 있으면 시작하지 않는다. */
    static Map<String, SettingKey<?>> register(List<SettingDefinitions> definitions) {
        Map<String, SettingKey<?>> keys = new LinkedHashMap<>();
        Map<String, SettingGroup> groups = new HashMap<>();
        Map<String, FormEntry> forms = new HashMap<>();
        for (SettingDefinitions definition : definitions) {
            for (SettingKey<?> key : definition.settingKeys()) {
                if (keys.putIfAbsent(key.name(), key) != null) {
                    throw new IllegalStateException("같은 이름의 설정 키가 두 번 등록됐습니다: " + key.name());
                }
                SettingGroup group = key.group();
                SettingGroup known = groups.putIfAbsent(group.id(), group);
                if (known != null && !known.equals(group)) {
                    throw new IllegalStateException("같은 이름의 설정 묶음이 다르게 정의됐습니다: " + known + ", " + group
                            + " (키 " + key.name() + ")");
                }
                registerForm(forms, key);
            }
        }
        return Collections.unmodifiableMap(keys);
    }

    /** 묶음 폼의 규칙: 같은 id는 같은 정의, 같은 묶음(탭), 언어별 값을 갖지 않는 키, 내부 키가 아님. */
    private static void registerForm(Map<String, FormEntry> forms, SettingKey<?> key) {
        SettingForm form = key.form();
        if (form == null) {
            return;
        }
        if (key.localized() || key.internal()) {
            throw new IllegalStateException("묶음 폼에는 언어별 값을 갖거나 내부용인 키를 넣을 수 없습니다: " + key.name());
        }
        FormEntry known = forms.putIfAbsent(form.id(), new FormEntry(form, key.group()));
        if (known != null && (!known.form()
                .equals(form)
                || !known.group()
                        .equals(key.group()))) {
            throw new IllegalStateException("같은 이름의 설정 폼이 다르게 정의됐거나 다른 묶음에 있습니다: " + form.id() + " (키 "
                    + key.name() + ")");
        }
    }

    private record FormEntry(SettingForm form, SettingGroup group) {
    }

    /** 설정 파일에서 기본값을 읽는 키의 값을 읽고 검사한다. */
    private static Map<String, Object> resolveDefaults(Iterable<SettingKey<?>> keys, Binder binder) {
        Map<String, Object> defaults = new HashMap<>();
        for (SettingKey<?> key : keys) {
            Object value = resolveDefault(key, binder);
            if (value != null) {
                defaults.put(key.name(), value);
            }
        }
        return Collections.unmodifiableMap(defaults);
    }

    private static <T> @Nullable T resolveDefault(SettingKey<T> key, Binder binder) {
        Function<Binder, T> source = key.defaultSource();
        if (source == null) {
            return null;
        }
        T value = source.apply(binder);
        SettingProblem invalid = key.problem(value);
        if (invalid != null) {
            throw new IllegalStateException("설정 파일의 " + key.name() + " 기본값이 검증을 통과하지 못합니다(" + invalid
                    .messageKey() + "): "
                    + value);
        }
        List<ComplianceCheck> violations = ComplianceValidator.violations(key.complianceChecks(value));
        if (!violations.isEmpty()) {
            throw new IllegalStateException("설정 파일의 " + key.name() + " 기본값이 법정 기준보다 느슨합니다: " + violations.get(0)
                    .describe());
        }
        return value;
    }

    private void requireRegistered(SettingKey<?> key) {
        // 이름만 같은 다른 정의(다른 타입이나 규칙)로 읽고 쓰지 못하게 등록한 객체 그 자체인지 본다.
        if (keys.get(key.name()) != key) {
            throw new UnknownSettingKeyException(key.name());
        }
    }

    private String storedLocale(SettingKey<?> key, @Nullable String locale) {
        if (key.localized()) {
            if (locale == null || locale.isBlank()) {
                throw new InvalidSettingValueException(key.name(), InvalidSettingValueException.LOCALE, List.of());
            }
            return locale;
        }
        if (locale != null && !locale.isEmpty()) {
            throw new InvalidSettingValueException(key.name(), InvalidSettingValueException.LOCALE, List.of());
        }
        return NO_LOCALE;
    }

    /** 언어별 값을 갖지 않는 키의 값이거나 기본 언어의 값인지. 비우면 대신 쓸 값이 기본값뿐이다. */
    private boolean isMainCell(String storedLocale) {
        return storedLocale.equals(NO_LOCALE) || storedLocale.equals(defaultLocale);
    }

    @SuppressWarnings("unchecked")
    private static <T> T strip(T value) {
        return value instanceof String text ? (T) text.strip() : value;
    }

    private static void requireReason(SettingKey<?> key, SettingChange change) {
        String reason = change.reason();
        if (key.requiresReason() && (reason == null || reason.isBlank())) {
            throw new InvalidSettingValueException(key.name(), InvalidSettingValueException.REASON_REQUIRED,
                    List.of());
        }
    }

    private static void checkVersion(SettingKey<?> key, SettingChange change, @Nullable Row before) {
        Long expected = change.expectedVersion();
        long actual = before == null ? 0 : before.version();
        if (expected != null && expected != actual) {
            throw new SettingConflictException(key.name(), expected, actual);
        }
    }

    private void recordChange(SettingKey<?> key, String storedLocale, @Nullable Object before, @Nullable Object after,
            SettingChange change) {
        auditLog.record(AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                .target("setting", key.name())
                .detail("locale", storedLocale.isEmpty() ? null : storedLocale)
                .detail("before", before)
                .detail("after", after)
                .detail("reason", change.reason())
                .build());
        SettingChanged changed = new SettingChanged(key, storedLocale.isEmpty() ? null : storedLocale, before, after);
        for (SettingChangeListener listener : listeners) {
            listener.settingChanged(changed);
        }
    }

    private @Nullable Long currentAdminId() {
        AuditActor actor = contextProvider.current()
                .actor();
        return actor.type() == AuditActorType.ADMIN ? actor.id() : null;
    }

    private <T> T decode(SettingKey<T> key, String json) {
        Object value = Json.read(json);
        if (value == null) {
            return defaultValue(key);
        }
        return key.type()
                .fromJson(value);
    }

    private @Nullable Row lock(String key, String locale) {
        return repository.lock(key, locale)
                .orElse(null);
    }

    private Map<String, Row> rows() {
        Writing writing = writing();
        if (writing != null) {
            Map<String, Row> rows = writing.rows;
            if (rows == null) {
                rows = load();
                writing.rows = rows;
            }
            return rows;
        }
        return cache.get(clock.instant(), this::load);
    }

    /** 캐시를 바로 비운다. 다른 길(테스트의 표 비우기, 복원 등)로 값이 바뀌었을 때 쓴다. */
    public void invalidate() {
        forgetWritingRows();
        cache.invalidate();
    }

    private Map<String, Row> load() {
        Map<String, Row> rows = new LinkedHashMap<>();
        for (Row row : repository.findAll()) {
            rows.put(cell(row.key(), row.locale()), row);
        }
        return rows;
    }

    /**
     * 이 트랜잭션이 설정을 썼다고 표시한다. 끝날 때까지 이 스레드의 읽기는 캐시를 거치지 않고, 끝나면(커밋이든 롤백이든) 캐시를 비운다. 새 트랜잭션을 시작해 이 트랜잭션이 멈춘 동안에는 표시를 거둔다:
     * 다른 연결로 읽은 값이 이 트랜잭션의 값과 섞이지 않는다.
     */
    private void markWriting() {
        if (writing() != null) {
            return;
        }
        Writing writing = new Writing();
        TransactionSynchronizationManager.bindResource(this, writing);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void suspend() {
                TransactionSynchronizationManager.unbindResourceIfPossible(Settings.this);
            }

            @Override
            public void resume() {
                TransactionSynchronizationManager.bindResource(Settings.this, writing);
            }

            @Override
            public void afterCompletion(int status) {
                TransactionSynchronizationManager.unbindResourceIfPossible(Settings.this);
                cache.invalidate();
            }
        });
    }

    private @Nullable Writing writing() {
        return (Writing) TransactionSynchronizationManager.getResource(this);
    }

    /** 이 트랜잭션에서 읽어 둔 값을 버린다. 방금 쓴 값이 다음 읽기에 보인다. */
    private void forgetWritingRows() {
        Writing writing = writing();
        if (writing != null) {
            writing.rows = null;
        }
    }

    /** 설정을 쓴 트랜잭션에서 읽어 둔 값. 그 트랜잭션의 스레드만 쓴다. */
    private static final class Writing {

        private @Nullable Map<String, Row> rows;
    }

    private static String cell(String key, String locale) {
        return key + " " + locale;
    }
}

package dev.isaacwell.kasl.legal.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.legal.RetentionSettingSource;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 앱이 일반(웹) 모드로 시작하면 보관 기간 설정({@link RetentionSettingSource})을 마지막으로 적용한 값({@code kasl.retention_setting_applied})과
 * 비교한다.
 *
 * <ul>
 * <li>처음 보는 설정이면 "처음 값"을 감사 로그({@code legal.retention.initial})에 남기고 행을 만든다.
 * <li>값이 바뀌었으면 옛 값과 새 값을 감사 로그({@code legal.retention.change})에 남기고 행을 고친다. 감사 기록의 시각이 새 값을 적용하기 시작한 때다.
 * <li>모듈을 빼 설정이 없어졌으면 새 값 없이 {@code legal.retention.change}를 남기고 행을 지운다.
 * </ul>
 * 값은 설정 파일에만 있어 누가 바꿨는지 앱은 모른다: 행위자는 "설정 파일"({@code kasl.audit.system.retention-settings})이다. 이 기록은 다른 감사 기록과 같은 보관 규칙을
 * 따른다.
 */
public class RetentionSettingRecorder implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger LOG = LoggerFactory.getLogger(RetentionSettingRecorder.class);

    /** 감사 로그의 행위자 이름({@code kasl.audit.system.retention-settings}). */
    public static final String ACTOR_NAME = "retention-settings";

    private final Supplier<List<RetentionSettingSource>> sources;

    private final JdbcClient jdbc;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param sources
     *            설정을 내놓는 곳(쓸 때 꺼낸다)
     * @param jdbc
     *            DB
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            비교와 기록을 한 번에 하는 트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public RetentionSettingRecorder(Supplier<List<RetentionSettingSource>> sources, JdbcClient jdbc,
            AuditLog auditLog, TransactionTemplate transaction, Clock clock) {
        this.sources = sources;
        this.jdbc = jdbc;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        record();
    }

    /**
     * 지금 설정을 마지막으로 적용한 값과 비교해 적는다.
     *
     * @return 감사 로그에 남긴 기록의 수
     */
    public int record() {
        Map<String, @Nullable String> next = new LinkedHashMap<>();
        for (RetentionSettingSource source : sources.get()) {
            for (RetentionSettingSource.Setting setting : source.retentionSettings()) {
                if (next.containsKey(setting.name())) {
                    throw new IllegalStateException("보관 기간 설정의 이름이 겹칩니다: " + setting.name());
                }
                next.put(setting.name(), setting.value());
            }
        }
        Integer recorded = transaction.execute(status -> {
            Map<String, @Nullable String> applied = applied();
            Timestamp now = Timestamp.from(clock.instant());
            List<AuditEntry> entries = new ArrayList<>();
            next.forEach((name, value) -> {
                if (!applied.containsKey(name)) {
                    jdbc.sql(
                            "INSERT INTO kasl.retention_setting_applied (name, value, applied_at) VALUES (:name, :value, :now)")
                            .param("name", name)
                            .param("value", value)
                            .param("now", now)
                            .update();
                    entries.add(entry(LegalAuditAction.RETENTION_INITIAL, name).detail("after", value)
                            .build());
                } else if (!Objects.equals(applied.get(name), value)) {
                    jdbc.sql(
                            "UPDATE kasl.retention_setting_applied SET value = :value, applied_at = :now WHERE name = :name")
                            .param("name", name)
                            .param("value", value)
                            .param("now", now)
                            .update();
                    entries.add(entry(LegalAuditAction.RETENTION_CHANGE, name).detail("before", applied.get(name))
                            .detail("after", value)
                            .build());
                    LOG.warn("보관 기간 설정이 바뀌었습니다: {} {} → {}", name, applied.get(name), value);
                }
            });
            applied.forEach((name, value) -> {
                if (!next.containsKey(name)) {
                    jdbc.sql("DELETE FROM kasl.retention_setting_applied WHERE name = :name")
                            .param("name", name)
                            .update();
                    entries.add(entry(LegalAuditAction.RETENTION_CHANGE, name).detail("before", value)
                            .detail("after", null)
                            .build());
                    LOG.warn("보관 기간 설정이 없어졌습니다(모듈을 뺐습니다): {} {}", name, value);
                }
            });
            for (AuditEntry entry : entries) {
                auditLog.record(entry);
            }
            return entries.size();
        });
        return recorded == null ? 0 : recorded;
    }

    private static AuditEntry.Builder entry(LegalAuditAction action, String name) {
        return AuditEntry.builder(action)
                .actor(AuditActor.system(ACTOR_NAME))
                .channel(AuditChannel.SYSTEM)
                .target("legal-profile", null)
                .detail("setting", name);
    }

    private Map<String, @Nullable String> applied() {
        Map<String, @Nullable String> applied = new HashMap<>();
        jdbc.sql("SELECT name, value FROM kasl.retention_setting_applied ORDER BY name")
                .query(rs -> {
                    applied.put(rs.getString(1), rs.getString(2));
                });
        return applied;
    }
}

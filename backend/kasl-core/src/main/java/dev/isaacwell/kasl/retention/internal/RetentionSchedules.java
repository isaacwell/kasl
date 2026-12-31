package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.retention.RetentionHolds;
import dev.isaacwell.kasl.retention.RetentionSchedule;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** 기한 삭제 선언({@link RetentionSchedule})을 실행하고, 앱이 시작할 때 선언이 DB와 맞는지 확인한다. */
public class RetentionSchedules {

    /** 작업의 실행 간격. 보관 기간의 상한은 이만큼 앞당겨 삭제해야 다음 실행까지 기한을 넘기지 않는다. */
    static final Duration INTERVAL = Duration.ofHours(1);

    /** 트랜잭션 하나에서 삭제하는 행의 수. */
    static final int BATCH = 1_000;

    private static final Logger LOG = LoggerFactory.getLogger(RetentionSchedules.class);

    /** 보관 기간의 상한: 기준 시각에 기간을 더한 시각이 다음 실행 전에 온다. */
    private static final String UPPER_LIMIT = """
            (t.%s AT TIME ZONE :zone + CAST(:period AS interval)) AT TIME ZONE :zone <= :before""";

    /**
     * 법정 최소 보존 기간: 첫날을 세지 않고 마지막 날이 끝난 뒤. 다음 날부터 기간을 세면 해당하는 날의 0시이고, 그 달에 해당하는 날이 없으면 그 달의 말일이 끝난 때다(민법 제157조, 제159조,
     * 제160조). 말일로 줄어든 날짜에 하루를 더한 값과 비교해 늦은 쪽을 사용하면 두 경우가 모두 맞는다.
     */
    private static final String LOWER_LIMIT = """
            GREATEST(CAST(t.%1$s AT TIME ZONE :zone AS date) + CAST(:period AS interval) + interval '1 day',
                     CAST(t.%1$s AT TIME ZONE :zone AS date) + 1 + CAST(:period AS interval))
                AT TIME ZONE :zone <= :before""";

    private final List<RetentionSchedule> schedules;

    private final RetentionHolds holds;

    private final AuditLog auditLog;

    private final @Nullable Settings settings;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param schedules
     *            등록한 선언
     * @param holds
     *            자동 삭제 보류
     * @param auditLog
     *            감사 로그
     * @param settings
     *            설정 저장소. 없으면 설정으로 기간을 정한 선언을 사용할 수 없다
     * @param jdbcClient
     *            DB 연결
     * @param transaction
     *            트랜잭션
     * @param clock
     *            시계
     */
    public RetentionSchedules(List<RetentionSchedule> schedules, RetentionHolds holds, AuditLog auditLog,
            @Nullable Settings settings, JdbcClient jdbcClient, TransactionTemplate transaction, Clock clock) {
        this.schedules = List.copyOf(schedules);
        this.holds = holds;
        this.auditLog = auditLog;
        this.settings = settings;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 선언마다 기한이 지난 행을 삭제한다. 선언 하나가 실패해도 나머지는 계속하고, 마지막에 예외로 알린다: 실패가 이어지면 처리방침에 적은 기간을 넘겨 보관하게 되므로 조용히 넘기지 않는다.
     *
     * @return 삭제한 행의 수
     */
    public int purge() {
        int total = 0;
        List<String> failed = new ArrayList<>();
        RuntimeException first = null;
        for (RetentionSchedule schedule : schedules) {
            try {
                total += purge(schedule);
            } catch (RuntimeException exception) {
                LOG.error("기한이 지난 행을 삭제하지 못했습니다: {}({})", schedule.name(), schedule.table(), exception);
                failed.add(schedule.name());
                first = first == null ? exception : first;
            }
        }
        if (first != null) {
            throw new IllegalStateException("기한 삭제에 실패한 선언이 있습니다: " + String.join(", ", failed), first);
        }
        return total;
    }

    private int purge(RetentionSchedule schedule) {
        int total = 0;
        int deleted;
        do {
            // 묶음마다 보류를 다시 읽는다: 삭제하는 중에 등록된 보류를 다음 묶음부터 지킨다
            deleted = schedule.holdType() == null
                    ? deleteBatch(schedule, null)
                    : holds.autoDelete(held -> deleteBatch(schedule, held));
            total += deleted;
        } while (deleted == BATCH);
        return total;
    }

    private int deleteBatch(RetentionSchedule schedule, RetentionHolds.@Nullable Held held) {
        Map<String, Object> parameters = new HashMap<>();
        SqlFragment due = due(schedule, held, parameters);
        SqlFragment sql = SqlFragment.format("""
                DELETE FROM %1$s
                 WHERE id IN (SELECT t.id FROM %1$s t WHERE %2$s ORDER BY t.id LIMIT :batch FOR UPDATE)
                """, SqlFragment.identifier(schedule.table()), due);
        parameters.put("batch", BATCH);
        Integer deleted = transaction.execute(status -> {
            int count = jdbcClient.sql(sql.sql())
                    .params(parameters)
                    .update();
            if (count > 0) {
                auditLog.record(AuditEntry.builder(RetentionScheduleAuditAction.PURGE)
                        .actor(AuditActor.system("retention-schedule"))
                        .detail("schedule", schedule.name())
                        .detail("table", schedule.table())
                        .detail("count", count)
                        .build());
            }
            return count;
        });
        return deleted == null ? 0 : deleted;
    }

    /** 지금 삭제할 행의 조건. 테이블의 별칭은 {@code t}다. */
    private SqlFragment due(RetentionSchedule schedule, RetentionHolds.@Nullable Held held,
            Map<String, Object> parameters) {
        List<SqlFragment> conditions = new ArrayList<>();
        SqlFragment time = SqlFragment.identifier(schedule.timeColumn());
        boolean atLeast = schedule.keep()
                .atLeast();
        conditions.add(atLeast ? SqlFragment.format(LOWER_LIMIT, time) : SqlFragment.format(UPPER_LIMIT, time));
        Instant now = clock.instant();
        parameters.put("zone", KstTime.ZONE_ID);
        parameters.put("period", RetentionPeriods.current(schedule, settings)
                .toString());
        parameters.put("before", Timestamp.from(atLeast ? now : now.plus(INTERVAL)));
        SqlFragment condition = schedule.condition();
        if (condition != null) {
            conditions.add(SqlFragment.format("(%s)", condition));
        }
        if (held != null) {
            addHolds(schedule, held, conditions, parameters);
        }
        return SqlFragment.join(" AND ", conditions);
    }

    private static void addHolds(RetentionSchedule schedule, RetentionHolds.Held held, List<SqlFragment> conditions,
            Map<String, Object> parameters) {
        Set<Long> heldIds = held.heldIds(Objects.requireNonNull(schedule.holdType())
                .type());
        if (!heldIds.isEmpty()) {
            // 대상 열이 비어 있으면 어느 보류에도 걸리지 않은 행이다
            conditions.add(SqlFragment.format("COALESCE(t.%s NOT IN (:held), TRUE)",
                    SqlFragment.identifier(schedule.targetColumn())));
            parameters.put("held", List.copyOf(heldIds));
        }
        RetentionSchedule.MemberColumns columns = schedule.memberColumns();
        if (columns == null) {
            return;
        }
        SqlFragment member = SqlFragment.identifier(columns.member());
        SqlFragment writtenAt = SqlFragment.identifier(columns.writtenAt());
        int number = 0;
        for (RetentionHolds.MemberScope scope : held.memberScopes()) {
            String suffix = String.valueOf(number++);
            List<SqlFragment> covered = new ArrayList<>();
            covered.add(SqlFragment.format("t.%s = %s", member, SqlFragment.parameter("heldMember" + suffix)));
            parameters.put("heldMember" + suffix, scope.memberId());
            // 작성 시각을 모르는 행은 보류의 기간 안에 있는 것으로 본다: 확인하지 못한 채 삭제하지 않는다
            if (scope.from() != null) {
                covered.add(SqlFragment.format("COALESCE(t.%s >= %s, TRUE)", writtenAt,
                        SqlFragment.parameter("heldFrom" + suffix)));
                parameters.put("heldFrom" + suffix, Timestamp.from(scope.from()));
            }
            if (scope.until() != null) {
                covered.add(SqlFragment.format("COALESCE(t.%s < %s, TRUE)", writtenAt,
                        SqlFragment.parameter("heldUntil" + suffix)));
                parameters.put("heldUntil" + suffix, Timestamp.from(scope.until()));
            }
            conditions.add(SqlFragment.format("NOT COALESCE(%s, FALSE)", SqlFragment.join(" AND ", covered)));
        }
    }

    /**
     * 선언이 DB, 테이블의 보관 성격 선언, 설정, 문구와 맞는지 확인한다. 맞지 않으면 엉뚱한 행을 삭제하거나 아무것도 삭제하지 않으므로 앱이 시작하지 않는다.
     *
     * @param tables
     *            모듈과 사이트가 등록한 테이블의 보관 성격
     * @param messages
     *            문구 사전
     * @return 문제를 설명하는 문장들. 없으면 빈 목록
     */
    public List<String> findProblems(List<RetentionTables> tables, MessageSource messages) {
        List<String> problems = new ArrayList<>();
        Set<String> names = new TreeSet<>();
        for (RetentionSchedule schedule : schedules) {
            if (!names.add(schedule.name())) {
                problems.add("이름이 " + schedule.name() + "인 RetentionSchedule 빈이 둘 이상입니다: 선언마다 다른 이름을 사용하세요");
            }
            String prefix = "기한 삭제 선언 " + schedule.name() + ": ";
            checkTable(problems, prefix, schedule, tables);
            boolean readable = checkPeriod(problems, prefix, schedule);
            String reason = messages.getMessage(schedule.keep()
                    .reasonKey(), null, null, KaslLocales.ADMIN_LOCALE);
            if (reason == null || reason.isBlank()) {
                problems.add(prefix + "보관하는 이유의 문구가 없습니다: 사이트의 문구 사전에 " + schedule.keep()
                        .reasonKey() + "을(를) 한국어로 작성하세요. 법정 보존이면 근거 법령과 조문을 적습니다");
            }
            if (checkColumns(problems, prefix, schedule) && readable) {
                checkSql(problems, prefix, schedule);
            }
        }
        return problems;
    }

    private static void checkTable(List<String> problems, String prefix, RetentionSchedule schedule,
            List<RetentionTables> tables) {
        RetentionTables declared = tables.stream()
                .filter(table -> table.tables()
                        .contains(schedule.table()))
                .findFirst()
                .orElse(null);
        if (declared == null) {
            problems.add(prefix + "테이블 " + schedule.table() + "의 보관 성격이 RetentionTables로 선언되지 않았습니다");
            return;
        }
        if (schedule.holdType() == null) {
            if (declared.kind() != RetentionTables.Kind.NOT_HELD) {
                problems.add(prefix + "테이블 " + schedule.table()
                        + "은 보류 대상으로 선언되어 있습니다: notHeld(…) 대신 테이블의 선언과 같은 보류 종류로 heldBy(…)를 사용하세요");
            }
            return;
        }
        if (declared.kind() != RetentionTables.Kind.HELD || !Objects.requireNonNull(declared.holdType())
                .type()
                .equals(schedule.holdType()
                        .type())) {
            problems.add(
                    prefix + "보류 종류가 테이블 " + schedule.table() + "의 RetentionTables 선언과 다릅니다: 같은 RetentionHoldType을 "
                            + "heldBy(…)에 넘기세요. 콘텐츠 종류의 테이블은 휴지통이 삭제하므로 이 선언을 사용하지 않습니다");
        } else if (!declared.tables()
                .getFirst()
                .equals(schedule.table())
                && schedule.targetColumn()
                        .equals("id")) {
            problems.add(prefix + schedule.table() + "은 " + declared.tables()
                    .getFirst()
                    + "에 딸린 테이블입니다: 보류의 대상 번호가 들어 있는 열을 holdTargetColumn(\"<열>\")로 지정하세요. "
                    + "지정하지 않으면 다른 번호와 비교해 보류된 행을 삭제합니다");
        }
    }

    private boolean checkPeriod(List<String> problems, String prefix, RetentionSchedule schedule) {
        SettingKey<Long> key = schedule.keep()
                .days();
        if (key == null) {
            return true;
        }
        if (settings == null || settings.findKey(key.name())
                .isEmpty()) {
            problems.add(prefix + "설정 " + key.name() + "이(가) 등록되지 않았습니다: SettingDefinitions 빈으로 등록하세요");
            return false;
        }
        Long min = key.min();
        if (!key.access()
                .superAdminOnly() || !key.requiresReason() || min == null || min < 1 || key.problem(0L) == null) {
            problems.add(prefix + "설정 " + key.name() + "은(는) 개인정보 처리방침의 보유 기간을 변경하므로 "
                    + "access(SettingAccess.superAdmin()), requiresReason(), 1 이상의 최솟값(range), 0을 거부하는 validator가 모두 있어야 합니다");
            return false;
        }
        return true;
    }

    private boolean checkColumns(List<String> problems, String prefix, RetentionSchedule schedule) {
        Map<String, String> types = RetentionTableCatalog.columnTypes(jdbcClient, schedule.table());
        List<String> wrong = new ArrayList<>();
        expect(wrong, types, "id", "bigint");
        expect(wrong, types, schedule.timeColumn(), "timestamp with time zone");
        if (!schedule.targetColumn()
                .equals("id")) {
            expect(wrong, types, schedule.targetColumn(), "bigint");
        }
        RetentionSchedule.MemberColumns columns = schedule.memberColumns();
        if (columns != null) {
            expect(wrong, types, columns.member(), "bigint");
            expect(wrong, types, columns.writtenAt(), "timestamp with time zone");
        }
        if (!wrong.isEmpty()) {
            problems.add(prefix + "테이블 " + schedule.table() + "의 열이 맞지 않습니다: " + String.join(", ", wrong));
        }
        return wrong.isEmpty();
    }

    private static void expect(List<String> wrong, Map<String, String> types, String column, String type) {
        String actual = types.get(column);
        if (actual == null) {
            wrong.add(column + " 열이 없습니다");
        } else if (!actual.equals(type)) {
            wrong.add(column + " 열은 " + type + " 형식이어야 합니다(지금: " + actual + ")");
        }
    }

    /** 행을 읽지 않고 SQL만 해석하게 해 {@code onlyWhere} 조건의 오류를 시작할 때 찾는다. */
    private void checkSql(List<String> problems, String prefix, RetentionSchedule schedule) {
        Map<String, Object> parameters = new HashMap<>();
        SqlFragment sql = SqlFragment.format("SELECT t.id FROM %s t WHERE %s LIMIT 0",
                SqlFragment.identifier(schedule.table()), due(schedule, null, parameters));
        try {
            jdbcClient.sql(sql.sql())
                    .params(parameters)
                    .query(Long.class)
                    .list();
        } catch (DataAccessException exception) {
            problems.add(prefix + "onlyWhere 조건을 DB가 해석하지 못했습니다: " + exception.getMostSpecificCause()
                    .getMessage());
        }
    }
}

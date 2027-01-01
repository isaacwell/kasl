package dev.isaacwell.kasl.db;

import java.time.Duration;
import org.jspecify.annotations.Nullable;

/**
 * 스키마 변경 실행 설정.
 *
 * @param lockTimeout
 *            잠금 대기 한도. 스키마 변경은 사이트가 동작하는 중에 실행될 수 있으므로, 잠금을 못 얻으면 요청을 멈춰 세우지 않고 실패한다
 *            ({@code docs/site-guide/external-postgresql.md} "스키마 변경")
 * @param statementTimeout
 *            문장 하나의 실행 한도. 잠금을 얻은 뒤 오래 걸리는 문장이 그 잠금을 쥔 채 사이트를 멈춰 세우지 않게 한다. 한도를 넘는 변경은 한도를 올려 실행하거나 점검 표시를 붙인다
 *            ({@code docs/site-guide/external-postgresql.md} "스키마 변경")
 * @param concurrentStatementTimeout
 *            {@code CONCURRENTLY}가 든 파일(트랜잭션 밖에서 실행되는 색인 만들기·지우기)의 문장 실행 한도. 이런 문장은 읽기·쓰기를 막지 않으므로 짧게 끊을 까닭이 없다. 중간에
 *            취소되면 쓸 수 없는(INVALID) 색인도 남는다. 그래서 한도를 따로, 길게 둔다 ({@code docs/manual/operator/05-server-commands.md}
 *            "migrate-repair: 실패한 스키마 변경의 뒷정리")
 * @param allowMaintenance
 *            적용할 파일에 {@code -- kasl:maintenance-required} 표시가 있을 때 실행을 허용할지. 허용하면 그 실행에서는 잠금 대기 한도와 문장 실행 한도를 푼다. 배포
 *            스크립트가 점검 모드를 켜고 운영자 확인을 받은 뒤에만 켠다
 * @param expectedDatabase
 *            접속한 DB 이름이 이 값(사이트 코드)과 다르면 실행하지 않는다. 다른 사이트의 DB를 바꾸는 실수를 막는다. 검사하지 않으려면 {@code null}
 * @param roles
 *            사이트의 DB 역할 이름. 스키마 변경 파일의 Flyway 자리표시자({@code ${app_role}} 등)와 이력 테이블의 권한에 쓴다
 * @param requireCompatibilityMark
 *            적용할 파일마다 {@code -- kasl:compatible-with-previous-app: <이유>} 표시를 요구할지. 이전 앱을 중지하지 않고 스키마를 변경하는 무중단 배포만
 *            활성화한다. 표시가 없는 파일이 하나라도 있으면 아무것도 적용하지 않고 거부한다. 기본값({@code false})이면 이 표시를 확인하지 않는다
 */
public record MigrationSettings(Duration lockTimeout, Duration statementTimeout, Duration concurrentStatementTimeout,
        boolean allowMaintenance, @Nullable String expectedDatabase, DbRoles roles,
        boolean requireCompatibilityMark) {

    /** 잠금 대기 한도의 기본값. */
    public static final Duration DEFAULT_LOCK_TIMEOUT = Duration.ofSeconds(5);

    /** 문장 실행 한도의 기본값. */
    public static final Duration DEFAULT_STATEMENT_TIMEOUT = Duration.ofSeconds(60);

    /** {@code CONCURRENTLY}가 든 파일의 문장 실행 한도의 기본값. */
    public static final Duration DEFAULT_CONCURRENT_STATEMENT_TIMEOUT = Duration.ofMinutes(30);

    /**
     * 값을 검증한다.
     */
    public MigrationSettings {
        if (lockTimeout.isNegative() || lockTimeout.isZero()) {
            throw new IllegalArgumentException("lockTimeout은 0보다 커야 합니다: " + lockTimeout);
        }
        if (statementTimeout.isNegative() || statementTimeout.isZero()) {
            throw new IllegalArgumentException("statementTimeout은 0보다 커야 합니다: " + statementTimeout);
        }
        if (concurrentStatementTimeout.isNegative() || concurrentStatementTimeout.isZero()) {
            throw new IllegalArgumentException(
                    "concurrentStatementTimeout은 0보다 커야 합니다: " + concurrentStatementTimeout);
        }
    }

    /**
     * 이전 앱과 함께 동작한다는 표시를 요구하지 않는 설정.
     */
    public MigrationSettings(Duration lockTimeout, Duration statementTimeout, Duration concurrentStatementTimeout,
            boolean allowMaintenance, @Nullable String expectedDatabase, DbRoles roles) {
        this(lockTimeout, statementTimeout, concurrentStatementTimeout, allowMaintenance, expectedDatabase, roles,
                false);
    }

    /**
     * 역할 이름을 기본값(접두어 없음)으로 둔 설정.
     */
    public MigrationSettings(Duration lockTimeout, Duration statementTimeout, Duration concurrentStatementTimeout,
            boolean allowMaintenance, @Nullable String expectedDatabase) {
        this(lockTimeout, statementTimeout, concurrentStatementTimeout, allowMaintenance, expectedDatabase,
                DbRoles.defaults());
    }

    /**
     * {@code CONCURRENTLY}가 든 파일의 한도와 역할 이름을 기본값(30분, 접두어 없음)으로 둔 설정.
     */
    public MigrationSettings(Duration lockTimeout, Duration statementTimeout, boolean allowMaintenance,
            @Nullable String expectedDatabase) {
        this(lockTimeout, statementTimeout, DEFAULT_CONCURRENT_STATEMENT_TIMEOUT, allowMaintenance, expectedDatabase,
                DbRoles.defaults());
    }

    /**
     * 기본 설정: 잠금 대기 5초, 문장 실행 60초({@code CONCURRENTLY}가 든 파일은 30분), 점검 표시가 있으면 거부, DB 이름 검사 없음, 기본 역할 이름.
     */
    public static MigrationSettings defaults() {
        return new MigrationSettings(DEFAULT_LOCK_TIMEOUT, DEFAULT_STATEMENT_TIMEOUT, false, null);
    }
}

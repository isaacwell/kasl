package dev.isaacwell.kasl.retention;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.settings.SettingKey;
import java.time.Period;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 기한이 지난 행을 삭제하는 일의 선언. 빈으로 등록하면 코어의 매시 작업이 기한이 지난 행을 삭제하고, 자동 삭제 보류를 확인하고, 감사 로그({@code retention.purge})에 선언의 이름과 건수를
 * 남긴다. 기능이 예약 작업을 직접 만들지 않는다.
 *
 * <pre>
 * &#64;Bean
 * RetentionSchedule counselExpiry(RetentionHoldType counselRetentionHoldType) {
 *     return RetentionSchedule.of("counsel-expiry", "site.counsel", "closed_at")
 *             .keepFor(Period.ofYears(1), "site.counsel.policy.retention-reason")
 *             .heldBy(counselRetentionHoldType)
 *             .memberColumn("member_id", "created_at");
 * }
 * </pre>
 *
 * <p>
 * 이 선언을 {@code PersonalDataProcessing.withRetention(…)}에 연결하면 개인정보 처리방침의 보유 기간에도 같은 기간이 들어간다. 삭제하는 작업과 처리방침이 한 선언에서
 * 나오므로 서로 달라지지 않는다. {@link Unheld#heldBy}로 선언한 사이트의 테이블은 연결하지 않으면 앱이 시작하지 않는다. 이미 시행한 처리방침의 본문은 자동으로 변경되지 않는다: 기간을 변경하면
 * "갱신 필요"가 표시되고 관리자가 새 버전을 시행한다.
 *
 * <p>
 * <b>기간은 두 가지 가운데 하나로 정한다.</b> 시각을 계산하는 방향이 반대다.
 * <ul>
 * <li>{@link Unscheduled#keepFor(Period, String)}: 보관하는 기간의 <b>상한</b>. 필요 없어진 개인정보를 지체 없이 파기하는 것이므로(개인정보 보호법 제21조 ①)
 * 작업의 실행 간격(1시간)만큼 앞당겨 삭제한다. 실제 보관이 기한을 넘지 않는다.
 * <li>{@link Unscheduled#keepAtLeast}: 법령이 정한 <b>최소</b> 보존 기간. 기간이 끝난 뒤에만 삭제한다.
 * </ul>
 *
 * <p>
 * 행을 삭제하는 것만 한다. 익명화하거나 따로 보관하는 처리는 기능이 직접 만든다. 딸린 테이블은 외래 키의 {@code ON DELETE CASCADE}로 함께 삭제되게 한다. 파일을 붙인 행은 삭제하면 파일이
 * 남으므로 이 선언을 사용하지 않고 {@code StoredFiles.unlinkAll}을 호출하는 작업을 만든다. 테이블에는 {@code bigint} 형식의 {@code id} 열이 있어야 한다. 기준 시각이
 * 비어 있는 행은 삭제하지 않는다.
 */
public final class RetentionSchedule {

    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    private static final Pattern TABLE = Pattern.compile("[a-z_][a-z0-9_]{0,62}\\.[a-z_][a-z0-9_]{0,62}");

    private static final Pattern COLUMN = Pattern.compile("[a-z_][a-z0-9_]{0,62}");

    private final String name;

    private final String table;

    private final String timeColumn;

    private final Keep keep;

    private final @Nullable RetentionHoldType holdType;

    private final @Nullable String notHeldReason;

    private final String targetColumn;

    private final @Nullable SqlFragment condition;

    private final @Nullable MemberColumns memberColumns;

    private RetentionSchedule(Unscheduled origin, Keep keep, @Nullable RetentionHoldType holdType,
            @Nullable String notHeldReason, String targetColumn, @Nullable SqlFragment condition,
            @Nullable MemberColumns memberColumns) {
        this.name = origin.name;
        this.table = origin.table;
        this.timeColumn = origin.timeColumn;
        this.keep = keep;
        this.holdType = holdType;
        this.notHeldReason = notHeldReason;
        this.targetColumn = targetColumn;
        this.condition = condition;
        this.memberColumns = memberColumns;
    }

    /**
     * 선언을 시작한다. 이어서 기간({@link Unscheduled})과 보류({@link Unheld})를 정해야 선언이 완성된다.
     *
     * @param name
     *            선언의 이름. 소문자로 시작하고 소문자, 숫자, 붙임표만 사용한다(50자까지). 감사 로그에 남는다
     * @param table
     *            스키마를 붙인 테이블 이름(예: {@code site.counsel}). {@link RetentionTables}로도 선언한 테이블이어야 한다
     * @param timeColumn
     *            기간을 계산하는 기준 시각의 열({@code timestamptz})
     */
    public static Unscheduled of(@CompileTimeConstant String name, @CompileTimeConstant String table,
            @CompileTimeConstant String timeColumn) {
        if (!NAME.matcher(name)
                .matches()) {
            throw new IllegalArgumentException(
                    "기한 삭제 선언의 이름은 소문자로 시작하고 소문자, 숫자, 붙임표만 50자까지 사용할 수 있습니다(예: counsel-expiry): " + name);
        }
        if (!TABLE.matcher(table)
                .matches()) {
            throw new IllegalArgumentException("테이블은 스키마를 붙여 소문자로 지정하세요(예: site.counsel): " + table);
        }
        return new Unscheduled(name, table, column(timeColumn));
    }

    private static String column(String name) {
        if (!COLUMN.matcher(name)
                .matches()) {
            throw new IllegalArgumentException("열 이름은 소문자, 숫자, 밑줄만 사용할 수 있습니다(예: closed_at): " + name);
        }
        return name;
    }

    /**
     * 이 조건에 맞는 행만 삭제한다(예: {@code "status = 'CLOSED'"}). 조건에 맞지 않는 행은 기한이 지나도 남으므로, 처리방침의 보유 기간 문구에도 그 조건을 적는다.
     *
     * @param sql
     *            {@code WHERE}에 넣을 SQL 조건. 상수만 받는다
     */
    public RetentionSchedule onlyWhere(@CompileTimeConstant String sql) {
        return new RetentionSchedule(origin(), keep, holdType, notHeldReason, targetColumn, SqlFragment.of(sql),
                memberColumns);
    }

    /**
     * 회원이 작성한 행이면 작성한 회원과 작성 시각의 열을 지정한다. 회원에게 걸린 보류는 "그 회원이 그 기간에 작성한 것"을 덮으므로 두 열이 모두 필요하다. 지정하지 않으면 회원에게 걸린 보류를 확인하지
     * 못하고 삭제한다. 작성 시각이 비어 있는 행은 보류된 것으로 본다.
     *
     * @param member
     *            작성한 회원의 id 열(예: {@code member_id}). 탈퇴해 비어 있으면 행에 직접 걸린 보류만 확인한다
     * @param writtenAt
     *            작성 시각의 열(예: {@code created_at})
     */
    public RetentionSchedule memberColumn(@CompileTimeConstant String member, @CompileTimeConstant String writtenAt) {
        if (holdType == null) {
            throw new IllegalStateException("보류 대상이 아닌 테이블(notHeld)에는 회원 열을 지정하지 않습니다: " + name);
        }
        return new RetentionSchedule(origin(), keep, holdType, null, targetColumn, condition,
                new MemberColumns(column(member), column(writtenAt)));
    }

    /**
     * 보류의 대상 번호가 들어 있는 열. 기본은 {@code id}다. 딸린 테이블이 본문 테이블의 보류로 지켜지면(예: 상담의 답변) 본문을 가리키는 열을 지정한다.
     *
     * @param target
     *            보류 종류의 대상 id를 담은 열(예: {@code counsel_id})
     */
    public RetentionSchedule holdTargetColumn(@CompileTimeConstant String target) {
        if (holdType == null) {
            throw new IllegalStateException("보류 대상이 아닌 테이블(notHeld)에는 보류의 대상 열을 지정하지 않습니다: " + name);
        }
        return new RetentionSchedule(origin(), keep, holdType, null, column(target), condition, memberColumns);
    }

    private Unscheduled origin() {
        return new Unscheduled(name, table, timeColumn);
    }

    /** 선언의 이름. */
    @ModuleApi
    public String name() {
        return name;
    }

    /** 스키마를 붙인 테이블 이름. */
    @ModuleApi
    public String table() {
        return table;
    }

    /** 기준 시각의 열. */
    @ModuleApi
    public String timeColumn() {
        return timeColumn;
    }

    /** 보관하는 기간과 그 이유. */
    @ModuleApi
    public Keep keep() {
        return keep;
    }

    /** 보류 종류. 보류 대상이 아니면 {@code null}. */
    @ModuleApi
    public @Nullable RetentionHoldType holdType() {
        return holdType;
    }

    /** 보류의 대상 번호가 들어 있는 열. */
    @ModuleApi
    public String targetColumn() {
        return targetColumn;
    }

    /** 삭제할 행의 조건. 없으면 {@code null}. */
    @ModuleApi
    public @Nullable SqlFragment condition() {
        return condition;
    }

    /** 작성한 회원과 작성 시각의 열. 없으면 {@code null}. */
    @ModuleApi
    public @Nullable MemberColumns memberColumns() {
        return memberColumns;
    }

    @Override
    public String toString() {
        return "RetentionSchedule[" + name + " " + table + "]";
    }

    /** 기간을 정하기 전의 선언. */
    public static final class Unscheduled {

        private final String name;

        private final String table;

        private final String timeColumn;

        private Unscheduled(String name, String table, String timeColumn) {
            this.name = name;
            this.table = table;
            this.timeColumn = timeColumn;
        }

        /**
         * 이 기간까지만 보관한다(상한). 기간은 한국 시간으로 계산하고, 작업의 실행 간격만큼 앞당겨 삭제한다. <b>법령이 최소 보존 기간을 정한 기록에는 사용하지 않는다</b>: 최대 1시간 일찍
         * 삭제된다. 그런 기록은 {@link #keepAtLeast}로 정한다.
         *
         * @param period
         *            기준 시각부터 보관하는 기간
         * @param reasonKey
         *            그 기간만큼 보관하는 이유의 문구 키(한국어). 개인정보 처리방침에 표시된다
         */
        public Unheld keepFor(Period period, String reasonKey) {
            return new Unheld(this, new Keep(positive(period), null, false, reasonKey));
        }

        /**
         * 관리자가 사이트 설정에서 정한 일수까지만 보관한다(상한). 설정을 변경하면 다음 실행부터 적용되고, 시행 중인 처리방침에 "갱신 필요"가 표시된다. 그래서 그 설정은 최고관리자만 변경하고, 사유가
         * 필수이고, 최솟값이 1 이상이어야 한다(아니면 앱이 시작하지 않는다).
         *
         * @param days
         *            보관하는 일수의 설정
         * @param reasonKey
         *            그 기간만큼 보관하는 이유의 문구 키(한국어). 개인정보 처리방침에 표시된다
         */
        public Unheld keepFor(SettingKey<Long> days, String reasonKey) {
            return new Unheld(this, new Keep(null, days, false, reasonKey));
        }

        /**
         * 법령이 정한 기간 동안 반드시 보관하고 그 뒤에 삭제한다(최소). 기간의 첫날을 세지 않고 마지막 날이 끝난 뒤에(한국 시간 0시) 삭제한다(민법 제157조, 제159조, 제160조).
         *
         * @param period
         *            기준 시각부터 보존하는 기간
         * @param reasonKey
         *            보존하는 이유의 문구 키(한국어). <b>근거 법령과 조문을 적는다</b>. 개인정보 처리방침에 표시된다
         */
        public Unheld keepAtLeast(Period period, String reasonKey) {
            return new Unheld(this, new Keep(positive(period), null, true, reasonKey));
        }

        private static Period positive(Period period) {
            if (period.isNegative() || period.isZero()) {
                throw new IllegalArgumentException("보관 기간은 하루 이상이어야 합니다: " + period);
            }
            return period;
        }
    }

    /** 자동 삭제 보류를 확인할지 정하기 전의 선언. */
    public static final class Unheld {

        private final Unscheduled origin;

        private final Keep keep;

        private Unheld(Unscheduled origin, Keep keep) {
            this.origin = origin;
            this.keep = keep;
        }

        /**
         * 이 종류로 보류를 확인하고 삭제한다. 테이블의 {@link RetentionTables#heldBy} 선언과 같은 종류여야 한다. 백업에서 복원한 뒤 며칠은 삭제하지
         * 않는다({@link RetentionHolds#autoDelete}).
         *
         * @param holdType
         *            빈으로 등록한 보류 종류
         */
        public RetentionSchedule heldBy(RetentionHoldType holdType) {
            return new RetentionSchedule(origin, keep, holdType, null, "id", null, null);
        }

        /**
         * 보류를 확인하지 않고 삭제한다. 테이블을 {@link RetentionTables#notHeld}로 선언했을 때만 사용한다.
         *
         * @param reason
         *            보류 대상이 아닌 이유(비울 수 없다)
         */
        public RetentionSchedule notHeld(String reason) {
            if (reason.isBlank()) {
                throw new IllegalArgumentException("보류 대상이 아닌 이유를 작성하세요: " + origin.name);
            }
            return new RetentionSchedule(origin, keep, null, reason.strip(), "id", null, null);
        }
    }

    /**
     * 보관하는 기간. {@code period}와 {@code days} 가운데 하나만 있다.
     *
     * @param period
     *            코드로 정한 기간
     * @param days
     *            설정으로 정한 일수
     * @param atLeast
     *            법령이 정한 최소 보존 기간인지. 거짓이면 상한이다
     * @param reasonKey
     *            이유의 문구 키
     */
    @ModuleApi
    public record Keep(@Nullable Period period, @Nullable SettingKey<Long> days, boolean atLeast, String reasonKey) {
    }

    /**
     * 작성한 회원과 작성 시각의 열.
     *
     * @param member
     *            회원의 id 열
     * @param writtenAt
     *            작성 시각의 열
     */
    @ModuleApi
    public record MemberColumns(String member, String writtenAt) {
    }
}

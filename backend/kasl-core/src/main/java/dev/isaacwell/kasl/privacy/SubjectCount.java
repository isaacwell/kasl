package dev.isaacwell.kasl.privacy;

import com.google.errorprone.annotations.CompileTimeConstant;
import java.util.function.LongSupplier;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 정보주체 종류의 기록이 지금 몇 개인지 세는 방법. {@link DataSubjectKind}를 만들 때 필수 인자다. 개인정보 이용·제공 내역 통지(개인정보 보호법 제20조의2)의 화면과 알림이 이 사이트가
 * 개인정보를 보관하는 사람의 수를 종류마다 보이고 더한다. 회원뿐 아니라 사이트 기능이 만든 명단도 빠지지 않게 하려고 필수로 둔다.
 *
 * <p>
 * 지금 보관하는 것만 센다. 이미 파기한 기록은 세지 않는다.
 */
public final class SubjectCount {

    /** 세는 단위. */
    public enum Unit {

        /** 한 줄이 한 사람이다(회원, 명단). 화면에 "명"으로 보인다. */
        PEOPLE,

        /** 한 사람이 여러 줄일 수 있다(폼 제출, 비회원 댓글). 화면에 "건"으로 보인다. */
        RECORDS
    }

    private final Unit unit;

    private final LongSupplier counter;

    private SubjectCount(Unit unit, LongSupplier counter) {
        this.unit = unit;
        this.counter = counter;
    }

    /**
     * 한 줄이 한 사람인 종류.
     *
     * @param jdbcClient
     *            DB
     * @param countSql
     *            수 하나를 돌려주는 SQL({@code SELECT count(*) FROM site.sponsor})
     */
    public static SubjectCount people(JdbcClient jdbcClient, @CompileTimeConstant String countSql) {
        return new SubjectCount(Unit.PEOPLE, () -> count(jdbcClient, countSql));
    }

    /**
     * 한 사람이 여러 줄일 수 있는 종류.
     *
     * @param jdbcClient
     *            DB
     * @param countSql
     *            수 하나를 돌려주는 SQL({@code SELECT count(*) FROM site.counsel})
     */
    public static SubjectCount records(JdbcClient jdbcClient, @CompileTimeConstant String countSql) {
        return new SubjectCount(Unit.RECORDS, () -> count(jdbcClient, countSql));
    }

    private static long count(JdbcClient jdbcClient, @CompileTimeConstant String countSql) {
        return jdbcClient.sql(countSql)
                .query(Long.class)
                .single();
    }

    /** 세는 단위. */
    public Unit unit() {
        return unit;
    }

    /** 지금의 수. 부를 때마다 DB에서 센다. */
    public long current() {
        return counter.getAsLong();
    }
}

package dev.isaacwell.kasl.privacy;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.privacy.internal.SqlSubjectExistence;
import java.util.Collection;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 정보주체 종류의 기록 가운데 이미 파기된 것을 알려 주는 곳. {@link DataSubjectKind}를 만들 때 필수 인자다. 코어의 밤 작업이 제공 대장과 정보주체 요구에 이어 둔 연결을 1,000개씩
 * 물어, 원천 기록(회원 행, 폼 제출, 댓글)이 파기된 연결을 지운다. 그래서 어느 삭제 경로(본인 탈퇴, 강제 탈퇴, 장기 미이용 파기, 야간 파기, 사이트 기능)든 고치지 않아도 연결이 늦어도 하루 뒤에
 * 지워진다.
 */
@FunctionalInterface
public interface SubjectExistence {

    /**
     * 그 id들 가운데 더는 없는(파기된) 것.
     */
    Set<Long> missing(Collection<Long> ids);

    /**
     * 그 표에 행이 없으면 파기된 것으로 보는 방법.
     *
     * @param jdbcClient
     *            DB
     * @param table
     *            {@code id} 열이 있는 표({@code site.counsel}처럼 스키마를 붙인다)
     */
    static SubjectExistence table(JdbcClient jdbcClient, String table) {
        return SqlSubjectExistence.table(jdbcClient, table);
    }

    /**
     * 아직 있는 id를 읽는 SQL로 만든다. SQL은 매개변수 {@code :ids}(목록)를 쓰고 첫 열에 아직 있는 기록의 id를 돌려준다. SQL이 돌지 않거나 첫 열이 정수가 아니면 웹 앱이 시작하지
     * 않는다. {@code :ids}에 없는 번호를 돌려주면 밤 작업이 연결을 지우지 않고 실패한다.
     *
     * @param jdbcClient
     *            DB
     * @param existingSql
     *            아직 있는 id를 읽는 SQL
     */
    static SubjectExistence sql(JdbcClient jdbcClient, @CompileTimeConstant String existingSql) {
        return new SqlSubjectExistence(jdbcClient, existingSql);
    }
}

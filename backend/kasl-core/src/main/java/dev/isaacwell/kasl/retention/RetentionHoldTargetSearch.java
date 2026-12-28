package dev.isaacwell.kasl.retention;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.internal.SearchSql;
import dev.isaacwell.kasl.retention.internal.SqlHoldTargetSearch;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 자동 삭제 보류를 등록할 때 대상을 찾는 방법. 빈으로 따로 등록하지 않고 {@link RetentionHoldType}을 만들 때 필수 인자로 넘긴다: 찾기 없는 종류는 만들 수 없고, 찾기는 종류에 묶여
 * 종류의 이름을 따로 적지 않는다. 최고관리자는 보류 등록 화면에서 종류를 고르고 제목·닉네임·이메일 같은 말로 찾아 결과에서 대상을 고른다(번호를 직접 적는 칸은 없다).
 *
 * <p>
 * 코어의 콘텐츠 종류({@code ContentType})는 코어가 제목 열로 찾으므로 따로 만들지 않는다. SQL 한 줄로 찾을 수 있으면 {@link #sql(JdbcClient, String)}로 만든다.
 *
 * <p>
 * 결과는 개인정보일 수 있으므로 코어가 결과를 보여 줄 때마다 열람 기록(대상 종류 {@code retention-hold}, 참조 {@code <종류>:<id>})을 남긴다. 찾은 말은 기록하지 않는다(그 말이
 * 이메일 같은 개인정보일 수 있다). 결과에는 대상을 고르는 데 필요한 것만 넣는다.
 *
 * <pre>
 * &#64;Bean
 * RetentionHoldType memberRetentionHoldType(JdbcClient jdbc) {
 *     return RetentionHoldType.member("kasl.member.retention-type", new MemberHoldTargetSearch(jdbc),
 *             new MemberHoldSnapshots(jdbc));
 * }
 *
 * &#64;Bean
 * RetentionHoldType counselRetentionHoldType(JdbcClient jdbc) {
 *     return RetentionHoldType.of("counsel", "site.counsel.name", HoldTargetReauth.NOT_REQUIRED,
 *             RetentionHoldTargetSearch.sql(jdbc, CounselRepository.HOLD_SEARCH_SQL), // SQL은 기능의 저장소 클래스에 둔다
 *             new CounselHoldSnapshots(jdbc));
 * }
 * </pre>
 */
public interface RetentionHoldTargetSearch {

    /** 찾는 말의 최대 길이. */
    int MAX_QUERY_LENGTH = 100;

    /**
     * 대상을 찾아 한 페이지를 돌려준다. 최근 것부터이고, 같은 날짜이면 번호가 큰 것부터다(페이지를 옮길 때 같은 것이 두 번 나오거나 빠지지 않게 순서가 정해져 있어야 한다). 전체 건수는 조건에 맞는
     * 모두의 수다.
     *
     * @param query
     *            찾는 말(앞뒤 공백을 뗀 1~100자). 숫자만이면 번호로도 찾는다({@link #idOf(String)})
     * @param page
     *            페이지와 한 페이지의 행 수(100까지)
     */
    PageResponse<RetentionHoldCandidate> search(String query, PageRequestParams page);

    /**
     * 번호로 고른 대상 하나를 다시 보인다. 없으면 빈 값이다.
     */
    Optional<RetentionHoldCandidate> find(long id);

    /**
     * 웹 앱이 시작할 때 한 번 불린다. 쓸 수 없는 찾기이면 예외를 던져 시작을 멈춘다. {@link #sql}로 만든 찾기는 SQL이 도는지와 열의 이름을 본다.
     *
     * <p>
     * 기본 구현은 아무것도 하지 않는다.
     */
    default void verify() {
    }

    /**
     * SQL 한 줄로 찾는 방법을 만든다. 조건이 든 {@code SELECT}만 적는다: <b>정렬, {@code LIMIT}, 전체 건수는 코어가 붙인다</b>.
     *
     * <ul>
     * <li>반드시 읽는 열: {@code id}, {@code label}(대상을 알아볼 제목·이름), {@code date}(작성·접수한 날짜나 시각. 최근 것부터 정렬하는 데도 쓴다)
     * <li>있으면 읽는 열: {@code author}(글쓴이의 이름), {@code status}(상태의 메시지 키), {@code detail}(그 밖에 고르는 데 필요한 것),
     * {@code email}(가려서 {@code detail}로 보인다). 그 종류에 없는 것은 열을 적지 않는다: 화면의 표에도 그 열이 없다
     * <li>매개변수: {@code :pattern}(들어 있음 패턴. {@code ILIKE :pattern ESCAPE '\'}로 비교한다), {@code :exact}(찾는 말 그대로. 가려서 보이는
     * 이메일처럼 전체가 같아야 하는 값에 쓴다), {@code :id}(찾는 말이 숫자일 때의 번호, 아니면 0. 꼭 쓴다)
     * </ul>
     *
     * 필수 열이 없거나 열의 이름이 다르거나 SQL이 돌지 않으면 웹 앱이 시작하지 않는다.
     *
     * <pre>
     * SELECT id, title AS label, writer_name AS author, created_at AS date, 'site.counsel.status.' || status AS status
     *   FROM site.counsel
     *  WHERE title ILIKE :pattern ESCAPE '\' OR writer_name ILIKE :pattern ESCAPE '\' OR id = :id
     * </pre>
     *
     * @param jdbcClient
     *            DB
     * @param sql
     *            위의 열을 읽는 SQL
     */
    static RetentionHoldTargetSearch sql(JdbcClient jdbcClient, @CompileTimeConstant String sql) {
        return new SqlHoldTargetSearch(jdbcClient, sql);
    }

    /**
     * 받은 찾는 말을 검사한다. 앞뒤 공백을 뗀 1~{@value #MAX_QUERY_LENGTH}자를 돌려준다.
     *
     * @throws InvalidInputException
     *             비었거나 너무 길 때(칸 이름 {@code q})
     */
    static String checked(String query) {
        String checked = query.strip();
        if (checked.isEmpty()) {
            throw InvalidInputException.of("q", "kasl.retention.error.search-required");
        }
        if (checked.length() > MAX_QUERY_LENGTH) {
            throw InvalidInputException.of("q", "kasl.retention.error.search-too-long", MAX_QUERY_LENGTH);
        }
        return checked;
    }

    /**
     * SQL {@code ILIKE … ESCAPE '\'}에 넣을 "이 말이 들어 있음" 패턴. {@code % _ \}를 글자 그대로 찾게 한다.
     */
    static String containing(String query) {
        return SearchSql.containing(query);
    }

    /**
     * 찾는 말이 번호(양의 정수)이면 그 값, 아니면 {@code 0}(어떤 id와도 맞지 않는다).
     */
    static long idOf(String query) {
        return SearchSql.idOf(query);
    }
}

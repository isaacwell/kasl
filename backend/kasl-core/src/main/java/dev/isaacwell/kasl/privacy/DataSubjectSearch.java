package dev.isaacwell.kasl.privacy;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.internal.SearchSql;
import dev.isaacwell.kasl.privacy.internal.SqlDataSubjectSearch;
import java.util.Collection;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 정보주체 종류의 기록을 찾는 방법. 빈으로 따로 등록하지 않고 {@link DataSubjectKind}를 만들 때 필수 인자로 넘긴다: 찾기 없는 종류는 만들 수 없다. 제공 대장의 대상, 정보주체 요구의
 * 기록 고르기, 유출 통지의 회원 고르기, 감사 로그의 정보주체 필터가 같은 찾기를 쓴다. 관리자는 번호 형식({@code member:42})을 몰라도 된다.
 *
 * <p>
 * 결과를 보여 줄 때마다 코어가 개인정보 열람 기록({@code personal-data.list}, 참조 {@code <종류>:<id>})을 남긴다. 찾은 말은 남기지 않는다(그 말이 이메일 같은 개인정보일 수
 * 있다). 결과에는 고르는 데 필요한 것만 넣고 이메일은 가린다({@link DataSubjectCandidate#maskEmail}).
 *
 * <p>
 * 일부만 넣어도 찾는 것은 이름·닉네임처럼 화면에 보이는 값만이다. 가리거나 보이지 않는 값(이메일, 전화번호)은 전체가 같을 때만 찾고, 본문 같은 내용에서는 찾지 않는다. 일부로 찾으면 말을 바꿔 가며 가린
 * 값을 한 글자씩 알아낼 수 있다.
 */
public interface DataSubjectSearch {

    /** 찾는 말의 최소 길이. */
    int MIN_QUERY_LENGTH = 2;

    /** 찾는 말의 최대 길이. */
    int MAX_QUERY_LENGTH = 100;

    /**
     * 기록을 찾아 한 페이지와 전체 건수를 돌려준다. 최근 것부터이고, 같은 날짜이면 번호가 큰 것부터다.
     *
     * @param query
     *            찾는 말(앞뒤 공백을 뗀 2~100자). 숫자만이면 번호로도 찾는다({@link #idOf(String)})
     * @param page
     *            페이지와 한 페이지의 행 수(100까지)
     */
    PageResponse<DataSubjectCandidate> search(String query, PageRequestParams page);

    /**
     * 고른 기록을 다시 보인다(상세 화면, 고른 것의 확인). 없는(파기된) id는 빠진다.
     */
    List<DataSubjectCandidate> describe(Collection<Long> ids);

    /**
     * 웹 앱이 시작할 때 한 번 불린다. 쓸 수 없는 찾기이면 예외를 던져 시작을 멈춘다. {@link #sql}로 만든 찾기는 SQL이 도는지와 열의 이름을 본다.
     *
     * <p>
     * 기본 구현은 아무것도 하지 않는다.
     */
    default void verify() {
    }

    /**
     * SQL로 찾는 방법을 만든다. 두 SQL 모두 {@code id}, {@code label}, {@code date}(날짜나 시각. 최근 것부터 정렬하는 데도 쓴다)를 반드시 읽고, 있으면
     * {@code secondary}, {@code status}(상태의 메시지 키), {@code email}(가려서 {@code secondary}로 쓴다)을 읽는다. 없는 것은 열을 적지 않는다. 찾기
     * SQL은 조건이 든 {@code SELECT}만 적는다: <b>정렬, {@code LIMIT}, 전체 건수는 코어가 붙인다</b>. 매개변수는 {@code :pattern}(들어 있음 패턴.
     * {@code ILIKE :pattern ESCAPE '\'}. 화면에 보이는 이름에만 쓴다), {@code :exact}(찾는 말 그대로. 이메일·전화번호처럼 전체가 같아야 하는 값에 쓴다),
     * {@code :id}(찾는 말이 숫자이면 그 번호, 아니면 0. 꼭 쓴다)다. 보이기 SQL은 {@code :ids}(목록)를 쓴다. 필수 열이 없거나 열의 이름이 다르거나 찾기 SQL이 돌지 않으면 웹
     * 앱이 시작하지 않는다.
     *
     * <pre>
     * DataSubjectSearch.sql(jdbc, """
     *         SELECT id, name AS label, email, created_at AS date FROM site.counsel
     *          WHERE name ILIKE :pattern ESCAPE '\\' OR lower(email) = lower(:exact) OR id = :id
     *         """, """
     *         SELECT id, name AS label, email, created_at AS date FROM site.counsel WHERE id IN (:ids)
     *         """);
     * </pre>
     *
     * @param jdbcClient
     *            DB
     * @param searchSql
     *            찾기 SQL
     * @param describeSql
     *            고른 것을 다시 보이는 SQL
     */
    static DataSubjectSearch sql(JdbcClient jdbcClient, @CompileTimeConstant String searchSql,
            @CompileTimeConstant String describeSql) {
        return new SqlDataSubjectSearch(jdbcClient, searchSql, describeSql);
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

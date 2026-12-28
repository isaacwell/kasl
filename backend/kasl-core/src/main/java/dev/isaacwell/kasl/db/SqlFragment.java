package dev.isaacwell.kasl.db;

import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import com.google.errorprone.annotations.CompileTimeConstant;

/**
 * 상수로만 만든 SQL 조각. 검색 필터에 따라 조건을 붙이거나 빼는 SQL처럼 글을 이어 붙여야 할 때 쓴다. 값은 여기에 넣지 않고 매개변수({@code :name})로 넘긴다.
 *
 * <p>
 * 조각의 글은 {@code @CompileTimeConstant}로 받으므로 리터럴과 {@code static final} 상수만 들어온다: 받은 값이나 읽은 값을 넣으면 Error Prone이 컴파일 오류로
 * 막는다. 그래서 정적 분석(semgrep의 {@code kasl-sql-string-concat})은 {@code SqlFragment} 변수의 {@link #sql()}을 안전한 글로 본다. 그 규칙이
 * 알아보려면 조각을 {@code SqlFragment} 형의 변수에 담은 뒤 {@code sql()}을 부른다({@code where(…).sql()}처럼 메서드 호출의 결과에 바로 부르면 형을 모른다).
 *
 * <p>
 * 상수가 아닌 것은 형식이 정해진 것만 받는다: 형식을 검사한 식별자({@link #identifier(String)}), 이름을 만들어 쓰는 매개변수 자리({@link #parameter(String)}),
 * 정수({@link #number(long)}). 카탈로그에서 읽은 테이블·열 이름처럼 대소문자나 특수 문자가 있을 수 있는 식별자는 따옴표를 붙여
 * 잇는다({@link #quoteIdentifier(String)}, 글을 돌려준다).
 */
public final class SqlFragment {

    private static final SqlFragment EMPTY = new SqlFragment("");
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]{0,62}(\\.[a-z_][a-z0-9_]{0,62})?");
    private static final Pattern PARAMETER_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");

    private final String sql;

    private SqlFragment(String sql) {
        this.sql = sql;
    }

    /** 상수 글 하나의 조각. */
    public static SqlFragment of(@CompileTimeConstant String sql) {
        return new SqlFragment(sql);
    }

    /** 빈 조각. */
    public static SqlFragment empty() {
        return EMPTY;
    }

    /**
     * 조각들을 구분자로 잇는다({@link String#join}처럼 조각 사이마다 구분자를 둔다. 빈 조각도 한 자리를 차지한다). 목록이 비었으면 빈 조각이다.
     */
    public static SqlFragment join(@CompileTimeConstant String separator, List<SqlFragment> parts) {
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                joined.append(separator);
            }
            joined.append(parts.get(i).sql);
        }
        return new SqlFragment(joined.toString());
    }

    /**
     * 상수 템플릿의 {@code %s} 자리에 조각들을 차례로 넣는다({@link String#formatted(Object...)}와 같은 규칙).
     *
     * @param template
     *            상수 템플릿
     */
    public static SqlFragment format(@CompileTimeConstant String template, SqlFragment... parts) {
        Object[] texts = new Object[parts.length];
        for (int i = 0; i < parts.length; i++) {
            texts[i] = parts[i].sql;
        }
        return new SqlFragment(template.formatted(texts));
    }

    /**
     * 따옴표 없이 쓰는 식별자(소문자로 시작하고 소문자·숫자·밑줄만 든 이름, 스키마를 붙이면 점 하나로 잇는다. 예: {@code site.notice}). 등록할 때 형식을 검사한 테이블·열 이름을 조각에
     * 넣을 때 쓴다.
     *
     * <p>
     * <b>요청 값을 넣지 않는다.</b> 형식 검사는 SQL 문법이 깨지지 않게 할 뿐, 어느 테이블·열을 읽을지는 막지 않는다. 코드가 정한 허용 목록(등록한 콘텐츠 종류, 상수 목록)에서 고른 이름만
     * 넣는다.
     *
     * @throws IllegalArgumentException
     *             형식이 틀렸을 때
     */
    public static SqlFragment identifier(String name) {
        if (!IDENTIFIER.matcher(name)
                .matches()) {
            throw new IllegalArgumentException("식별자의 형식이 잘못됐습니다: " + name);
        }
        return new SqlFragment(name);
    }

    /**
     * 이름 붙은 매개변수의 자리({@code :name}). 이름을 만들어 써야 할 때(목록의 n번째 값 등) 쓴다. 값은 여전히 매개변수로 넘긴다.
     *
     * @param name
     *            영문자로 시작하고 영문자·숫자·밑줄만 든 이름
     * @throws IllegalArgumentException
     *             이름의 형식이 틀렸을 때
     */
    public static SqlFragment parameter(String name) {
        if (!PARAMETER_NAME.matcher(name)
                .matches()) {
            throw new IllegalArgumentException("매개변수 이름의 형식이 잘못됐습니다: " + name);
        }
        return new SqlFragment(":" + name);
    }

    /** 정수 하나(검증한 설정 값처럼 식에 바로 넣는 수). */
    public static SqlFragment number(long value) {
        return new SqlFragment(Long.toString(value));
    }

    /**
     * PostgreSQL 식별자에 큰따옴표를 붙인다. 안의 큰따옴표는 두 번 적는다({@code quote_ident}와 같은 규칙). 대소문자를 그대로 지킨다.
     *
     * @param identifier
     *            스키마·테이블·열·역할의 이름(카탈로그나 설정에서 읽은 값)
     */
    public static String quoteIdentifier(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    /** 뒤에 다른 조각을 잇는다. */
    public SqlFragment append(SqlFragment next) {
        return new SqlFragment(sql + next.sql);
    }

    /** 뒤에 상수 글을 잇는다. */
    public SqlFragment append(@CompileTimeConstant String next) {
        return new SqlFragment(sql + next);
    }

    /** 빈 조각인가. */
    public boolean isEmpty() {
        return sql.isEmpty();
    }

    /** SQL 글. */
    public String sql() {
        return sql;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof SqlFragment fragment && sql.equals(fragment.sql);
    }

    @Override
    public int hashCode() {
        return sql.hashCode();
    }

    @Override
    public String toString() {
        return sql;
    }
}

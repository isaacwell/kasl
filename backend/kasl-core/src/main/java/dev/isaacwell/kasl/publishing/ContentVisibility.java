package dev.isaacwell.kasl.publishing;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 콘텐츠 종류의 공개 범위: 누구나 보는 글인지, 회원만 보는 글인지 ({@code docs/recipes/README.md} "공개 범위와 공개 검색").
 *
 * <p>
 * 이 사실은 <b>콘텐츠를 등록하는 한 곳</b>에만 적는다: 관리자가 쓰는 글은 {@link ContentType}을 등록할 때, 콘텐츠 종류가 아닌 방문자의 글(회원 글)은 신고
 * 대상({@code ReportTarget.visibility()})에. 댓글·신고·공개 검색은 이 값을 읽기만 하고 따로 선언하지 않는다. 기본값이 없다: 회원만 보는 글을 공개로 잘못 두면 댓글이 공개 캐시가
 * 붙은 공개 API로 나가므로, 등록할 때 반드시 고른다.
 */
public final class ContentVisibility {

    private static final ContentVisibility PUBLIC = new ContentVisibility(false, (id, memberId) -> true, List.of());

    private static final Pattern TABLE = Pattern.compile("[a-z_][a-z0-9_]{0,62}\\.[a-z_][a-z0-9_]{0,62}");

    private final boolean membersOnly;

    private final MemberAccess access;

    private final List<String> tables;

    private ContentVisibility(boolean membersOnly, MemberAccess access, List<String> tables) {
        this.membersOnly = membersOnly;
        this.access = access;
        this.tables = List.copyOf(tables);
    }

    /**
     * 누구나 보는 콘텐츠: 공개 상태이면 로그인 없이 누구나 공개 API로 읽는다.
     */
    public static ContentVisibility publicContent() {
        return PUBLIC;
    }

    /**
     * 회원만 보는 콘텐츠: 글의 API가 회원 영역({@code /api/member/**})에 있다. 댓글은 회원 영역으로만 나가고, 비회원의 신고에는 글이 있는지 드러내지 않으며, 공개 검색에 넣을 수
     * 없다. 콘텐츠 종류가 아닌 방문자의 글(신고 대상의 {@code visibility()})이 쓴다. 콘텐츠 종류는 {@code ContentType.of(…).membersOnly(access)}로
     * 고르고 테이블은 엔티티에서 읽는다.
     *
     * <p>
     * 글을 담은 테이블을 <b>반드시</b> 적는다: 코어가 공개 노출 경로(공개 API의 읽기, {@code /api} 밖의 요청, 첫 HTML, sitemap, RSS)에서 그 테이블을 읽는 SQL을
     * JDBC 층에서 막고(없는 글과 같은 404), 그 종류의 파일을 공개하지 않는다. 테이블이 DB에 있는지와 보관 성격 선언({@code RetentionTables})이 있는지는 앱 시작과
     * {@code kasl-test}의 시작 계약 테스트가 본다.
     *
     * @param access
     *            그 회원이 그 글을 볼 수 있는지. 글의 읽기 API가 쓰는 검사를 그대로 부른다(글은 못 보는데 댓글은 보이거나 그 반대가 되지 않게). 모든 회원이 보는 글이면
     *            {@code (id, memberId) -> true}
     * @param table
     *            글을 담은 테이블. 스키마를 붙여 소문자로 적는다(예: {@code site.member_post})
     * @param moreTables
     *            글의 내용을 담은 다른 테이블(본문을 따로 둔 테이블 등)
     * @throws IllegalArgumentException
     *             테이블 이름의 모양이 틀렸을 때
     */
    public static ContentVisibility membersOnly(MemberAccess access, String table, String... moreTables) {
        List<String> tables = new ArrayList<>();
        tables.add(table);
        tables.addAll(List.of(moreTables));
        for (String name : tables) {
            if (!TABLE.matcher(name)
                    .matches()) {
                throw new IllegalArgumentException("회원만 보는 글의 테이블은 스키마를 붙여 소문자로 지정하세요(예: site.member_post): " + name);
            }
        }
        return new ContentVisibility(true, access, tables);
    }

    /**
     * 콘텐츠 종류의 회원 전용 공개 범위. 테이블은 엔티티의 {@code @Table}에서 읽은 것이다({@code ContentType}이 검사했다).
     */
    static ContentVisibility membersOnlyType(MemberAccess access, String table) {
        return new ContentVisibility(true, access, List.of(table));
    }

    /** 회원만 보는 콘텐츠인지. */
    public boolean membersOnly() {
        return membersOnly;
    }

    /**
     * 회원만 보는 글을 담은 테이블(스키마를 붙인 이름). 누구나 보는 콘텐츠는 빈 목록이다. 코어가 공개 노출 경로에서 이 테이블을 읽지 못하게 막는다.
     */
    public List<String> tables() {
        return tables;
    }

    /**
     * 그 사람이 그 글을 볼 수 있는지. 누구나 보는 콘텐츠는 늘 참이다. 회원만 보는 콘텐츠는 로그인한 회원이고 {@link MemberAccess#canView}가 참일 때만 참이다. 글이 지금 보이는
     * 상태인지(공개 상태, 휴지통)는 따지지 않는다.
     *
     * @param id
     *            글의 id
     * @param memberId
     *            로그인한 회원의 id. 비회원이면 {@code null}
     */
    public boolean viewableBy(long id, @Nullable Long memberId) {
        if (!membersOnly) {
            return true;
        }
        return memberId != null && access.canView(id, memberId);
    }

    @Override
    public String toString() {
        return membersOnly ? "MEMBERS_ONLY" : "PUBLIC";
    }

    /**
     * 회원만 보는 글을 그 회원이 볼 수 있는지 판단한다.
     *
     * <p>
     * 인자가 회원 id인 까닭: 코어와 댓글·신고 모듈은 회원 모듈 없이도 뜨므로 회원 모듈의 타입({@code MemberPrincipal})을 쓰지 않는다. 정지·탈퇴한 회원은 회원 영역에 들어오지
     * 못하므로 여기까지 오지 않는다.
     */
    @FunctionalInterface
    public interface MemberAccess {

        /**
         * 그 회원이 그 글을 볼 수 있는지.
         *
         * @param id
         *            글의 id
         * @param memberId
         *            로그인한 회원의 id
         * @return 볼 수 있으면 참
         */
        boolean canView(long id, long memberId);
    }
}

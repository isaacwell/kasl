package dev.isaacwell.kasl.comment;

import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentVisibility;
import dev.isaacwell.kasl.publishing.ContentVisibility.MemberAccess;
import java.util.List;
import java.util.Optional;
import java.util.function.LongFunction;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 댓글을 받을 콘텐츠의 연결 지점 ({@code docs/recipes/post.md} "댓글"). 기능이 빈으로 등록한다.
 *
 * <pre>{@code
 * @Bean
 * CommentTarget noticeComments(ContentType<Notice> noticeContent, NoticeService notices) {
 *     return CommentTarget.of(noticeContent) // 종류 이름·관리자 메뉴·공개 범위를 콘텐츠 종류에서 읽는다
 *             .lookup(id -> notices.findCommentable(id)) // 지금 보이는 글만 → Optional<CommentableView>
 *             .defaults(CommentAudience.BOTH, CommentReview.IMMEDIATE, CommentReview.APPROVAL)
 *             .build();
 * }
 * }</pre>
 *
 * <p>
 * <b>공개 범위를 여기 다시 적지 않는다</b>: 글 종류에 대한 사실은 그 글을 등록하는 한 곳에 붙인다. 관리자가 쓰는 글은 콘텐츠 종류({@link ContentType}의
 * {@code publicContent()}·{@code membersOnly(access)})에, 콘텐츠 종류가 아닌 방문자의 글(회원 글)은 신고
 * 대상({@link ReportTarget#visibility()})에 있다. 그래서 {@link #of(ContentType)}과 {@link #of(ReportTarget, String)}만 있고, 종류
 * 이름을 문자열로 받는 메소드는 없다: 회원만 보는 글을 공개로 잘못 적어 그 댓글이 공개 캐시가 붙은 공개 API로 나가는 실수를 막는다.
 *
 * <pre>{@code
 * @Bean
 * CommentTarget clubPostComments(ClubPostService posts) { // ClubPostService implements ReportTarget
 *     return CommentTarget.of(posts, CommentFeature.MENU) // 종류 이름과 공개 범위는 신고 대상의 것
 *             .lookup(id -> posts.findCommentable(id)) // 회원에게 지금 보이는 글만
 *             .defaults(CommentAudience.MEMBERS, CommentReview.IMMEDIATE, CommentReview.APPROVAL)
 *             .build();
 * }
 * }</pre>
 *
 * <p>
 * <b>방문자의 글은 회원의 글이다</b>(비회원 글쓰기는 지원하지 않는다). 글쓴이에게 새 댓글을 메일로 알리며, 글쓴이는 신고 대상의 {@link ReportTarget#authorMemberId}에서
 * 읽는다: 여기에 따로 적지 않는다({@link #noticeTo}).
 *
 * <p>
 * 관리자 큐에서는 댓글 메뉴 권한과 함께 이 메뉴의 보기 권한이 있어야 그 글의 댓글이 보인다. 코드가 정한 기본값은 관리자 화면 "댓글 설정"이 기능(과 묶음)마다 바꿀 수 있다. 회원 모듈이 없는데 기본값이
 * 회원 댓글을 받으면 앱이 시작하지 않는다.
 *
 * <p>
 * <b>회원만 보는 콘텐츠</b>({@code docs/recipes/post.md} "회원만 보는 글의 댓글"): 댓글의 목록·개수·쓰기·고치기·지우기·신고가 모두 로그인한 회원이고 공개 범위의
 * {@link MemberAccess#canView}가 참일 때만 된다. 회원 영역({@code /api/member/comments})으로만
 * 나가고({@code Cache-Control: no-store, private}), 공개 API는 그 종류를 모르는 종류처럼 404로 답한다. 비회원 댓글은 받지 않는다(기본값이 비회원을 받으면
 * {@link Builder#build}가 거부한다). 회원 모듈이 없으면 앱이 시작하지 않는다. 콘텐츠 종류가 아닌 글은 지울 때 기능이 {@code ContentPurges.purged}를 불러 댓글 묶음을
 * 함께 지운다.
 */
public final class CommentTarget {

    /** 기능 전체가 한 설정을 쓸 때의 묶음 이름. */
    public static final String ALL_SCOPES = "*";

    private static final Pattern TYPE = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    private final String type;

    private final String menu;

    private final CommentAudience audience;

    private final CommentReview memberReview;

    private final CommentReview guestReview;

    private final ContentVisibility visibility;

    private final LongFunction<Optional<CommentableView>> lookup;

    private final Supplier<List<CommentScope>> scopes;

    private final LongFunction<Optional<String>> scopeOf;

    private final LongFunction<Optional<Long>> noticeTo;

    private CommentTarget(Builder builder) {
        this.type = builder.type;
        this.menu = builder.menu;
        this.audience = builder.audience;
        this.memberReview = builder.memberReview;
        this.guestReview = builder.guestReview;
        this.visibility = builder.visibility;
        this.lookup = builder.lookup;
        this.scopes = builder.scopes;
        this.scopeOf = builder.scopeOf;
        this.noticeTo = builder.noticeTo;
    }

    /**
     * 콘텐츠 종류의 글에 댓글을 붙인다. 종류 이름·관리자 메뉴·공개 범위는 그 콘텐츠 종류의 것이다. 이어서 글을 찾는 함수를 준다({@link LookupStep}).
     *
     * @param content
     *            그 글의 콘텐츠 종류(빈으로 등록한 것을 받는다)
     */
    public static LookupStep of(ContentType<?> content) {
        return new LookupStep(content.type(), content.menu(), content.visibility(), id -> Optional.empty());
    }

    /**
     * 콘텐츠 종류가 아닌 방문자의 글(회원 글 등)에 댓글을 붙인다. 종류 이름과 공개 범위는 그 글의 신고 대상의 것이다(방문자가 쓴 글은 신고를 받는다). 글을 지울 때 기능이
     * {@code ContentPurges.purged(Owner.of(종류, id))}를 부른다. 글쓴이 회원에게 새 댓글을 알린다({@link #noticeTo}).
     *
     * @param content
     *            그 글의 신고 대상(빈으로 등록한 것을 받는다)
     * @param menu
     *            그 글의 관리자 메뉴. 관리자 메뉴가 없는 기능은 {@link CommentFeature#MENU}
     */
    public static LookupStep of(ReportTarget content, String menu) {
        return new LookupStep(content.type(), menu, content.visibility(), id -> Optional.ofNullable(content
                .authorMemberId(id)));
    }

    /** 소유자 종류. */
    public String type() {
        return type;
    }

    /** 그 글의 관리자 메뉴. */
    public String menu() {
        return menu;
    }

    /** 코드가 정한 댓글을 쓸 수 있는 사람. */
    public CommentAudience defaultAudience() {
        return audience;
    }

    /** 코드가 정한 회원 댓글의 검토 방식. */
    public CommentReview defaultMemberReview() {
        return memberReview;
    }

    /** 코드가 정한 비회원 댓글의 검토 방식. */
    public CommentReview defaultGuestReview() {
        return guestReview;
    }

    /** 글의 공개 범위(콘텐츠 종류나 신고 대상의 것). */
    public ContentVisibility visibility() {
        return visibility;
    }

    /** 회원만 보는 콘텐츠인지. */
    public boolean membersOnly() {
        return visibility.membersOnly();
    }

    /**
     * 지금 보이는 글의 정보. 없거나 보이는 상태가 아니면(임시·예약·숨김·휴지통) 비어 있다. 보는 사람은 따지지 않는다: 회원만 보는 콘텐츠에서 방문자의 요청은 {@link #viewableBy}를 함께
     * 본다(관리자 화면, 신고 기록의 유통 위치는 이것만 본다).
     */
    public Optional<CommentableView> lookup(long id) {
        return lookup.apply(id);
    }

    /**
     * 그 글의 설정을 고르는 묶음. {@link #lookup}과 달리 초안·숨긴 글도 찾는다: 관리자 화면이 공개하기 전의 글에도 댓글을 받는지 알린다. 묶음이 없는 기능은
     * {@link #ALL_SCOPES}, 없는 글이면 비어 있다.
     */
    public Optional<String> scopeOf(long id) {
        return scopeOf.apply(id);
    }

    /**
     * 그 사람이 이 글과 댓글을 볼 수 있는지. 공개 콘텐츠는 늘 참이다. 회원만 보는 콘텐츠는 로그인한 회원이고 {@link MemberAccess#canView}가 참일 때만 참이다.
     *
     * @param id
     *            글의 id
     * @param memberId
     *            로그인한 회원의 id. 비회원이면 {@code null}
     */
    public boolean viewableBy(long id, @Nullable Long memberId) {
        return visibility.viewableBy(id, memberId);
    }

    /**
     * 그 글의 새 댓글을 알릴 회원(글쓴이). 회원이 쓴 글이 아니거나 글쓴이가 탈퇴했으면 비어 있다. 신고 대상의 {@link ReportTarget#authorMemberId}를 보낼 때마다 읽고 회원
     * 번호와 이메일을 따로 저장하지 않는다.
     */
    public Optional<Long> noticeTo(long id) {
        return noticeTo.apply(id);
    }

    /**
     * 등록의 첫 단계: 글을 찾는 함수를 준다.
     */
    public static final class LookupStep {

        private final String type;

        private final String menu;

        private final ContentVisibility visibility;

        private final LongFunction<Optional<Long>> noticeTo;

        private LookupStep(String type, String menu, ContentVisibility visibility,
                LongFunction<Optional<Long>> noticeTo) {
            if (!TYPE.matcher(type)
                    .matches()) {
                throw new IllegalArgumentException(
                        "댓글 대상의 종류(type)는 소문자로 시작하고 소문자, 숫자, 붙임표만 50자까지 사용할 수 있습니다: " + type);
            }
            this.type = type;
            this.menu = menu;
            this.visibility = visibility;
            this.noticeTo = noticeTo;
        }

        /**
         * 글을 찾는 함수.
         *
         * @param lookup
         *            <b>지금 보이는 글만</b> 돌려준다(공개 상태, 휴지통 밖. 회원만 보는 글이면 회원에게 보이는 상태인지). 보는 사람은 따지지 않는다: 그 회원이 볼 수 있는지는 공개
         *            범위의 {@link MemberAccess}가 본다
         */
        public Builder lookup(LongFunction<Optional<CommentableView>> lookup) {
            return new Builder(type, menu, visibility, lookup, noticeTo);
        }
    }

    /**
     * 설정을 따로 고르는 묶음(게시판 등). 기능 전체가 한 설정이면 비어 있다.
     */
    public List<CommentScope> scopes() {
        return scopes.get();
    }

    /**
     * 설정을 따로 고르는 묶음 하나.
     *
     * @param id
     *            묶음의 id({@link CommentableView#scope()}와 같은 글자)
     * @param label
     *            관리자 화면에 보일 이름
     */
    public record CommentScope(String id, String label) {
    }

    /**
     * 등록의 단계.
     */
    public static final class Builder {

        private final String type;

        private final String menu;

        private CommentAudience audience = CommentAudience.OFF;

        private CommentReview memberReview = CommentReview.IMMEDIATE;

        private CommentReview guestReview = CommentReview.APPROVAL;

        private final ContentVisibility visibility;

        private final LongFunction<Optional<CommentableView>> lookup;

        private final LongFunction<Optional<Long>> noticeTo;

        private Supplier<List<CommentScope>> scopes = List::of;

        private LongFunction<Optional<String>> scopeOf = id -> Optional.of(ALL_SCOPES);

        private Builder(String type, String menu, ContentVisibility visibility,
                LongFunction<Optional<CommentableView>> lookup, LongFunction<Optional<Long>> noticeTo) {
            this.type = type;
            this.menu = menu;
            this.visibility = visibility;
            this.lookup = lookup;
            this.noticeTo = noticeTo;
        }

        /**
         * 기본값. 부르지 않으면 아무도 쓸 수 없음({@link CommentAudience#OFF}), 회원은 바로 공개, 비회원은 승인 뒤다. 회원만 보는 콘텐츠는
         * {@link CommentAudience#MEMBERS}나 {@link CommentAudience#OFF}만 된다.
         */
        public Builder defaults(CommentAudience audience, CommentReview memberReview, CommentReview guestReview) {
            this.audience = audience;
            this.memberReview = memberReview;
            this.guestReview = guestReview;
            return this;
        }

        /**
         * 설정을 따로 고르는 묶음(게시판 등). 관리자 "댓글 설정"에 나온다.
         *
         * @param scopes
         *            묶음의 목록
         * @param scopeOf
         *            글의 묶음 id({@link CommentScope#id()}와 같은 글자). <b>공개 상태를 보지 않는다</b>: 초안과 숨긴 글의 묶음도 돌려준다. 없는 글이면 빈 값
         */
        public Builder scopes(Supplier<List<CommentScope>> scopes, LongFunction<Optional<String>> scopeOf) {
            this.scopes = scopes;
            this.scopeOf = scopeOf;
            return this;
        }

        /**
         * 등록을 끝낸다.
         *
         * @throws IllegalStateException
         *             회원만 보는 콘텐츠인데 기본값이 비회원 댓글을 받을 때
         */
        public CommentTarget build() {
            if (visibility.membersOnly() && audience.guests()) {
                throw new IllegalStateException("댓글 대상 " + type + "은(는) 회원만 보는 콘텐츠라 비회원 댓글을 받을 수 없습니다(" + audience
                        + "). 기본값을 MEMBERS나 OFF로 두세요");
            }
            return new CommentTarget(this);
        }
    }
}

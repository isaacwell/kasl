package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentAudience;
import dev.isaacwell.kasl.comment.CommentReview;
import dev.isaacwell.kasl.exposure.ExposureFinding;
import dev.isaacwell.kasl.exposure.Exposures;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 댓글 API가 주고받는 모양. 공개 응답에는 IP 해시·회원 id·비밀번호 해시·이메일이 없다.
 */
public final class CommentDtos {

    private CommentDtos() {
    }

    /**
     * 댓글 대상의 공개 범위. 화면은 이 값으로 공개 API와 회원 영역의 API 가운데 어느 쪽을 부를지 정한다. 사이트가 화면에 공개 범위를 따로 적지 않는다.
     *
     * @param membersOnlyTypes
     *            회원만 보는 대상의 종류(콘텐츠 종류의 {@code membersOnly(…)}나 신고 대상의 {@code visibility()}에서 읽는다). 이름 순
     */
    public record CommentTargets(List<String> membersOnlyTypes) {

        /** 목록을 바뀌지 않게 복사한다. */
        public CommentTargets {
            membersOnlyTypes = List.copyOf(membersOnlyTypes);
        }
    }

    /**
     * 공개 목록의 댓글 하나. 자리만 남은 댓글({@code HIDDEN}, {@code DELETED}, {@code BLOCKED}, {@code REMOVED}, 그리고 보는 회원 자신의 것이 아닌
     * {@code PENDING})은 {@code body}와 {@code author.name}이 {@code null}이다.
     *
     * @param id
     *            댓글 id
     * @param parentId
     *            답글이면 원 댓글
     * @param author
     *            작성자의 종류와 이름
     * @param body
     *            본문(글자 그대로. 화면이 텍스트로 그린다)
     * @param state
     *            {@code PUBLISHED}, {@code PENDING}(본문은 회원 자기 것만. 보이는 답글이 있는 원 댓글은 남에게 자리만), {@code HIDDEN},
     *            {@code DELETED}, {@code BLOCKED}(임시조치), {@code REMOVED}(신고로 지움)
     * @param createdAt
     *            쓴 시각
     * @param edited
     *            고쳤는지
     * @param mine
     *            내가 작성한 댓글인지(회원 API로 부를 때만, 공개 API는 {@code null})
     * @param replies
     *            답글(원 댓글만, 오래된 순)
     * @param blockBasis
     *            {@code BLOCKED}인데 기관 등의 요청이나 저작권 게시중단으로 가렸으면 그 근거(예: {@code ELECTION}, {@code COPYRIGHT_TAKEDOWN}). 글
     *            자리에 임시조치 문구 대신 근거별 안내를 보인다. 그 밖에는 {@code null}
     * @param exposureHidden
     *            개인정보 노출로 가린 {@code HIDDEN} 댓글을 쓴 회원 본인이 볼 때만 그 이유(본문도 함께 온다). 그 밖에는 {@code null}
     * @param version
     *            본문의 버전(고칠 때 함께 보낸다). 본문을 고칠 때만 오르고 관리자의 처리에는 오르지 않는다. 자기 댓글과 비회원 댓글에만 있고, 자리만 남은 댓글과 그 밖에는
     *            {@code null}
     * @param replyNotice
     *            이 댓글에 답글이 달리면 메일로 알리는지. 보는 회원 자신의 원 댓글이고 공개·승인 대기일 때만 값이 있다(그 화면에서 켜고 끈다). 그 밖과 공개 API는 {@code null}
     */
    public record CommentView(long id, @Nullable Long parentId, CommentAuthor author, @Nullable String body,
            String state, Instant createdAt, boolean edited, @Nullable Boolean mine, List<CommentView> replies,
            @Nullable String blockBasis, @Nullable HiddenNoticeView exposureHidden, @Nullable Long version,
            @Nullable Boolean replyNotice) {
    }

    /**
     * 개인정보 노출로 가린 댓글의 이유. 작성자 본인에게만 간다. 찾은 값은 없다.
     *
     * @param found
     *            가릴 때 찾은 것(자리·종류·등급별 건수)
     * @param authorEditedAt
     *            작성자가 고쳐 관리자의 확인을 기다리면 그 때. 아니면 {@code null}
     */
    public record HiddenNoticeView(List<ExposureFinding> found, @Nullable Instant authorEditedAt) {

        /** 목록을 바뀌지 않게 복사한다. */
        public HiddenNoticeView {
            found = List.copyOf(found);
        }
    }

    static HiddenNoticeView hiddenNotice(Exposures.HiddenNotice notice) {
        return new HiddenNoticeView(notice.found(), notice.authorEditedAt());
    }

    /**
     * 비회원이 비밀번호로 연 자기 댓글.
     *
     * @param id
     *            댓글 id
     * @param body
     *            본문
     * @param state
     *            공개 목록의 상태
     * @param version
     *            본문의 버전(고칠 때 함께 보낸다)
     * @param exposureHidden
     *            가린 이유(가릴 때 찾은 종류·건수)
     */
    public record OwnComment(long id, String body, String state, long version, HiddenNoticeView exposureHidden) {
    }

    /**
     * 비회원이 자기 댓글을 여는 요청.
     *
     * @param password
     *            댓글의 비밀번호
     */
    public record GuestOwnRequest(@NotBlank @Size(max = 128) String password) {
    }

    /**
     * 회원의 "내가 작성한 댓글" 한 쪽. 최근에 쓴 것부터다.
     *
     * @param total
     *            내 댓글의 수(지운 것 제외)
     * @param page
     *            지금 쪽(1부터)
     * @param pageCount
     *            쪽 수(1 이상)
     * @param items
     *            이 쪽의 댓글
     * @param maxLength
     *            본문의 최대 글자 수(개인정보 노출로 가린 댓글을 고치는 폼이 쓴다)
     */
    public record MyCommentPage(int total, int page, int pageCount, List<MyComment> items, int maxLength) {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public MyCommentPage {
            items = List.copyOf(items);
        }
    }

    /**
     * 내가 작성한 댓글 하나. 남의 댓글과 남의 이름은 없다.
     *
     * @param id
     *            댓글 id
     * @param reply
     *            답글인지
     * @param body
     *            내가 쓴 본문(상태와 관계없이 낸다: 자기 글이다)
     * @param state
     *            {@code PUBLISHED}, {@code PENDING}(승인 대기), {@code HIDDEN}(관리자 숨김), {@code BLOCKED}(임시조치)
     * @param createdAt
     *            쓴 시각
     * @param edited
     *            고쳤는지
     * @param target
     *            댓글이 달린 글. <b>지금 그 글을 볼 수 없으면 {@code null}</b>(권한을 잃음, 글이 비공개·삭제됨, 댓글 대상이 없어짐): 제목도 경로도 내지 않는다
     * @param blockBasis
     *            기관 등의 요청이나 저작권 게시중단으로 가렸으면 그 근거. 그 밖에는 {@code null}
     * @param exposureHidden
     *            개인정보 노출로 가린 댓글이면 그 이유(가릴 때 찾은 종류·건수). 작성자가 고칠 수 있다. 그 밖에는 {@code null}
     * @param version
     *            본문의 버전(고칠 때 함께 보낸다)
     */
    public record MyComment(long id, boolean reply, String body, String state, Instant createdAt, boolean edited,
            @Nullable MyCommentTarget target, @Nullable String blockBasis, @Nullable HiddenNoticeView exposureHidden,
            long version) {
    }

    /**
     * 내 댓글이 달린 글(지금 볼 수 있을 때만).
     *
     * @param title
     *            글의 제목
     * @param path
     *            글을 보는 화면의 경로(언어 접두어 없이) 뒤에 댓글의 앵커({@code #comment-<id>})를 붙인 것
     * @param locale
     *            글의 언어(BCP 47). 언어가 없는 글이면 빈 글자(지금 화면의 언어로 연다)
     */
    public record MyCommentTarget(String title, String path, String locale) {
    }

    /**
     * 작성자.
     *
     * @param kind
     *            {@code GUEST}, {@code MEMBER}, {@code ADMIN}
     * @param name
     *            비회원은 닉네임, 회원은 지금 닉네임, 관리자는 사이트의 표시 이름. 탈퇴한 회원과 자리만 남은 댓글은 {@code null}
     */
    public record CommentAuthor(String kind, @Nullable String name) {
    }

    /**
     * 목록과 함께 오는 이 글의 댓글 규칙.
     *
     * @param audience
     *            댓글을 쓸 수 있는 사람
     * @param memberReview
     *            회원 댓글의 검토 방식
     * @param guestReview
     *            비회원 댓글의 검토 방식
     * @param closed
     *            관리자가 닫았는지(새 댓글·답글을 받지 않는다)
     * @param closedMode
     *            닫은 방식. {@code HIDE_ALL}이면 목록이 비고 화면은 숨겼다는 안내를 보인다
     * @param maxLength
     *            본문의 최대 글자 수
     * @param illegalFilmingNotice
     *            폼 위의 불법촬영물 사전 안내를 보일지
     * @param ipHashDays
     *            작성자 접속 정보(IP 해시)의 보관 날수(폼 아래 고지)
     * @param membersAvailable
     *            회원 모듈이 있는지(로그인 안내)
     * @param guestPasswordMinLength
     *            비회원 비밀번호의 최소 글자 수(회원 비밀번호와 같은 값)
     * @param guestPasswordMaxLength
     *            비회원 비밀번호의 최대 글자 수
     * @param guestPrivacyPolicyPending
     *            시행 중인 처리방침이 없어 지금은 비회원 댓글을 받지 않는지. 참이면 화면은 비회원 양식 대신 "준비 중"을 그린다(회원 댓글은 그대로)
     * @param guestTermsPending
     *            시행 중인 이용약관이 없어 지금은 비회원 댓글을 받지 않는지. 화면은 위와 같이 그린다. 둘 다 참이면 처리방침을 먼저 알린다
     */
    public record CommentPolicyView(CommentAudience audience, CommentReview memberReview, CommentReview guestReview,
            boolean closed, CommentClosedMode closedMode, int maxLength, boolean illegalFilmingNotice, long ipHashDays,
            boolean membersAvailable,
            int guestPasswordMinLength, int guestPasswordMaxLength, boolean guestPrivacyPolicyPending,
            boolean guestTermsPending) {
    }

    /**
     * 공개 목록 한 쪽.
     *
     * @param policy
     *            이 글의 규칙
     * @param total
     *            공개 댓글 수(자리만 남은 것은 세지 않는다)
     * @param page
     *            쪽 번호(1부터)
     * @param pageCount
     *            쪽 수(1 이상)
     * @param items
     *            원 댓글(오래된 순)과 각 답글
     * @param notice
     *            보는 회원의 댓글 알림(회원 API로 부를 때만). 공개 API는 {@code null}
     * @param viewerId
     *            이 목록을 받은 회원의 id(회원 API로 부를 때만). 화면이 쓰는 사이 다른 회원으로 바뀐 것을 알고, 작성할 때 {@code writerId}로 보낸다. 공개 API는
     *            {@code null}
     */
    public record CommentPage(CommentPolicyView policy, int total, int page, int pageCount, List<CommentView> items,
            @Nullable PageNotice notice, @Nullable Long viewerId) {
    }

    /**
     * 보는 회원의 댓글 알림.
     *
     * @param all
     *            내 정보의 댓글 알림 설정. 거짓이면 글과 댓글의 알림을 하나도 보내지 않는다
     * @param post
     *            보는 회원이 이 글의 글쓴이면 이 글의 새 댓글 알림을 받는지. 글쓴이가 아니면 {@code null}
     */
    public record PageNotice(boolean all, @Nullable Boolean post) {
    }

    /**
     * 작성 표.
     *
     * @param token
     *            작성할 때 함께 보낸다. 기한이 없다
     */
    public record FormToken(String token) {
    }

    /**
     * 비회원 작성 요청.
     *
     * @param type
     *            글의 종류
     * @param id
     *            글의 id
     * @param parentId
     *            답글이면 원 댓글
     * @param nickname
     *            닉네임(2~20자)
     * @param password
     *            비밀번호(회원 비밀번호와 같은 15~128자)
     * @param body
     *            본문
     * @param token
     *            작성 표
     * @param website
     *            봇 함정(사람은 비워 둔다)
     * @param email
     *            조치 사실을 통지받을 이메일(선택). 적으면 이 브라우저가 인증 코드로 확인한 주소여야 한다. 조치·유출 통지와 본인 삭제 확인 링크, 등록 안내 메일에 쓴다
     * @param emailConsent
     *            이메일 수집·이용 동의. 이메일을 줄 때 참이어야 한다
     * @param replyNotice
     *            이메일을 답글 알림에 이용하는 데 동의하는지(선택). 원 댓글에만 뜻이 있고, 참이면 이메일이 있어야 한다
     * @param personalDataConfirmed
     *            개인정보 경고를 보고도 그대로 보낼지(그러면 승인 대기로 받는다)
     */
    public record GuestCreateRequest(@NotBlank @Size(max = 50) String type, @NotNull Long id,
            @Nullable Long parentId, @NotBlank @Size(max = 100) String nickname,
            @NotBlank @Size(max = 128) String password, @NotBlank @Size(max = 6000) String body,
            @Nullable @Size(max = 200) String token, @Nullable @Size(max = 200) String website,
            @Nullable @Email @Size(max = 254) String email, @Nullable Boolean emailConsent,
            @Nullable Boolean replyNotice, @Nullable Boolean personalDataConfirmed) {
    }

    /**
     * 비회원이 댓글에 남길 이메일의 인증 코드 요청. 등록할 댓글 전체를 함께 받아, 등록할 수 없는 댓글이면 코드를 보내기 전에 알린다. 댓글은 저장하지 않는다.
     *
     * @param comment
     *            등록할 댓글(이메일 포함)
     * @param resend
     *            참이면 쓸 수 있는 코드가 있어도 새 코드를 보낸다. 거짓이거나 없으면 이미 보낸 코드를 이어 쓴다
     */
    public record GuestEmailCodeRequest(@Valid @NotNull GuestCreateRequest comment, @Nullable Boolean resend) {
    }

    /**
     * 인증 코드 요청의 결과.
     *
     * @param verified
     *            이 브라우저가 이미 인증한 주소인지. 참이면 바로 등록할 수 있다
     * @param sent
     *            새 코드를 보냈는지. 거짓이고 인증하지도 않았으면 앞서 보낸 코드를 그대로 쓴다
     * @param expiresInSeconds
     *            코드의 남은 시간(초). 이미 인증했으면 {@code null}
     * @param extensionsLeft
     *            더 연장할 수 있는 수. 이미 인증했으면 {@code null}
     */
    public record EmailCodeState(boolean verified, boolean sent, @Nullable Long expiresInSeconds,
            @Nullable Integer extensionsLeft) {
    }

    /**
     * 인증 코드 확인 요청.
     *
     * @param code
     *            메일로 받은 6자리
     */
    public record EmailCodeVerifyRequest(@NotBlank @Size(max = 20) String code) {

        /** 코드가 로그에 찍히지 않게 가린다. */
        @Override
        public String toString() {
            return "EmailCodeVerifyRequest[****]";
        }
    }

    /**
     * 인증 코드를 연장한 결과.
     *
     * @param expiresAt
     *            새 기한
     * @param expiresInSeconds
     *            남은 시간(초). 기기의 시계가 틀려도 되게 화면은 이것으로 잰다
     * @param extensionsLeft
     *            더 연장할 수 있는 수
     */
    public record EmailCodeExtension(Instant expiresAt, long expiresInSeconds, int extensionsLeft) {
    }

    /**
     * 비회원 수정 요청.
     *
     * @param password
     *            쓸 때의 비밀번호
     * @param body
     *            새 본문
     * @param version
     *            읽은 본문의 버전. 지금 버전과 다르거나 보내지 않으면 409다
     * @param personalDataConfirmed
     *            개인정보 경고를 보고도 그대로 보낼지
     */
    public record GuestEditRequest(@NotBlank @Size(max = 128) String password, @NotBlank @Size(max = 6000) String body,
            @Nullable Long version, @Nullable Boolean personalDataConfirmed) {
    }

    /**
     * 비회원 삭제 요청.
     *
     * @param password
     *            쓸 때의 비밀번호
     */
    public record GuestDeleteRequest(@NotBlank @Size(max = 128) String password) {
    }

    /**
     * 비회원 삭제 확인 링크 요청. 응답은 늘 같다(주소가 맞는지 드러내지 않는다).
     *
     * @param email
     *            댓글을 쓸 때 남긴 통지용 이메일
     * @param locale
     *            메일의 언어(선택)
     */
    public record DeleteLinkRequest(@NotBlank @Email @Size(max = 254) String email,
            @Nullable @Pattern(regexp = "[A-Za-z-]{2,10}") String locale) {
    }

    /**
     * 메일의 링크로 지우기.
     *
     * @param token
     *            링크의 일회용 값
     */
    public record DeleteByLinkRequest(@NotBlank @Size(max = 200) String token) {
    }

    /**
     * 회원 작성 요청.
     *
     * @param type
     *            글의 종류
     * @param id
     *            글의 id
     * @param parentId
     *            답글이면 원 댓글
     * @param body
     *            본문
     * @param personalDataConfirmed
     *            개인정보 경고를 보고도 그대로 보낼지
     * @param writerId
     *            화면에서 댓글을 쓴 회원의 id(목록의 {@code viewerId}). 지금 로그인한 회원과 다르면 409 {@code writer-changed}다
     */
    public record MemberCreateRequest(@NotBlank @Size(max = 50) String type, @NotNull Long id,
            @Nullable Long parentId, @NotBlank @Size(max = 6000) String body, @Nullable Boolean personalDataConfirmed,
            @NotNull Long writerId) {
    }

    /**
     * 회원·관리자 수정 요청.
     *
     * @param body
     *            새 본문
     * @param version
     *            읽은 본문의 버전. 지금 버전과 다르거나 보내지 않으면 409다
     * @param personalDataConfirmed
     *            개인정보 경고를 보고도 그대로 보낼지
     */
    public record EditRequest(@NotBlank @Size(max = 6000) String body, @Nullable Long version,
            @Nullable Boolean personalDataConfirmed) {
    }

    /**
     * 작성·수정의 결과.
     *
     * @param id
     *            댓글 id(봇 함정에 걸린 요청은 저장하지 않아 {@code null})
     * @param status
     *            {@code PUBLISHED}, {@code PENDING}, 또는 {@code HIDDEN}(개인정보 노출로 가린 댓글을 고쳐 관리자의 확인을 기다림)
     * @param comment
     *            공개된 댓글이면 그 모양(화면이 목록에 바로 넣는다)
     * @param version
     *            지금 본문의 버전
     * @param stateToken
     *            승인 대기로 받은 비회원 댓글이면 그 댓글의 상태를 확인할 때 함께 보내는 값
     */
    public record CommentReceipt(@Nullable Long id, String status, @Nullable CommentView comment, long version,
            @Nullable String stateToken) {
    }

    /**
     * 비회원이 승인 대기로 쓴 자기 댓글들의 상태를 확인하는 요청.
     *
     * @param comments
     *            확인할 댓글(많아야 50개)
     */
    public record GuestStatesRequest(@NotEmpty @Size(max = 50) List<@Valid GuestStateRequest> comments) {
    }

    /**
     * 상태를 확인할 댓글 하나.
     *
     * @param id
     *            댓글 id
     * @param token
     *            댓글을 쓰거나 고칠 때 받은 값({@link CommentReceipt#stateToken})
     */
    public record GuestStateRequest(long id, @NotBlank @Size(max = 200) String token) {
    }

    /**
     * 비회원이 쓴 자기 댓글들의 상태. 요청한 순서다.
     *
     * @param items
     *            댓글마다의 상태
     */
    public record GuestStates(List<GuestStateView> items) {
    }

    /**
     * 비회원이 쓴 자기 댓글 하나의 상태.
     *
     * @param id
     *            댓글 id
     * @param state
     *            상태
     */
    public record GuestStateView(long id, GuestState state) {
    }

    /** 비회원에게 알리는 자기 댓글의 상태. 숨기거나 가린 까닭은 알리지 않는다. */
    public enum GuestState {
        /** 관리자의 확인을 기다린다. */
        PENDING,
        /** 공개됐다. */
        PUBLISHED,
        /** 관리자가 숨겼고 공개 목록에 자리도 없다. */
        HIDDEN,
        /** 내용은 보이지 않고 공개 목록에 자리 문구가 있다(신고로 가림, 자리가 남는 숨김). */
        LISTED,
        /** 지워졌다. */
        DELETED,
        /** 확인할 수 없다: 값이 틀렸거나 기한이 지났다. 없는 댓글도 같다. */
        UNKNOWN
    }

    /**
     * 회원의 댓글 알림 설정(내 정보). 끄면 글과 댓글마다의 설정과 관계없이 하나도 보내지 않는다.
     *
     * @param notice
     *            내 글의 새 댓글과 내 댓글의 답글을 메일로 알릴지
     */
    public record NoticeSettings(@NotNull Boolean notice) {
    }

    /**
     * 댓글 하나의 답글 알림 켜고 끄기. 응답도 같은 모양이다.
     *
     * @param enabled
     *            알림을 받을지
     */
    public record NoticeToggle(@NotNull Boolean enabled) {
    }

    /**
     * 내가 쓴 글 하나의 댓글 알림 켜고 끄기.
     *
     * @param type
     *            글의 종류
     * @param id
     *            글의 id
     * @param enabled
     *            알림을 받을지
     */
    public record PostNoticeRequest(@NotBlank @Size(max = 50) String type, @NotNull Long id,
            @NotNull Boolean enabled) {
    }

    /**
     * 메일의 "알림 끄기" 링크로 끄기.
     *
     * @param token
     *            링크의 값
     */
    public record NoticeOffRequest(@NotBlank @Size(max = 200) String token) {
    }

    /**
     * 메일의 링크로 비회원의 이메일을 지우기.
     *
     * @param token
     *            링크의 값
     */
    public record EmailLinkRequest(@NotBlank @Size(max = 200) String token) {
    }
}

package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentPage;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentReceipt;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentView;
import dev.isaacwell.kasl.comment.internal.CommentDtos.EditRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.MemberCreateRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.MyCommentPage;
import dev.isaacwell.kasl.comment.internal.CommentDtos.NoticeSettings;
import dev.isaacwell.kasl.comment.internal.CommentDtos.NoticeToggle;
import dev.isaacwell.kasl.comment.internal.CommentDtos.PostNoticeRequest;
import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 댓글의 API ({@code /api/member/comments}, 회원 로그인 필요, 응답 {@code no-store, private}). "내가 작성한 댓글"({@code /mine})은 글을
 * 가리지 않고 내 댓글만 낸다. 목록은 공개 목록과 같고 내 댓글 표시({@code mine})만 더한다. 회원만 보는 콘텐츠의 댓글은 이 주소로만 나간다: 공유 캐시도 브라우저 캐시도 저장하지 않는다. 댓글
 * 알림의 설정(전체, 내 댓글 하나, 내 글 하나)도 여기 있다.
 *
 * <p>
 * 바뀐 이용약관에 아직 동의하지 않은 회원은 "내가 작성한 댓글"의 목록과 삭제, 내 정보에 있는 알림 전체 설정만 쓴다. 이용약관이 그동안에도 자기 게시물의 확인과 삭제, 내 정보의 확인과 수정은 된다고
 * 정한다.
 */
@RestController
public class CommentMemberController {

    /** 회원 API의 바탕. */
    public static final String BASE = CommentFeature.MEMBER_API;

    /** 회원 영역의 응답: 어느 캐시도 저장하지 않고({@code no-store}), 공유 캐시가 그 지시를 모르더라도 개인 응답임을 밝힌다({@code private}). */
    private static final CacheControl PRIVATE = CacheControl.noStore()
            .cachePrivate();

    private final Comments comments;

    private final CommentNotices notices;

    private final ClientIpResolver clientIpResolver;

    /**
     * @param comments
     *            댓글
     * @param notices
     *            댓글 알림
     * @param clientIpResolver
     *            방문자 IP
     */
    public CommentMemberController(Comments comments, CommentNotices notices,
            ClientIpResolver clientIpResolver) {
        this.comments = comments;
        this.notices = notices;
        this.clientIpResolver = clientIpResolver;
    }

    @GetMapping(BASE)
    ResponseEntity<CommentPage> list(@CurrentMember MemberPrincipal member, @RequestParam String type,
            @RequestParam long id, @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) @Nullable Long comment, Locale locale) {
        return noStore(comments.list(type, id, locale, page, comment, member.id()));
    }

    @GetMapping(BASE + "/mine")
    ResponseEntity<MyCommentPage> mine(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @RequestParam(defaultValue = "1") int page) {
        return noStore(comments.mine(member.id(), page));
    }

    @GetMapping(BASE + "/pending")
    ResponseEntity<List<CommentView>> pending(@CurrentMember MemberPrincipal member, @RequestParam String type,
            @RequestParam long id, Locale locale) {
        return noStore(comments.pendingOf(member.id(), type, id, locale));
    }

    @PostMapping(BASE)
    ResponseEntity<CommentReceipt> create(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberCreateRequest body, Locale locale, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(PRIVATE)
                .body(comments.createMember(member.id(), body, locale, clientIpResolver.resolve(request)
                        .ip()));
    }

    @PutMapping(BASE + "/{id}")
    ResponseEntity<CommentReceipt> edit(@CurrentMember MemberPrincipal member, @PathVariable long id,
            @Valid @RequestBody EditRequest body) {
        return noStore(comments.editMember(member.id(), id, body));
    }

    @DeleteMapping(BASE + "/{id}")
    ResponseEntity<Void> delete(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @PathVariable long id) {
        comments.deleteMember(member.id(), id);
        return ResponseEntity.noContent()
                .cacheControl(PRIVATE)
                .build();
    }

    @GetMapping(BASE + "/settings")
    ResponseEntity<NoticeSettings> settings(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member) {
        return noStore(notices.settingsOf(member.id()));
    }

    @PutMapping(BASE + "/settings")
    ResponseEntity<NoticeSettings> updateSettings(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @Valid @RequestBody NoticeSettings body) {
        return noStore(notices.update(member.id(), body.notice()));
    }

    /** 내 원 댓글 하나의 답글 알림. */
    @PutMapping(BASE + "/{id}/notice")
    ResponseEntity<NoticeToggle> commentNotice(@CurrentMember MemberPrincipal member, @PathVariable long id,
            @Valid @RequestBody NoticeToggle body) {
        notices.setCommentNotice(member.id(), id, body.enabled());
        return noStore(body);
    }

    /** 내가 쓴 글 하나의 새 댓글 알림. */
    @PutMapping(BASE + "/post-notice")
    ResponseEntity<NoticeToggle> postNotice(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody PostNoticeRequest body) {
        notices.setPostNotice(member.id(), body.type(), body.id(), body.enabled());
        return noStore(new NoticeToggle(body.enabled()));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok()
                .cacheControl(PRIVATE)
                .body(body);
    }
}

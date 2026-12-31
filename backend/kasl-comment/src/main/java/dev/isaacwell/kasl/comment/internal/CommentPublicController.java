package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentPage;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentReceipt;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentTargets;
import dev.isaacwell.kasl.comment.internal.CommentDtos.DeleteByLinkRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.DeleteLinkRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.EmailCodeExtension;
import dev.isaacwell.kasl.comment.internal.CommentDtos.EmailCodeState;
import dev.isaacwell.kasl.comment.internal.CommentDtos.EmailCodeVerifyRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.EmailLinkRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.FormToken;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestCreateRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestDeleteRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestEditRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestEmailCodeRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestOwnRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestStates;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestStatesRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.NoticeOffRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.OwnComment;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.SameOriginOnly;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 댓글의 공개 API. 목록과 작성 표는 로그인 없이 GET으로, 비회원의 작성·수정·삭제는 CSRF와 IP별 횟수 제한을 거는 POST로 받는다. 비회원 수정·삭제가
 * {@code PUT}·{@code DELETE}가 아닌 까닭: 비밀번호를 본문으로 받아야 하고 {@code DELETE} 본문은 중간 장치가 버릴 수 있다.
 */
@RestController
public class CommentPublicController {

    /** 목록. */
    public static final String LIST = CommentFeature.PUBLIC_API;

    /** 댓글 대상의 공개 범위(회원만 보는 대상의 종류). */
    public static final String TARGETS = CommentFeature.PUBLIC_API + "/targets";

    /** 작성 표. */
    public static final String FORM_TOKEN = CommentFeature.PUBLIC_API + "/form-token";

    /** 비회원 작성. */
    public static final String CREATE = CommentFeature.PUBLIC_API;

    /** 비회원 수정. */
    public static final String EDIT = CommentFeature.PUBLIC_API + "/{id}/edit";

    /** 비회원 삭제. */
    public static final String DELETE = CommentFeature.PUBLIC_API + "/{id}/delete";

    /** 비회원이 비밀번호로 자기 댓글을 연다(개인정보 노출로 가린 댓글의 본문과 이유). */
    public static final String OWN = CommentFeature.PUBLIC_API + "/{id}/own";

    /** 비회원이 승인 대기로 쓴 자기 댓글의 상태 확인. */
    public static final String GUEST_STATES = CommentFeature.PUBLIC_API + "/guest-states";

    /** 비회원 삭제 확인 링크 받기. */
    public static final String DELETE_LINK = CommentFeature.PUBLIC_API + "/{id}/delete-link";

    /** 메일의 링크로 지우기. */
    public static final String DELETE_BY_LINK = CommentFeature.PUBLIC_API + "/delete-by-link";

    /** 메일의 "알림 끄기" 링크로 끄기(댓글 하나의 답글 알림, 글 하나의 댓글 알림). */
    public static final String NOTICE_OFF = CommentFeature.PUBLIC_API + "/notice-off";

    /** 비회원이 댓글에 남길 이메일의 인증 코드 받기. */
    public static final String EMAIL_CODE = CommentFeature.PUBLIC_API + "/email-code";

    /** 이메일 인증 코드 확인. */
    public static final String EMAIL_CODE_VERIFY = EMAIL_CODE + "/verify";

    /** 이메일 인증 코드의 시간 연장. */
    public static final String EMAIL_CODE_EXTEND = EMAIL_CODE + "/extend";

    /** 메일의 링크로 비회원의 이메일 지우기. */
    public static final String EMAIL_REMOVE = CommentFeature.PUBLIC_API + "/email-remove";

    /** 공개 목록의 공개 캐시(30초). 쓰기 뒤 바로 안 보일 수 있어 화면이 자기 글을 직접 넣는다. */
    private static final CacheControl LIST_CACHE = CacheControl.maxAge(Duration.ofSeconds(30))
            .cachePublic();

    private final Comments comments;

    private final CommentNotices notices;

    private final CommentEmailCodes emailCodes;

    private final ClientIpResolver clientIpResolver;

    /**
     * @param comments
     *            댓글
     * @param notices
     *            알림과 비회원의 이메일
     * @param emailCodes
     *            이메일 인증 코드를 묶는 브라우저 세션의 값
     * @param clientIpResolver
     *            방문자 IP
     */
    public CommentPublicController(Comments comments, CommentNotices notices, CommentEmailCodes emailCodes,
            ClientIpResolver clientIpResolver) {
        this.comments = comments;
        this.notices = notices;
        this.emailCodes = emailCodes;
        this.clientIpResolver = clientIpResolver;
    }

    @GetMapping(LIST)
    ResponseEntity<CommentPage> list(@RequestParam String type, @RequestParam long id,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) @Nullable Long comment, Locale locale) {
        return ResponseEntity.ok()
                .cacheControl(LIST_CACHE)
                .body(comments.list(type, id, locale, page, comment, null));
    }

    /**
     * 댓글 대상의 공개 범위. 화면이 공개 API와 회원 영역 가운데 어디를 부를지 정한다(사이트가 화면에 따로 적지 않는다). 첫 HTML에도 실린다
     * ({@code CommentTargetsLayoutData}). 등록에서 읽는 값이라 앱이 떠 있는 동안 바뀌지 않는다.
     */
    @GetMapping(TARGETS)
    ResponseEntity<CommentTargets> targets() {
        return ResponseEntity.ok()
                .cacheControl(LIST_CACHE)
                .body(comments.targets());
    }

    // 이 사이트의 작성 화면이 쓰기 요청에 담을 값이다
    @GetMapping(FORM_TOKEN)
    @SameOriginOnly
    ResponseEntity<FormToken> formToken(@RequestParam String type, @RequestParam long id, Locale locale) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(comments.formToken(type, id, locale));
    }

    @PostMapping(CREATE)
    ResponseEntity<CommentReceipt> create(@Valid @RequestBody GuestCreateRequest body, Locale locale,
            HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(comments.createGuest(body, locale, ip(request), session == null ? null : session.getId(),
                        emailCodes.existingBinding(request)
                                .orElse(null)));
    }

    @PostMapping(EDIT)
    CommentReceipt edit(@PathVariable long id, @Valid @RequestBody GuestEditRequest body,
            HttpServletRequest request) {
        return comments.editGuest(id, body, ip(request));
    }

    @PostMapping(OWN)
    OwnComment own(@PathVariable long id, @Valid @RequestBody GuestOwnRequest body, HttpServletRequest request) {
        return comments.ownGuest(id, body.password(), ip(request));
    }

    /** 확인하는 값이 주소와 접속 기록에 남지 않게 본문으로 받는다. */
    @PostMapping(GUEST_STATES)
    ResponseEntity<GuestStates> guestStates(@Valid @RequestBody GuestStatesRequest body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(comments.guestStates(body));
    }

    @PostMapping(DELETE)
    ResponseEntity<Void> delete(@PathVariable long id, @Valid @RequestBody GuestDeleteRequest body,
            HttpServletRequest request) {
        comments.deleteGuest(id, body.password(), ip(request));
        return ResponseEntity.noContent()
                .build();
    }

    @PostMapping(DELETE_LINK)
    ResponseEntity<Void> deleteLink(@PathVariable long id, @Valid @RequestBody DeleteLinkRequest body) {
        comments.requestDeleteLink(id, body);
        return ResponseEntity.noContent()
                .build();
    }

    @PostMapping(DELETE_BY_LINK)
    ResponseEntity<Void> deleteByLink(@Valid @RequestBody DeleteByLinkRequest body) {
        comments.deleteByLink(body.token());
        return ResponseEntity.noContent()
                .build();
    }

    @PostMapping(NOTICE_OFF)
    ResponseEntity<Void> noticeOff(@Valid @RequestBody NoticeOffRequest body) {
        notices.turnOff(body.token());
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 비회원이 댓글에 남길 이메일로 인증 코드를 보낸다. 등록할 수 없는 댓글이면 등록할 때와 같은 오류로 답하고 보내지 않는다. 코드는 요청한 브라우저 세션에 묶인다.
     */
    @PostMapping(EMAIL_CODE)
    ResponseEntity<EmailCodeState> emailCode(@Valid @RequestBody GuestEmailCodeRequest body, Locale locale,
            HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(comments.requestEmailCode(body, locale, ip(request), emailCodes.binding(request)));
    }

    @PostMapping(EMAIL_CODE_VERIFY)
    ResponseEntity<Void> verifyEmailCode(@Valid @RequestBody EmailCodeVerifyRequest body,
            HttpServletRequest request) {
        comments.verifyEmailCode(emailCodes.existingBinding(request)
                .orElse(null), body.code());
        return ResponseEntity.noContent()
                .build();
    }

    @PostMapping(EMAIL_CODE_EXTEND)
    ResponseEntity<EmailCodeExtension> extendEmailCode(HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(comments.extendEmailCode(emailCodes.existingBinding(request)
                        .orElse(null)));
    }

    @PostMapping(EMAIL_REMOVE)
    ResponseEntity<Void> removeEmail(@Valid @RequestBody EmailLinkRequest body) {
        notices.removeEmail(body.token());
        return ResponseEntity.noContent()
                .build();
    }

    private String ip(HttpServletRequest request) {
        return clientIpResolver.resolve(request)
                .ip();
    }
}

package org.example.demo.memberpost;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberBodies;
import dev.isaacwell.kasl.member.MemberPrincipal;
import jakarta.validation.Valid;
import java.util.Locale;
import org.example.demo.memberpost.MemberPostDtos.MemberPostDetail;
import org.example.demo.memberpost.MemberPostDtos.MemberPostEditRequest;
import org.example.demo.memberpost.MemberPostDtos.MemberPostItem;
import org.example.demo.memberpost.MemberPostDtos.MemberPostNoticeSetting;
import org.example.demo.memberpost.MemberPostDtos.MemberPostRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 글 견본의 API. 회원 공개 콘텐츠라 읽기까지 모두 회원 영역({@code /api/member/**})에 둔다: 로그인하지 않으면 코어가 401로 답하고(화면이 로그인 화면으로 보낸다), 응답은
 * 캐시되지 않는다.
 */
@RestController
public class MemberPostController {

    /** 회원 글의 주소. */
    public static final String BASE = "/api/member/member-posts";

    private final MemberPostService service;

    private final MemberBodies bodies;

    private final MemberPostNotices notices;

    MemberPostController(MemberPostService service, MemberBodies bodies, MemberPostNotices notices) {
        this.notices = notices;
        this.service = service;
        this.bodies = bodies;
    }

    @GetMapping(BASE)
    PageResponse<MemberPostItem> list(@CurrentMember MemberPrincipal member, PageRequestParams page) {
        return service.list(member, page);
    }

    /**
     * 내가 쓴 글의 목록. 바뀐 이용약관에 아직 동의하지 않은 회원에게도 연다({@code whileTermsUnagreed}): 다른 회원의 글이 든 {@link #list}는 막히지만 자기 글은 보고 지울
     * 수 있어야 한다.
     */
    @GetMapping(BASE + "/mine")
    PageResponse<MemberPostItem> mine(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            PageRequestParams page) {
        return service.mine(member, page);
    }

    /** 내가 쓴 글 하나. 남의 글이면 404다. {@link #mine}과 같은 까닭으로 따로 둔다. */
    @GetMapping(BASE + "/mine/{id}")
    MemberPostDetail getMine(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @PathVariable long id, Locale locale) {
        return service.getMine(member, id, locale);
    }

    /** 새 글 알림 설정. 바뀐 이용약관에 아직 동의하지 않은 회원도 확인하고 바꿀 수 있어야 한다: 그 회원에게도 알림이 간다. */
    @GetMapping(BASE + "/notice")
    MemberPostNoticeSetting notice(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member) {
        return new MemberPostNoticeSetting(notices.wanted(member.id()));
    }

    @PutMapping(BASE + "/notice")
    MemberPostNoticeSetting updateNotice(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @Valid @RequestBody MemberPostNoticeSetting request) {
        notices.update(member.id(), request.notice());
        return notice(member);
    }

    @GetMapping(BASE + "/{id}")
    MemberPostDetail get(@CurrentMember MemberPrincipal member, @PathVariable long id, Locale locale) {
        return service.get(member, id, locale);
    }

    @PostMapping(BASE)
    ResponseEntity<MemberPostDetail> create(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberPostRequest request, Locale locale) {
        // 횟수는 따로 커밋하므로, DB 연결 둘을 겹쳐 잡지 않게 서비스의 트랜잭션을 열기 전에 센다
        bodies.countWrite(member);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(member, request, locale));
    }

    /**
     * 자기 글을 고친다: 글을 쓰기 시작한 회원과 지금 로그인한 회원이 다르면 409 {@code writer-changed}, 남의 글 403, 처리 중인 신고 409 {@code under-report},
     * 신고로 조치했거나 보호자 동의를 기다리는 글 409 {@code member-post-locked}, 다른 곳에서 먼저 고친 글 409 {@code conflict}.
     */
    @PutMapping(BASE + "/{id}")
    MemberPostDetail update(@CurrentMember MemberPrincipal member, @PathVariable long id,
            @Valid @RequestBody MemberPostEditRequest request, Locale locale) {
        bodies.countWrite(member);
        return service.update(member, id, request, locale);
    }

    @DeleteMapping(BASE + "/{id}")
    ResponseEntity<Void> delete(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @PathVariable long id) {
        service.delete(member, id);
        return ResponseEntity.noContent()
                .build();
    }
}

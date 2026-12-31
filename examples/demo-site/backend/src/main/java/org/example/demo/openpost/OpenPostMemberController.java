package org.example.demo.openpost;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberBodies;
import dev.isaacwell.kasl.member.MemberPrincipal;
import jakarta.validation.Valid;
import java.util.Locale;
import org.example.demo.openpost.OpenPostDtos.OpenPostMine;
import org.example.demo.openpost.OpenPostDtos.OpenPostMineItem;
import org.example.demo.openpost.OpenPostDtos.OpenPostRequest;
import org.example.demo.openpost.OpenPostDtos.OpenPostViewer;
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
 * 회원 이야기 견본의 작성자 API: 등록, 내 글, 수정, 삭제. 내 글의 조회와 삭제는 변경된 이용약관에 아직 동의하지 않은 회원에게도 제공한다({@code whileTermsUnagreed}): 약관에
 * 동의하지 않는 회원도 자신의 글과 조치를 확인하고 삭제할 수 있어야 한다.
 */
@RestController
public class OpenPostMemberController {

    /** 작성자 API의 주소. */
    public static final String BASE = "/api/member/open-posts";

    private static final String MINE = BASE + "/mine";

    private final OpenPostService service;

    private final MemberBodies bodies;

    OpenPostMemberController(OpenPostService service, MemberBodies bodies) {
        this.service = service;
        this.bodies = bodies;
    }

    @GetMapping(MINE)
    PageResponse<OpenPostMineItem> mine(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            PageRequestParams page) {
        return service.mine(member, page);
    }

    @GetMapping(MINE + "/{id}")
    OpenPostMine getMine(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member, @PathVariable long id,
            Locale locale) {
        return service.getMine(member, id, locale);
    }

    /** 작성자가 조치 안내의 [확인]을 눌렀다. */
    @PostMapping(MINE + "/{id}/measures/confirm")
    ResponseEntity<Void> confirmMeasures(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @PathVariable long id) {
        service.confirmMeasures(member, id);
        return ResponseEntity.noContent()
                .build();
    }

    /** 공개된 글이 내 글인지. 없는 글과 다른 회원의 글을 구분하지 않는다. */
    @GetMapping(BASE + "/{id}/viewer")
    OpenPostViewer viewer(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member, @PathVariable long id) {
        return new OpenPostViewer(service.isMine(member, id));
    }

    @PostMapping(BASE)
    ResponseEntity<OpenPostMine> create(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody OpenPostRequest request, Locale locale) {
        // 횟수는 따로 커밋하므로 서비스의 트랜잭션을 시작하기 전에 집계한다
        bodies.countWrite(member);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(member, request, locale));
    }

    @PutMapping(BASE + "/{id}")
    OpenPostMine update(@CurrentMember MemberPrincipal member, @PathVariable long id,
            @Valid @RequestBody OpenPostRequest request, Locale locale) {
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

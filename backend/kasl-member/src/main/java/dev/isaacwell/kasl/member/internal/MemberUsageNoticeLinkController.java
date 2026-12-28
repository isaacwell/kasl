package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTokenRequest;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices.MemberUsageNoticeLinkChoice;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices.MemberUsageNoticeLinkState;
import jakarta.validation.Valid;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 통지 메일의 "이 통지를 받지 않기" 링크. 로그인 없이 부르고, 링크의 토큰은 주소가 아니라 요청 본문으로 받는다. 링크를 열기만 해서는 아무것도 바뀌지 않는다: 화면은 확인 API로 지금 상태를 보이고,
 * 사람이 버튼을 눌러야 고르는 API를 부른다. 둘 다 CSRF를 검사하고 IP별 횟수 제한이 걸린다(회원 자동 설정의 공개 API 목록). 쓸 수 없는 링크는 까닭과 관계없이 404다.
 */
@RestController
public class MemberUsageNoticeLinkController {

    /** 링크의 상태를 보는 주소. 읽기만 하지만 토큰을 본문에 싣기 위해 POST다. */
    public static final String CHECK_PATH = "/api/member/auth/usage-notice/check";

    /** 링크로 받지 않기(또는 다시 받기)를 고르는 주소. */
    public static final String CHOOSE_PATH = "/api/member/auth/usage-notice/choose";

    private final Supplier<@Nullable MemberUsageNotices> notices;

    /**
     * @param notices
     *            이용·제공 내역 통지. 없는 구성이면 {@code null}을 준다
     */
    public MemberUsageNoticeLinkController(Supplier<@Nullable MemberUsageNotices> notices) {
        this.notices = notices;
    }

    private MemberUsageNotices notices() {
        MemberUsageNotices found = notices.get();
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    /** 이 링크의 받는 사람이 지금 통지를 거부했는지. 쓸 수 없는 링크 404, 사이트가 대상이 아니면 409. */
    @PostMapping(CHECK_PATH)
    ResponseEntity<MemberUsageNoticeLinkState> check(@Valid @RequestBody MemberTokenRequest body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notices().linkState(body.token()));
    }

    /** 받지 않기(또는 다시 받기)를 고른다. 같은 선택을 다시 해도 결과가 같다. */
    @PostMapping(CHOOSE_PATH)
    ResponseEntity<MemberUsageNoticeLinkState> choose(@Valid @RequestBody MemberUsageNoticeLinkChoice body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notices().chooseByLink(body.token(), body.refuse()));
    }
}

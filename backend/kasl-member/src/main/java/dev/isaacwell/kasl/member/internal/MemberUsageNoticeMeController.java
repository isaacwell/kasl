package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices.MemberUsageNoticeChoice;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices.MemberUsageNoticeState;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 정보의 "개인정보 이용·제공 내역 통지" (시행령 제15조의3 ② 1호): 사이트가 통지 대상이면 회원이 통지를 받지 않겠다고 밝히거나 다시 받겠다고 할 수 있다. 회원 세션이 없으면 401이다. 이행
 * 점검이 없는 구성이면 404다.
 */
@RestController
public class MemberUsageNoticeMeController {

    /** 주소. */
    public static final String PATH = MemberMeController.ME_PATH + "/usage-notice";

    private final Supplier<@Nullable MemberUsageNotices> notices;

    /**
     * @param notices
     *            이용·제공 내역 통지. 없는 구성이면 {@code null}을 준다
     */
    public MemberUsageNoticeMeController(Supplier<@Nullable MemberUsageNotices> notices) {
        this.notices = notices;
    }

    private MemberUsageNotices notices() {
        MemberUsageNotices found = notices.get();
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    /** 사이트가 통지 대상인지와 이 회원이 거부했는지. */
    @GetMapping(PATH)
    ResponseEntity<MemberUsageNoticeState> get(@CurrentMember MemberPrincipal member) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notices().state(member));
    }

    /** 통지를 받지 않겠다고(또는 다시 받겠다고) 밝힌다. 사이트가 통지 대상이 아니면 409. */
    @PutMapping(PATH)
    ResponseEntity<MemberUsageNoticeState> choose(@CurrentMember MemberPrincipal member,
            @RequestBody MemberUsageNoticeChoice body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notices().choose(member, body.refuse()));
    }
}

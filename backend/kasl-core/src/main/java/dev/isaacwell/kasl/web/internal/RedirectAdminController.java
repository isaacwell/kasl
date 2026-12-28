package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.web.RedirectRequest;
import dev.isaacwell.kasl.web.RedirectRule;
import dev.isaacwell.kasl.web.Redirects;
import jakarta.validation.Valid;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 옛 주소 리다이렉트의 관리자 API: 목록, 추가, 삭제. 설정 분류의 메뉴 {@code redirect}의 권한을 본다. 규칙을 고치는 API는 없다: 지우고 다시 넣는다.
 */
@RestController
public class RedirectAdminController {

    /** 규칙 목록의 주소. */
    public static final String BASE = "/api/admin/redirects";

    private final Redirects redirects;

    /**
     * @param redirects
     *            리다이렉트 서비스
     */
    public RedirectAdminController(Redirects redirects) {
        this.redirects = redirects;
    }

    /** 규칙 목록(최근에 넣은 것부터). {@code q}는 옛 경로·새 경로·메모에서 찾는다. */
    @GetMapping(BASE)
    @RequiresPermission(menu = Redirects.MENU, action = PermissionAction.VIEW)
    PageResponse<RedirectRuleView> list(
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        PageResponse<RedirectRule> rules = redirects.list(q, page);
        return new PageResponse<>(rules.items()
                .stream()
                .map(this::view)
                .toList(), rules.page(), rules.size(), rules.totalItems(), rules.totalPages());
    }

    /** 규칙 추가. 새 경로가 다른 규칙의 옛 경로면 그 규칙의 끝으로 바뀌어 저장된다(그 옛 경로가 지금 쓰는 주소면 그대로다). */
    @PostMapping(BASE)
    @RequiresPermission(menu = Redirects.MENU, action = PermissionAction.CREATE)
    ResponseEntity<RedirectRuleView> add(@Valid @RequestBody RedirectRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(view(redirects.add(body)));
    }

    /** 규칙 삭제. */
    @DeleteMapping(BASE + "/{id}")
    @RequiresPermission(menu = Redirects.MENU, action = PermissionAction.DELETE)
    ResponseEntity<Void> remove(@PathVariable long id) {
        redirects.remove(id);
        return ResponseEntity.noContent()
                .build();
    }

    private RedirectRuleView view(RedirectRule rule) {
        return new RedirectRuleView(rule.id(), rule.oldPath(), rule.newPath(), rule.prefix(), rule.source(),
                rule.note(), rule.createdBy(), rule.createdAt(), redirects.oldPathLive(rule),
                redirects.newPathKnown(rule));
    }

    /**
     * 관리자 화면의 규칙 하나: 저장한 값과, 지금 라우트 표로 본 두 가지.
     *
     * @param id
     *            규칙의 id
     * @param oldPath
     *            옛 경로
     * @param newPath
     *            새 경로
     * @param prefix
     *            접두 규칙인지
     * @param source
     *            누가 넣었는지
     * @param note
     *            메모. 없으면 {@code null}
     * @param createdBy
     *            넣은 관리자 계정의 id. 서버 명령이나 예약 작업이 넣었으면 {@code null}
     * @param createdAt
     *            넣은 시각
     * @param oldPathLive
     *            옛 경로가 지금 쓰는 고정 주소인지({@link Redirects#oldPathLive})
     * @param newPathKnown
     *            새 경로가 사이트에 있을 수 있는 주소인지({@link Redirects#newPathKnown})
     */
    public record RedirectRuleView(long id, String oldPath, String newPath, boolean prefix, String source,
            @Nullable String note, @Nullable Long createdBy, Instant createdAt, boolean oldPathLive,
            boolean newPathKnown) {
    }
}

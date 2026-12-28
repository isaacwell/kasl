package dev.isaacwell.kasl.trash.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import dev.isaacwell.kasl.trash.TrashOperations;
import dev.isaacwell.kasl.trash.TrashedItem;
import dev.isaacwell.kasl.trash.TrashedType;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 휴지통의 관리자 API. 모든 기능의 휴지통을 한 화면에서 다룬다.
 *
 * <p>
 * 목록과 복구는 특정 메뉴의 API가 아니라서 선언은 {@code @AuthenticatedOnly}이고, 글마다 <b>그 글의 메뉴의 삭제 권한</b>을 본다: 목록에는 권한이 있는 종류만 나오고, 권한 없는
 * 종류의 복구는 403이다. 영구 삭제는 되돌릴 수 없어 최고관리자만 한다.
 */
@RestController
public class TrashController {

    /** 휴지통 목록의 주소. */
    public static final String BASE = "/api/admin/trash";

    /** 종류 목록의 주소. */
    public static final String TYPES = BASE + "/types";

    /** 휴지통 글 하나의 주소(영구 삭제). */
    public static final String ITEM = BASE + "/{type}/{id}";

    /** 복구의 주소. */
    public static final String RESTORE = ITEM + "/restore";

    private final TrashOperations trash;

    public TrashController(TrashOperations trash) {
        this.trash = trash;
    }

    /**
     * 휴지통 목록. 이 관리자가 삭제 권한을 가진 종류의 글만, 최근에 옮긴 것부터.
     */
    @GetMapping(BASE)
    @AuthenticatedOnly
    PageResponse<TrashedItem> list(@CurrentAdmin AdminPrincipal admin,
            @RequestParam(name = "type", required = false) @Nullable String type,
            @RequestParam(name = KaslLocales.LOCALE_PARAMETER, required = false) @Nullable String locale,
            PageRequestParams page) {
        List<TrashedItem> all = trash.list(admin, type, KaslLocales.filterTag(locale));
        int from = (int) Math.min(all.size(), page.offset());
        int to = Math.min(all.size(), from + page.size());
        return PageResponse.of(trash.withPurgeChecks(all.subList(from, to)), page, all.size());
    }

    /**
     * 휴지통 화면의 종류 필터: 이 관리자가 삭제 권한을 가진 종류와 종류별 글 수.
     */
    @GetMapping(TYPES)
    @AuthenticatedOnly
    List<TrashedType> types(@CurrentAdmin AdminPrincipal admin) {
        return trash.types(admin);
    }

    /**
     * 복구의 요청 본문. 없어도 된다.
     *
     * @param slug
     *            함께 바꿀 새 slug. 같은 slug의 글이 그사이 생겨 409 {@code slug-conflict}로 거부된 복구를 다시 할 때 보낸다
     */
    record TrashRestoreRequest(@Nullable String slug) {
    }

    /**
     * 복구. 글은 돌아오지만 다시 공개되지는 않는다.
     */
    @PostMapping(RESTORE)
    @AuthenticatedOnly
    ResponseEntity<Void> restore(@CurrentAdmin AdminPrincipal admin, @PathVariable String type,
            @PathVariable long id, @RequestBody(required = false) @Nullable TrashRestoreRequest request) {
        ContentType<?> contentType = trash.requireType(type);
        if (!admin.has(contentType.menu(), PermissionAction.DELETE)) {
            throw new ForbiddenException();
        }
        trash.restore(type, id, request == null ? null : request.slug());
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 영구 삭제의 요청 본문. 없어도 된다.
     *
     * @param reason
     *            까닭. 근거가 "기타"인 자동 삭제 보류가 걸린 글을 지울 때 꼭 보낸다(감사 로그에 남는다)
     */
    record TrashPurgeRequest(@Nullable String reason) {
    }

    /**
     * 영구 삭제. 최고관리자 전용. 지웠으면 204다. 그 글이나 그 글의 댓글에 처리 중인 신고가 있어 내용을 남겨 뒀으면 202다: 신고 처리가 끝나면 영구 삭제된다. 근거가 영장·법원 명령, 법령상 보존
     * 의무인 자동 삭제 보류가 걸린 글은 409이고, 근거가 "기타"인 보류만 걸린 글은 까닭이 없으면 400이다.
     */
    @DeleteMapping(ITEM)
    @SuperAdminOnly
    ResponseEntity<Void> purge(@PathVariable String type, @PathVariable long id,
            @RequestBody(required = false) @Nullable TrashPurgeRequest request) {
        if (trash.purge(type, id, request == null ? null : request.reason()) == TrashOperations.PurgeOutcome.HELD) {
            return ResponseEntity.accepted()
                    .build();
        }
        return ResponseEntity.noContent()
                .build();
    }
}

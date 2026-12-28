package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.board.BoardDtos.BoardChoice;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostAdminDetail;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostAdminItem;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostDetail;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostRequest;
import dev.isaacwell.kasl.board.BoardFeature;
import dev.isaacwell.kasl.board.BoardService;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.PublishStatusRequest;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import java.util.List;
import org.jspecify.annotations.Nullable;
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
 * 게시글의 관리자 API. 게시물형 기능의 표준 모양이다({@code docs/recipes/post.md}). 메뉴는 "게시판"({@code board}) 하나이고 모든 게시판의 글에 함께 적용된다.
 */
@RestController
public class BoardPostAdminController {

    /** 관리자 API의 주소. */
    public static final String BASE = "/api/admin/board-posts";

    private static final String MENU = BoardFeature.MENU;

    private final BoardPostService service;

    private final BoardService boards;

    public BoardPostAdminController(BoardPostService service, BoardService boards) {
        this.service = service;
        this.boards = boards;
    }

    /**
     * 글을 쓰는 화면이 고를 게시판과 분류(순서대로). 게시판 설정 메뉴의 목록({@code /api/admin/boards})은 {@code board-settings} 권한이 있어야 해서, 글 권한만 가진
     * 사람이 글을 쓸 수 있게 글 메뉴의 조회 권한으로 따로 내준다. 사이트 설정에서 빠졌지만 글이 남은 게시판도 있다(글을 옮길 수 있게).
     */
    @GetMapping(BASE + "/boards")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    List<BoardChoice> boards() {
        // 관리자 화면의 언어: 기본 언어의 이름이 아니라도 같은 규칙으로 고른다
        return boards.findChoices(KaslLocales.ADMIN_LOCALE);
    }

    @GetMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    PageResponse<BoardPostAdminItem> list(@RequestParam(name = "boardId", required = false) @Nullable Long boardId,
            @RequestParam(name = KaslLocales.LOCALE_PARAMETER, required = false) @Nullable String locale,
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        return service.find(boardId, locale, q, page);
    }

    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    BoardPostAdminDetail get(@PathVariable long id) {
        return service.get(id);
    }

    /** 미리보기: 공개 상세와 같은 모양. 공개 주소에는 미리보기 경로가 없다. */
    @GetMapping(BASE + "/{id}/preview")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    BoardPostDetail preview(@PathVariable long id) {
        return service.preview(id);
    }

    @PostMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.CREATE)
    ResponseEntity<BoardPostAdminDetail> create(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody BoardPostRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(admin, request));
    }

    @PutMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    BoardPostAdminDetail update(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody BoardPostRequest request) {
        return service.update(admin, id, request);
    }

    /** 공개 상태 변경: 공개, 예약(시각 필요), 숨김, 임시. */
    @PostMapping(BASE + "/{id}/status")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    BoardPostAdminDetail changeStatus(@PathVariable long id, @Valid @RequestBody PublishStatusRequest request) {
        return service.changeStatus(id, request);
    }

    /** 삭제: 휴지통으로 옮긴다. */
    @DeleteMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.DELETE)
    ResponseEntity<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ResponseEntity.noContent()
                .build();
    }
}

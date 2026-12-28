package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.board.BoardDtos.BoardAdminView;
import dev.isaacwell.kasl.board.BoardDtos.BoardRequest;
import dev.isaacwell.kasl.board.BoardFeature;
import dev.isaacwell.kasl.board.BoardService;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 게시판의 설명과 분류의 관리자 API. 메뉴는 "게시판 설정"({@code board-settings})이다: 글을 쓰는 권한({@code board})만으로는 고칠 수 없다.
 *
 * <p>
 * 게시판의 추가·삭제와 주소·이름·순서는 API가 없다: 공개 메뉴와 함께 개발자가 사이트 설정에 정한다({@code kasl.board.boards}).
 */
@RestController
public class BoardAdminController {

    /** 관리자 API의 주소. */
    public static final String BASE = "/api/admin/boards";

    private static final String MENU = BoardFeature.SETTINGS_MENU;

    private final BoardService service;

    public BoardAdminController(BoardService service) {
        this.service = service;
    }

    /** 게시판 전부(사이트 설정의 순서대로, 분류와 글 수 포함)와, 설정에서 빠졌지만 글이 남은 게시판. 개수가 적어 쪽으로 나누지 않는다. */
    @GetMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    List<BoardAdminView> list() {
        return service.findAll();
    }

    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    BoardAdminView get(@PathVariable long id) {
        return service.get(id);
    }

    @PutMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    BoardAdminView update(@PathVariable long id, @Valid @RequestBody BoardRequest request) {
        return service.update(id, request);
    }
}

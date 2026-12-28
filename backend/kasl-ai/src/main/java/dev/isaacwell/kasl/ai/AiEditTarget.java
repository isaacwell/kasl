package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.security.PermissionAction;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * AI 작업을 부른 편집 화면이 다루는 글. 작성 보조와 대체 텍스트 제안은 <b>그 글을 편집할 권한이 있는 사람만</b> 부른다: 만들기 화면({@code id} 없음)이면 그 글의 메뉴의
 * {@code CREATE}, 고치기 화면이면 {@code UPDATE}를 서버가 확인한다.
 *
 * @param menu
 *            그 글을 다루는 관리자 메뉴의 키(편집 화면이 저장할 때 쓰는 권한의 메뉴. 예: 게시판 글은 {@code board}, 기능은 보통 콘텐츠 종류와 같은 이름)
 * @param id
 *            고치는 글의 id. 만들기 화면이면 {@code null}
 */
public record AiEditTarget(String menu, @Nullable Long id) {

    private static final Pattern MENU = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    public AiEditTarget {
        if (!MENU.matcher(menu)
                .matches()) {
            throw new IllegalArgumentException("메뉴 키가 맞지 않습니다: " + menu);
        }
        if (id != null && id < 1) {
            throw new IllegalArgumentException("글 id는 1 이상이어야 합니다");
        }
    }

    /** 이 편집에 필요한 동작: 만들기면 {@code CREATE}, 고치기면 {@code UPDATE}. */
    public PermissionAction action() {
        return id == null ? PermissionAction.CREATE : PermissionAction.UPDATE;
    }

    /** 그 관리자가 이 글을 편집할 수 있는지(그 메뉴의 권한). */
    public boolean allows(AdminPrincipal admin) {
        return admin.has(menu, action());
    }

    /** 모양이 맞는 메뉴 키인지. */
    public static boolean validMenu(@Nullable String menu) {
        return menu != null && MENU.matcher(menu)
                .matches();
    }
}

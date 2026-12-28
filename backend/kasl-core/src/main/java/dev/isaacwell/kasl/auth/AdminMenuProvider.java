package dev.isaacwell.kasl.auth;

import java.util.List;

/**
 * 관리자 메뉴를 여러 개 한꺼번에 등록하는 자리. 메뉴의 수가 다른 등록에서 정해지는 영역이 쓴다(공개 폼: 폼마다 메뉴 하나).
 *
 * <p>
 * 보통의 기능은 {@link AdminMenu} 빈 하나를 등록하면 된다. 이 인터페이스의 빈이 내놓은 메뉴도 같은 목록({@link AdminMenus})에 들어간다.
 */
@FunctionalInterface
public interface AdminMenuProvider {

    /**
     * 등록할 메뉴들.
     */
    List<AdminMenu> adminMenus();

    /**
     * 지금은 내놓지 않지만 이 영역의 API가 권한 선언({@code @RequiresPermission})에 쓰는 메뉴 키. 예를 들어 신고를 받는 콘텐츠가 없는 사이트에는 신고 처리 메뉴를 내놓지 않는다.
     * 그 키를 여기서 알려야 시작 검사가 오타나 빠뜨린 메뉴로 보지 않는다. 메뉴가 없는 동안 그 API는 최고관리자만 부른다. 설정 파일로 끈 기능의 메뉴도 여기서 알린다: 역할에 저장된 이 메뉴의 권한은
     * 보이지 않을 뿐 지워지지 않아, 기능을 다시 켜면 그대로 쓴다. 기본은 없다.
     */
    default List<String> withheldMenuKeys() {
        return List.of();
    }
}

package dev.isaacwell.kasl.i18n.internal;

import dev.isaacwell.kasl.audit.NotPersonalData;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 종류 키의 표시 이름. 관리자 화면이 종류 키({@code member-post})를 이름("회원 글")으로 바꾸는 데 쓴다. 메뉴 권한과 무관한 이름 목록이라 로그인한 관리자 누구나 읽는다.
 */
@RestController
public class TypeNamesController {

    /** 주소. */
    public static final String PATH = "/api/admin/type-names";

    private final TypeNames typeNames;

    /**
     * @param typeNames
     *            종류 이름
     */
    public TypeNamesController(TypeNames typeNames) {
        this.typeNames = typeNames;
    }

    /**
     * 등록된 종류 전부와 그 이름(등록한 순서).
     */
    @GetMapping(PATH)
    @AuthenticatedOnly
    @NotPersonalData("기능과 메뉴가 등록한 종류의 이름뿐이다")
    Map<String, String> names() {
        return typeNames.registered();
    }
}

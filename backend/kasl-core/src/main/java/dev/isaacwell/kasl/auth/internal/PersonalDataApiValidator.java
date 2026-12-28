package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.PersonalDataApis;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * "개인정보 처리" 메뉴의 조회·내려받기 API가 정보주체 참조를 내놓는 응답을 쓰는지 시작할 때 확인한다. 어긋나면 앱이 시작하지 않는다.
 *
 * <p>
 * 응답에서 정보주체를 읽을 수 없으면 열람 기록을 남길 수 없다. 실행 중에 500으로 드러나기 전에, 새 API를 만든 사람이 시작(과 테스트)에서 바로 알게 한다.
 */
public final class PersonalDataApiValidator implements SmartInitializingSingleton {

    private final ObjectProvider<RequestMappingHandlerMapping> handlerMappings;

    private final AdminMenus menus;

    /**
     * @param handlerMappings
     *            앱의 핸들러 목록
     * @param menus
     *            등록된 메뉴
     */
    public PersonalDataApiValidator(ObjectProvider<RequestMappingHandlerMapping> handlerMappings, AdminMenus menus) {
        this.handlerMappings = handlerMappings;
        this.menus = menus;
    }

    @Override
    public void afterSingletonsInstantiated() {
        List<String> violations = handlerMappings.stream()
                .flatMap(mapping -> PersonalDataApis.findViolations(mapping, menus)
                        .stream())
                .toList();
        if (!violations.isEmpty()) {
            throw new IllegalStateException("개인정보 처리 메뉴의 API가 열람 기록 규칙을 어겼습니다:\n  " + String.join("\n  ", violations));
        }
    }
}

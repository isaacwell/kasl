package dev.isaacwell.kasl.i18n;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Map;

/**
 * 종류 키의 표시 이름을 아는 곳 하나. 콘텐츠 종류, 관리자 메뉴, 자동 삭제 보류의 종류, 신고 대상처럼 기능·모듈이 이미 이름을 가진 목록을 {@link TypeNames}에 알린다.
 *
 * <p>
 * {@link TypeNames}가 처음 쓰일 때 한 번 부른다. 빈을 만들 때 부르지 않으므로 다른 빈을 늦게 꺼내도 된다.
 */
@FunctionalInterface
@ModuleApi
public interface TypeNameSource {

    /**
     * 종류 키와 그 표시 이름의 메시지 키. 등록한 순서대로 보며, 같은 종류를 앞 출처가 이미 알면 뒤의 것은 쓰지 않는다.
     */
    Map<String, String> typeNameKeys();
}

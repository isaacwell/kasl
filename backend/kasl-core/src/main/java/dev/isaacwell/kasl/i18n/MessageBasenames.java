package dev.isaacwell.kasl.i18n;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;

/**
 * 선택 모듈이 자기 문구 사전을 등록하는 인터페이스.
 *
 * <p>
 * 빈으로 등록하면 코어의 {@code MessageSource}가 코어 사전({@code messages/kasl/} 아래 영역별 파일)과 함께 읽는다. 찾는 순서는 사이트
 * 사전({@code kasl.i18n.message-basenames}, 기본 {@code messages/site}) → 사이트 기능 사전({@code messages/site/}) → 모듈 사전 → 코어
 * 사전이다. 사이트는 같은 키를 자기 사전에 적어 코어 문구를 바꿀 수 있다.
 */
@FunctionalInterface
@ModuleApi
public interface MessageBasenames {

    /**
     * 클래스패스의 사전 기본 이름(예: {@code messages/kasl-board}). 언어별 파일은 {@code _en} 같은 접미어를 붙인다.
     */
    List<String> basenames();
}

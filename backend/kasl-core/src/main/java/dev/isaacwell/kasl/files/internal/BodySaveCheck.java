package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.Owner;

/**
 * {@link HtmlBodies#save}가 정화한 본문을 저장하기 전에 부르는 검사. 다른 영역이 빈으로 등록한다(개인정보 노출 경고 등). 기능 코드는 쓰지 않는다.
 */
@FunctionalInterface
public interface BodySaveCheck {

    /**
     * 본문을 검사한다. 저장을 거부하려면 오류 응답이 되는 예외를 던진다.
     *
     * @param owner
     *            글
     * @param field
     *            요청에서 이 본문의 필드 이름
     * @param html
     *            정화한 저장본 HTML
     */
    void check(Owner owner, String field, String html);
}

package dev.isaacwell.kasl.audit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * "개인정보 처리" 메뉴의 조회 API이지만 응답에 정보주체의 정보가 없음을 알린다(건수, 설정 값, 선택지 목록 등). 코어가 열람 기록을 남기지 않는다.
 *
 * <p>
 * 개인정보 처리 메뉴의 조회 API는 응답이 {@link PersonalDataView}가 아니면 앱이 시작하지 않는다. 정말로 개인정보가 없는 응답에만 이유를 적고 붙인다.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface NotPersonalData {

    /**
     * 응답에 개인정보가 없는 이유(코드를 읽는 사람을 위한 글).
     */
    String value();
}

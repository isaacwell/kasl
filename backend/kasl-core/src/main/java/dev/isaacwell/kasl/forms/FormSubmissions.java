package dev.isaacwell.kasl.forms;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.forms.FormViews.PublicFormView;
import java.util.Locale;

/**
 * 공개 폼의 정의를 화면에 내주는 곳 ({@code docs/recipes/public-screen.md} "공개 폼"). 사이트는 {@link PublicForm} 빈으로 폼을 정의하고, 폼이 있는 화면의 첫
 * HTML에 초기 데이터를 실을 때 이것을 쓴다. 제출 접수, 동의 검사, 관리자의 열람·답변·파기는 코어의 API와 화면이 한다.
 */
public interface FormSubmissions {

    /**
     * 방문자 화면이 폼을 그리는 데 쓰는 정의(문구는 그 언어로 푼 글). 공개 API({@link PublicForm#publicApiPath})의 응답과 같다.
     *
     * @throws NotFoundException
     *             등록하지 않은 폼
     */
    PublicFormView describe(String key, Locale locale);
}

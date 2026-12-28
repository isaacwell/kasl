/**
 * 본문 HTML 정화({@code HtmlSanitizer}), 글자 색 대비 계산({@code ColorContrast}), 동영상 출처({@code VideoProviders}).
 *
 * <p>
 * 서버는 에디터가 보낸 본문을 믿지 않고 저장 전에 반드시 정화한다. 저장본을 화면용으로 바꾸는 출력 함수는 파일을 알아야 하므로 {@code files} 영역({@code HtmlBodies})에 있다.
 */
@NullMarked
package dev.isaacwell.kasl.html;

import org.jspecify.annotations.NullMarked;

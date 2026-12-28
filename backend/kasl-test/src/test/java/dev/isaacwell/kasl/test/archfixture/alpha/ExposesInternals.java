package dev.isaacwell.kasl.test.archfixture.alpha;

import dev.isaacwell.kasl.html.internal.HtmlText;
import java.util.Map;

/**
 * 규칙을 어긴 견본: 공개 record의 구성 요소가 제네릭 인자로 내부 타입을 드러낸다. 패키지 공개 메서드와 생성자는 규칙에 걸리지 않는다.
 *
 * @param texts
 *            내부 타입이 든 값
 */
public record ExposesInternals(Map<String, HtmlText> texts) {

    HtmlText packageOnly() {
        return new HtmlText("x");
    }
}

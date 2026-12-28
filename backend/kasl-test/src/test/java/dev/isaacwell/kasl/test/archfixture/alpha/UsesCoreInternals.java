package dev.isaacwell.kasl.test.archfixture.alpha;

import dev.isaacwell.kasl.html.internal.HtmlText;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import dev.isaacwell.kasl.test.archfixture.beta.UnrestrictedTrashable;

/**
 * 규칙을 어긴 견본: 코어의 내부 패키지를 쓰고, 다른 기능의 패키지를 참조하고, 최고관리자 전용 선언을 쓴다.
 */
public class UsesCoreInternals {

    public HtmlText text() {
        return new HtmlText("x");
    }

    public Class<?> otherFeature() {
        return UnrestrictedTrashable.class;
    }

    @SuperAdminOnly
    public void superOnly() {
    }
}

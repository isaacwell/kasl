package dev.isaacwell.kasl.test.archfixture.alpha;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;

/**
 * 규칙을 어긴 견본: 코어의 설정 속성을 주입받아 쓴다.
 */
public class InjectsKaslProperties {

    private final KaslProperties properties;

    public InjectsKaslProperties(KaslProperties properties) {
        this.properties = properties;
    }

    public String siteCode() {
        return properties.site()
                .requiredCode();
    }
}

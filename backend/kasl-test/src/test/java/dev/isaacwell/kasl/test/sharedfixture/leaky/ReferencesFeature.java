package dev.isaacwell.kasl.test.sharedfixture.leaky;

import dev.isaacwell.kasl.test.sharedfixture.notice.Notice;

/** 공용 패키지로 정해도 허용하지 않는 참조. */
public final class ReferencesFeature {

    /** 기능의 글. */
    public String text() {
        return new Notice().text();
    }
}

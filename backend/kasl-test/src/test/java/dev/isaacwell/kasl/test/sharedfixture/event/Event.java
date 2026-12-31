package dev.isaacwell.kasl.test.sharedfixture.event;

import dev.isaacwell.kasl.test.sharedfixture.SiteDates;

/** 최상위 패키지에 직접 둔 클래스만 참조하는 기능. */
public final class Event {

    /** 표시할 글. */
    public String text() {
        return String.valueOf(SiteDates.today());
    }
}

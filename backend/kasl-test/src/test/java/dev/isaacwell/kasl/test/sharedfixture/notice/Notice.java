package dev.isaacwell.kasl.test.sharedfixture.notice;

import dev.isaacwell.kasl.test.sharedfixture.shared.PhoneNumbers;

/** 공용 패키지를 참조하는 기능. */
public final class Notice {

    /** 표시할 글. */
    public String text() {
        return PhoneNumbers.display();
    }
}

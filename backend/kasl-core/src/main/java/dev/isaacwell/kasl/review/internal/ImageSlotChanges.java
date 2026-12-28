package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.review.ReviewViews.ImageSlotChange;
import java.util.List;

/**
 * 정의가 바뀌어 사본을 다시 만들어야 하는 이미지 슬롯을 내놓는 자리. 파일 영역의 내부 상태를 점검 영역이 직접 보지 않게, 자동 구성이 이 인터페이스로 잇는다.
 */
@FunctionalInterface
public interface ImageSlotChanges {

    /**
     * 지금 알릴 슬롯들(이름 순). 없으면 빈 목록.
     */
    List<ImageSlotChange> current();
}

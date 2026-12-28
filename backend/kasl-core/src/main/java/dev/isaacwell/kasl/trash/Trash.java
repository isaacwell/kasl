package dev.isaacwell.kasl.trash;

import dev.isaacwell.kasl.publishing.ContentType;
import java.time.Duration;

/**
 * 휴지통. 기능의 삭제 API가 글을 휴지통으로 옮길 때 주입받아 쓴다. 복구와 영구 삭제는 코어의 휴지통 화면이, 보관 기간이 지난 글의 영구 삭제는 예약 작업이 한다.
 */
public interface Trash {

    /**
     * 휴지통의 보관 기간. 글을 휴지통에 넣은 때부터 센다. 그 뒤에 백업에서 복원했으면 복원한 때부터 다시 센다.
     */
    Duration retention();

    /**
     * 글을 휴지통으로 옮긴다. 이 호출 뒤로 그 글은 기능의 조회에 나오지 않는다. 공개·예약 중인 글은 먼저 내리고(공개 → 숨김, 예약 → 임시) 파일은 비공개로 바꾼다. 복구해도 다시 공개되지는 않는다.
     * 이미 휴지통에 있는 글이면 아무것도 하지 않는다.
     *
     * @param entity
     *            저장된 글. {@link ContentType}으로 등록한 엔티티여야 한다
     */
    void moveToTrash(Trashable entity);
}

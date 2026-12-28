package dev.isaacwell.kasl.replay;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 기록을 모두 다시 적용한 뒤에 할 마무리 작업 ({@code docs/manual/operator/06-backup-restore.md} "다시 적용 순서").
 *
 * <p>
 * 공개 상태 재계산, 전체 캐시 퍼지와 회원의 보호자 동의 기한 다시 잡기가 이 자리에 빈으로 등록된다. {@code replay} 명령이 미리 보기가 아닐 때 등록 순서({@code @Order})대로 부른다.
 * 여러 번 실행해도 안전해야 한다.
 */
@ModuleApi
public interface ReplayFinisher {

    /**
     * 보고에 보일 이름(예: {@code publishing-recalculate}, {@code cache-purge}).
     */
    String name();

    /**
     * 마무리 작업을 실행한다. 실패하면 예외를 던진다.
     */
    void finish(ReplayReport report);
}

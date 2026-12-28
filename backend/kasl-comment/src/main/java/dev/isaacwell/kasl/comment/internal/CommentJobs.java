package dev.isaacwell.kasl.comment.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 댓글 모듈의 예약 작업. ShedLock은 값을 돌려주는 메소드를 잠그지 못하므로 예약 진입점은 돌려주는 값이 없다. 테스트에서는 스케줄러가 꺼져 있어 {@link CommentLifecycle}의 메소드를
 * 직접 부른다.
 */
public class CommentJobs {

    private final CommentLifecycle lifecycle;

    /**
     * @param lifecycle
     *            정리
     */
    public CommentJobs(CommentLifecycle lifecycle) {
        this.lifecycle = lifecycle;
    }

    /** 매시 45분: 기한이 지난 작성자 IP 해시·방문자 막기·삭제 확인 링크와, 보류가 끝난 잠가 둔 댓글의 내용. */
    @Scheduled(cron = "0 45 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.comment.purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void runPurge() {
        lifecycle.purgeHourly();
    }

    /** 매일 04:20: 답글이 모두 빠진 자리 행과 글이 지워진 빈 묶음의 정리, 공개 댓글 수 다시 세기. */
    @Scheduled(cron = "0 20 4 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.comment.cleanup", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void runCleanup() {
        lifecycle.cleanupDaily();
    }
}

package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.FileQuarantine;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.StoredFileOperations;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 파일 영역의 예약 작업: 삭제·퍼지 재시도, 공유 이미지 사본 재시도, 임시 파일 정리, 업로드 임시 폴더 정리, 전체 검사 결과 확인, 일관성 점검, 업로드 차단 알림, 삭제·퍼지 실패 알림.
 */
public class FileScheduledJobs {

    /** 업로드 임시 폴더({@code .tmp/})에서 지우는 파일의 나이. 배포 전환 중 다른 앱이 올리는 중인 파일을 건드리지 않게 넉넉히 둔다. */
    static final Duration STALE_UPLOAD_AGE = Duration.ofDays(1);

    private static final Logger log = LoggerFactory.getLogger(FileScheduledJobs.class);

    private final FilePurgeJobs purgeJobs;

    private final StoredFileOperations files;

    private final FileQuarantine quarantine;

    private final FileConsistency consistency;

    private final OgImageJobs ogJobs;

    private final FileStore store;

    private final UploadBlockAlerts blockAlerts;

    private final FilePurgeAlerts purgeAlerts;

    private final Clock clock;

    /**
     * @param purgeJobs
     *            삭제·퍼지 대기열
     * @param files
     *            파일 서비스
     * @param quarantine
     *            격리 서비스
     * @param consistency
     *            일관성 점검
     * @param ogJobs
     *            공유 이미지 사본 만들기의 대기열
     * @param store
     *            저장소(업로드 임시 폴더 정리)
     * @param blockAlerts
     *            업로드 차단의 운영 알림
     * @param purgeAlerts
     *            오래 끝내지 못한 삭제·퍼지의 운영 알림
     * @param clock
     *            현재 시각의 출처
     */
    public FileScheduledJobs(FilePurgeJobs purgeJobs, StoredFileOperations files, FileQuarantine quarantine,
            FileConsistency consistency, OgImageJobs ogJobs, FileStore store, UploadBlockAlerts blockAlerts,
            FilePurgeAlerts purgeAlerts, Clock clock) {
        this.purgeAlerts = purgeAlerts;
        this.ogJobs = ogJobs;
        this.store = store;
        this.blockAlerts = blockAlerts;
        this.clock = clock;
        this.purgeJobs = purgeJobs;
        this.files = files;
        this.quarantine = quarantine;
        this.consistency = consistency;
    }

    /**
     * 1분마다: 커밋 직후에 끝내지 못한 디스크 삭제와 캐시 퍼지를 다시 한다.
     */
    @Scheduled(cron = "40 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.files.purge-retry", lockAtMostFor = "PT10M", lockAtLeastFor = "PT20S")
    public void retryPurgeJobs() {
        purgeJobs.runPending();
    }

    /**
     * 10분마다: 한 시간 넘게 끝내지 못한 디스크 삭제와 캐시 퍼지가 있으면 운영 알림 메일로 알린다(남아 있는 동안 하루에 한 번).
     */
    @Scheduled(cron = "10 6/10 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.files.purge-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void alertStuckPurges() {
        purgeAlerts.alert();
    }

    /**
     * 1분마다: 커밋 직후에 만들지 못한 공유 이미지({@code og}) 사본을 다시 만든다.
     */
    @Scheduled(cron = "50 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.files.og-retry", lockAtMostFor = "PT30M", lockAtLeastFor = "PT20S")
    public void retryOgImages() {
        ogJobs.runPending();
    }

    /**
     * 매시 17분: 임시 상태로 24시간이 지난 파일을 지운다.
     */
    @Scheduled(cron = "0 17 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.files.temporary-cleanup", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeExpiredTemporary() {
        files.purgeExpiredTemporary();
    }

    /**
     * 매시 23분: 업로드 임시 폴더({@code .tmp/})에서 하루가 지난 파일을 지운다(올리는 중에 앱이 죽어 남은 것). 시작할 때 통째로 비우지 않는다: 배포 전환 중에는 앱 둘이 같은 폴더를
     * 쓴다.
     */
    @Scheduled(cron = "0 23 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.files.stale-upload-cleanup", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeStaleUploads() {
        try {
            int deleted = store.purgeStaleTempFiles(clock.instant()
                    .minus(STALE_UPLOAD_AGE));
            if (deleted > 0) {
                log.info("업로드 임시 폴더에서 하루 지난 파일 {}개를 지웠습니다", deleted);
            }
        } catch (IOException e) {
            log.warn("업로드 임시 폴더를 정리하지 못했습니다", e);
        }
    }

    /**
     * 5분마다: 서버의 전체 검사 결과를 읽어 탐지된 업로드 파일을 격리한다.
     */
    @Scheduled(cron = "30 2/5 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.files.scan-result", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void applyScanResult() {
        quarantine.applyScanResult();
    }

    /**
     * 5분마다: 쌓인 업로드 차단(검사기 탐지, 서버 백신이 막음)을 받는 사람마다 메일 한 통으로 알린다. 간격은 고정이다(설정 없음). 전체 검사 결과 확인(2분 30초, 7분 30초, …)과 겹치지 않는
     * 때다.
     */
    @Scheduled(cron = "20 */5 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.files.upload-block-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void sendUploadBlockAlerts() {
        blockAlerts.sendPending();
    }

    /**
     * 매일 05:10: 저장소와 DB를 비교한다. 전체 검사(01시), 백업(03시), 자동 재부팅(04시)과 겹치지 않는 시간이다.
     */
    @Scheduled(cron = "0 10 5 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.files.consistency-check", lockAtMostFor = "PT2H", lockAtLeastFor = "PT1M")
    public void checkConsistency() {
        consistency.check();
    }
}

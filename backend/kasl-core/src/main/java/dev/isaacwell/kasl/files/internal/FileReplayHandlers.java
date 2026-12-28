package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.CachePurger;
import dev.isaacwell.kasl.files.FileQuarantine;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayResult;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * 파일 영역의 다시 적용 처리기와 마무리 작업 ({@code docs/manual/operator/06-backup-restore.md} "다시 적용 순서").
 *
 * <p>
 * 복원된 DB와 업로드 폴더는 백업 시점의 것이라, 그 뒤에 지운 파일이 다시 살아 있고 격리한 파일이 다시 열려 있다. 기록대로 다시 지우고 다시 격리한다. 여러 번 실행해도 결과가 같다.
 *
 * <ul>
 * <li>{@code file.delete}: 파일 행과 저장소의 파일을 지운다. 복원된 DB에 그 파일의 연결이 남아 있어도 연결째 지우고 "더 닫힌 쪽으로 처리함"으로 보고한다. 행은 없는데 저장소에 파일이
 * 남아 있으면 그것만 지운다.
 * <li>{@code file.quarantine}: 다시 격리한다.
 * <li>마무리: 모든 파일의 공개 상태를 연결에서 다시 계산하고, 캐시 전체를 지운다.
 * </ul>
 */
public class FileReplayHandlers {

    private final StoredFileOperations files;

    private final FileQuarantine quarantine;

    private final FilePurgeJobs purgeJobs;

    private final FileStore store;

    private final CachePurger purger;

    /**
     * @param files
     *            파일 서비스
     * @param quarantine
     *            격리 서비스
     * @param purgeJobs
     *            삭제·퍼지 대기열
     * @param store
     *            저장소
     * @param purger
     *            캐시 퍼지
     */
    public FileReplayHandlers(StoredFileOperations files, FileQuarantine quarantine, FilePurgeJobs purgeJobs,
            FileStore store,
            CachePurger purger) {
        this.files = files;
        this.quarantine = quarantine;
        this.purgeJobs = purgeJobs;
        this.store = store;
        this.purger = purger;
    }

    /** 파일 삭제를 다시 적용한다. */
    public ReplayHandler fileDelete() {
        return handler(StoredFileOperations.REPLAY_FILE_DELETE, this::delete);
    }

    /** 파일 격리를 다시 적용한다. */
    public ReplayHandler fileQuarantine() {
        return handler(FileQuarantine.REPLAY_FILE_QUARANTINE, this::quarantine);
    }

    /** 마무리: 모든 파일의 공개 상태를 다시 계산한다. 글의 공개 범위를 다시 맞추는 마무리 작업보다 뒤에 돈다. */
    public ReplayFinisher visibilityRecalculation() {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return "file-visibility-recalculate";
            }

            @Override
            public void finish(ReplayReport report) {
                files.recalculateAllVisibility();
            }
        };
    }

    /** 마무리: 캐시 전체를 지운다. 복원으로 비공개가 된 파일과 지워진 파일이 엣지에 남아 있지 않게 한다. */
    public ReplayFinisher cachePurge() {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return "cache-purge";
            }

            @Override
            public void finish(ReplayReport report) {
                purger.purgeAll();
            }
        };
    }

    private ReplayResult delete(ReplayRecord record) {
        String fileId = record.target()
                .id();
        Optional<Integer> links = files.deleteWithLinks(fileId, "replay");
        if (links.isPresent()) {
            return links.get() == 0
                    ? ReplayResult.applied()
                    : ReplayResult.appliedClosed("연결 " + links.get() + "개를 함께 지움");
        }
        List<String> leftover = new ArrayList<>();
        if (record.payload()
                .get("storageKeys") instanceof List<?> keys) {
            for (Object key : keys) {
                if (key instanceof String storageKey && StorageKeys.isValid(storageKey) && store.exists(storageKey)) {
                    leftover.add(storageKey);
                }
            }
        }
        if (leftover.isEmpty()) {
            return ReplayResult.skipped("파일 없음");
        }
        purgeJobs.enqueue(leftover, true, false);
        return ReplayResult.applied();
    }

    private ReplayResult quarantine(ReplayRecord record) {
        Object signature = record.payload()
                .get("signature");
        return quarantine.quarantine(record.target()
                .id(), signature instanceof String name ? name : null)
                .map(file -> ReplayResult.applied())
                .orElseGet(() -> ReplayResult.skipped("없거나 이미 격리된 파일"));
    }

    private static ReplayHandler handler(String kind, Function<ReplayRecord, ReplayResult> body) {
        return new ReplayHandler() {

            @Override
            public String kind() {
                return kind;
            }

            @Override
            public ReplayResult apply(ReplayRecord record) {
                return body.apply(record);
            }
        };
    }
}

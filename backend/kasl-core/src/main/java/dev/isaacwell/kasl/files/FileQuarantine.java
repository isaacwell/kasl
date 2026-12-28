package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.files.internal.FilePurgeJobs;
import dev.isaacwell.kasl.files.internal.FileRepository.FileRow;
import dev.isaacwell.kasl.files.internal.FileRepository;
import dev.isaacwell.kasl.files.internal.StorageKeys;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.status.HostJobState;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.status.internal.HostJobStatus;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * 업로드 때는 통과했지만 나중에 새 서명으로 탐지된 파일의 격리 ({@code docs/environment/roles/malware-scan.md}).
 *
 * <p>
 * 서버의 매일 밤 전체 검사는 결과를 {@code status/malware-scan.json}에 남긴다. 앱은 이 파일을 몇 분마다 읽어, 탐지 경로가 업로드 폴더 아래이면 그 상대 경로(= 저장 경로)로
 * 파일을 찾아 격리한다. 서버는 탐지한 파일을 지우지 않고, 앱도 지우지 않는다(오탐일 수 있다).
 *
 * <ul>
 * <li>격리: 연결과 관계없이 비공개로 고정하고 캐시를 퍼지한다. 서명된 임시 주소로도 받을 수 없다. 감사 로그, 다시 적용 기록, 운영 알림 메일(파일 id, 탐지 이름, 어느 글에 쓰였는지)을 남긴다.
 * <li>이미 격리한 파일은 다시 알리지 않는다(같은 문제는 처음 한 번).
 * <li>격리는 풀지 않는다. 오탐이었으면 백신 엔진이 업데이트된 뒤 관리자가 원래 파일을 다시 올려 교체한다.
 * </ul>
 *
 * <p>
 * 결과 파일의 탐지 목록은 {@code details.detections}에 {@code [{ "path": "uploads/2026/11/…/file.pdf", "signature": "…" }]} 모양으로
 * 온다. 경로는 사이트 폴더({@code /srv/<사이트>/}) 기준이고, 절대 경로로 와도 {@code /uploads/} 뒤를 저장 경로로 읽는다.
 */
@Transactional
@ModuleApi
public class FileQuarantine {

    /** 전체 검사 작업의 이름({@code status/malware-scan.json}). */
    public static final String SCAN_JOB = "malware-scan";

    /** 다시 적용 기록의 종류: 파일 격리. */
    public static final String REPLAY_FILE_QUARANTINE = "file.quarantine";

    private static final String UPLOADS = "uploads/";

    private final FileRepository repository;

    private final FilePurgeJobs purgeJobs;

    private final HostJobStatusReader statusReader;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final OpsAlerts opsAlerts;

    private final Clock clock;

    /**
     * @param repository
     *            파일 테이블
     * @param purgeJobs
     *            삭제·퍼지 대기열
     * @param statusReader
     *            서버 작업 결과 파일
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param opsAlerts
     *            운영 알림 메일
     * @param clock
     *            현재 시각의 출처
     */
    public FileQuarantine(FileRepository repository, FilePurgeJobs purgeJobs, HostJobStatusReader statusReader,
            AuditLog auditLog, ReplayLog replayLog, OpsAlerts opsAlerts, Clock clock) {
        this.repository = repository;
        this.purgeJobs = purgeJobs;
        this.statusReader = statusReader;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.opsAlerts = opsAlerts;
        this.clock = clock;
    }

    /**
     * 전체 검사의 결과 파일을 읽어 탐지된 업로드 파일을 격리한다. 예약 작업이 몇 분마다 부른다.
     *
     * @return 이번에 새로 격리한 파일
     */
    public List<StoredFile> applyScanResult() {
        Optional<HostJobStatus> found = statusReader.read(SCAN_JOB);
        if (found.isEmpty()) {
            return List.of();
        }
        HostJobStatus status = found.get();
        if (status.state() == HostJobState.RUNNING || status.state() == HostJobState.UNREADABLE) {
            return List.of();
        }
        List<StoredFile> quarantined = new ArrayList<>();
        if (!(status.details()
                .get("detections") instanceof List<?> detections)) {
            return quarantined;
        }
        for (Object detection : detections) {
            if (!(detection instanceof Map<?, ?> entry) || !(entry.get("path") instanceof String path)) {
                continue;
            }
            String storageKey = storageKeyOf(path);
            if (storageKey == null) {
                continue;
            }
            String signature = entry.get("signature") instanceof String name ? name : null;
            quarantineByStorageKey(storageKey, signature).ifPresent(quarantined::add);
        }
        return quarantined;
    }

    /**
     * 저장 경로(보관본이나 사본)의 파일을 격리한다.
     *
     * @param storageKey
     *            탐지된 저장 경로
     * @param signature
     *            탐지 이름
     * @return 새로 격리했으면 그 파일. 없는 파일이거나 이미 격리했으면 빈 값
     */
    public Optional<StoredFile> quarantineByStorageKey(String storageKey, @Nullable String signature) {
        Optional<FileRow> found = repository.findByStorageKey(storageKey);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        return quarantine(found.get()
                .file()
                .id(), signature);
    }

    /**
     * 파일을 격리한다.
     *
     * @return 새로 격리했으면 그 파일. 없는 파일이거나 이미 격리했으면 빈 값
     */
    public Optional<StoredFile> quarantine(String fileId, @Nullable String signature) {
        Optional<FileRow> locked = repository.lock(List.of(fileId))
                .stream()
                .findFirst();
        if (locked.isEmpty()) {
            return Optional.empty();
        }
        FileRow row = locked.get();
        StoredFile file = row.file();
        if (file.quarantined()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        repository.quarantine(row.dbId(), now, signature);
        purgeJobs.enqueue(repository.storageKeys(row.dbId()), false, true);
        List<String> usages = repository.linksOf(row.dbId())
                .stream()
                .map(link -> link.owner()
                        .toString())
                .distinct()
                .toList();
        replayLog.record(REPLAY_FILE_QUARANTINE, new ReplayTarget(StoredFileOperations.TARGET_FILE, file.id()),
                signature == null ? Map.of() : Map.of("signature", signature));
        auditLog.record(AuditEntry.builder(FileAuditAction.QUARANTINE)
                .target(StoredFileOperations.TARGET_FILE, file.id(), file.originalName())
                .detail("signature", signature)
                .detail("was_public", file.visibility() == FileVisibility.PUBLIC)
                .detail("used_by", usages)
                .build());
        opsAlerts.send("malware-quarantine", MailTemplate.builder("kasl.mail.ops.malware-quarantine.subject")
                .paragraph("kasl.mail.ops.malware-quarantine.body")
                .fact("kasl.mail.ops.common.at", KstTime.format(now, Locale.KOREAN))
                .fact("kasl.mail.ops.common.signature", signature == null ? "-" : signature)
                .fact("kasl.mail.ops.common.file-id", file.id())
                .fact("kasl.mail.ops.common.used-by", usages.isEmpty()
                        ? "-"
                        : usages.stream()
                                .collect(Collectors.joining(", ")))
                .paragraph("kasl.mail.ops.common.no-content")
                .build());
        return repository.findByPublicId(fileId)
                .map(FileRow::file);
    }

    /**
     * 검사 결과의 경로에서 저장 경로를 읽는다. 업로드 폴더 아래가 아니거나 모양이 틀리면 {@code null}.
     */
    static @Nullable String storageKeyOf(String path) {
        String key;
        if (path.startsWith(UPLOADS)) {
            key = path.substring(UPLOADS.length());
        } else {
            int index = path.indexOf("/" + UPLOADS);
            if (index < 0) {
                return null;
            }
            key = path.substring(index + 1 + UPLOADS.length());
        }
        return StorageKeys.isValid(key) ? key : null;
    }
}

package dev.isaacwell.kasl.exposure.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.exposure.ExposureAuthorNotifier;
import dev.isaacwell.kasl.exposure.ExposureDeletion;
import dev.isaacwell.kasl.exposure.ExposureDetector;
import dev.isaacwell.kasl.exposure.ExposureFeature;
import dev.isaacwell.kasl.exposure.ExposureFinding;
import dev.isaacwell.kasl.exposure.ExposureGrade;
import dev.isaacwell.kasl.exposure.ExposureKind;
import dev.isaacwell.kasl.exposure.ExposureSource;
import dev.isaacwell.kasl.exposure.ExposureWarningException;
import dev.isaacwell.kasl.exposure.Exposures;
import dev.isaacwell.kasl.exposure.internal.ExposureRepository.ContentRow;
import dev.isaacwell.kasl.exposure.internal.ExposureRepository.Cursor;
import dev.isaacwell.kasl.exposure.internal.ExposureRepository.HiddenSince;
import dev.isaacwell.kasl.exposure.internal.ExposureRepository.Row;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import dev.isaacwell.kasl.publishing.ContentPurgedEvent;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.PublishStatusChangedEvent;
import dev.isaacwell.kasl.publishing.Publishable;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.retention.RetentionHolds;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.security.KeyedHasher;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.trash.Trashable;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 개인정보 노출 예방의 한 곳 (개인정보 보호법 제34조의2 ①). 다른 모듈과 사이트에는 {@link Exposures}만 공개하고, 관리자 화면과 예약 작업은 이 타입을 주입받는다.
 *
 * <ul>
 * <li><b>저장 전 경고</b>({@link #checkWrite}): 관리자 본문 저장({@code HtmlBodies.save})이 부른다. 자기 표에 글을 쓰는 모듈·기능도 저장 트랜잭션에서 부른다.
 * 찾으면 아직 확인하지 않은 요청은 422 {@code exposure-warning}으로 돌려보내고, 확인한 요청(헤더 {@value ExposureFeature#CONFIRM_HEADER})은 감사 로그
 * {@code exposure.write-confirm}에 남기고 그 글을 "개인정보 노출 점검" 목록에 올린다. 막지 않는다.
 * <li><b>밤마다의 점검</b>({@link #scan}): 등록된 콘텐츠 종류의 공개 글(휴지통 제외)과 {@link ExposureSource}가 내주는 글을 모두 다시 본다. 첨부 파일은 보지 않는다.
 * <li><b>목록과 처리</b>: [가리기]·[되돌리기]·[문제없음], 허용 값.
 * <li><b>숨긴 글의 처리 기한</b>: 처음 숨긴 때부터 {@link #HIDE_MAX_DAYS}일 안에 관리자가 글마다 삭제, 고친 뒤 공개, 숨김 해제 가운데 하나를 정한다. 근거는 정보통신망법
 * 제44조의3 ②, 제44조의2 ④이고 사이트가 바꿀 수 없다.
 * <ul>
 * <li>작성자가 고치거나 관리자가 숨김을 유지해도 기한은 늘지 않는다. 해제했다가 다시 숨기면 새로 센다.
 * <li>다가온 기한과 지난 기한을 알린다. 지나면 감사 로그에 한 번 남긴다({@link #recordOverdue}).
 * <li>지나도 저절로 지우거나 공개하지 않는다. 자동으로는 개인정보인지 판단할 수 없다.
 * <li>휴지통에 있는 대상은 뺀다.
 * </ul>
 * <li><b>작성자의 고침</b>: 가린 글·댓글은 작성자 본인에게만 이유({@link #hiddenNotice})와 함께 보인다. 작성자가 고쳐 저장하면({@link #checkAuthorEdit},
 * {@link #recordAuthorEdit}) 바로 다시 검사하고 상태를 {@code AUTHOR_EDITED}(작성자가 고침, 다시 확인 필요)로 둔다. 가린 채로 남고, 관리자가 확인한 뒤 [숨김
 * 해제]하거나 [가린 채로 두기]를 한다. 고치기 전 원문은 남기지 않는다.
 * </ul>
 * 찾은 값은 어디에도 저장하지 않는다. 목록의 제목은 검사기가 후보로 보는 자리를 모두 가려 둔다. 허용 값은 비교할 때만 풀 수 있게 잠가 두고, 화면과 감사 로그에는 가린 형태만 낸다.
 */
public class ExposureService implements Exposures {

    private static final Logger log = LoggerFactory.getLogger(ExposureService.class);

    /** 숨긴 글의 처리를 정할 기한(처음 숨긴 때부터의 날 수). 법에서 온 값이다. */
    public static final int HIDE_MAX_DAYS = ComplianceDefaults.TEMPORARY_MEASURE_MAX_DAYS;

    private static final Duration HIDE_MAX = Duration.ofDays(HIDE_MAX_DAYS);

    /** 허용 값을 잠그는 키의 용도 이름. */
    public static final String ALLOW_SEAL_PURPOSE = "kasl.exposure.allow";

    private static final String ALLOW_SEAL_COLUMN = "kasl.exposure_allow_value.value_sealed";

    /** 허용 값을 잠글 때의 자리. */
    public static final String ALLOW_SEAL_CONTEXT = "exposure-allow";

    /** 한 트랜잭션에서 보는 글 수. */
    private static final int BATCH = 200;

    private static final int LABEL_LIMIT = 200;

    private static final String ORIGIN_SCAN = "SCAN";

    private static final String HIDDEN = "HIDDEN";

    private static final String AUTHOR_EDITED = "AUTHOR_EDITED";

    private static final List<String> STATUSES = List.of("OPEN", HIDDEN, "DISMISSED", AUTHOR_EDITED);

    /** 처리 중인 신고 때문에 지울 수 없다. */
    private static final String DELETE_LOCKED = "kasl.exposure.error.delete-locked";

    private static final String ORIGIN_WRITE = "WRITE_CONFIRM";

    private final ExposureRepository repository;

    private final ExposureDetector detector;

    private final ContentTypes contentTypes;

    private final Supplier<List<ExposureSource>> sources;

    private final Publishing publishing;

    private final EntityManager entityManager;

    private final AuditLog auditLog;

    private final KeyedHasher hasher;

    private final Supplier<@Nullable Boolean> confirmation;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final Sealer allowSealer;

    private final ContentPurges purges;

    private final Supplier<@Nullable RetentionHolds> retentionHolds;

    private final MessageSource messages;

    private final Supplier<@Nullable ExposureAuthorNotifier> authorNotifier;

    /** 허용 값을 잠그는 것. */
    public static Sealer allowSealer(ServerKeys keys) {
        return new Sealer(keys, ALLOW_SEAL_PURPOSE, ALLOW_SEAL_COLUMN);
    }

    /**
     * @param repository
     *            노출 점검의 표
     * @param contentTypes
     *            등록된 콘텐츠 종류
     * @param sources
     *            모듈이 등록한 글의 출처
     * @param publishing
     *            콘텐츠 글을 가리고 되돌린다
     * @param entityManager
     *            콘텐츠 글의 엔티티를 읽는다
     * @param auditLog
     *            감사 로그
     * @param hasher
     *            글 내용의 키 있는 해시("문제없음"으로 둔 글이 바뀌었는지)
     * @param allowSealer
     *            허용 값을 잠근다({@link #allowSealer(ServerKeys)})
     * @param confirmation
     *            지금 요청이 경고를 확인했는지. 웹 요청 밖이면 {@code null}(경고할 사람이 없으므로 밤마다의 점검에 맡긴다)
     * @param transaction
     *            점검을 나눠 커밋한다
     * @param clock
     *            현재 시각의 출처
     * @param purges
     *            영구 삭제 전의 확인(처리 중인 신고 등)
     * @param retentionHolds
     *            자동 삭제 보류. 없는 구성이면 {@code null}
     * @param messages
     *            문구 사전(삭제 확인 창의 안내)
     * @param authorNotifier
     *            지운 글을 쓴 회원에게 알리는 것. 회원 모듈이 없으면 {@code null}
     */
    public ExposureService(ExposureRepository repository, ContentTypes contentTypes,
            Supplier<List<ExposureSource>> sources,
            Publishing publishing, EntityManager entityManager, AuditLog auditLog, KeyedHasher hasher,
            Sealer allowSealer, Supplier<@Nullable Boolean> confirmation, TransactionTemplate transaction,
            Clock clock, ContentPurges purges, Supplier<@Nullable RetentionHolds> retentionHolds,
            MessageSource messages, Supplier<@Nullable ExposureAuthorNotifier> authorNotifier) {
        this.repository = repository;
        this.purges = purges;
        this.retentionHolds = retentionHolds;
        this.messages = messages;
        this.authorNotifier = authorNotifier;
        this.allowSealer = allowSealer;
        this.detector = new ExposureDetector(clock);
        this.contentTypes = contentTypes;
        this.sources = sources;
        this.publishing = publishing;
        this.entityManager = entityManager;
        this.auditLog = auditLog;
        this.hasher = hasher;
        this.confirmation = confirmation;
        this.transaction = transaction;
        this.clock = clock;
    }

    // ---- 저장 전 경고 ----

    @Override
    public void checkWrite(Owner owner, Map<String, String> fields) {
        Boolean confirmed = confirmation.get();
        if (confirmed == null) {
            return;
        }
        List<ExposureFinding> findings = detector.detect(fields, allowedKeys());
        if (findings.isEmpty()) {
            return;
        }
        if (!confirmed) {
            throw new ExposureWarningException(findings);
        }
        auditLog.record(AuditEntry.builder(ExposureAuditAction.WRITE_CONFIRM)
                .target(owner.type(), owner.id())
                .detail("findings", summary(findings))
                .build());
        String hash = hash(fields);
        String label = label(fields.get("title"));
        Instant now = clock.instant();
        Optional<Row> existing = insertOrFind(owner.type(), owner.id(), label, findings, hash, ORIGIN_WRITE, now);
        if (existing.isEmpty()) {
            return;
        }
        Row row = existing.get();
        switch (row.status()) {
            // 가린 동안 고쳐 저장한 글: 가린 채로 두고 찾은 것만 고친다(공개로 돌리는 것은 [되돌리기]나 밤마다의 점검)
            case "HIDDEN" -> repository.refresh(row.id(), label, findings, hash, ORIGIN_WRITE, false, now);
            case "DISMISSED" -> {
                if (!row.contentHash()
                        .equals(hash)) {
                    repository.refresh(row.id(), label, findings, hash, ORIGIN_WRITE, true, now);
                }
            }
            default -> repository.refresh(row.id(), label, findings, hash, ORIGIN_WRITE, false, now);
        }
    }

    /**
     * 새 행을 넣는다. 이미 있으면(다른 트랜잭션이 먼저 넣었어도) 그 행을 돌려준다. 새로 넣었으면 빈 값.
     */
    private Optional<Row> insertOrFind(String type, long targetId, @Nullable String label,
            List<ExposureFinding> findings, String hash, String origin, Instant now) {
        Optional<Row> existing = repository.findByTarget(type, targetId);
        if (existing.isPresent()) {
            return existing;
        }
        if (repository.insert(type, targetId, label, findings, hash, origin, now)
                .isPresent()) {
            return Optional.empty();
        }
        return repository.findByTarget(type, targetId);
    }

    /**
     * 콘텐츠 종류의 글을 저장할 때 본다: 종류가 등록돼 있으면 지금 트랜잭션의 엔티티에서 제목을 함께 읽는다. 관리자 본문 저장이 부른다.
     *
     * @param owner
     *            글
     * @param field
     *            본문의 자리 이름
     * @param html
     *            정화한 본문
     */
    public void checkContentWrite(Owner owner, String field, String html) {
        Map<String, String> fields = new LinkedHashMap<>();
        Optional<ContentType<?>> type = contentTypes.find(owner.type());
        if (type.isPresent()) {
            Object entity = entityManager.find(type.get()
                    .entityClass(), owner.id());
            if (entity != null) {
                fields.put("title", type.get()
                        .titleOf(entity));
            }
        }
        fields.put(field, html);
        checkWrite(owner, fields);
    }

    // ---- 밤마다의 점검 ----

    @Override
    public int scan() {
        Set<String> allowed = transaction.execute(status -> allowedKeys());
        int seen = 0;
        for (ContentType<?> type : contentTypes.all()) {
            seen += scanIsolated(type.type(), allowed, (after, limit) -> repository.scanContent(type, after, limit)
                    .stream()
                    .map(ExposureService::item)
                    .toList());
            reconcileIsolated(type.type(), id -> repository.contentState(type, id));
        }
        for (ExposureSource source : sources.get()) {
            seen += scanIsolated(source.type(), allowed, source::scan);
            reconcileIsolated(source.type(), source::state);
        }
        recordOverdue();
        log.info("개인정보 노출 점검: 글 {}개를 봤습니다", seen);
        return seen;
    }

    /** 한 종류의 실패가 다른 종류의 점검을 막지 않게 한다. 실패는 로그와 점검 알림({@code exposure-scan-failed})으로 알린다. */
    private int scanIsolated(String type, @Nullable Set<String> allowed, Reader reader) {
        try {
            return scanType(type, allowed, reader);
        } catch (RuntimeException e) {
            log.error("개인정보 노출 점검: 종류 {}를 보다가 멈췄습니다(다음 실행이 이어서 봅니다)", type, e);
            Instant now = clock.instant();
            try {
                transaction.executeWithoutResult(status -> repository.markFailed(type, now));
            } catch (RuntimeException marking) {
                log.error("개인정보 노출 점검: 종류 {}의 실패를 적지 못했습니다", type, marking);
            }
            return 0;
        }
    }

    /**
     * 가린 행을 대상의 지금 상태와 맞춘다: 대상이 없어졌으면 행을 지우고, 다른 경로로 다시 보이면 처리 전으로 돌리고, 아직 가려져 있으면 그대로 둔다. 가린 행은 대상이 가려져 있는 동안 남는다(작성자가
     * 이유를 보고 고칠 수 있게). 한 종류의 실패는 다른 종류를 막지 않고 점검 알림으로 알린다.
     */
    private void reconcileIsolated(String type, StateReader reader) {
        try {
            reconcile(type, reader);
        } catch (RuntimeException e) {
            log.error("개인정보 노출 점검: 종류 {}의 가린 행을 맞추다가 멈췄습니다(다음 실행이 다시 맞춥니다)", type, e);
            Instant now = clock.instant();
            try {
                transaction.executeWithoutResult(status -> repository.markFailed(type, now));
            } catch (RuntimeException marking) {
                log.error("개인정보 노출 점검: 종류 {}의 실패를 적지 못했습니다", type, marking);
            }
        }
    }

    private void reconcile(String type, StateReader reader) {
        long lastId = 0;
        while (true) {
            long after = lastId;
            List<Row> rows = transaction.execute(status -> {
                List<Row> read = repository.hiddenRows(type, after, BATCH);
                Instant now = clock.instant();
                for (Row row : read) {
                    switch (reader.state(row.targetId())) {
                        case GONE -> repository.deleteHidden(row.id());
                        case VISIBLE -> repository.reopenHidden(row.id(), now);
                        case HIDDEN -> {
                            // 가려져 있는 동안은 남긴다
                        }
                    }
                }
                return read;
            });
            if (rows == null || rows.size() < BATCH) {
                return;
            }
            lastId = rows.get(rows.size() - 1)
                    .id();
        }
    }

    private interface StateReader {
        ExposureSource.TargetState state(long id);
    }

    private interface Reader {
        List<ExposureSource.Item> read(long afterId, int limit);
    }

    private int scanType(String type, @Nullable Set<String> allowed, Reader reader) {
        Set<String> allowedKeys = allowed == null ? Set.of() : allowed;
        Instant start = clock.instant();
        Cursor cursor = transaction.execute(status -> repository.cursor(type)
                .orElse(new Cursor(0, ExposureDetector.RULES_VERSION, start, null)));
        if (cursor == null) {
            return 0;
        }
        if (cursor.rulesVersion() != ExposureDetector.RULES_VERSION || cursor.lastId() == 0) {
            // 새 점검 회차는 이번 실행이 시작한 시각부터다: 회차가 끝나면 그 시각 뒤로 다시 보지 못한 행을 지운다
            cursor = new Cursor(0, ExposureDetector.RULES_VERSION, start, cursor.lastPassFinishedAt());
        }
        int seen = 0;
        long lastId = cursor.lastId();
        Cursor next = cursor;
        while (true) {
            int limit = Math.min(BATCH, ExposureFeature.SCAN_BUDGET - seen);
            if (limit <= 0) {
                next = new Cursor(lastId, cursor.rulesVersion(), cursor.passStartedAt(), cursor.lastPassFinishedAt());
                break;
            }
            long after = lastId;
            List<ExposureSource.Item> items = transaction.execute(status -> {
                List<ExposureSource.Item> read = reader.read(after, limit);
                for (ExposureSource.Item item : read) {
                    inspect(type, item, allowedKeys);
                }
                return read;
            });
            if (items == null) {
                items = List.of();
            }
            seen += items.size();
            if (!items.isEmpty()) {
                lastId = items.get(items.size() - 1)
                        .id();
            }
            if (items.size() < limit) {
                Instant passStarted = cursor.passStartedAt();
                Instant finished = clock.instant();
                transaction.executeWithoutResult(status -> repository.deleteUnseen(type, passStarted));
                next = new Cursor(0, ExposureDetector.RULES_VERSION, finished, finished);
                break;
            }
        }
        Cursor saved = next;
        transaction.executeWithoutResult(status -> repository.saveCursor(type, saved));
        return seen;
    }

    private void inspect(String type, ExposureSource.Item item, Set<String> allowed) {
        List<ExposureFinding> findings = detector.detect(item.fields(), allowed);
        Optional<Row> existing = repository.findByTarget(type, item.id());
        Instant now = clock.instant();
        if (findings.isEmpty()) {
            if (existing.isPresent()) {
                repository.deleteByTarget(type, item.id());
            }
            return;
        }
        String hash = hash(item.fields());
        String label = label(item.label());
        if (existing.isEmpty()) {
            existing = insertOrFind(type, item.id(), label, findings, hash, ORIGIN_SCAN, now);
            if (existing.isEmpty()) {
                return;
            }
        }
        Row row = existing.get();
        boolean same = row.contentHash()
                .equals(hash);
        if (row.status()
                .equals("OPEN")) {
            if (same) {
                repository.touch(row.id(), now);
            } else {
                repository.refresh(row.id(), label, findings, hash, row.origin(), false, now);
            }
        } else if (row.status()
                .equals("DISMISSED") && same) {
            repository.touch(row.id(), now);
        } else {
            // 문제없음으로 둔 글이 바뀌었거나, 가린 글이 다시 공개됐다
            repository.refresh(row.id(), label, findings, hash, ORIGIN_SCAN, true, now);
        }
    }

    private static ExposureSource.Item item(ContentRow row) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("title", row.title());
        fields.putAll(row.html());
        return new ExposureSource.Item(row.id(), row.title(), fields);
    }

    // ---- 목록과 처리 ----

    /**
     * 점검 목록.
     *
     * @param status
     *            상태 필터(OPEN, HIDDEN, DISMISSED, AUTHOR_EDITED). 없으면 모두
     * @param grade
     *            가장 높은 등급 필터
     * @param kind
     *            종류 필터
     */
    public PageResponse<ExposureFindingView> list(@Nullable String status, @Nullable ExposureGrade grade,
            @Nullable ExposureKind kind, PageRequestParams page) {
        return list(status, grade, kind, null, page);
    }

    /**
     * 점검 목록.
     *
     * @param status
     *            상태 필터(OPEN, HIDDEN, DISMISSED, AUTHOR_EDITED). 없으면 모두
     * @param grade
     *            가장 높은 등급 필터
     * @param kind
     *            종류 필터
     * @param deadline
     *            주면 처리 기한이 다가왔거나 지난 숨긴 글만(작성자가 고친 것도. 휴지통에 있는 대상은 뺀다), 기한이 이른 것부터
     * @throws InvalidInputException
     *             알 수 없는 상태일 때
     */
    public PageResponse<ExposureFindingView> list(@Nullable String status, @Nullable ExposureGrade grade,
            @Nullable ExposureKind kind, @Nullable ExposureHideDeadline deadline, PageRequestParams page) {
        if (status != null && !STATUSES.contains(status)) {
            throw InvalidInputException.of("status", "kasl.exposure.error.status");
        }
        String gradeName = grade == null ? null : grade.name();
        String kindName = kind == null ? null : kind.name();
        Instant now = clock.instant();
        HiddenSince since = deadline == null ? null : hiddenSince(deadline, now);
        return transaction.execute(tx -> {
            List<Row> rows = repository.list(status, gradeName, kindName, since, page);
            Map<Long, List<ExposureFinding>> items = repository.items(rows.stream()
                    .map(Row::id)
                    .toList());
            ViewContext context = context(rows, now);
            List<ExposureFindingView> views = new ArrayList<>();
            for (Row row : rows) {
                views.add(view(row, items.getOrDefault(row.id(), List.of()), context));
            }
            return PageResponse.of(views, page, repository.count(status, gradeName, kindName, since));
        });
    }

    /** 점검 화면 위쪽의 요약: 검사하는 종류, 마지막으로 다 본 시각, 숨긴 글의 처리 기한과 그 건수. */
    public ExposureOverview overview() {
        List<String> types = new ArrayList<>();
        for (ContentType<?> type : contentTypes.all()) {
            types.add(type.type());
        }
        for (ExposureSource source : sources.get()) {
            types.add(source.type());
        }
        Instant last = transaction.execute(tx -> repository.lastFullScan()
                .orElse(null));
        Instant now = clock.instant();
        return new ExposureOverview(types, last, ExposureDetector.LIST_MIN_ROWS, HIDE_MAX_DAYS,
                ExposureFeature.HIDE_DEADLINE_ALERT_DAYS, countStatus(HIDDEN, now), countStatus(AUTHOR_EDITED, now),
                countHidden(
                        ExposureHideDeadline.SOON, now),
                countHidden(ExposureHideDeadline.OVERDUE, now));
    }

    /**
     * 가린다: 콘텐츠 종류는 공개를 내리고(숨김), 모듈의 글은 {@link ExposureSource#hide}. 지금부터 {@link #HIDE_MAX_DAYS}일 안에 처리를 정해야 한다.
     *
     * @throws ConflictException
     *             버전이 다르거나 처리 전이 아닐 때, 가릴 수 없는 종류
     */
    public ExposureFindingView hide(AdminPrincipal admin, long id, long version) {
        return transaction.execute(tx -> {
            Row row = require(id, version);
            if (!row.status()
                    .equals("OPEN")) {
                throw new ConflictException("kasl.exposure.error.not-open");
            }
            String before = hideTarget(row);
            if (repository.handle(row.id(), row.version(), "HIDDEN", admin.id(), admin.displayName(), null, before,
                    clock.instant()) == 0) {
                throw new ConflictException();
            }
            auditLog.record(AuditEntry.builder(ExposureAuditAction.HIDE)
                    .target(row.targetType(), row.targetId())
                    .detail("finding", id)
                    .build());
            return reload(id);
        });
    }

    /**
     * 가린 것을 가리기 전의 상태로 되돌리고(승인 대기였던 댓글은 승인 대기로), 되돌린 글의 지금 내용을 같은 트랜잭션에서 다시 검사한다. 앞서 작성자가 고칠 때 검사한 결과는 믿지 않는다: 그 뒤에 또
     * 바뀌었을 수 있다.
     *
     * <ul>
     * <li>찾은 것이 없으면 처리가 끝난 것이라 행을 지운다(다른 화면에서 다시 공개했을 때의 {@link #targetShown}, 밤마다의 점검과 같다). 이력은 감사 로그
     * {@code exposure.unhide}에 남는다. "문제없음"으로 두지 않는다: 그것은 찾은 값이 개인정보가 아니라고 관리자가 판단한 기록이다.
     * <li>남았으면 처리 전으로 돌리고 찾은 것을 지금 값으로 바꾼다.
     * <li>점검이 볼 수 없는 글이면(다른 까닭으로 아직 보이지 않는 글 등) 끝났는지 알 수 없으므로 처리 전으로 둔다.
     * </ul>
     *
     * 가린 뒤 휴지통으로 옮겼거나 공개 상태를 바꿨으면 되돌리지 않는다(409).
     */
    public ExposureUnhideView unhide(AdminPrincipal admin, long id, long version) {
        return transaction.execute(tx -> {
            Row row = require(id, version);
            if (!hiddenStatus(row.status())) {
                throw new ConflictException("kasl.exposure.error.not-hidden");
            }
            // 행을 먼저 돌린다: 콘텐츠를 공개하면 onPublishStatusChanged가 불리는데, 그때 이미 가린 행이 아니어야 한다
            if (repository.handle(id, version, "OPEN", null, null, null, null, null) == 0) {
                throw new ConflictException();
            }
            unhideTarget(row);
            // 점검은 SQL로 읽으므로 엔티티에만 있는 수정을 먼저 DB로 보낸다. 되돌리며 대상의 행을 고쳤으므로 커밋까지 내용이 바뀌지 않는다
            entityManager.flush();
            Optional<ExposureSource.Item> item = visibleItem(Owner.of(row.targetType(), row.targetId()));
            List<ExposureFinding> found = item.map(shown -> detector.detect(shown.fields(), allowedKeys()))
                    .orElse(List.of());
            ExposureUnhideOutcome outcome = item.isEmpty()
                    ? ExposureUnhideOutcome.NOT_CHECKED
                    : found.isEmpty() ? ExposureUnhideOutcome.FINISHED : ExposureUnhideOutcome.FOUND;
            switch (outcome) {
                case FINISHED -> targetDeleted(Owner.of(row.targetType(), row.targetId()));
                case FOUND -> item.ifPresent(shown -> repository.refresh(id, label(shown.label()), found,
                        hash(shown.fields()), row.origin(), true, clock.instant()));
                case NOT_CHECKED -> {
                    // 앞서 찾은 것을 그대로 두고 처리 전으로 남긴다
                }
            }
            auditLog.record(AuditEntry.builder(ExposureAuditAction.UNHIDE)
                    .target(row.targetType(), row.targetId())
                    .detail("finding", id)
                    .detail("author_edited", row.status()
                            .equals(AUTHOR_EDITED) ? Boolean.TRUE : null)
                    .detail("outcome", outcome.name())
                    .detail("recheck", item.isEmpty() ? null : summary(found))
                    .build());
            return new ExposureUnhideView(outcome, outcome == ExposureUnhideOutcome.FINISHED ? null : reload(id));
        });
    }

    /** 숨김을 해제하며 지금 내용을 다시 검사한 결과. */
    public enum ExposureUnhideOutcome {

        /** 찾은 것이 없어 처리를 마쳤다. 행은 목록에서 빠졌다. */
        FINISHED,

        /** 찾은 것이 남아 처리 전으로 돌렸다. */
        FOUND,

        /** 다른 까닭으로 아직 보이지 않는 글 등이라 검사하지 못해 처리 전으로 두었다. */
        NOT_CHECKED
    }

    /**
     * 숨김 해제의 결과.
     *
     * @param outcome
     *            다시 검사한 결과
     * @param finding
     *            처리 전으로 남은 행. 처리를 마쳤으면 {@code null}
     */
    public record ExposureUnhideView(ExposureUnhideOutcome outcome, @Nullable ExposureFindingView finding) {
    }

    /**
     * 관리 화면이 없는 종류({@link ExposureDeletion.OnFindings})의 글의 지금 내용. 관리 화면이 있는 글은 그 화면에서 연다. 찾은 값을 따로 뽑거나 저장하지 않고 글을 그대로
     * 읽어 준다. 처리할 일이 남은 행에서만 연다: 처리를 마친 글의 내용은 점검 업무에 필요하지 않다(개인정보의 안전성 확보조치 기준 제5조 제1항, 업무 수행에 필요한 최소한의 범위).
     *
     * @throws NotFoundException
     *             행이나 글이 없을 때, 처리를 마친 행일 때, 관리 화면이 있는 종류일 때, 기능이 닫아 둔 글일 때
     */
    public FindingContent content(long id) {
        Row row = repository.find(id)
                .filter(found -> contentNeeded(found.status()))
                .orElseThrow(NotFoundException::new);
        ExposureSource source = source(row.targetType())
                .orElseThrow(NotFoundException::new);
        if (!(source.deletion() instanceof ExposureDeletion.OnFindings onFindings)) {
            throw new NotFoundException();
        }
        ExposureDeletion.Content content = onFindings.content(row.targetId());
        if (content == null) {
            throw new NotFoundException();
        }
        return new FindingContent(row.targetType(), row.targetId(), content);
    }

    /**
     * 점검에서 연 글.
     *
     * @param targetType
     *            글의 종류
     * @param targetId
     *            글의 번호
     * @param content
     *            지금 내용
     */
    public record FindingContent(String targetType, long targetId, ExposureDeletion.Content content) {
    }

    /**
     * 숨긴 글을 지운다: 관리 화면이 없는 종류({@link ExposureDeletion.OnFindings})만. 관리 화면이 있는 글은 그 화면에서 지운다. 지우는 일은 기능의 삭제 경로가 하고, 그
     * 전의 확인(권한, 처리 중인 신고, 자동 삭제 보류)은 여기서 한다. 점검 행은 같은 트랜잭션에서 지워지므로 기한 알림이 바로 준다. 회원이 쓴 글이면 쓴 회원에게 지웠다고
     * 알린다({@link ExposureAuthorNotifier}).
     *
     * @param reason
     *            지우는 사유(필수, 500자까지). 감사 로그 {@code exposure.delete}에 그대로 남는다
     * @throws InvalidInputException
     *             사유가 비었거나 너무 길 때
     * @throws ForbiddenException
     *             그 글을 다루는 메뉴의 삭제 권한이 없을 때(메뉴가 없는 기능의 글은 최고관리자가 아닐 때)
     * @throws ConflictException
     *             버전이 다르거나, 숨긴 항목이 아니거나, 관리 화면에서 지우는 종류이거나, 이 글이나 이 글의 댓글에 처리 중인 신고가 있을 때
     */
    public void delete(AdminPrincipal admin, long id, long version, @Nullable String reason) {
        if (reason == null || reason.isBlank()) {
            throw InvalidInputException.of("reason", "kasl.exposure.error.delete-reason");
        }
        String trimmed = reason.strip();
        if (trimmed.length() > 500) {
            throw InvalidInputException.of("reason", "kasl.exposure.error.note-length");
        }
        transaction.executeWithoutResult(tx -> {
            Row row = require(id, version);
            if (!hiddenStatus(row.status())) {
                throw new ConflictException("kasl.exposure.error.delete-not-hidden");
            }
            ExposureSource source = source(row.targetType())
                    .orElseThrow(() -> new ConflictException("kasl.exposure.error.delete-on-screen"));
            if (!(source.deletion() instanceof ExposureDeletion.OnFindings deletion)) {
                throw new ConflictException("kasl.exposure.error.delete-on-screen");
            }
            String menu = deletion.menu();
            if (menu == null ? !admin.superAdmin() : !admin.has(menu, PermissionAction.DELETE)) {
                throw new ForbiddenException();
            }
            if (repository.deleteHidden(id, version) == 0) {
                throw new ConflictException();
            }
            Owner owner = Owner.of(row.targetType(), row.targetId());
            // 기능의 행보다 확인 장치(신고)의 행을 먼저 잠근다. 막으면 적은 것까지 모두 되돌아간다
            if (purges.hold(owner, ContentPurgeCause.ADMIN)) {
                throw new ConflictException(DELETE_LOCKED);
            }
            // 지우면 쓴 회원을 알 수 없으므로 먼저 읽는다
            ExposureDeletion.Author author = deletion.author(row.targetId());
            confirmHolds(owner, author, trimmed);
            deletion.delete(row.targetId());
            if (source.state(row.targetId()) != ExposureSource.TargetState.GONE) {
                throw new IllegalStateException("지웠다는 글이 남아 있습니다(ExposureDeletion.OnFindings.delete, "
                        + "ExposureSource.state를 확인하세요): " + owner);
            }
            ExposureAuthorNotifier notifier = author == null ? null : authorNotifier.get();
            if (author != null && notifier != null) {
                notifier.deleted(author.memberId(), source.nameKey(), author.writtenAt());
            }
            auditLog.record(AuditEntry.builder(ExposureAuditAction.DELETE)
                    .target(row.targetType(), row.targetId())
                    .detail("finding", id)
                    .detail("reason", trimmed)
                    .detail("author_edited", row.status()
                            .equals(AUTHOR_EDITED) ? Boolean.TRUE : null)
                    .detail("authorNotified", notifier != null)
                    .build());
        });
    }

    /** 근거가 "기타"인 자동 삭제 보류가 덮으면(쓴 회원에 걸린 것도) 사유를 그 보류의 감사 기록에도 남긴다. */
    private void confirmHolds(Owner owner, ExposureDeletion.@Nullable Author author, String reason) {
        RetentionHolds holds = retentionHolds.get();
        if (author == null || holds == null) {
            purges.confirmAdminPurge(owner, reason);
        } else {
            holds.confirmAdminDeletion(owner.type(), owner.id(), author.memberId(), author.writtenAt(), reason);
        }
    }

    private AdminPurgeCheck checkHolds(Owner owner, ExposureDeletion.@Nullable Author author) {
        RetentionHolds holds = retentionHolds.get();
        return author == null || holds == null
                ? purges.adminPurgeCheck(owner)
                : holds.adminDeletionCheck(owner.type(), owner.id(), author.memberId(), author.writtenAt());
    }

    private ExposureDeletionView deletionView(Row row, ExposureDeletion.OnFindings deletion) {
        Owner owner = Owner.of(row.targetType(), row.targetId());
        String locked = purges.wouldHold(owner, ContentPurgeCause.ADMIN)
                ? messages.getMessage(DELETE_LOCKED, null, KaslLocales.ADMIN_LOCALE)
                : null;
        ExposureDeletion.Author author = deletion.author(row.targetId());
        return new ExposureDeletionView(deletion.menu(), deletion.restorable(), messages.getMessage(
                deletion.noticeKey(), null, KaslLocales.ADMIN_LOCALE), locked, checkHolds(owner, author),
                author != null && authorNotifier.get() != null);
    }

    /**
     * 모듈이 등록한 삭제 방법({@link ExposureDeletion})을 쓸 수 있는지 본다. 앱이 시작할 때 부른다: 권한을 줄 수 없는 메뉴나 없는 문구를 적은 채로 뜨지 않게 한다.
     *
     * @param menus
     *            등록된 관리자 메뉴
     * @throws IllegalStateException
     *             메뉴가 등록되지 않았거나 삭제 동작이 없을 때, 안내 문구가 없을 때
     */
    public void requireDeletions(AdminMenus menus) {
        for (ExposureSource source : sources.get()) {
            if (!(source.deletion() instanceof ExposureDeletion.OnFindings deletion)) {
                continue;
            }
            String menu = deletion.menu();
            if (menu != null && !menus.supports(menu, PermissionAction.DELETE)) {
                throw new IllegalStateException("노출 점검 종류 " + source.type() + "의 삭제 메뉴 " + menu
                        + "가 등록되지 않았거나 삭제 동작이 없습니다. ExposureDeletion.OnFindings의 menu()에 삭제 동작(DELETE)이 있는 "
                        + "AdminMenu의 키를 적으세요");
            }
            if (messages.getMessage(deletion.noticeKey(), null, null, KaslLocales.ADMIN_LOCALE) == null) {
                throw new IllegalStateException("노출 점검 종류 " + source.type() + "의 삭제 안내 문구가 문구 사전에 없습니다. "
                        + "사이트 사전(messages/site…)에 문구를 두세요: " + deletion.noticeKey());
            }
        }
    }

    /**
     * "문제없음": 그 글의 내용이 바뀌기 전까지 다시 올리지 않는다.
     *
     * @param note
     *            판단한 이유(필수, 500자까지). 감사 로그 {@code exposure.dismiss}에 그대로 남는다. 행의 메모는 글이 바뀌어 다시 올라오면 비워지므로 이력은 감사 로그가
     *            맡는다
     * @throws InvalidInputException
     *             이유가 비었을 때
     */
    public ExposureFindingView dismiss(AdminPrincipal admin, long id, long version, @Nullable String note) {
        if (note == null || note.isBlank()) {
            throw InvalidInputException.of("note", "kasl.exposure.error.note-required");
        }
        String trimmed = note.strip();
        if (trimmed.length() > 500) {
            throw InvalidInputException.of("note", "kasl.exposure.error.note-length");
        }
        return transaction.execute(tx -> {
            Row row = require(id, version);
            if (!row.status()
                    .equals("OPEN")) {
                throw new ConflictException("kasl.exposure.error.not-open");
            }
            if (repository.handle(row.id(), row.version(), "DISMISSED", admin.id(), admin.displayName(), trimmed,
                    null, clock.instant()) == 0) {
                throw new ConflictException();
            }
            auditLog.record(AuditEntry.builder(ExposureAuditAction.DISMISS)
                    .target(row.targetType(), row.targetId())
                    .detail("finding", id)
                    .detail("note", trimmed)
                    .build());
            return reload(id);
        });
    }

    /**
     * 작성자가 고친 것이 충분하지 않아 다시 고치게 한다: 가린 채로 두고 상태를 숨김으로 되돌린다(가린 사람·때와 가릴 때 찾은 것은 그대로). 작성자는 다시 고칠 수 있다. 처리 기한은 처음 숨긴 때부터
     * 세므로 늘지 않고, 기한이 지났으면 더 미룰 수 없어 받지 않는다.
     *
     * @throws ConflictException
     *             버전이 다르거나, 작성자가 고친 항목이 아니거나, 처리 기한이 지났을 때
     */
    public ExposureFindingView keepHidden(AdminPrincipal admin, long id, long version) {
        return transaction.execute(tx -> {
            Row row = require(id, version);
            if (!row.status()
                    .equals(AUTHOR_EDITED)) {
                throw new ConflictException("kasl.exposure.error.not-author-edited");
            }
            Instant deadline = hideDeadline(row);
            if (deadline != null && !deadline.isAfter(clock.instant()) && !trashed(row)) {
                throw new ConflictException("kasl.exposure.error.keep-hidden-overdue");
            }
            if (repository.keepHidden(id, version) == 0) {
                throw new ConflictException();
            }
            auditLog.record(AuditEntry.builder(ExposureAuditAction.KEEP_HIDDEN)
                    .target(row.targetType(), row.targetId())
                    .detail("finding", id)
                    .detail("recheck", row.recheck() == null ? null : summary(row.recheck()))
                    .build());
            return reload(id);
        });
    }

    // ---- 숨긴 글의 처리 기한 ----

    /**
     * 처리 기한을 넘긴 숨긴 글을 감사 로그 {@code exposure.hide-overdue}에 남긴다. 숨길 때마다 한 번만 남기고(다시 부르면 남기지 않는다), 글은 그대로 둔다. 대상이 다른 경로로
     * 이미 보이거나 지워졌으면 남기지 않는다. 밤마다의 점검이 끝에 부른다. 한 글의 실패는 다른 글을 막지 않고 다음 실행이 다시 본다.
     *
     * @return 이번에 남긴 수
     */
    public int recordOverdue() {
        Instant now = clock.instant();
        HiddenSince since = hiddenSince(ExposureHideDeadline.OVERDUE, now);
        int recorded = 0;
        long lastId = 0;
        while (true) {
            long after = lastId;
            List<Row> rows = transaction.execute(tx -> repository.overdueUnrecorded(since, after, BATCH));
            if (rows == null || rows.isEmpty()) {
                return recorded;
            }
            for (Row row : rows) {
                try {
                    if (Boolean.TRUE.equals(transaction.execute(tx -> recordOverdue(row, since.until(), now)))) {
                        recorded++;
                    }
                } catch (RuntimeException e) {
                    log.error("개인정보 노출 점검: 숨긴 글(행 {})의 기한 넘김을 적지 못했습니다(다음 실행이 다시 봅니다)", row.id(), e);
                }
            }
            lastId = rows.get(rows.size() - 1)
                    .id();
        }
    }

    private boolean recordOverdue(Row row, Instant hiddenUntil, Instant now) {
        if (stateOf(row) != ExposureSource.TargetState.HIDDEN || !repository.markOverdue(row.id(), hiddenUntil, now)) {
            return false;
        }
        auditLog.record(AuditEntry.builder(ExposureAuditAction.HIDE_OVERDUE)
                .actor(AuditActor.system("exposure-scan"))
                .target(row.targetType(), row.targetId())
                .detail("finding", row.id())
                .detail("hidden_at", String.valueOf(row.handledAt()))
                .detail("deadline", String.valueOf(hideDeadline(row)))
                .build());
        return true;
    }

    /** 대상의 지금 상태. 종류가 더는 등록돼 있지 않으면 바뀐 것을 알 수 없으므로 가려져 있다고 본다. */
    private ExposureSource.TargetState stateOf(Row row) {
        return source(row.targetType()).map(source -> source.state(row.targetId()))
                .or(() -> contentTypes.find(row.targetType())
                        .map(type -> repository.contentState(type, row.targetId())))
                .orElse(ExposureSource.TargetState.HIDDEN);
    }

    /** 숨긴 행의 처리 기한: 처음 숨긴 때부터 센다. 숨긴 행이 아니면 {@code null}. */
    private static @Nullable Instant hideDeadline(Row row) {
        Instant hiddenAt = row.handledAt();
        return hiddenStatus(row.status()) && hiddenAt != null ? hiddenAt.plus(HIDE_MAX) : null;
    }

    private HiddenSince hiddenSince(ExposureHideDeadline deadline, Instant now) {
        Instant overdue = now.minus(HIDE_MAX);
        return switch (deadline) {
            case SOON -> new HiddenSince(overdue, overdue.plus(Duration.ofDays(
                    ExposureFeature.HIDE_DEADLINE_ALERT_DAYS)), trashableTypes());
            case OVERDUE -> new HiddenSince(Instant.EPOCH, overdue, trashableTypes());
        };
    }

    private int countHidden(ExposureHideDeadline deadline, Instant now) {
        HiddenSince since = hiddenSince(deadline, now);
        Integer count = transaction.execute(tx -> repository.countHidden(since));
        return count == null ? 0 : count;
    }

    /** 처리를 정해야 하는 숨긴 행 가운데 처리 상태가 {@code status}인 것의 수. 그 상태로 거른 목록과 맞게 상태마다 따로 센다. */
    private int countStatus(String status, Instant now) {
        HiddenSince since = new HiddenSince(Instant.EPOCH, now, trashableTypes());
        Long count = transaction.execute(tx -> repository.count(status, null, null, since));
        return count == null ? 0 : Math.toIntExact(count);
    }

    private List<ContentType<?>> trashableTypes() {
        List<ContentType<?>> trashable = new ArrayList<>();
        for (ContentType<?> type : contentTypes.all()) {
            if (type.trashable()) {
                trashable.add(type);
            }
        }
        return trashable;
    }

    private boolean trashed(Row row) {
        return contentTypes.find(row.targetType())
                .map(type -> repository.trashedIds(type, List.of(row.targetId()))
                        .contains(row.targetId()))
                .orElse(false);
    }

    /** 걸친 날 수(하루가 안 되는 나머지도 하루로 센다). */
    private static int daysCeil(Duration duration) {
        long days = duration.toDays();
        return (int) (duration.equals(Duration.ofDays(days)) ? days : days + 1);
    }

    // ---- 작성자의 고침 ----

    @Override
    public Optional<HiddenNotice> hiddenNotice(Owner owner) {
        return repository.findByTarget(owner.type(), owner.id())
                .filter(row -> hiddenStatus(row.status()))
                .map(row -> new HiddenNotice(repository.items(List.of(row.id()))
                        .getOrDefault(row.id(), List.of()), row.handledAt(), row.authorEditedAt(), row.hiddenState()));
    }

    @Override
    public AuthorEdit checkAuthorEdit(Owner owner, Map<String, String> fields) {
        List<ExposureFinding> findings = detector.detect(fields, allowedKeys());
        Boolean confirmed = confirmation.get();
        if (!findings.isEmpty() && Boolean.FALSE.equals(confirmed)) {
            throw new ExposureWarningException(findings);
        }
        return markAuthorEdited(owner, findings, true, null);
    }

    @Override
    public AuthorEdit recordAuthorEdit(Owner owner, Map<String, String> fields) {
        return markAuthorEdited(owner, detector.detect(fields, allowedKeys()), true, null);
    }

    @Override
    public AuthorEdit recordAuthorEdit(Owner owner, Map<String, String> fields, @Nullable String hiddenState) {
        return markAuthorEdited(owner, detector.detect(fields, allowedKeys()), false, hiddenState);
    }

    private AuthorEdit markAuthorEdited(Owner owner, List<ExposureFinding> findings, boolean keepState,
            @Nullable String hiddenState) {
        Row row = repository.findByTarget(owner.type(), owner.id())
                .filter(found -> hiddenStatus(found.status()))
                .orElseThrow(() -> new ConflictException("kasl.exposure.error.not-hidden"));
        Instant now = clock.instant();
        if (!repository.markAuthorEdited(row.id(), findings, keepState, hiddenState, now)) {
            throw new ConflictException("kasl.exposure.error.not-hidden");
        }
        auditLog.record(AuditEntry.builder(ExposureAuditAction.AUTHOR_EDIT)
                .target(owner.type(), owner.id())
                .detail("finding", row.id())
                .detail("recheck", summary(findings))
                .build());
        return new AuthorEdit(findings);
    }

    @Override
    public void targetDeleted(Owner owner) {
        repository.deleteByTarget(owner.type(), owner.id());
    }

    /** 콘텐츠 글이 영구 삭제됐다(휴지통, 휴지통 없이 지우는 기능). 지운 트랜잭션 안에서 불린다. */
    @EventListener
    public void onPurged(ContentPurgedEvent event) {
        targetDeleted(Owner.of(event.type(), event.id()));
    }

    @Override
    public void targetShown(Owner owner) {
        if (hiddenRow(owner).isEmpty()) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            transaction.executeWithoutResult(status -> inspectShown(owner));
            return;
        }
        // 같은 트랜잭션에서 공개한 뒤에 본문을 고칠 수도 있으므로 마지막 내용을 본다
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void beforeCommit(boolean readOnly) {
                inspectShown(owner);
            }
        });
    }

    private Optional<Row> hiddenRow(Owner owner) {
        return repository.findByTarget(owner.type(), owner.id())
                .filter(row -> hiddenStatus(row.status()));
    }

    /** 다시 보이게 된 글을 지금 내용으로 맞춘다. 점검은 SQL로 읽으므로 엔티티에만 있는 수정을 먼저 DB로 보낸다. */
    private void inspectShown(Owner owner) {
        entityManager.flush();
        Optional<Row> hidden = hiddenRow(owner);
        if (hidden.isEmpty()) {
            return;
        }
        Row row = hidden.get();
        switch (stateOf(row)) {
            case GONE -> repository.deleteHidden(row.id());
            case HIDDEN -> {
                // 그 사이 다시 숨겼다
            }
            case VISIBLE -> visibleItem(owner).ifPresentOrElse(item -> inspect(owner.type(), item, allowedKeys()),
                    () -> repository.reopenHidden(row.id(), clock.instant()));
        }
    }

    /** 점검이 볼 글 하나. 점검 대상이 아니면(신고로 막힌 댓글 등) 빈 값. */
    private Optional<ExposureSource.Item> visibleItem(Owner owner) {
        Optional<ExposureSource> source = source(owner.type());
        if (source.isPresent()) {
            return source.get()
                    .scan(owner.id() - 1, 1)
                    .stream()
                    .filter(item -> item.id() == owner.id())
                    .findFirst();
        }
        return contentTypes.find(owner.type())
                .flatMap(type -> repository.content(type, owner.id()))
                .map(ExposureService::item);
    }

    /** 숨긴 콘텐츠 글이 글의 관리 화면에서 다시 공개됐다({@link #targetShown}). */
    @EventListener
    public void onPublishStatusChanged(PublishStatusChangedEvent event) {
        if (event.to() == PublishStatus.PUBLISHED) {
            targetShown(Owner.of(event.type(), event.id()));
        }
    }

    /** 관리자가 글을 읽고 정할 일이 남은 행인지: 처리 전이거나 숨긴 글. "문제없음"으로 닫은 행은 아니다. */
    private static boolean contentNeeded(String status) {
        return status.equals("OPEN") || hiddenStatus(status);
    }

    private static boolean hiddenStatus(String status) {
        return status.equals(HIDDEN) || status.equals(AUTHOR_EDITED);
    }

    /** 대상을 가리고 가리기 전의 상태를 돌려준다. */
    private @Nullable String hideTarget(Row row) {
        Optional<ExposureSource> source = source(row.targetType());
        if (source.isPresent()) {
            return source.get()
                    .hide(row.targetId());
        }
        Publishable publishable = publishable(row);
        if (publishable.getStatus() != PublishStatus.PUBLISHED) {
            throw new ConflictException("kasl.exposure.error.not-public");
        }
        publishing.change(publishable, PublishStatus.HIDDEN);
        return PublishStatus.PUBLISHED.name();
    }

    /** 대상을 가리기 전의 상태로 돌린다. 가린 뒤 다른 처리가 있었으면 409. */
    private void unhideTarget(Row row) {
        Optional<ExposureSource> source = source(row.targetType());
        if (source.isPresent()) {
            source.get()
                    .unhide(row.targetId(), row.hiddenState());
            return;
        }
        Publishable publishable = publishable(row);
        boolean trashed = publishable instanceof Trashable trashable && trashable.getDeletedAt() != null;
        if (trashed || publishable.getStatus() != PublishStatus.HIDDEN) {
            throw new ConflictException("kasl.exposure.error.changed-since-hide");
        }
        publishing.change(publishable, PublishStatus.PUBLISHED);
    }

    private Optional<ExposureSource> source(String type) {
        for (ExposureSource source : sources.get()) {
            if (source.type()
                    .equals(type)) {
                return Optional.of(source);
            }
        }
        return Optional.empty();
    }

    private Publishable publishable(Row row) {
        ContentType<?> type = contentTypes.find(row.targetType())
                .orElseThrow(() -> new ConflictException("kasl.exposure.error.cannot-hide"));
        if (!type.publishable()) {
            throw new ConflictException("kasl.exposure.error.cannot-hide");
        }
        Object entity = entityManager.find(type.entityClass(), row.targetId());
        if (!(entity instanceof Publishable publishable)) {
            throw new NotFoundException();
        }
        return publishable;
    }

    private Row require(long id, long version) {
        Row row = repository.find(id)
                .orElseThrow(NotFoundException::new);
        if (row.version() != version) {
            throw new ConflictException();
        }
        return row;
    }

    private ExposureFindingView reload(long id) {
        Row row = repository.find(id)
                .orElseThrow(NotFoundException::new);
        return view(row, repository.items(List.of(id))
                .getOrDefault(id, List.of()), context(List.of(row), clock.instant()));
    }

    /** 행을 화면에 보일 때 함께 쓰는 것: 지금, 휴지통에 있는 대상. */
    private record ViewContext(Instant now, Map<String, Set<Long>> trashed) {
    }

    private ViewContext context(List<Row> rows, Instant now) {
        Map<String, List<Long>> hiddenTargets = new HashMap<>();
        for (Row row : rows) {
            if (hiddenStatus(row.status())) {
                hiddenTargets.computeIfAbsent(row.targetType(), key -> new ArrayList<>())
                        .add(row.targetId());
            }
        }
        Map<String, Set<Long>> trashed = new HashMap<>();
        for (Map.Entry<String, List<Long>> entry : hiddenTargets.entrySet()) {
            contentTypes.find(entry.getKey())
                    .ifPresent(type -> trashed.put(entry.getKey(), repository.trashedIds(type, entry.getValue())));
        }
        return new ViewContext(now, trashed);
    }

    private ExposureFindingView view(Row row, List<ExposureFinding> findings, ViewContext context) {
        String adminPath = null;
        boolean hideable = false;
        boolean adminEditable = false;
        boolean contentViewable = false;
        boolean contentClosed = false;
        ExposureDeletionView deletion = null;
        for (ExposureSource source : sources.get()) {
            if (source.type()
                    .equals(row.targetType())) {
                switch (source.deletion()) {
                    case ExposureDeletion.OnScreen screen -> adminPath = screen.path()
                            .apply(row.targetId());
                    case ExposureDeletion.OnFindings onFindings -> {
                        if (contentNeeded(row.status())) {
                            contentViewable = onFindings.content(row.targetId()) != null;
                            contentClosed = !contentViewable;
                        }
                        deletion = hiddenStatus(row.status()) ? deletionView(row, onFindings) : null;
                    }
                }
                hideable = true;
                adminEditable = source.adminEditable();
            }
        }
        Optional<ContentType<?>> type = contentTypes.find(row.targetType());
        if (type.isPresent()) {
            hideable = type.get()
                    .publishable();
            adminEditable = true;
        }
        boolean trashed = context.trashed()
                .getOrDefault(row.targetType(), Set.of())
                .contains(row.targetId());
        // 휴지통에 있는 대상은 이미 삭제를 골랐으므로 기한을 보이지 않는다
        Instant deadline = trashed ? null : hideDeadline(row);
        Integer remainingDays = null;
        Integer overdueDays = null;
        if (deadline != null) {
            if (deadline.isAfter(context.now())) {
                remainingDays = daysCeil(Duration.between(context.now(), deadline));
            } else {
                overdueDays = Math.max(1, daysCeil(Duration.between(deadline, context.now())));
            }
        }
        return new ExposureFindingView(row.id(), row.targetType(), row.targetId(), row.label(), row.topGrade(),
                row.listed(),
                row.status(), row.origin(), row.firstFoundAt(), row.checkedAt(), row.handledByName(), row.handledAt(),
                row.note(), row.version(), findings, adminPath, hideable, row.authorEditedAt(), row.recheck(),
                adminEditable, deadline, remainingDays, overdueDays, trashed, deletion, contentViewable, contentClosed);
    }

    // ---- 허용 값 ----

    /** 풀어 놓은 허용 값({@link ExposureDetector#allowKey} 형식). 열리지 않는 값은 뺀다: 허용하지 않은 것으로 보고 점검이 알린다. */
    private Set<String> allowedKeys() {
        return repository.allowedSealed()
                .stream()
                .flatMap(sealed -> allowSealer.open(ALLOW_SEAL_CONTEXT, sealed)
                        .stream())
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * 이 글들에서 확실한 등급으로 찾은 개인의 번호(식별번호, 카드번호, 계좌번호). 등록한 허용 값은 뺀다. 글을 저장하지도 기록하지도 않는다. 여러 사람에게 보낼 글에 개인의 값이 섞였는지 볼 때 쓴다.
     *
     * @param fields
     *            자리 이름 → 글
     */
    public List<ExposureFinding> certainNumbers(Map<String, String> fields) {
        Set<String> allowed = transaction.execute(status -> allowedKeys());
        return detector.certainNumbers(fields, allowed == null ? Set.of() : allowed);
    }

    /** 허용 값 목록. */
    public List<ExposureAllowedValue> allowedValues() {
        return transaction.execute(tx -> repository.allowed()
                .stream()
                .map(row -> new ExposureAllowedValue(row.id(), row.display(), row.description(), row.createdAt()))
                .toList());
    }

    /**
     * 허용 값을 더한다. 숫자만 남기고(이메일은 소문자로) 4자 이상 254자 이하여야 한다. 잠근 값(비교하기)과 가린 형태(화면·감사 로그)로 둔다.
     *
     * @throws InvalidInputException
     *             길이가 4~254자가 아닐 때, 주민·외국인등록번호나 여권·운전면허·카드번호로 보일 때(운영 주체가 공개할 값이 아니다), 이미 있을 때
     */
    public ExposureAllowedValue addAllowedValue(AdminPrincipal admin, String value, String description) {
        String key = ExposureDetector.allowKey(value);
        if (key.length() < 4 || key.length() > 254) {
            throw InvalidInputException.of("value", "kasl.exposure.error.allow-value");
        }
        if (detector.neverAllowed(value)) {
            throw InvalidInputException.of("value", "kasl.exposure.error.allow-sensitive");
        }
        String display = allowDisplay(key);
        String trimmed = description.strip();
        return transaction.execute(tx -> {
            Instant now = clock.instant();
            repository.lockAllowed();
            if (allowedKeys().contains(key)) {
                throw InvalidInputException.of("value", "kasl.exposure.error.allow-exists");
            }
            long id = repository.addAllowed(allowSealer.seal(ALLOW_SEAL_COLUMN, ALLOW_SEAL_CONTEXT, key), display,
                    trimmed, admin.id(),
                    now);
            auditLog.record(AuditEntry.builder(ExposureAuditAction.ALLOW_ADD)
                    .target("exposure-allow-value", id)
                    .detail("value", display)
                    .detail("description", trimmed)
                    .build());
            return new ExposureAllowedValue(id, display, trimmed, now);
        });
    }

    /** 허용 값의 가린 형태: 끝 4자만 남긴다(이메일은 @ 뒤를 남기고 앞의 첫 글자만). */
    static String allowDisplay(String key) {
        int at = key.indexOf('@');
        if (at > 0) {
            return key.charAt(0) + "*".repeat(Math.max(1, at - 1)) + key.substring(at);
        }
        return "*".repeat(key.length() - 4) + key.substring(key.length() - 4);
    }

    /**
     * 허용 값을 지운다.
     *
     * @throws NotFoundException
     *             없는 값
     */
    public void removeAllowedValue(long id) {
        transaction.executeWithoutResult(tx -> {
            ExposureRepository.AllowedRow removed = repository.removeAllowed(id)
                    .orElseThrow(NotFoundException::new);
            auditLog.record(AuditEntry.builder(ExposureAuditAction.ALLOW_REMOVE)
                    .target("exposure-allow-value", id)
                    .detail("value", removed.display())
                    .build());
        });
    }

    // ---- 점검 알림 ----

    /**
     * 처리하지 않은 "확실" 행, 작성자가 고쳐 확인을 기다리는 가린 글, 멈춘 점검, 처리 기한이 다가왔거나 지난 숨긴 글이 있으면 알린다. 기한은 휴지통에 있는 대상을 세지 않는다.
     */
    public List<ReviewAlert> reviewAlerts() {
        List<ReviewAlert> alerts = new ArrayList<>();
        Integer count = transaction.execute(tx -> repository.countOpenCertain());
        if (count != null && count > 0) {
            alerts.add(ReviewAlert.counted(ExposureReviewAlertType.FINDINGS, "open", count));
        }
        Integer edited = transaction.execute(tx -> repository.countAuthorEdited());
        if (edited != null && edited > 0) {
            alerts.add(ReviewAlert.counted(ExposureReviewAlertType.AUTHOR_EDITED, "edited", edited));
        }
        Integer failed = transaction.execute(tx -> repository.countFailed());
        if (failed != null && failed > 0) {
            alerts.add(ReviewAlert.counted(ExposureReviewAlertType.SCAN_FAILED, "failed", failed));
        }
        Instant now = clock.instant();
        int overdue = countHidden(ExposureHideDeadline.OVERDUE, now);
        if (overdue > 0) {
            alerts.add(new ReviewAlert(ExposureReviewAlertType.HIDE_OVERDUE, "decide", overdue, null, List.of(overdue,
                    HIDE_MAX_DAYS)));
        }
        int soon = countHidden(ExposureHideDeadline.SOON, now);
        if (soon > 0) {
            alerts.add(new ReviewAlert(ExposureReviewAlertType.HIDE_DEADLINE_SOON, "soon", soon, null, List.of(soon,
                    ExposureFeature.HIDE_DEADLINE_ALERT_DAYS, HIDE_MAX_DAYS)));
        }
        return alerts;
    }

    // ---- 도움 ----

    private String hash(Map<String, String> fields) {
        StringBuilder canonical = new StringBuilder();
        for (Map.Entry<String, String> field : new TreeMap<>(fields).entrySet()) {
            canonical.append(field.getKey())
                    .append('\u0000')
                    .append(field.getValue())
                    .append('\u0001');
        }
        return hasher.hash(canonical.toString());
    }

    private @Nullable String label(@Nullable String title) {
        if (title == null || title.isBlank()) {
            return null;
        }
        String masked = detector.mask(title)
                .strip();
        return masked.length() <= LABEL_LIMIT ? masked : masked.substring(0, LABEL_LIMIT - 1) + "…";
    }

    private static List<Map<String, Object>> summary(List<ExposureFinding> findings) {
        List<Map<String, Object>> summary = new ArrayList<>();
        for (ExposureFinding finding : findings) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("field", finding.field());
            item.put("kind", finding.kind()
                    .name());
            item.put("grade", finding.grade()
                    .name());
            item.put("count", finding.count());
            item.put("list", finding.list());
            summary.add(item);
        }
        return summary;
    }

    /**
     * 점검 목록의 행 하나. 찾은 값은 없다.
     *
     * @param id
     *            행 번호
     * @param targetType
     *            대상 종류
     * @param targetId
     *            대상 글의 id
     * @param label
     *            제목(검사기가 후보로 보는 자리를 모두 가린 것). 없으면 {@code null}
     * @param topGrade
     *            가장 높은 등급
     * @param listed
     *            명단이 있는지
     * @param status
     *            OPEN, HIDDEN, DISMISSED, AUTHOR_EDITED(작성자가 가린 글을 고쳐 다시 확인을 기다림)
     * @param origin
     *            SCAN(밤마다의 점검), WRITE_CONFIRM(경고를 보고 그대로 올림)
     * @param firstFoundAt
     *            처음 찾은 시각
     * @param checkedAt
     *            마지막으로 본 시각
     * @param handledByName
     *            처리한 관리자의 그때 이름
     * @param handledAt
     *            처리한 시각
     * @param note
     *            "문제없음"으로 판단한 이유
     * @param version
     *            버전(처리할 때 함께 보낸다)
     * @param findings
     *            자리·종류·등급별 건수
     * @param adminPath
     *            모듈이 알려 준 관리자 화면 주소. 콘텐츠 종류는 화면이 안다
     * @param hideable
     *            [가리기]를 할 수 있는지
     * @param authorEditedAt
     *            작성자가 가린 글을 고친 때({@code AUTHOR_EDITED}일 때만)
     * @param recheck
     *            작성자가 고친 뒤 다시 검사해 찾은 것(비었으면 찾은 것 없음, {@code AUTHOR_EDITED}일 때만). {@code findings}는 가릴 때 찾은 것 그대로다
     * @param adminEditable
     *            관리자가 그 글의 관리 화면에서 내용을 고쳐 다시 공개할 수 있는지. 거짓이면 작성자가 고쳐야 한다
     * @param hideDeadline
     *            숨긴 글의 처리를 정할 기한(처음 숨긴 때부터 {@link #HIDE_MAX_DAYS}일). 숨긴 행({@code HIDDEN}, {@code AUTHOR_EDITED})이 아니거나
     *            휴지통에 있으면 {@code null}
     * @param remainingDays
     *            기한까지 남은 날 수(하루가 안 되는 나머지도 하루). 기한이 없거나 지났으면 {@code null}
     * @param overdueDays
     *            기한이 지난 날 수(지난 첫날이 1). 기한이 없거나 지나지 않았으면 {@code null}
     * @param trashed
     *            대상이 휴지통에 있는지(숨긴 행만 본다)
     * @param deletion
     *            이 화면에서 바로 지우는 글의 삭제 안내(숨긴 행만). 관리 화면에서 지우는 글이면 {@code null}
     * @param contentViewable
     *            이 화면에서 내용을 열 수 있는지({@link ExposureService#content}): 관리 화면이 없는 종류이고 처리할 일이 남은 행
     * @param contentClosed
     *            처리할 일이 남았지만 기능이 관리자에게도 닫아 둔 글이라 내용을 열 수 없는지(신고 조치, 보호자 동의 대기 등)
     */
    public record ExposureFindingView(long id, String targetType, long targetId, @Nullable String label,
            ExposureGrade topGrade,
            boolean listed, String status, String origin, Instant firstFoundAt, Instant checkedAt,
            @Nullable String handledByName, @Nullable Instant handledAt, @Nullable String note, long version,
            List<ExposureFinding> findings, @Nullable String adminPath, boolean hideable,
            @Nullable Instant authorEditedAt, @Nullable List<ExposureFinding> recheck, boolean adminEditable,
            @Nullable Instant hideDeadline, @Nullable Integer remainingDays, @Nullable Integer overdueDays,
            boolean trashed, @Nullable ExposureDeletionView deletion, boolean contentViewable,
            boolean contentClosed) {
    }

    /**
     * 노출 점검 화면에서 바로 지우는 글의 삭제 안내.
     *
     * @param menu
     *            이 메뉴의 삭제 권한이 있어야 지운다. {@code null}이면 최고관리자만
     * @param restorable
     *            지운 뒤에 되돌릴 수 있는지
     * @param notice
     *            무엇이 함께 지워지는지, 되돌릴 수 있으면 어떻게 되돌리는지
     * @param locked
     *            지금 지울 수 없는 이유(처리 중인 신고). 없으면 {@code null}
     * @param purgeCheck
     *            근거가 "기타"인 자동 삭제 보류가 덮는지
     * @param notifiesAuthor
     *            지우면 글을 쓴 회원에게 알리는지. 쓴 회원이 탈퇴했거나 회원의 글이 아니면 거짓
     */
    public record ExposureDeletionView(@Nullable String menu, boolean restorable, String notice,
            @Nullable String locked, AdminPurgeCheck purgeCheck, boolean notifiesAuthor) {
    }

    /**
     * 점검 화면 위쪽의 요약.
     *
     * @param types
     *            검사하는 종류
     * @param lastFullScanAt
     *            모든 종류를 마지막으로 다 본 시각(가장 이른 것). 아직 없으면 {@code null}
     * @param listMinRows
     *            명단으로 보는 줄 수
     * @param hideMaxDays
     *            숨긴 글의 처리를 정할 기한(처음 숨긴 때부터의 날 수, 법에서 온 값)
     * @param hideDeadlineAlertDays
     *            기한이 이만큼 남았을 때부터 알린다(운영 값)
     * @param hiddenCount
     *            처리를 정해야 하는, 상태가 "숨김"인 글·댓글 수(휴지통에 있는 것과 작성자가 고친 것은 뺀다)
     * @param authorEditedCount
     *            숨긴 뒤 작성자가 고쳐 다시 확인을 기다리는 글·댓글 수(휴지통에 있는 것은 뺀다)
     * @param hideDeadlineSoonCount
     *            기한이 다가온 숨긴 글·댓글 수(휴지통에 있는 것은 뺀다)
     * @param hideOverdueCount
     *            기한이 지난 숨긴 글·댓글 수(휴지통에 있는 것은 뺀다)
     */
    public record ExposureOverview(List<String> types, @Nullable Instant lastFullScanAt, int listMinRows,
            int hideMaxDays, int hideDeadlineAlertDays, int hiddenCount, int authorEditedCount,
            int hideDeadlineSoonCount, int hideOverdueCount) {
    }

    /** 허용 값 하나. {@code value}는 가린 형태다(숫자는 끝 4자리만, 이메일은 첫 글자와 @ 뒤만 보인다). */
    public record ExposureAllowedValue(long id, String value, String description, Instant createdAt) {
    }
}

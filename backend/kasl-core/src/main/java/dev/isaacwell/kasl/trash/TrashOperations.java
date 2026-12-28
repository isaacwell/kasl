package dev.isaacwell.kasl.trash;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.internal.CurrentActorIdProvider;
import dev.isaacwell.kasl.files.FileOwnerTypes;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.publishing.AiAssistMarks;
import dev.isaacwell.kasl.publishing.ContentAuditAction;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.publishing.HeldPurgeHandler;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.Publishable;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.publishing.internal.ContentTables.TrashedRow;
import dev.isaacwell.kasl.publishing.internal.ContentTables;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.tags.Tags;
import dev.isaacwell.kasl.viewcount.ViewCounts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

/**
 * 휴지통의 구현. 사이트에는 {@link Trash}만 공개하고, 관리자 화면과 예약 작업, KASL 모듈의 테스트 지원은 이 타입을 주입받는다.
 *
 * <ul>
 * <li><b>옮기기</b>({@link #moveToTrash}): 기능의 삭제 API가 부른다. 공개·예약 중인 글은 먼저 내린다(공개 → 숨김, 예약 → 임시). 파일은 비공개가 된다.
 * <li><b>복구</b>({@link #restore}): 글이 돌아오되 <b>다시 공개되지는 않는다</b>. 공개는 관리자가 다시 한다(설명 없는 이미지 검사를 다시 거친다).
 * <li><b>영구 삭제</b>({@link #purge}, {@link #purgeExpired}): 행을 지우고 파일 연결을 푼다. 다른 글이 쓰지 않는 파일은 지워진다. 조회수·태그·AI 도움 기록도 함께
 * 지운다. <b>영구 삭제 전에 확인 장치에 묻는다</b>({@link ContentPurges#hold}): 그 글이나 그 글에 달린 댓글에 처리 중인 신고가 있으면 지우지 않고 남겨 둔다. 남겨 둔 글은
 * 휴지통 목록에 "삭제 보류 중 보존"으로 보이고 <b>복구할 수 없다</b>(영구 삭제를 이미 요청했다). 신고 처리가 끝나면 영구 삭제를 마무리한다({@link #finishPurge}).
 * </ul>
 * 셋 다 감사 기록을 남기고, 옮기기와 영구 삭제는 복원 뒤 다시 적용 기록에도 남긴다.
 */
@ModuleApi
@Transactional
public class TrashOperations implements Trash, HeldPurgeHandler {

    /** 영구 삭제를 요청했지만 남겨 둔 글을 복구하거나 다시 지우려 할 때의 오류. */
    static final String PURGE_HELD = "kasl.trash.error.purge-held";

    /** 영구 삭제 요청의 결과. */
    public enum PurgeOutcome {
        /** 영구 삭제했다. */
        PURGED,
        /** 확인 장치(처리 중인 신고 등)가 막아 내용을 남겨 뒀다. 풀리면 영구 삭제된다. */
        HELD
    }

    private enum PurgeStep {
        PURGED, HELD, GONE
    }

    /** 다시 적용 기록의 종류: 휴지통 이동. */
    public static final String REPLAY_TRASH = "content.trash";

    /** 복구할 때 받는 새 slug의 최대 길이. */
    private static final int MAX_SLUG_LENGTH = 100;

    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

    /** 다시 적용 기록의 종류: 영구 삭제. */
    public static final String REPLAY_PURGE = "content.purge";

    private final ContentTypes types;

    private final ContentTables tables;

    private final Publishing publishing;

    private final StoredFiles files;

    private final FileOwnerTypes ownerTypes;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final ObjectProvider<CurrentActorIdProvider> actorIdProvider;

    private final ObjectProvider<ViewCounts> viewCounts;

    private final ObjectProvider<AiAssistMarks> aiAssistMarks;

    private final ContentPurges purges;

    private final Tags tags;

    private final MessageSource messages;

    private final Clock clock;

    private final Duration retention;

    /**
     * @param types
     *            등록된 콘텐츠 종류
     * @param tables
     *            기능의 테이블을 다루는 SQL
     * @param publishing
     *            공개 상태 변경
     * @param files
     *            파일
     * @param ownerTypes
     *            등록된 파일 소유자 종류
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param actorIdProvider
     *            지금 로그인한 관리자의 id
     * @param viewCounts
     *            조회수. 글을 영구 삭제할 때 그 글의 조회수도 지운다(조회수 기능이 없는 실행 모드에서는 비어 있다)
     * @param aiAssistMarks
     *            AI 도움 기록. 글을 영구 삭제할 때 그 글의 기록도 지운다(AI 모듈이 없으면 비어 있다)
     * @param tags
     *            태그. 글을 영구 삭제할 때 그 글의 태그도 지운다
     * @param purges
     *            영구 삭제의 알림({@code ContentPurgedEvent}). 댓글처럼 글 밖에 딸린 것을 가진 선택 모듈이 듣는다
     * @param messages
     *            종류 이름을 풀 문구 사전
     * @param clock
     *            현재 시각의 출처
     * @param retention
     *            휴지통의 보관 기간({@code kasl.trash.retention}, 기본 30일)
     */
    public TrashOperations(ContentTypes types, ContentTables tables, Publishing publishing, StoredFiles files,
            FileOwnerTypes ownerTypes, AuditLog auditLog, ReplayLog replayLog,
            ObjectProvider<CurrentActorIdProvider> actorIdProvider, ObjectProvider<ViewCounts> viewCounts,
            ObjectProvider<AiAssistMarks> aiAssistMarks, Tags tags, ContentPurges purges, MessageSource messages,
            Clock clock, Duration retention) {
        this.types = types;
        this.tables = tables;
        this.publishing = publishing;
        this.files = files;
        this.ownerTypes = ownerTypes;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.actorIdProvider = actorIdProvider;
        this.viewCounts = viewCounts;
        this.aiAssistMarks = aiAssistMarks;
        this.tags = tags;
        this.purges = purges;
        this.messages = messages;
        this.clock = clock;
        this.retention = retention;
    }

    @Override
    public Duration retention() {
        return retention;
    }

    @Override
    public void moveToTrash(Trashable entity) {
        ContentType<?> type = types.require(entity);
        Long id = entity.getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 글은 휴지통으로 옮길 수 없습니다");
        }
        if (entity.getDeletedAt() != null) {
            return;
        }
        if (entity instanceof Publishable publishable) {
            if (publishable.getStatus() == PublishStatus.PUBLISHED) {
                publishing.change(publishable, PublishStatus.HIDDEN);
            } else if (publishable.getStatus() == PublishStatus.SCHEDULED) {
                publishing.change(publishable, PublishStatus.DRAFT);
            }
        }
        CurrentActorIdProvider actor = actorIdProvider.getIfAvailable();
        entity.markDeleted(clock.instant(), actor == null ? null : actor.currentActorId());
        closeFiles(type, id);
        replayLog.record(REPLAY_TRASH, ReplayTarget.of(type.type(), id), Map.of());
        auditLog.record(AuditEntry.builder(ContentAuditAction.TRASH)
                .target(type.type(), id, type.titleOf(entity))
                .build());
    }

    /**
     * 이 관리자가 복구할 수 있는(그 메뉴의 삭제 권한이 있는) 휴지통 글 전부. 최근에 옮긴 것부터.
     *
     * @param typeFilter
     *            한 종류만 볼 때 그 이름. {@code null}이면 전부
     */
    @Transactional(readOnly = true)
    public List<TrashedItem> list(AdminPrincipal admin, @Nullable String typeFilter) {
        return list(admin, typeFilter, null);
    }

    /**
     * 휴지통 글을 언어로도 거른다.
     *
     * @param typeFilter
     *            한 종류만 볼 때 그 이름. {@code null}이면 전부
     * @param localeFilter
     *            한 언어의 글만 볼 때 그 언어(BCP 47, {@link KaslLocales#filterTag}로 맞춘 값). 언어를 갖지 않는 종류의 글은 모든 언어의 것이라 남긴다.
     *            {@code null}이면 전부
     */
    @Transactional(readOnly = true)
    public List<TrashedItem> list(AdminPrincipal admin, @Nullable String typeFilter, @Nullable String localeFilter) {
        List<TrashedItem> items = new ArrayList<>();
        Instant restartedAt = tables.trashRetentionRestartedAt();
        for (ContentType<?> type : types.all()) {
            if (!type.trashable() || !admin.has(type.menu(), PermissionAction.DELETE)
                    || (typeFilter != null && !typeFilter.equals(type.type()))) {
                continue;
            }
            String label = label(type);
            Map<Long, Instant> held = purges.heldOf(type.type());
            for (TrashedRow row : tables.trashed(type)) {
                if (localeFilter != null && row.locale() != null && !localeFilter.equals(row.locale())) {
                    continue;
                }
                items.add(new TrashedItem(type.type(), label == null ? type.type() : label, row.id(), row.title(),
                        row.deletedAt(), row.deletedBy(), row.deletedByName(), retentionStart(row, restartedAt)
                                .plus(retention),
                        held.get(row.id()), AdminPurgeCheck.FREE, row.locale(), type.publishable()));
            }
        }
        items.sort(Comparator.comparing(TrashedItem::deletedAt)
                .reversed()
                .thenComparing(TrashedItem::type)
                .thenComparingLong(TrashedItem::id));
        return items;
    }

    /**
     * 이 관리자가 휴지통에서 볼 수 있는(그 메뉴의 삭제 권한이 있는) 종류 전부와 종류별 글 수. 휴지통 화면의 종류 필터에 쓴다. 등록한 순서대로, 글이 없는 종류도 낸다.
     */
    @Transactional(readOnly = true)
    public List<TrashedType> types(AdminPrincipal admin) {
        List<TrashedType> result = new ArrayList<>();
        for (ContentType<?> type : types.all()) {
            if (type.trashable() && admin.has(type.menu(), PermissionAction.DELETE)) {
                result.add(new TrashedType(type.type(), label(type), tables.countTrashed(type)));
            }
        }
        return result;
    }

    /** 이 관리자가 휴지통에서 글을 볼 수 있는지: 삭제 권한을 가진 종류가 하나라도 있다. */
    public boolean usable(AdminPrincipal admin) {
        return types.all()
                .stream()
                .anyMatch(type -> type.trashable() && admin.has(type.menu(), PermissionAction.DELETE));
    }

    private String label(ContentType<?> type) {
        String label = messages.getMessage(type.labelKey(), null, type.type(), KaslLocales.ADMIN_LOCALE);
        return label == null ? type.type() : label;
    }

    /**
     * 휴지통 종류를 찾는다. 권한 검사(그 메뉴의 {@code DELETE})는 부르는 쪽이 이 값의 {@code menu()}로 한다.
     *
     * @throws NotFoundException
     *             없는 종류이거나 휴지통을 쓰지 않는 종류일 때
     */
    public ContentType<?> requireType(String type) {
        return types.find(type)
                .filter(ContentType::trashable)
                .orElseThrow(NotFoundException::new);
    }

    /**
     * 휴지통의 글을 되돌린다. 공개 상태는 옮길 때 내린 그대로다(숨김이나 임시). 휴지통에 있는 동안 같은 언어의 번역을 새로 만들었으면 번역 묶음에서 떼어 따로 되돌린다.
     *
     * @throws NotFoundException
     *             휴지통에 그 글이 없을 때
     * @throws SlugConflictException
     *             slug 열을 등록한 종류에서, 그사이 같은 slug의 글이 생겨 되돌릴 수 없을 때
     * @throws ConflictException
     *             그 밖의 고유값 충돌
     */
    public void restore(String typeName, long id) {
        restore(typeName, id, null);
    }

    /**
     * 휴지통의 글을 되돌리면서 slug를 새 값으로 바꾼다. 같은 slug의 글이 그사이 생겨 {@link SlugConflictException}으로 거부된 복구를 다시 할 때 쓴다.
     *
     * @param newSlug
     *            새 slug(소문자·숫자와 그 사이의 붙임표, {@value #MAX_SLUG_LENGTH}자 이하). {@code null}이면 그대로 되돌린다
     * @throws InvalidInputException
     *             slug 열을 등록하지 않은 종류에 slug를 주었거나 형식이 맞지 않을 때({@code errors[].field}는 {@code slug})
     * @throws SlugConflictException
     *             새 slug도 이미 쓰이고 있을 때
     * @throws ConflictException
     *             영구 삭제를 요청했지만 신고 처리가 끝나지 않아 남겨 둔 글일 때(복구할 수 없다)
     */
    public void restore(String typeName, long id, @Nullable String newSlug) {
        ContentType<?> type = requireType(typeName);
        TrashedRow row = tables.findTrashed(type, id)
                .orElseThrow(NotFoundException::new);
        if (purges.isHeld(Owner.of(type.type(), id))) {
            throw new ConflictException(PURGE_HELD);
        }
        String slug = newSlug == null ? null : newSlug.strip();
        if (slug != null) {
            if (type.slugColumn() == null) {
                throw InvalidInputException.of("slug", "kasl.trash.error.slug-unsupported");
            }
            if (slug.length() > MAX_SLUG_LENGTH || !SLUG.matcher(slug)
                    .matches()) {
                throw InvalidInputException.of("slug", "kasl.trash.error.slug-invalid");
            }
        }
        try {
            tables.restore(type, id, clock.instant(), slug);
        } catch (DataIntegrityViolationException e) {
            String taken = slug != null ? slug : row.slug();
            if (type.slugColumn() != null && taken != null) {
                throw new SlugConflictException(taken);
            }
            throw new ConflictException("kasl.trash.error.restore-conflict");
        }
        boolean leftTranslations = type.publishable() && tables.leaveTakenTranslationGroup(type, id);
        // 행을 고친 뒤에 다시 본다: 같은 순간의 영구 삭제 요청이 먼저 남겨 뒀으면 되돌린다
        if (purges.isHeld(Owner.of(type.type(), id))) {
            throw new ConflictException(PURGE_HELD);
        }
        if (!type.publishable() && ownerTypes.find(type.type())
                .isPresent()) {
            // 공개 상태가 없는 종류(정렬 목록형 등)는 휴지통에 없는 동안 공개다.
            files.setOwnerVisibility(Owner.of(type.type(), id), OwnerVisibility.PUBLIC);
        }
        AuditEntry.Builder entry = AuditEntry.builder(ContentAuditAction.RESTORE)
                .target(type.type(), id, row.title());
        if (slug != null) {
            entry.detail("slug_changed", true);
        }
        if (leftTranslations) {
            entry.detail("translation_group_left", true);
        }
        auditLog.record(entry.build());
    }

    /**
     * 목록의 한 쪽에 관리자의 영구 삭제 답을 채운다. 쪽에 든 글만 묻는다.
     */
    public List<TrashedItem> withPurgeChecks(List<TrashedItem> page) {
        return page.stream()
                .map(item -> item.purgeHeldAt() != null
                        ? item
                        : item.withPurgeCheck(purges.adminPurgeCheck(Owner.of(item.type(), item.id()))))
                .toList();
    }

    /**
     * 까닭 없이 영구 삭제한다({@link #purge(String, long, String)}에 까닭 {@code null}). 근거가 "기타"인 자동 삭제 보류가 걸린 글은 400이다.
     */
    public PurgeOutcome purge(String typeName, long id) {
        return purge(typeName, id, null);
    }

    /**
     * 휴지통의 글을 영구 삭제한다. 되돌릴 수 없다(최고관리자 전용). 확인 장치가 막으면(그 글이나 그 글의 댓글에 처리 중인 신고가 있다) 지우지 않고 남겨 두며, 신고 처리가 끝나면 영구 삭제된다.
     * 지우기 전에 확인 장치에 관리자의 영구 삭제를 확인한다: 근거가 "기타"인 자동 삭제 보류가 걸린 글은 까닭을 받아 감사 로그에 남긴 뒤 지운다. 근거가 영장·법원 명령, 법령상 보존 의무인 보류는 걸
     * 때 사본을 떠 두었으므로 막지 않는다.
     *
     * @param reason
     *            관리자가 적은 까닭(근거가 "기타"인 보류가 걸린 글에 꼭 필요하다). 없으면 {@code null}
     * @return 지웠는지, 남겨 뒀는지
     * @throws NotFoundException
     *             휴지통에 그 글이 없을 때
     * @throws ConflictException
     *             이미 영구 삭제를 요청해 남겨 둔 글일 때
     */
    public PurgeOutcome purge(String typeName, long id, @Nullable String reason) {
        ContentType<?> type = requireType(typeName);
        TrashedRow row = tables.findTrashed(type, id)
                .orElseThrow(NotFoundException::new);
        if (purges.isHeld(Owner.of(type.type(), id))) {
            throw new ConflictException(PURGE_HELD);
        }
        purges.confirmAdminPurge(Owner.of(type.type(), id), reason);
        PurgeStep step = purge(type, row, null, "manual", ContentPurgeCause.ADMIN);
        if (step == PurgeStep.GONE) {
            // 읽은 뒤에 다른 요청이 복구했다: 휴지통에 없는 글이다.
            throw new NotFoundException();
        }
        return step == PurgeStep.HELD ? PurgeOutcome.HELD : PurgeOutcome.PURGED;
    }

    /** 보관 기간을 세기 시작하는 때: 휴지통에 넣은 때, 그 뒤에 복원했으면 복원한 때({@link #restartRetention}). */
    private static Instant retentionStart(TrashedRow row, @Nullable Instant restartedAt) {
        return restartedAt == null || restartedAt.isBefore(row.deletedAt()) ? row.deletedAt() : restartedAt;
    }

    /**
     * 지금 휴지통에 있는 글의 보관 기간을 지금부터 다시 잰다. 복원 뒤 다시 적용의 마무리에서만 쓴다. 백업 뒤에 되살린 글은 복원으로 휴지통에 돌아오는데, 되살렸다는 것은 알 수 없다(여는 변경이라 다시
     * 적용 기록에 없다). 넣은 때부터 세면 그 글을 그날 밤 되돌릴 수 없게 지운다.
     *
     * <p>
     * 늦추는 것은 보관 기간이 지나서 지우는 것({@link #purgeExpired})뿐이다. 이미 영구 삭제를 요청해 남겨 둔 글은 확인 장치가 풀리면 바로 지우고, 다시 적용 기록에 있는 영구 삭제와
     * 관리자의 영구 삭제도 기다리지 않는다. 회원 탈퇴 때의 삭제는 휴지통을 거치지 않는다.
     */
    public void restartRetention() {
        tables.restartTrashRetention(clock.instant());
    }

    /**
     * 보관 기간이 지난 휴지통 글을 영구 삭제한다. 예약 작업이 부른다. 확인 장치가 막는 글은 남겨 두고 세지 않는다. 복원한 뒤 보관 기간이 지나기 전에는 아무것도 지우지
     * 않는다({@link #restartRetention}).
     *
     * @return 지운 글의 수
     */
    public int purgeExpired() {
        if (purges.autoPurgePaused()) {
            // 복원으로 사라진 보류를 다시 등록할 때까지 쉰다. 쉬는 날은 처음 물을 때부터 세므로 다른 이유로 돌아가기 전에 묻는다
            return 0;
        }
        Instant cutoff = clock.instant()
                .minus(retention);
        Instant restartedAt = tables.trashRetentionRestartedAt();
        if (restartedAt != null && restartedAt.isAfter(cutoff)) {
            // 복원 전에 넣은 글은 복원한 때부터 세고, 그 뒤에 넣은 글은 더 늦다: 기간이 지난 글이 없다
            return 0;
        }
        int purged = 0;
        for (ContentType<?> type : types.all()) {
            if (!type.trashable()) {
                continue;
            }
            Map<Long, Instant> held = purges.heldOf(type.type());
            for (Long id : tables.trashedBefore(type, cutoff)) {
                if (held.containsKey(id)) {
                    // 이미 영구 삭제를 요청해 남겨 둔 글이다: 신고 처리가 끝나면 지워진다
                    continue;
                }
                TrashedRow row = tables.findTrashed(type, id)
                        .orElse(null);
                // 목록을 읽은 뒤에 복구된 글은 지우지 않는다: 지우는 문장이 보관 기간을 다시 본다.
                if (row != null && purge(type, row, cutoff, "expired", ContentPurgeCause.SYSTEM) == PurgeStep.PURGED) {
                    purged++;
                }
            }
        }
        return purged;
    }

    /**
     * 글을 지우고 파일 연결을 푼다(상태와 관계없이). 복원 뒤 다시 적용에서만 쓴다. 복원된 DB에서 확인 장치가 막으면(처리 중인 신고가 있다) 지우지 않고 휴지통에 넣어 남겨 둔다.
     *
     * @return 지웠거나 남겨 뒀으면 {@code true}, 없는 글이거나 이미 남겨 둔 글이면 {@code false}
     */
    public boolean purgeForReplay(ContentType<?> type, long id) {
        Owner owner = Owner.of(type.type(), id);
        if (!tables.exists(type, id) || purges.isHeld(owner)) {
            return false;
        }
        if (type.trashable() && purges.hold(owner, ContentPurgeCause.REPLAY)) {
            Instant now = clock.instant();
            if (type.publishable()) {
                tables.unpublish(type, id, PublishStatus.HIDDEN, now);
            }
            tables.markTrashed(type, id, now);
            closeFiles(type, id);
            tables.clearBlocked(type.type(), id);
            return true;
        }
        if (tables.delete(type, id) == 0) {
            return false;
        }
        unlinkFiles(type, id);
        deleteViewCount(type, id);
        tags.delete(Owner.of(type.type(), id));
        auditLog.record(AuditEntry.builder(ContentAuditAction.PURGE)
                .target(type.type(), id)
                .detail("reason", "replay")
                .build());
        return true;
    }

    /**
     * 글을 휴지통으로 옮긴다(공개·예약 중이면 내리고). 복원 뒤 다시 적용에서만 쓴다.
     *
     * @return 옮겼으면 {@code true}, 없거나 이미 휴지통에 있으면 {@code false}
     */
    public boolean trashForReplay(ContentType<?> type, long id) {
        Instant now = clock.instant();
        if (type.publishable()) {
            tables.unpublish(type, id, PublishStatus.HIDDEN, now);
        }
        if (tables.markTrashed(type, id, now) == 0) {
            return false;
        }
        closeFiles(type, id);
        auditLog.record(AuditEntry.builder(ContentAuditAction.TRASH)
                .target(type.type(), id)
                .detail("reason", "replay")
                .build());
        return true;
    }

    /**
     * 휴지통의 글을 지우고 딸린 것을 정리한다. 행을 지우는 문장이 "아직 휴지통에 있는가"(와 보관 기간)를 다시 보므로, 읽은 뒤에 복구된 글은 지우지 않고 아무것도 남기지 않는다.
     *
     * <p>
     * 지우기 전에 확인 장치에 묻는다. 장치가 자기 행(신고)을 먼저 잠그도록 글의 행을 건드리기 전에 묻고, 막으면 행·파일·조회수·태그를 그대로 둔다(댓글 묶음 같은 딸린 것의 정리는
     * {@link ContentPurges#hold}가 알린다). 휴지통의 영구 삭제는 본인의 삭제가 아니다(관리자의 영구 삭제, 보관 기간 만료, 다시 적용): 근거가 "기타"인 자동 삭제 보류도 막는다.
     * 영구 삭제의 요청은 닫는 변경이라 이때도 다시 적용 기록을 남긴다: 복원 뒤에 같은 판단을 다시 한다.
     */
    private PurgeStep purge(ContentType<?> type, TrashedRow row, @Nullable Instant cutoff, String reason,
            ContentPurgeCause cause) {
        Owner owner = Owner.of(type.type(), row.id());
        if (purges.hold(owner, cause)) {
            if (tables.lockTrashed(type, row.id(), cutoff) == 0) {
                // 장치에 묻는 사이에 복구됐다: 남겨 둔 것까지 모두 되돌린다
                throw new ConflictException();
            }
            tables.clearBlocked(type.type(), row.id());
            replayLog.record(REPLAY_PURGE, ReplayTarget.of(type.type(), row.id()), Map.of());
            return PurgeStep.HELD;
        }
        if (tables.deleteTrashed(type, row.id(), cutoff) == 0) {
            return PurgeStep.GONE;
        }
        cleanUpPurged(type, row, reason);
        return PurgeStep.PURGED;
    }

    /** 지운 글의 딸린 것을 정리한다. {@code reason}이 없으면 감사 기록을 남기지 않는다(부른 쪽이 남긴다). */
    private void cleanUpPurged(ContentType<?> type, TrashedRow row, @Nullable String reason) {
        tables.clearBlocked(type.type(), row.id());
        unlinkFiles(type, row.id());
        deleteViewCount(type, row.id());
        tags.delete(Owner.of(type.type(), row.id()));
        aiAssistMarks.ifAvailable(marks -> marks.clear(Owner.of(type.type(), row.id())));
        purges.purged(Owner.of(type.type(), row.id()));
        replayLog.record(REPLAY_PURGE, ReplayTarget.of(type.type(), row.id()), Map.of());
        if (reason != null) {
            auditLog.record(AuditEntry.builder(ContentAuditAction.PURGE)
                    .target(type.type(), row.id(), row.title())
                    .detail("reason", reason)
                    .build());
        }
    }

    // ---- 남겨 둔 글 (HeldPurgeHandler) ----

    /** 휴지통을 쓰는 종류의 남겨 둔 글은 휴지통이 맡는다. */
    @Override
    public boolean handles(String type) {
        return types.find(type)
                .filter(ContentType::trashable)
                .isPresent();
    }

    /** 확인 장치가 모두 풀렸다: 남겨 둔 글의 영구 삭제를 마무리한다. 감사 기록은 {@link ContentPurges#release}가 남긴다. */
    @Override
    public boolean finishPurge(Owner owner) {
        Optional<ContentType<?>> type = types.find(owner.type())
                .filter(ContentType::trashable);
        if (type.isEmpty()) {
            return false;
        }
        Optional<TrashedRow> row = tables.findTrashed(type.get(), owner.id());
        if (row.isEmpty() || tables.deleteTrashed(type.get(), owner.id(), null) == 0) {
            return false;
        }
        cleanUpPurged(type.get(), row.get(), null);
        return true;
    }

    /** 남겨 둔 글의 제목과 본문(HTML 열의 글자만). */
    @Override
    @Transactional(readOnly = true)
    public @Nullable HeldPurgeContent heldContent(Owner owner) {
        Optional<ContentType<?>> type = types.find(owner.type())
                .filter(ContentType::trashable);
        if (type.isEmpty()) {
            return null;
        }
        Optional<TrashedRow> row = tables.findTrashed(type.get(), owner.id());
        if (row.isEmpty()) {
            return null;
        }
        List<String> texts = tables.htmlValues(type.get(), owner.id())
                .stream()
                .map(html -> Jsoup.parse(html)
                        .text())
                .filter(text -> !text.isBlank())
                .toList();
        return new HeldPurgeContent(row.get()
                .title(), texts.isEmpty() ? null : String.join("\n\n", texts));
    }

    /** 영구 삭제한 글의 조회수를 지운다. 조회수를 쓰지 않는 종류면 지울 행이 없을 뿐이다. */
    private void deleteViewCount(ContentType<?> type, long id) {
        viewCounts.ifAvailable(counts -> counts.delete(Owner.of(type.type(), id)));
    }

    private void closeFiles(ContentType<?> type, long id) {
        if (ownerTypes.find(type.type())
                .isPresent()) {
            files.setOwnerVisibility(Owner.of(type.type(), id), OwnerVisibility.PRIVATE);
        }
    }

    private void unlinkFiles(ContentType<?> type, long id) {
        if (ownerTypes.find(type.type())
                .isPresent()) {
            files.unlinkAll(Owner.of(type.type(), id));
        }
    }
}

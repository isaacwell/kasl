package org.example.demo.openpost;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.exposure.ExposureDeletion;
import dev.isaacwell.kasl.exposure.ExposureSource;
import dev.isaacwell.kasl.exposure.Exposures;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.PublicImage;
import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.member.MemberBodies;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.member.MemberImages;
import dev.isaacwell.kasl.member.MemberLookup;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.MemberUploads;
import dev.isaacwell.kasl.member.WithdrawalNotice;
import dev.isaacwell.kasl.moderation.AuthorDisclosure;
import dev.isaacwell.kasl.moderation.ReportEditPolicy;
import dev.isaacwell.kasl.moderation.ReportEdits;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.moderation.ReportMeasureContext;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.privacy.WithdrawnContent;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.publishing.ContentVisibility;
import dev.isaacwell.kasl.publishing.HeldPurgeHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.web.RssItem;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.example.demo.openpost.OpenPostDtos.OpenPostDetail;
import org.example.demo.openpost.OpenPostDtos.OpenPostHiddenNotice;
import org.example.demo.openpost.OpenPostDtos.OpenPostItem;
import org.example.demo.openpost.OpenPostDtos.OpenPostMeasure;
import org.example.demo.openpost.OpenPostDtos.OpenPostMine;
import org.example.demo.openpost.OpenPostDtos.OpenPostMineItem;
import org.example.demo.openpost.OpenPostDtos.OpenPostRequest;
import org.example.demo.openpost.OpenPostRepository.Row;
import org.jspecify.annotations.Nullable;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 이야기 견본의 업무 규칙. 탈퇴와 보호자 동의({@link MemberContentHandler}), 신고 대상({@link ReportTarget}), 남겨 둔 글의
 * 마무리({@link HeldPurgeHandler}), 탈퇴한 회원의 글 삭제 요구({@link WithdrawnContent})를 함께 구현한다.
 *
 * <p>
 * <b>회원만 열람하는 글({@code memberpost})과 다른 것</b>
 * <ul>
 * <li>파일도 공개한다. 공개 파일의 주소는 로그인 없이 열리고 캐시에 저장되므로, 글을 숨기는 것만으로는 이미지가 차단되지 않는다. <b>글의 상태를 변경하는 모든 메소드가 같은 트랜잭션에서
 * {@link #syncFiles}를 호출한다.</b> 글마다 호출하는 값을 계산하지 않고, 변경한 행을 다시 읽어 {@link Row#open()} 하나로 정한다: 신고로 숨긴 글의 개인정보 노출 숨김을 해제할
 * 때처럼 이유가 둘이면 하나를 해제해도 비공개로 남아야 한다.
 * <li>공개 응답은 로그인 여부와 관계없이 같다. 작성자에게만 보낼 값은 내 글({@link #getMine})에 둔다.
 * </ul>
 */
@Service
public class OpenPostService implements MemberContentHandler, ReportTarget, HeldPurgeHandler, WithdrawnContent {

    /** 다시 적용 기록의 종류: 글을 삭제했다. */
    static final String REPLAY_DELETE = "open-post.delete";

    /** 탈퇴 화면의 안내: 남긴 글은 탈퇴한 뒤에도 누구나 열람할 수 있다. */
    static final String WITHDRAWAL_KEY = "site.open-post.withdrawal.public";

    private static final Pattern PATH = Pattern.compile("^" + OpenPostFeature.PAGE + "/(\\d{1,18})/?(?:[?#].*)?$");

    private final OpenPostRepository repository;

    private final OpenPostContents contents;

    private final StoredFiles files;

    private final MemberUploads uploads;

    private final MemberLookup members;

    private final MemberBodies bodies;

    private final MemberImages images;

    private final ReplayLog replayLog;

    private final ContentPurges purges;

    private final ReportLookup reports;

    private final ReportEdits reportEdits;

    private final Exposures exposures;

    private final Clock clock;

    OpenPostService(OpenPostRepository repository, OpenPostContents contents, StoredFiles files, MemberUploads uploads,
            MemberLookup members, MemberBodies bodies, MemberImages images, ReplayLog replayLog, ContentPurges purges,
            ReportLookup reports, ReportEdits reportEdits, Exposures exposures, Clock clock) {
        this.repository = repository;
        this.contents = contents;
        this.files = files;
        this.uploads = uploads;
        this.members = members;
        this.bodies = bodies;
        this.images = images;
        this.replayLog = replayLog;
        this.purges = purges;
        this.reports = reports;
        this.reportEdits = reportEdits;
        this.exposures = exposures;
        this.clock = clock;
    }

    private static Owner owner(long id) {
        return OpenPostContents.owner(id);
    }

    /** 회원의 이미지 업로드를 사용하는 사이트인지. */
    boolean uploadsEnabled() {
        return uploads.enabled();
    }

    /**
     * 글의 현재 상태에 맞춰 파일을 공개하거나 비공개로 변경한다. 글을 숨기거나 해제하거나 삭제한 뒤, 같은 트랜잭션에서 호출한다. 비공개로 변경한 파일은 커밋한 뒤 코어가 캐시에서 삭제한다. 삭제한 글은
     * 비공개다.
     */
    private void syncFiles(long id) {
        boolean open = repository.findRow(id)
                .filter(Row::open)
                .isPresent();
        files.setOwnerVisibility(owner(id), open ? OwnerVisibility.PUBLIC : OwnerVisibility.PRIVATE);
    }

    // ---- 공개 ----

    /**
     * 공개 목록(최근 글부터). 숨긴 글은 자리를 남겨 숨긴 사실만 알리고(정보통신망법 제44조의2 ②), 삭제한 글과 "보호자 동의 필요" 회원의 글은 제외한다.
     */
    @Transactional(readOnly = true)
    public PageResponse<OpenPostItem> list(PageRequestParams page) {
        List<Row> rows = repository.listPlaces(page.size(), page.offset());
        List<Row> open = rows.stream()
                .filter(Row::open)
                .toList();
        Map<Long, String> nicknames = members.nicknames(open.stream()
                .map(Row::memberId)
                .filter(Objects::nonNull)
                .toList());
        // 공개된 글의 이미지만 조회한다: publicImages는 글을 숨겼는지 확인하지 않는다
        Map<Owner, List<PublicImage>> covers = files.publicImages(open.stream()
                .map(row -> owner(row.id()))
                .toList(), OpenPostContents.COVER);
        List<OpenPostItem> items = rows.stream()
                .map(row -> row.open()
                        ? new OpenPostItem(row.id(), row.title(), row.memberId() == null
                                ? null
                                : nicknames.get(row.memberId()), first(covers.getOrDefault(owner(row.id()), List.of())),
                                null, row.createdAt(), row.editedAt())
                        : new OpenPostItem(row.id(), null, null, null, placeMeasure(row), row.createdAt(), null))
                .toList();
        return PageResponse.of(items, page, repository.countPlaces());
    }

    /**
     * 공개된 글 하나. 숨긴 글은 숨긴 사실만 돌려준다: 제목, 내용, 작성자, 이미지가 없다.
     *
     * @throws NotFoundException
     *             없거나 삭제한 글, "보호자 동의 필요" 회원의 글일 때
     */
    @Transactional(readOnly = true)
    public OpenPostDetail get(long id, Locale locale) {
        Row row = repository.findRow(id)
                .filter(found -> !found.authorHidden())
                .orElseThrow(NotFoundException::new);
        if (!row.open()) {
            String basis = row.measure() == OpenPostMeasure.BLOCKED
                    ? reports.legalBlockBasis(OpenPostFeature.TYPE, id)
                            .orElse(null)
                    : null;
            return new OpenPostDetail(id, null, null, null, null, placeMeasure(row), basis, row.createdAt(), null);
        }
        return new OpenPostDetail(id, row.title(), bodies.render(owner(id), row.body(), locale), nickname(row
                .memberId()), first(files.publicImages(owner(id), OpenPostContents.COVER)), null, null, row.createdAt(),
                row.editedAt());
    }

    /** 숨긴 글의 자리에 표시할 사실: 신고로 조치했으면 그 조치, 아니면 관리자가 숨긴 것. */
    private static OpenPostMeasure placeMeasure(Row row) {
        OpenPostMeasure measure = row.measure();
        return measure == null ? OpenPostMeasure.HIDDEN : measure;
    }

    /** sitemap에 넣을 글: 내용까지 공개된 글만. */
    @Transactional(readOnly = true)
    List<SitemapItem> sitemap() {
        return repository.listOpen(SITEMAP_MAX)
                .stream()
                .map(row -> new SitemapItem(row.id(), row.editedAt() == null ? row.createdAt() : row.editedAt()))
                .toList();
    }

    /** sitemap 파일 하나에 넣을 수 있는 주소의 수를 넘지 않게 하는 상한. */
    private static final int SITEMAP_MAX = 10_000;

    /** RSS에 넣을 글: 내용까지 공개된 글만. */
    @Transactional(readOnly = true)
    List<RssItem> feed(int limit) {
        return repository.listOpen(limit)
                .stream()
                .map(row -> new RssItem(publicPath(row.id()), row.title(), RssItem.summaryOf(row.body()), row
                        .createdAt(), List.of()))
                .toList();
    }

    private static @Nullable PublicImage first(List<PublicImage> found) {
        return found.isEmpty() ? null : found.getFirst();
    }

    /** 작성자의 현재 닉네임. 탈퇴한 회원이면 {@code null}. */
    private @Nullable String nickname(@Nullable Long memberId) {
        return memberId == null
                ? null
                : members.nicknames(List.of(memberId))
                        .get(memberId);
    }

    // ---- 작성자 ----

    /** 로그인한 회원이 작성한 글인지. 공개 화면이 [내 글 관리]와 [신고] 가운데 무엇을 표시할지 정한다. */
    @Transactional(readOnly = true)
    public boolean isMine(MemberPrincipal member, long id) {
        return repository.findRow(id)
                .filter(row -> !row.authorHidden() && row.writtenBy(member))
                .isPresent();
    }

    /** 내 글 목록(최근 글부터). */
    @Transactional(readOnly = true)
    public PageResponse<OpenPostMineItem> mine(MemberPrincipal member, PageRequestParams page) {
        List<OpenPostMineItem> items = repository.listByMember(member.id(), page.size(), page.offset())
                .stream()
                .map(row -> new OpenPostMineItem(row.id(), ownTitle(row), row.measure(), row.measureUnread(),
                        row.exposureHidden(), row.exposureHidden() && hiddenNotice(row.id()).authorEditedAt() != null,
                        row.createdAt(), row.editedAt()))
                .toList();
        return PageResponse.of(items, page, repository.countByMember(member.id()));
    }

    /**
     * 작성자에게 표시할 제목. 숨긴 글이 여럿이면 제목 없이는 어느 글인지 알 수 없다. 불법촬영물등으로 신고된 글은 제목도 피해일 수 있어 작성자에게도 표시하지 않는다.
     */
    private @Nullable String ownTitle(Row row) {
        if (row.measure() == null) {
            return row.title();
        }
        return row.measure() == OpenPostMeasure.BLOCKED && !reports.hasPendingIllegalFilmingReport(OpenPostFeature.TYPE,
                row.id()) ? row.title() : null;
    }

    /**
     * 내 글 하나. 조치된 글은 내용 대신 조치 내역을 돌려준다. 조치 내역은 저장해 두지 않고 매번 신고 모듈에서 조회한다: 작성자에게 알려도 되는 범위가 나중에 줄어들 수 있다.
     *
     * @throws NotFoundException
     *             없거나 삭제한 글, 다른 회원의 글일 때
     */
    @Transactional(readOnly = true)
    public OpenPostMine getMine(MemberPrincipal member, long id, Locale locale) {
        Row row = repository.findRow(id)
                .filter(found -> !found.authorHidden() && found.writtenBy(member))
                .orElseThrow(NotFoundException::new);
        boolean measured = row.measure() != null;
        return new OpenPostMine(id, ownTitle(row), measured
                ? null
                : bodies.render(owner(id), row.body(), locale),
                measured ? null : first(files.signedImages(owner(id), OpenPostContents.COVER)), row.measure(), reports
                        .authorMeasures(OpenPostFeature.TYPE, id),
                row.measureUnread(), row.exposureHidden() ? hiddenNotice(id) : null, row.createdAt(), row.editedAt(),
                measured ? null : bodies.forEdit(owner(id), row.body()),
                measured
                        ? null
                        : images.forEdit(owner(id), OpenPostContents.COVER)
                                .stream()
                                .findFirst()
                                .orElse(null),
                row.version());
    }

    private OpenPostHiddenNotice hiddenNotice(long id) {
        return exposures.hiddenNotice(owner(id))
                .map(notice -> new OpenPostHiddenNotice(notice.found(), notice.authorEditedAt()))
                .orElse(new OpenPostHiddenNotice(List.of(), null));
    }

    /** 작성자가 조치 안내를 확인했다. */
    @Transactional
    public void confirmMeasures(MemberPrincipal member, long id) {
        Row row = lockOwn(member, id);
        if (row.measureUnread()) {
            repository.setMeasureUnread(id, false);
        }
    }

    private Row lockOwn(MemberPrincipal member, long id) {
        return repository.lockRow(id)
                .filter(row -> row.writtenBy(member))
                .orElseThrow(NotFoundException::new);
    }

    /**
     * 글을 등록한다. 등록하면 바로 누구나 열람할 수 있으므로 저장하기 전에 개인정보 노출 검사를 거친다.
     *
     * @throws dev.isaacwell.kasl.exposure.ExposureWarningException
     *             확인하지 않은 글에 개인정보로 보이는 값이 있을 때
     */
    @Transactional
    public OpenPostMine create(MemberPrincipal member, OpenPostRequest request, Locale locale) {
        String title = request.title()
                .strip();
        long id = repository.insert(member.id(), title, clock.instant());
        SavedBody body = saveContent(member, id, request);
        exposures.checkWrite(owner(id), contents.exposureFields(id, title, body.html()));
        repository.fillBody(id, body);
        // 새 글의 파일은 비공개로 시작한다
        syncFiles(id);
        return getMine(member, id, locale);
    }

    /** 본문과 대표 이미지를 저장한다. 새로 붙이는 이미지는 이 회원이 업로드한 것이어야 한다. */
    private SavedBody saveContent(MemberPrincipal member, long id, OpenPostRequest request) {
        SavedBody body = bodies.save(member, owner(id), request.body());
        if (body.isEmpty()) {
            throw new InvalidInputException(List.of(FieldMessage.of("body.html", "kasl.validation.required")));
        }
        images.save(member, owner(id), OpenPostContents.COVER, "cover", request.cover() == null
                ? List.of()
                : List.of(request.cover()));
        return body;
    }

    /**
     * 내 글을 수정한다. 처리 중인 신고가 있거나 조치된 글은 수정하지 않는다. 개인정보 노출로 숨긴 글은 수정할 수 있고, 관리자가 확인해 해제할 때까지 숨긴 상태로 둔다.
     *
     * @throws NotFoundException
     *             없거나 삭제한 글일 때
     * @throws ForbiddenException
     *             다른 회원의 글일 때
     * @throws ReportEdits.Blocked
     *             처리 중인 신고가 있을 때(409 {@code under-report})
     * @throws OpenPostLockedException
     *             조치되었거나 보호자 동의를 기다리는 글일 때
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 곳에서 먼저 수정했을 때
     */
    @Transactional
    public OpenPostMine update(MemberPrincipal member, long id, OpenPostRequest request, Locale locale) {
        bodies.requireSameWriter(member, request.body());
        Row row = repository.lockRow(id)
                .orElseThrow(NotFoundException::new);
        if (!row.writtenBy(member)) {
            throw new ForbiddenException();
        }
        reportEdits.check(this, id, ReportEdits.Editor.AUTHOR);
        if (row.measure() == OpenPostMeasure.REMOVED) {
            throw new OpenPostLockedException(OpenPostFeature.REMOVED_KEY);
        }
        if (row.measure() == OpenPostMeasure.BLOCKED) {
            throw new OpenPostLockedException(reports.legalBlockBasis(OpenPostFeature.TYPE, id)
                    .isPresent() ? OpenPostFeature.LEGAL_BLOCKED_KEY : OpenPostFeature.BLOCKED_KEY);
        }
        if (row.authorHidden()) {
            throw new OpenPostLockedException(OpenPostFeature.GUARDIAN_KEY);
        }
        if (request.version() == null || request.version() != row.version()) {
            throw new ConflictException();
        }
        String title = request.title()
                .strip();
        SavedBody body = saveContent(member, id, request);
        Map<String, String> fields = contents.exposureFields(id, title, body.html());
        if (row.exposureHidden()) {
            exposures.checkAuthorEdit(owner(id), fields);
        } else {
            exposures.checkWrite(owner(id), fields);
        }
        // 새로 붙인 파일은 글의 공개 범위를 이어받으므로 여기서는 변경하지 않는다
        repository.updateContent(id, title, body, clock.instant());
        return getMine(member, id, locale);
    }

    /**
     * 내 글을 삭제한다. 처리 중인 신고가 있으면 숨기기만 하고 신고 처리가 끝난 뒤 삭제한다. 응답과 화면은 같다.
     *
     * @throws ForbiddenException
     *             다른 회원의 글일 때
     */
    @Transactional
    public void delete(MemberPrincipal member, long id) {
        Row row = repository.findRow(id)
                .orElseThrow(NotFoundException::new);
        if (!row.writtenBy(member)) {
            throw new ForbiddenException();
        }
        deleteAsAuthor(id);
    }

    private void deleteAsAuthor(long id) {
        deleteOrHold(id);
        // 휴지통 없이 삭제하므로 백업에서 복원하면 되살아난다: 복원한 뒤 다시 삭제하도록 기록한다(글의 id만)
        replayLog.record(REPLAY_DELETE, ReplayTarget.of(OpenPostFeature.TYPE, id), Map.of());
    }

    /**
     * 복원 뒤 다시 적용: 백업한 뒤에 삭제한 글을 다시 삭제한다.
     *
     * @return 삭제했으면 참, 이미 없는 글이면 거짓
     */
    @Transactional
    public boolean deleteForReplay(long id) {
        return repository.findRow(id)
                .isPresent() && deleteOrHold(id);
    }

    private boolean deleteOrHold(long id) {
        if (!holdForAuthorDeletion(id)) {
            return deleteRow(id);
        }
        boolean hidden = repository.hideForDeletion(id, clock.instant());
        // 내용은 신고 처리를 위해 남지만 이미지 주소는 지금 차단한다
        syncFiles(id);
        return hidden;
    }

    /** 작성자의 삭제를 신고 모듈에 알리고 남겨 두어야 하는지 확인한다. 참이면 내용을 남긴다. */
    private boolean holdForAuthorDeletion(long id) {
        reports.holdDeletion(OpenPostFeature.TYPE, id, ReportLookup.DeletionCause.AUTHOR);
        return purges.hold(owner(id), ContentPurgeCause.AUTHOR);
    }

    private boolean deleteRow(long id) {
        files.unlinkAll(owner(id));
        purges.purged(owner(id));
        return repository.delete(id);
    }

    // ---- 개인정보 노출 점검 (OpenPostExposureSource) ----

    /** 점검할 글: 내용이 공개된 글의 제목과 본문. */
    @Transactional(readOnly = true)
    List<ExposureSource.Item> exposureScan(long afterId, int limit) {
        return repository.exposureScan(afterId, limit)
                .stream()
                .map(row -> new ExposureSource.Item(row.id(), row.title(), contents.exposureFields(row.id(), row
                        .title(), row.body())))
                .toList();
    }

    /** 숨긴 글의 현재 상태. */
    @Transactional(readOnly = true)
    ExposureSource.TargetState exposureState(long id) {
        return repository.findRow(id)
                .map(row -> row.exposureHidden()
                        ? ExposureSource.TargetState.HIDDEN
                        : ExposureSource.TargetState.VISIBLE)
                .orElse(ExposureSource.TargetState.GONE);
    }

    /**
     * 개인정보 노출로 숨긴다.
     *
     * @throws NotFoundException
     *             없는 글이거나 이미 숨긴 글일 때
     */
    @Transactional
    public void hideForExposure(long id) {
        if (!repository.setExposureHidden(id, true)) {
            throw new NotFoundException();
        }
        syncFiles(id);
    }

    /**
     * 개인정보 노출로 숨긴 것을 해제한다.
     *
     * @throws ConflictException
     *             숨긴 글이 아닐 때
     */
    @Transactional
    public void unhideForExposure(long id) {
        if (!repository.setExposureHidden(id, false)) {
            throw new ConflictException();
        }
        syncFiles(id);
    }

    /** 점검 화면에서 관리자가 읽을 제목과 본문. 삭제했거나 신고로 조치한 글이면 {@code null}. */
    @Transactional(readOnly = true)
    public ExposureDeletion.@Nullable Content exposureContent(long id) {
        return repository.findRow(id)
                .filter(row -> row.measure() == null && !row.authorHidden())
                .map(row -> new ExposureDeletion.Content(row.title(), reviewText(id, row.body())))
                .orElse(null);
    }

    /** 글을 작성한 회원과 작성 일시. 탈퇴한 회원의 글이거나 없는 글이면 {@code null}. */
    @Transactional(readOnly = true)
    public ExposureDeletion.@Nullable Author exposureAuthor(long id) {
        Row row = repository.findRow(id)
                .orElse(null);
        Long memberId = row == null ? null : row.memberId();
        return row == null || memberId == null ? null : new ExposureDeletion.Author(memberId, row.createdAt());
    }

    /**
     * 개인정보 노출로 숨긴 글을 관리자가 삭제한다. 처리 중인 신고와 자동 삭제 보류는 호출하기 전에 코어가 확인한다.
     *
     * @throws ConflictException
     *             숨긴 글이 아닐 때
     */
    @Transactional
    public void deleteForExposure(long id) {
        Row row = repository.lockRow(id)
                .orElseThrow(NotFoundException::new);
        if (!row.exposureHidden()) {
            throw new ConflictException();
        }
        deleteRow(id);
        replayLog.record(REPLAY_DELETE, ReplayTarget.of(OpenPostFeature.TYPE, id), Map.of());
    }

    // ---- 탈퇴와 보호자 동의 (MemberContentHandler) ----

    @Override
    public String key() {
        return OpenPostFeature.TYPE;
    }

    /**
     * 탈퇴한 회원과의 연결을 해제한다. 남기기로 한 글은 계속 공개되고 작성자만 "탈퇴한 회원"이 된다. 삭제하기로 한 글은 야간 정리를 기다리지 않고 지금 글과 이미지 주소를 모두 차단한다.
     */
    @Override
    public void detach(long memberId, MemberContentChoice choice) {
        boolean delete = choice == MemberContentChoice.DELETE;
        List<Long> own = delete ? repository.idsByMember(memberId) : List.of();
        for (long id : own) {
            if (holdForAuthorDeletion(id)) {
                repository.markDeleteRequested(id, clock.instant());
            }
        }
        repository.detach(memberId, delete);
        own.forEach(this::syncFiles);
    }

    @Override
    public Set<String> withdrawalNoticeKeys() {
        return Set.of(WITHDRAWAL_KEY);
    }

    /**
     * 글이 있는 회원에게만 안내한다. 회원 자신의 글이라 "모두 삭제"를 선택하면 모두 삭제한다: 선택과 관계없이 남긴다는 안내({@link WithdrawalNotice#keptRegardless})는
     * 단체의 이름으로 게시한 글에만 사용한다.
     */
    @Override
    @Transactional(readOnly = true)
    public List<WithdrawalNotice> withdrawalNotices(long memberId) {
        return repository.countByMember(memberId) == 0 ? List.of() : List.of(WithdrawalNotice.info(WITHDRAWAL_KEY));
    }

    @Override
    public void hideAuthorContent(long memberId) {
        repository.setAuthorHidden(memberId, true);
        repository.idsByMember(memberId)
                .forEach(this::syncFiles);
    }

    @Override
    public void showAuthorContent(long memberId) {
        repository.setAuthorHidden(memberId, false);
        repository.idsByMember(memberId)
                .forEach(this::syncFiles);
    }

    @Override
    @Transactional
    public int purgeDetached() {
        int purged = 0;
        for (long id : repository.purgePendingIds()) {
            // 탈퇴한 뒤에 접수된 신고가 있을 수 있으므로 비우기 직전에 다시 확인한다
            if (purges.hold(owner(id), ContentPurgeCause.AUTHOR)) {
                repository.markDeleteRequested(id, clock.instant());
            } else {
                purgeRow(id);
                purged++;
            }
        }
        return purged;
    }

    private void purgeRow(long id) {
        files.unlinkAll(owner(id));
        purges.purged(owner(id));
        repository.clearContent(id);
    }

    @Override
    public String ownContentNameKey() {
        return OpenPostFeature.NAME_KEY;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OwnContent> ownContent(long memberId, int offset, int limit) {
        return repository.listByMember(memberId, limit, offset)
                .stream()
                .map(row -> {
                    String title = ownTitle(row);
                    return new OwnContent(row.id(), title == null ? "" : OwnContent.summarize(title), row.createdAt());
                })
                .toList();
    }

    @Override
    @Transactional
    public void deleteOwn(long memberId, long id) {
        deleteAsAuthor(repository.findRow(id)
                .filter(row -> Objects.equals(row.memberId(), memberId))
                .orElseThrow(NotFoundException::new)
                .id());
    }

    // ---- 탈퇴한 회원의 글 삭제 요구 (WithdrawnContent) ----

    @Override
    public String labelKey() {
        return OpenPostFeature.NAME_KEY;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Item> find(long id) {
        return repository.findWithdrawn(id)
                .map(row -> new Item(row.id(), row.title(), publicPath(id), row.createdAt(), null, row.erased()));
    }

    @Override
    public Optional<Long> idFromPath(String path) {
        Matcher matcher = PATH.matcher(path);
        return matcher.matches() ? Optional.of(Long.parseLong(matcher.group(1))) : Optional.empty();
    }

    @Override
    public AdminPurgeCheck eraseCheck(long id) {
        return purges.adminPurgeCheck(owner(id));
    }

    @Override
    @Transactional
    public Erasure erase(long id, @Nullable String holdReason) {
        Item item = find(id).orElseThrow(NotFoundException::new);
        if (item.erased()) {
            return Erasure.ERASED;
        }
        purges.confirmAdminPurge(owner(id), holdReason);
        boolean held = purges.hold(owner(id), ContentPurgeCause.ADMIN);
        repository.hideForPurge(id);
        if (held) {
            repository.markDeleteRequested(id, clock.instant());
            syncFiles(id);
        } else {
            purgeRow(id);
        }
        replayLog.record(REPLAY_DELETE, ReplayTarget.of(OpenPostFeature.TYPE, id), Map.of());
        return held ? Erasure.HELD : Erasure.ERASED;
    }

    // ---- 신고 대상 (ReportTarget) ----

    @Override
    public String type() {
        return OpenPostFeature.TYPE;
    }

    @Override
    public String nameKey() {
        return OpenPostFeature.NAME_KEY;
    }

    @Override
    public @Nullable String title(long targetId) {
        return repository.findRow(targetId)
                .map(Row::title)
                .orElse(null);
    }

    /** 누구나 열람하는 글이다: 비회원도 신고할 수 있고, 코어가 파일의 공개를 허용한다. */
    @Override
    public ContentVisibility visibility() {
        return ContentVisibility.publicContent();
    }

    /** 작성자의 수정({@link #update})이 처리 중인 신고를 확인한다. 관리자가 수정하는 경로는 없다. */
    @Override
    public ReportEditPolicy editPolicy() {
        return ReportEditPolicy.guarded();
    }

    @Override
    public boolean exists(long targetId) {
        return repository.findRow(targetId)
                .filter(row -> row.measure() != OpenPostMeasure.REMOVED)
                .isPresent();
    }

    @Override
    public @Nullable Long authorMemberId(long targetId) {
        return repository.authorMemberId(targetId)
                .orElse(null);
    }

    @Override
    public boolean visibleToOthers(long targetId) {
        return repository.findRow(targetId)
                .filter(Row::open)
                .isPresent();
    }

    @Override
    public void block(long targetId) {
        blockNow(targetId);
    }

    @Override
    public void block(long targetId, ReportMeasureContext context) {
        if (blockNow(targetId)) {
            markUnread(targetId, context);
        }
    }

    private boolean blockNow(long id) {
        boolean changed = repository.block(id);
        syncFiles(id);
        return changed;
    }

    @Override
    public void unblock(long targetId) {
        unblockNow(targetId);
    }

    @Override
    public void unblock(long targetId, ReportMeasureContext context) {
        if (unblockNow(targetId)) {
            markUnread(targetId, context);
        }
    }

    private boolean unblockNow(long id) {
        boolean changed = repository.unblock(id);
        syncFiles(id);
        return changed;
    }

    /** 삭제: 내용을 비우고 파일을 삭제한 뒤 삭제한 사실만 남긴다. */
    @Override
    public void remove(long targetId) {
        removeNow(targetId);
    }

    @Override
    public void remove(long targetId, ReportMeasureContext context) {
        if (removeNow(targetId)) {
            markUnread(targetId, context);
        }
    }

    private boolean removeNow(long id) {
        files.unlinkAll(owner(id));
        purges.purged(owner(id));
        boolean changed = repository.markRemoved(id);
        syncFiles(id);
        return changed;
    }

    /**
     * 작성자가 확인하지 않은 조치가 있다고 기록한다. 조치의 상태가 실제로 변경되었을 때만 호출한다: 이미 숨긴 글에 신고가 더 접수된 것까지 표시하면 신고가 여러 건이라는 것이 드러난다.
     *
     * <p>
     * 개별 통지를 하지 않기로 한 조치는 표시하지 않는다. 백업에서 복원한 뒤 다시 적용하는 조치도 새 소식이 아니다. 조치의 사유와 범위는 저장하지 않는다({@link #getMine}이 매번 조회한다).
     */
    private void markUnread(long id, ReportMeasureContext context) {
        if (context.disclosure() != AuthorDisclosure.NOT_NOTIFIED && !context.replay()) {
            repository.setMeasureUnread(id, true);
        }
    }

    /** 다시 적용: 아직 조치하지 않은 글만 숨긴다. */
    @Override
    public boolean blockForReplay(long targetId) {
        return blockNow(targetId);
    }

    /** 다시 적용: 아직 삭제하지 않은 글만 삭제한다. */
    @Override
    public boolean removeForReplay(long targetId) {
        return exists(targetId) && removeNow(targetId);
    }

    /** 신고 처리가 끝났다. 남겨 둔 글이면 코어가 {@link #finishPurge}를 호출한다. */
    @Override
    public void finishDeletion(long targetId) {
        purges.release(owner(targetId));
    }

    /** 남겨 둔 글은 코어가 관리하므로 신고 모듈의 점검에 알릴 것이 없다. */
    @Override
    public List<Long> heldDeletionIds() {
        return List.of();
    }

    @Override
    public @Nullable HeldContent heldContent(long targetId) {
        return repository.findHeld(targetId)
                .map(held -> new HeldContent(nickname(held.memberId()), held.title(), reviewText(targetId, held.body()),
                        contents.signedImages(targetId)
                                .stream()
                                .map(image -> new HeldFile(image.alt(), image.url()))
                                .toList()))
                .orElse(null);
    }

    /** 신고 상세의 미리보기: 글자만인 본문과 이미지의 링크(서명된 임시 주소). */
    @Override
    public @Nullable Preview preview(long targetId) {
        return repository.findRow(targetId)
                .filter(row -> row.measure() != OpenPostMeasure.REMOVED && !row.authorHidden() && !row.exposureHidden())
                .map(row -> new Preview(reviewText(targetId, row.body()), contents.signedImages(targetId)
                        .stream()
                        .map(image -> new PreviewLink(image.alt(), PreviewLinkKind.IMAGE, image.url()))
                        .toList()))
                .orElse(null);
    }

    private String reviewText(long id, String html) {
        return contents.reviewText(id, html, LocaleContextHolder.getLocale());
    }

    @Override
    public String publicPath(long targetId) {
        return OpenPostFeature.PAGE + "/" + targetId;
    }

    /** 글에 언어가 없다: 받는 사람의 언어로 된 화면에서 열린다. */
    @Override
    public Locale pageLocale(long targetId, Locale reader) {
        return reader;
    }

    // ---- 남겨 둔 글의 마무리 (HeldPurgeHandler) ----

    @Override
    public boolean handles(String type) {
        return OpenPostFeature.TYPE.equals(type);
    }

    /** 신고 처리가 모두 끝났다: 작성자가 삭제한 글은 행까지, 탈퇴나 관리자가 삭제한 글은 내용과 파일을 삭제한다. */
    @Override
    @Transactional
    public boolean finishPurge(Owner owner) {
        Optional<Boolean> purgePending = repository.lockHeldPurgePending(owner.id());
        if (purgePending.isEmpty()) {
            return false;
        }
        if (purgePending.get()) {
            purgeRow(owner.id());
        } else {
            deleteRow(owner.id());
        }
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public @Nullable HeldPurgeContent heldContent(Owner owner) {
        return repository.findHeld(owner.id())
                .map(held -> new HeldPurgeContent(held.title(), reviewText(owner.id(), held.body())))
                .orElse(null);
    }

    /** sitemap의 글 하나. */
    record SitemapItem(long id, Instant updatedAt) {
    }
}

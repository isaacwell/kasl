package org.example.demo.memberpost;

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
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.member.MemberBodies;
import dev.isaacwell.kasl.member.MemberBodyRequest;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.member.MemberLookup;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.MemberUploads;
import dev.isaacwell.kasl.moderation.ReportEditPolicy;
import dev.isaacwell.kasl.moderation.ReportEdits;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.privacy.WithdrawnContent;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.publishing.HeldPurgeHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.example.demo.memberpost.MemberPostDtos.MemberPostDetail;
import org.example.demo.memberpost.MemberPostDtos.MemberPostEditRequest;
import org.example.demo.memberpost.MemberPostDtos.MemberPostHiddenNotice;
import org.example.demo.memberpost.MemberPostDtos.MemberPostItem;
import org.example.demo.memberpost.MemberPostDtos.MemberPostMeasure;
import org.example.demo.memberpost.MemberPostDtos.MemberPostRequest;
import org.example.demo.memberpost.MemberPostRepository.Row;
import org.jspecify.annotations.Nullable;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import dev.isaacwell.kasl.publishing.ContentVisibility;

/**
 * 회원 글 견본의 업무 규칙. 회원 모듈의 연결 지점 둘을 함께 구현한다: 탈퇴 처리와 "보호자 동의 필요" 회원의 글 가리기({@link MemberContentHandler}), 신고
 * 대상({@link ReportTarget}).
 *
 * <p>
 * 글은 공개 상태가 없다: 쓰면 바로 회원에게 보인다. 파일의 공개 범위는 처음 그대로 비공개이고, 이미지는 서명된 임시 주소로만 나간다.
 *
 * <p>
 * <b>본문</b>은 편집기로 쓴 HTML이다. 저장과 출력은 회원 모듈의 {@link MemberBodies}로만 한다: 저장할 때와 내보낼 때 정화하고, 새로 넣은 이미지가 그 회원의 것인지 본다. 관리자가
 * 신고와 노출 점검에서 읽을 때는 HTML로 그리지 않고 글자로 보인다.
 *
 * <p>
 * <b>다시 적용 기록</b>: 이 기능은 코어의 공개 상태와 휴지통을 쓰지 않고 글을 직접 지운다. 그래서 회원이 자기 글을 지울 때 기록을 남기고 처리기를
 * 등록한다({@code docs/recipes/README.md} "다시 적용 기록"). 신고 조치(차단·삭제)는 신고 모듈이, 탈퇴는 회원 모듈이 기록하고 다시 적용한다.
 *
 * <p>
 * <b>신고 처리 중의 삭제</b>: 글쓴이가 지우거나 탈퇴하며 "게시물 삭제"를 고른 글에 처리 중인 신고가 있거나, <b>그 글에 달린 댓글에 처리 중인 신고가 있으면</b> 지우지 않고 잠가
 * 둔다({@code hidden}, {@code delete_requested_at}). 지우기 전에 코어의 확인 장치에 묻는 것이 그 판단이다({@link ContentPurges#hold}: 신고 모듈과 댓글
 * 모듈이 답한다). 회원에게는 지운 글과 같고 내용은 관리자 신고 상세에서만 보인다(글의 신고는 {@link #heldContent(long)}, 댓글의 신고는 원본 글의 맥락으로). 그 신고들이 모두 끝나면
 * 코어가 {@link #finishPurge}를 불러 지운다: 휴지통을 쓰지 않는 기능이라 남겨 둔 글의 마무리를 스스로 맡는다({@link HeldPurgeHandler}). 다시 적용도 이 순서로 지운다.
 *
 * <p>
 * <b>자동 삭제 보류</b>: 글쓴이의 수정·삭제·탈퇴는 보류를 보지 않고 평소대로 처리한다. 영장·법원 명령, 법령상 보존 의무의 보류는 등록하는 순간 글의 사본을 떠
 * 둔다({@code MemberPostHoldSnapshots}). 그래서 본인의 응답과 화면은 보류가 있든 없든 같다.
 *
 * <p>
 * <b>신고 처리 중의 수정</b>: 처리 중인 신고가 있는 글은 글쓴이도 고치지 못한다({@link ReportEdits#check}, 409 {@code under-report}). 고치는 경로를 더하면 그
 * 경로도 같은 확인을 거치고 계약 테스트({@code MemberPostReportEditContractTest})에 넣는다.
 *
 * <p>
 * <b>탈퇴한 회원이 남긴 글의 삭제 요구</b>: 탈퇴하며 남긴 글은 작성자가 비어 있다({@code member_id}가 {@code NULL}). 관리자가 정보주체 요구 화면에서 지우기로 정하면 코어가
 * {@link #erase}를 부른다({@link WithdrawnContent}). 휴지통의 영구 삭제처럼 관리자 삭제의 확인을 거친다: 근거가 "기타"인 자동 삭제 보류가 덮으면 지우는 까닭을 받고, 처리
 * 중인 신고가 있으면 잠가 둔다.
 */
@Service
public class MemberPostService
        implements
            MemberContentHandler,
            ReportTarget,
            HeldPurgeHandler,
            WithdrawnContent {

    /** 다시 적용 기록의 종류: 회원이 자기 글을 지웠다. */
    static final String REPLAY_DELETE = "member-post.delete";

    private final MemberPostRepository repository;

    private final StoredFiles files;

    private final MemberUploads uploads;

    private final MemberLookup members;

    private final MemberBodies bodies;

    private final ReplayLog replayLog;

    private final ContentPurges purges;

    private final ReportLookup reports;

    private final ReportEdits reportEdits;

    private final Exposures exposures;

    private final MemberPostNotices notices;

    private final Clock clock;

    MemberPostService(MemberPostRepository repository, StoredFiles files, MemberUploads uploads, MemberLookup members,
            MemberBodies bodies, ReplayLog replayLog, ContentPurges purges, ReportLookup reports,
            ReportEdits reportEdits,
            Exposures exposures, MemberPostNotices notices, Clock clock) {
        this.notices = notices;
        this.exposures = exposures;
        this.reportEdits = reportEdits;
        this.repository = repository;
        this.replayLog = replayLog;
        this.purges = purges;
        this.reports = reports;
        this.files = files;
        this.uploads = uploads;
        this.members = members;
        this.bodies = bodies;
        this.clock = clock;
    }

    private static final Pattern PATH = Pattern.compile("^" + MemberPostFeature.PAGE + "/(\\d{1,18})/?(?:[?#].*)?$");

    private static Owner owner(long id) {
        return Owner.of(MemberPostFeature.TYPE, id);
    }

    /** 회원의 이미지 올리기를 쓰는 사이트인지. 삭제 안내가 이미지를 말할지 정한다. */
    boolean uploadsEnabled() {
        return uploads.enabled();
    }

    // ---- 회원의 읽기와 쓰기 ----

    /**
     * 목록(최근 글부터). 탈퇴하며 지운 글과 "보호자 동의 필요" 회원의 글은 빠지고, 신고로 조치한 글과 개인정보 노출로 가린 글은 자리를 남겨 조치한 사실만 알린다(정보통신망법 제44조의2 ②,
     * 제44조의3 ②).
     */
    @Transactional(readOnly = true)
    public PageResponse<MemberPostItem> list(MemberPrincipal member, PageRequestParams page) {
        List<MemberPostItem> items = items(repository.listVisible(page.size(), page.offset()), member);
        long total = repository.countVisible();
        return PageResponse.of(items, page, total);
    }

    /**
     * 그 회원이 쓴 글(최근 글부터). 개인정보 노출로 가린 글도 넣는다: 글쓴이는 그 글을 보고 고치거나 지울 수 있다.
     */
    @Transactional(readOnly = true)
    public PageResponse<MemberPostItem> mine(MemberPrincipal member, PageRequestParams page) {
        List<MemberPostItem> items = items(repository.listByMember(member.id(), page.size(), page.offset()), member);
        return PageResponse.of(items, page, repository.countByMember(member.id()));
    }

    /** 개인정보 노출로 가린 글을 글쓴이가 아닌 회원이 보는지: 숨긴 사실만 알리고 제목, 내용, 글쓴이, 까닭은 보내지 않는다. */
    private static boolean placeOnly(Row row, MemberPrincipal member) {
        return row.exposureHidden() && !row.writtenBy(member);
    }

    /** 가린 글의 자리에 알릴 조치: 신고로도 조치했으면 그 조치, 아니면 관리자가 숨긴 것. */
    private static MemberPostMeasure placeMeasure(Row row) {
        MemberPostMeasure measure = row.measure();
        return measure == null ? MemberPostMeasure.HIDDEN : measure;
    }

    /** 한 쪽의 글. 글쓴이의 이름은 저장하지 않고, 이 쪽의 회원 번호를 모아 지금 닉네임을 한 번에 묻는다. */
    private List<MemberPostItem> items(List<Row> rows, MemberPrincipal member) {
        Map<Long, String> nicknames = members.nicknames(rows.stream()
                .map(Row::memberId)
                .filter(Objects::nonNull)
                .toList());
        return rows.stream()
                .map(row -> item(row, member, row.memberId() == null ? null : nicknames.get(row.memberId())))
                .toList();
    }

    /** 글쓴이의 지금 닉네임. 탈퇴한 회원이면 {@code null}이고 화면이 "탈퇴한 회원"으로 보인다. */
    private @Nullable String nickname(@Nullable Long memberId) {
        return memberId == null
                ? null
                : members.nicknames(List.of(memberId))
                        .get(memberId);
    }

    private MemberPostItem item(Row row, MemberPrincipal member, @Nullable String authorName) {
        if (placeOnly(row, member)) {
            return new MemberPostItem(row.id(), null, null, false, placeMeasure(row), row.createdAt(), null, false,
                    false);
        }
        boolean edited = row.exposureHidden() && exposures.hiddenNotice(owner(row.id()))
                .filter(notice -> notice.authorEditedAt() != null)
                .isPresent();
        return new MemberPostItem(row.id(), listTitle(row, row.writtenBy(member)), authorName,
                row.writtenBy(member), row.measure(), row.createdAt(), row.editedAt(), row.exposureHidden(), edited);
    }

    /**
     * 목록에 보일 제목. 신고나 기관 요청으로 가린 글은 글쓴이 본인에게만 보인다: 가려진 글이 여럿이면 제목이 없이는 어느 글인지 알 수 없다. 불법촬영물 등으로 신고된 글은 제목도 피해일 수 있어
     * 글쓴이에게도 보이지 않고, 삭제한 글에는 제목이 남아 있지 않다.
     */
    private @Nullable String listTitle(Row row, boolean mine) {
        if (row.measure() == null) {
            return row.title();
        }
        return mine && row.measure() == MemberPostMeasure.BLOCKED && !reports.hasPendingIllegalFilmingReport(
                MemberPostFeature.TYPE, row.id()) ? row.title() : null;
    }

    /**
     * 그 회원이 쓴 글 하나({@link #get}과 같은 내용).
     *
     * @throws NotFoundException
     *             {@link #get}이 던질 때, 남이 쓴 글일 때
     */
    @Transactional(readOnly = true)
    public MemberPostDetail getMine(MemberPrincipal member, long id, Locale locale) {
        MemberPostDetail post = get(member, id, locale);
        if (!post.mine()) {
            throw new NotFoundException();
        }
        return post;
    }

    /**
     * 글 하나. 조치한 글은 내용과 이미지를 내보내지 않는다. 개인정보 노출로 가린 글은 글쓴이 본인에게만 이유와 함께 보이고(고칠 수 있게), 다른 회원에게는 없는 글이라고 하지 않고 숨긴 사실만
     * 알린다(정보통신망법 제44조의3 ②).
     *
     * @throws NotFoundException
     *             없는 글이거나 탈퇴하며 지운 글, "보호자 동의 필요" 회원의 글일 때
     */
    @Transactional(readOnly = true)
    public MemberPostDetail get(MemberPrincipal member, long id, Locale locale) {
        Row row = findRow(id).orElseThrow(NotFoundException::new);
        MemberPostHiddenNotice hiddenNotice = null;
        if (row.authorHidden()) {
            throw new NotFoundException();
        }
        if (row.exposureHidden()) {
            if (placeOnly(row, member)) {
                return new MemberPostDetail(row.id(), null, null, null, false, placeMeasure(row), row.createdAt(),
                        null, blockBasis(row), null, null, null);
            }
            hiddenNotice = exposures.hiddenNotice(owner(id))
                    .map(notice -> new MemberPostHiddenNotice(notice.found(), notice.authorEditedAt()))
                    .orElse(new MemberPostHiddenNotice(List.of(), null));
        }
        boolean measured = row.measure() != null;
        boolean mine = row.writtenBy(member);
        return new MemberPostDetail(row.id(), measured ? null : row.title(),
                measured ? null : bodies.render(owner(id), row.body(), locale), nickname(row.memberId()), mine,
                row.measure(),
                row.createdAt(), row.editedAt(), blockBasis(row),
                mine && !measured ? bodies.forEdit(owner(id), row.body()) : null, hiddenNotice,
                mine ? row.version() : null);
    }

    /** 기관 요청이나 저작권 게시중단으로 가린 글의 근거. 아니면 {@code null}. */
    private @Nullable String blockBasis(Row row) {
        return row.measure() == MemberPostMeasure.BLOCKED
                ? reports.legalBlockBasis(MemberPostFeature.TYPE, row.id())
                        .orElse(null)
                : null;
    }

    /**
     * 댓글을 받을 수 있는 글의 제목: 회원에게 내용이 보이는 글만이다({@link #get}이 내용을 내보내는 글과 같다). 없는 글, 탈퇴하며 지운 글, "보호자 동의 필요" 회원의 글, 신고로 조치한
     * 글은 비어 있다(댓글 API가 404). 견본의 회원 글은 모든 회원이 보므로 회원마다의 권한 판단은 없다({@code MemberPostComments}).
     */
    @Transactional(readOnly = true)
    public Optional<String> commentableTitle(long id) {
        return findRow(id).filter(row -> !row.veiled() && row.measure() == null)
                .map(Row::title);
    }

    /**
     * 글을 쓴다. 본문에 넣는 이미지는 이 회원이 올린 파일이어야 한다.
     *
     * <p>
     * <b>개인정보 노출 예방</b>(보호법 제34조의2 ①): 회원 글도 다른 회원에게 공개되므로 저장 전에 코어의 노출 검사를 거친다. 주민등록번호 등으로 보이는 값이 있으면 422
     * {@code exposure-warning}으로 되돌리고(글은 저장되지 않는다), 화면이 경고를 보인 뒤 회원이 [그대로 등록]을 고르면 확인 헤더를 붙여 다시 보낸다. 그때는 저장하고 관리자의
     * "개인정보 노출 점검" 목록에 올린다.
     *
     * @throws dev.isaacwell.kasl.exposure.ExposureWarningException
     *             확인 없이 보낸 글에 노출 후보가 있을 때
     */
    @Transactional
    public MemberPostDetail create(MemberPrincipal member, MemberPostRequest request, Locale locale) {
        String title = request.title()
                .strip();
        // 이미지는 글의 id에 연결하므로 글을 먼저 넣고 본문을 채운다. 어느 검사에서 거부해도 트랜잭션이 글까지 되돌린다
        long id = repository.insert(member.id(), title, clock.instant());
        SavedBody body = saveBody(member, id, request.body());
        exposures.checkWrite(owner(id), exposureFields(id, title, body.html()));
        repository.fillBody(id, body);
        notices.posted(member.id());
        return get(member, id, locale);
    }

    /** 본문을 정화하고 이미지를 글에 연결한다. 읽을 것이 없는 본문은 받지 않는다. */
    private SavedBody saveBody(MemberPrincipal member, long id, MemberBodyRequest request) {
        SavedBody body = bodies.save(member, owner(id), request);
        if (body.isEmpty()) {
            throw new InvalidInputException(List.of(FieldMessage.of("body.html", "kasl.validation.required")));
        }
        return body;
    }

    /** 노출 검사에 넘길 칸. 쓰기, 고치기, 밤마다의 점검이 같은 값을 넘긴다. */
    private Map<String, String> exposureFields(long id, String title, String html) {
        return Map.of("title", title, "body", bodies.exposureText(owner(id), html));
    }

    /**
     * 자기 글의 제목과 본문을 고친다. 고친 시각을 적어 화면이 "수정됨"을 보인다. 고치기 전 내용은 남기지 않는다(영장·법령 근거의 보류는 걸 때 사본을 떠 두었다).
     *
     * <p>
     * 글 행을 잠근 뒤, 덮어쓰기 전에 처리 중인 신고를 본다: 신고를 판단하는 동안 내용이 바뀌지 않게 한다. 신고로 조치한 글(임시조치·삭제, 기관 요청으로 가림)과 보호자 동의를 기다리는 회원의 글은
     * 고치지 않고 까닭마다 다른 문구로 409 {@value MemberPostLockedException#CODE}를 돌려준다. 저장 전에 쓰기와 같은 개인정보 노출 검사를 다시 거친다. 새로 넣는 이미지는
     * 쓰기와 같이 이 회원이 올린 파일이어야 하고, 본문에서 뺀 이미지는 연결을 풀어 다른 글이 쓰지 않으면 지운다(글을 지울 때와 같다).
     *
     * <p>
     * <b>개인정보 노출로 가린 글</b>: 글쓴이는 고칠 수 있다. 저장하면 바로 다시 검사해 노출 점검에 "작성자가 수정함"으로 올리고, 글은 관리자가 확인해 숨김을 해제할 때까지 가린 채로
     * 둔다({@link Exposures#checkAuthorEdit}).
     *
     * @throws dev.isaacwell.kasl.member.MemberWriterChangedException
     *             글을 쓰기 시작한 회원과 지금 로그인한 회원이 다를 때(409 {@code writer-changed})
     * @throws NotFoundException
     *             없는 글이거나 지운 글
     * @throws ForbiddenException
     *             남의 글일 때
     * @throws ReportEdits.Blocked
     *             처리 중인 신고가 있을 때(409 {@code under-report})
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 탭이나 기기에서 먼저 고쳤거나 버전을 보내지 않았을 때(409 {@code conflict})
     * @throws MemberPostLockedException
     *             신고로 조치했거나 보호자 동의를 기다리는 글일 때
     * @throws dev.isaacwell.kasl.exposure.ExposureWarningException
     *             확인 없이 보낸 글에 노출 후보가 있을 때
     */
    @Transactional
    public MemberPostDetail update(MemberPrincipal member, long id, MemberPostEditRequest request, Locale locale) {
        // 다른 탭에서 다른 회원이 로그인했으면 남의 글(403)이 아니라 회원이 바뀌었다고 알린다
        bodies.requireSameWriter(member, request.body());
        Row row = repository.lockRow(id)
                .orElseThrow(NotFoundException::new);
        if (!row.writtenBy(member)) {
            throw new ForbiddenException();
        }
        reportEdits.check(this, id, ReportEdits.Editor.AUTHOR);
        if (row.measure() == MemberPostMeasure.REMOVED) {
            throw new MemberPostLockedException(MemberPostFeature.REMOVED_KEY);
        }
        if (row.measure() == MemberPostMeasure.BLOCKED) {
            throw new MemberPostLockedException(reports.legalBlockBasis(MemberPostFeature.TYPE, id)
                    .isPresent() ? MemberPostFeature.LEGAL_BLOCKED_KEY : MemberPostFeature.BLOCKED_KEY);
        }
        if (row.authorHidden()) {
            throw new MemberPostLockedException(MemberPostFeature.GUARDIAN_KEY);
        }
        // 고칠 수 없는 까닭이 따로 있으면 그것을 먼저 알린다. 다른 탭이나 기기에서 먼저 고친 내용은 모르고 덮어쓰지 않는다
        if (request.version() == null || request.version() != row.version()) {
            throw new ConflictException();
        }
        String title = request.title()
                .strip();
        SavedBody body = saveBody(member, id, request.body());
        Map<String, String> fields = exposureFields(id, title, body.html());
        if (row.exposureHidden()) {
            exposures.checkAuthorEdit(owner(id), fields);
        } else {
            exposures.checkWrite(owner(id), fields);
        }
        repository.updateContent(id, title, body, clock.instant());
        return get(member, id, locale);
    }

    /**
     * 자기 글을 지운다. 붙인 파일도 함께 지워진다. 처리 중인 신고가 있으면 지우지 않고 잠가 둔다(응답과 그 뒤의 화면은 지운 글과 같다).
     *
     * @throws ForbiddenException
     *             남의 글일 때
     */
    @Transactional
    public void delete(MemberPrincipal member, long id) {
        Row row = findRow(id).orElseThrow(NotFoundException::new);
        if (!row.writtenBy(member)) {
            throw new ForbiddenException();
        }
        deleteAsAuthor(row);
    }

    /** 글쓴이임을 확인한 뒤의 본인 삭제. */
    private void deleteAsAuthor(Row row) {
        deleteOrHold(row);
        // 코어의 휴지통을 거치지 않고 직접 지우는 데이터다. 복원하면 지운 글이 되살아나므로 다시 적용 기록을 남기고
        // 처리기(MemberPostFeature)를 등록한다. 기록에는 글의 id만 넣는다(글쓴이, 제목은 넣지 않는다)
        replayLog.record(REPLAY_DELETE, ReplayTarget.of(MemberPostFeature.TYPE, row.id()), Map.of());
    }

    /**
     * 복원 뒤 다시 적용: 백업 뒤에 회원이 지웠던 글을 다시 지운다. 여러 번 실행해도 결과가 같다.
     *
     * @return 지웠으면 참, 이미 없는 글이면 거짓
     */
    @Transactional
    public boolean deleteForReplay(long id) {
        Optional<Row> row = findRow(id);
        if (row.isEmpty()) {
            return false;
        }
        return deleteOrHold(row.get());
    }

    /**
     * 글쓴이의 삭제: 이 글이나 이 글의 댓글에 처리 중인 신고가 있으면 내용을 남기고 잠가 둔다. 신고 모듈의 행을 먼저 잠그므로 글을 고치기 전에 묻는다. 댓글은 글이 지워진 때처럼 지금 지워진다(코어가
     * 남겨 둘 때도 영구 삭제 알림을 낸다. 신고가 걸린 댓글은 댓글 모듈이 따로 잠가 둔다): 글에 댓글을 단 사람의 "내가 작성한 댓글"이 일반 삭제와 다르지 않게 한다. 자동 삭제 보류는 보지
     * 않는다(영장·법령 근거의 보류는 걸 때 사본을 떠 두었고, 근거가 "기타"인 보류는 본인의 삭제를 막지 않는다).
     */
    private boolean deleteOrHold(Row row) {
        long id = row.id();
        if (!holdForAuthorDeletion(id)) {
            return deleteRow(id);
        }
        return repository.hideForDeletion(id, clock.instant());
    }

    /**
     * 글쓴이 쪽의 삭제를 신고 모듈에 알리고(까닭: 작성자) 코어의 확인 장치에 묻는다. 참이면 내용을 남겨야 한다: 이 글이나 이 글의 댓글에 처리 중인 신고가 있다(그 신고가 모두 끝나면 코어가
     * {@link #finishPurge}로 마무리한다).
     */
    private boolean holdForAuthorDeletion(long id) {
        reports.holdDeletion(MemberPostFeature.TYPE, id, ReportLookup.DeletionCause.AUTHOR);
        // 본인의 삭제다: 까닭 AUTHOR로 묻는다. 자동 삭제 보류는 본인의 삭제를 붙잡지 않는다
        return purges.hold(owner(id), ContentPurgeCause.AUTHOR);
    }

    private boolean deleteRow(long id) {
        files.unlinkAll(owner(id));
        // 휴지통 없이 바로 지우는 글이다: 댓글처럼 글 밖에 딸린 것이 함께 지워지게 알린다
        purges.purged(owner(id));
        return repository.delete(id);
    }

    // ---- 개인정보 노출 점검 (MemberPostExposureSource) ----

    /** 점검할 글: 회원에게 보이는 글의 제목과 본문. */
    @Transactional(readOnly = true)
    List<ExposureSource.Item> exposureScan(long afterId, int limit) {
        return repository.exposureScan(afterId, limit)
                .stream()
                .map(row -> new ExposureSource.Item(row.id(), row.title(), exposureFields(row.id(), row.title(), row
                        .body())))
                .toList();
    }

    /**
     * 가린 글의 지금 상태: 지웠거나(삭제를 잠가 둔 글도) 없는 글은 없어진 것, 노출로 가린 글은 가려진 것, 그 밖은 보이는 것이다.
     */
    @Transactional(readOnly = true)
    ExposureSource.TargetState exposureState(long id) {
        return findRow(id).map(row -> row.exposureHidden()
                ? ExposureSource.TargetState.HIDDEN
                : ExposureSource.TargetState.VISIBLE)
                .orElse(ExposureSource.TargetState.GONE);
    }

    /**
     * 노출로 가린다. 다른 회원의 목록·상세에는 숨긴 사실만 남고, 신고 조치·탈퇴 표시와는 따로 남는다.
     *
     * @throws NotFoundException
     *             없는 글이거나 이미 가린 글
     */
    @Transactional
    public void hideForExposure(long id) {
        if (!repository.setExposureHidden(id, true)) {
            throw new NotFoundException();
        }
    }

    /**
     * 노출로 가린 것을 해제한다.
     *
     * @throws ConflictException
     *             가린 글이 아닐 때
     */
    @Transactional
    public void unhideForExposure(long id) {
        if (!repository.setExposureHidden(id, false)) {
            throw new ConflictException();
        }
    }

    /** 노출 점검 화면에서 관리자가 읽을 제목과 본문. 지웠거나 신고로 조치한 글이면 {@code null}. */
    @Transactional(readOnly = true)
    public ExposureDeletion.@Nullable Content exposureContent(long id) {
        return findRow(id).filter(row -> row.measure() == null && !row.authorHidden())
                .map(row -> new ExposureDeletion.Content(row.title(), reviewText(id, row.body())))
                .orElse(null);
    }

    /** 글을 쓴 회원과 쓴 때. 탈퇴한 회원이 남긴 글이거나 없는 글이면 {@code null}. */
    @Transactional(readOnly = true)
    public ExposureDeletion.@Nullable Author exposureAuthor(long id) {
        Row row = findRow(id).orElse(null);
        Long memberId = row == null ? null : row.memberId();
        return row == null || memberId == null ? null : new ExposureDeletion.Author(memberId, row.createdAt());
    }

    /**
     * 노출로 가린 글을 관리자가 노출 점검 화면에서 지운다. 글쓴이가 지울 때와 같다: 붙인 파일과 댓글이 함께 지워지고 다시 적용 기록을 남긴다. 처리 중인 신고와 자동 삭제 보류는 부르기 전에 코어가
     * 확인한다.
     *
     * @throws NotFoundException
     *             없는 글이거나 지운 글
     * @throws ConflictException
     *             노출로 가린 글이 아닐 때
     */
    @Transactional
    public void deleteForExposure(long id) {
        Row row = repository.lockRow(id)
                .orElseThrow(NotFoundException::new);
        if (!row.exposureHidden()) {
            throw new ConflictException();
        }
        deleteRow(id);
        replayLog.record(REPLAY_DELETE, ReplayTarget.of(MemberPostFeature.TYPE, id), Map.of());
    }

    // ---- 탈퇴 처리 (MemberContentHandler) ----

    @Override
    public String key() {
        return MemberPostFeature.TYPE;
    }

    @Override
    public void detach(long memberId, MemberContentChoice choice) {
        boolean delete = choice == MemberContentChoice.DELETE;
        if (delete) {
            // 처리 중인 신고가 있는 글(과 그런 댓글이 달린 글)은 야간 정리가 비우지 않게 잠가 둔다. 자동 삭제 보류는 보지
            // 않는다. 작성자와의 연결은 지금 끊는다(회원 파기가 앞선다)
            for (long own : repository.idsByMember(memberId)) {
                if (holdForAuthorDeletion(own)) {
                    markDeleteRequested(own);
                }
            }
        }
        repository.detach(memberId, delete);
    }

    /**
     * "보호자 동의 필요" 회원의 글을 목록과 상세에서 뺀다. 내용과 파일, 작성자는 그대로 둔다. 회원 글은 sitemap·RSS·공개 검색에 들어가지 않는다(회원 공개 콘텐츠).
     */
    @Override
    public void hideAuthorContent(long memberId) {
        repository.setAuthorHidden(memberId, true);
    }

    /** 가린 글을 다시 보인다(보호자 동의, 표시 되돌리기, 파기 직전). 신고 조치와 탈퇴 삭제는 그대로 둔다. */
    @Override
    public void showAuthorContent(long memberId) {
        repository.setAuthorHidden(memberId, false);
    }

    @Override
    @Transactional
    public int purgeDetached() {
        // 잠가 둔 글은 신고 처리가 끝날 때 finishPurge가 비운다
        List<Long> ids = repository.purgePendingIds();
        int purged = 0;
        for (long id : ids) {
            // 탈퇴한 뒤에 걸린 신고가 있을 수 있으므로 지우기 직전에 다시 묻는다. 탈퇴하며 고른 "내 글 삭제"라 본인의 삭제다
            if (purges.hold(owner(id), ContentPurgeCause.AUTHOR)) {
                markDeleteRequested(id);
            } else {
                purgeRow(id);
                purged++;
            }
        }
        return purged;
    }

    @Override
    public String ownContentNameKey() {
        return MemberPostFeature.NAME_KEY;
    }

    /** "내가 쓴 글"({@link #mine})과 같은 글을 같은 차례로 돌려준다. 제목도 거기서와 같게 보이거나 비운다. */
    @Override
    @Transactional(readOnly = true)
    public List<OwnContent> ownContent(long memberId, int offset, int limit) {
        return repository.listByMember(memberId, limit, offset)
                .stream()
                .map(row -> {
                    String title = listTitle(row, true);
                    return new OwnContent(row.id(), title == null ? "" : OwnContent.summarize(title), row.createdAt());
                })
                .toList();
    }

    /** 본인 삭제({@link #delete})와 같은 길로 지운다. */
    @Override
    @Transactional
    public void deleteOwn(long memberId, long id) {
        deleteAsAuthor(findRow(id).filter(row -> Objects.equals(row.memberId(), memberId))
                .orElseThrow(NotFoundException::new));
    }

    private void markDeleteRequested(long id) {
        repository.markDeleteRequested(id, clock.instant());
    }

    private void purgeRow(long id) {
        files.unlinkAll(owner(id));
        purges.purged(owner(id));
        repository.clearContent(id);
    }

    // ---- 탈퇴한 회원이 남긴 글의 삭제 요구 (WithdrawnContent) ----

    @Override
    public String labelKey() {
        return MemberPostFeature.NAME_KEY;
    }

    /** 작성자가 비어 있는 글(탈퇴한 회원의 글). 탈퇴하며 지운 글, 신고로 삭제한 글은 이미 지운 글이다. */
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

    /**
     * 관리자가 정보주체 요구로 지운다. 지운 글은 목록과 상세에서 빠지고 내용과 파일이 지워진다(행은 댓글 구조를 위해 남는다). 다시 적용 기록을 남긴다.
     */
    @Override
    @Transactional
    public Erasure erase(long id, @Nullable String holdReason) {
        Item item = find(id).orElseThrow(NotFoundException::new);
        if (item.erased()) {
            return Erasure.ERASED;
        }
        Owner owner = owner(id);
        purges.confirmAdminPurge(owner, holdReason);
        // 확인 장치(신고·보류)의 행을 글보다 먼저 잠근다
        boolean held = purges.hold(owner, ContentPurgeCause.ADMIN);
        repository.hideForPurge(id);
        if (held) {
            markDeleteRequested(id);
        } else {
            purgeRow(id);
        }
        replayLog.record(REPLAY_DELETE, ReplayTarget.of(MemberPostFeature.TYPE, id), Map.of());
        return held ? Erasure.HELD : Erasure.ERASED;
    }

    // ---- 신고 대상 (ReportTarget) ----

    @Override
    public String type() {
        return MemberPostFeature.TYPE;
    }

    /** 신고 목록 등 관리자 화면에 보일 종류 이름: "회원 글". */
    @Override
    public String nameKey() {
        return MemberPostFeature.NAME_KEY;
    }

    /** 신고 목록에 짧게 보일 제목. 불법촬영물 신고와 막은 글은 신고 기능이 가린다. */
    @Override
    public @Nullable String title(long targetId) {
        return findRow(targetId).map(Row::title)
                .orElse(null);
    }

    /**
     * 회원 글은 회원만 본다(모든 회원). 콘텐츠 종류가 아닌 글이라 공개 범위를 적는 곳은 여기 하나다: 신고는 비회원의 신고에 글이 있는지 드러내지 않고, 댓글
     * 대상({@link MemberPostComments})은 이 값을 읽어 회원 영역으로만 나간다. 등급·모임처럼 회원마다 다르면 글의 읽기 API가 쓰는 검사를 그대로 부른다. 글을 담은 테이블을 함께
     * 적으면 코어가 공개 노출 경로(공개 API의 읽기, /api 밖의 요청, 첫 HTML, sitemap, RSS)에서 그 테이블을 읽는 SQL을 막고 이 종류의 파일을 공개하지 않는다.
     */
    @Override
    public ContentVisibility visibility() {
        return ContentVisibility.membersOnly((id, memberId) -> true, MemberPostFeature.TABLE);
    }

    /**
     * 글쓴이가 고치는 경로가 있다({@link #update}): 처리 중인 신고가 있으면 {@link ReportEdits#check}가 막는다. 관리자가 회원 글을 고치는 경로는 없다(남이 쓴 글은 고치지
     * 않고 신고 조치로 가리거나 지운다).
     */
    @Override
    public ReportEditPolicy editPolicy() {
        return ReportEditPolicy.guarded();
    }

    @Override
    public boolean exists(long targetId) {
        return findRow(targetId).filter(row -> row.measure() != MemberPostMeasure.REMOVED)
                .isPresent();
    }

    /** 잠가 둔 글의 글쓴이에게도 조치를 알린다: 숨긴 글이어도 삭제 요청으로 잠가 둔 것이면 읽는다. */
    @Override
    public @Nullable Long authorMemberId(long targetId) {
        return repository.authorMemberId(targetId)
                .orElse(null);
    }

    /**
     * 이 글의 신고 처리가 모두 끝났다. 잠가 둔 글을 여기서 바로 지우지 않고 코어에 알린다: 이 글의 댓글에 처리 중인 신고가 남아 있으면 그것까지 끝난 뒤에 {@link #finishPurge}가
     * 지운다. 잠가 둔 글이 아니면 아무 일도 없다.
     */
    @Override
    public void finishDeletion(long targetId) {
        purges.release(owner(targetId));
    }

    /**
     * 잠가 둔 글은 코어가 남겨 둔 글로 맡는다({@code ContentPurges.hold}): 마무리를 놓쳐도 코어의 매시 작업이 다시 보므로 신고 모듈의 매일 점검에 내놓을 목록이 없다.
     */
    @Override
    public List<Long> heldDeletionIds() {
        return List.of();
    }

    // ---- 남겨 둔 글의 마무리 (HeldPurgeHandler) ----

    @Override
    public boolean handles(String type) {
        return MemberPostFeature.TYPE.equals(type);
    }

    /**
     * 이 글과 이 글의 댓글에 걸린 신고가 모두 끝났다: 잠가 둔 글의 삭제를 마무리한다. 글쓴이가 지운 글은 행까지 지우고, 탈퇴하며 지우기로 한 글은 야간 정리처럼 내용과 파일만 지운다. 신고가 해제나
     * "조치하지 않음"으로 끝나도 되살리지 않는다. 잠가 둔 글이 아니면 아무것도 하지 않는다.
     */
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
        // 지웠다고 답하면 코어가 파기 기록용 감사 기록을 남긴다: 여기서 따로 남기지 않는다
        return true;
    }

    /** 남겨 둔 글의 제목과 본문: 이 글에 달린 댓글의 신고 상세에 원본 글의 맥락으로 나간다. */
    @Override
    @Transactional(readOnly = true)
    public @Nullable HeldPurgeContent heldContent(Owner owner) {
        return repository.findHeld(owner.id())
                .map(held -> new HeldPurgeContent(held.title(), reviewText(owner.id(), held.body())))
                .orElse(null);
    }

    /** 잠가 둔 글의 내용: 관리자 신고 상세에만 나간다. 이미지는 서명된 임시 주소다. */
    @Override
    public @Nullable HeldContent heldContent(long targetId) {
        return repository.findHeld(targetId)
                .map(held -> new HeldContent(nickname(held.memberId()), held.title(), reviewText(targetId, held.body()),
                        heldFiles(
                                targetId)))
                .orElse(null);
    }

    /** 관리자 화면에서 읽을 본문: 글자만이라 회원이 넣은 링크·이미지·동영상이 관리자 화면에서 살아나지 않는다. */
    private String reviewText(long id, String html) {
        return bodies.reviewText(owner(id), html, LocaleContextHolder.getLocale());
    }

    private List<HeldFile> heldFiles(long id) {
        return files.signedImages(owner(id), StoredFiles.BODY_ROLE)
                .stream()
                .map(image -> new HeldFile(image.alt(), image.url()))
                .toList();
    }

    /**
     * 신고 상세의 미리보기: 본문(HTML로 그리지 않고 글자로: 링크의 주소, 이미지의 설명, 동영상의 주소도 글자다)과 이미지의 링크. 제목은 신고 목록·상세의 제목 자리가 맡는다. 이미지는 열지 않고
     * 링크(서명된 임시 주소)로만 보인다. 신고로 지운 글, 지웠거나 잠가 둔 글(잠가 둔 내용은 {@link #heldContent(long)}), 회원에게서 가린 글(보호자 동의 대기, 개인정보 노출로
     * 가림)은 미리 보이지 않는다.
     */
    @Override
    public @Nullable Preview preview(long targetId) {
        return findRow(targetId).filter(row -> row.measure() != MemberPostMeasure.REMOVED && !row.veiled())
                .map(row -> new Preview(reviewText(targetId, row.body()), files.signedImages(owner(targetId),
                        StoredFiles.BODY_ROLE)
                        .stream()
                        .map(image -> new PreviewLink(image.alt(), PreviewLinkKind.IMAGE, image.url()))
                        .toList()))
                .orElse(null);
    }

    /** 신고 기록의 유통 위치: 글을 보는 회원 공개 화면. */
    @Override
    public String publicPath(long targetId) {
        return "/member-posts/" + targetId;
    }

    /** 회원 글에는 언어가 없다: 받는 사람의 언어로 된 화면에서 열린다. */
    @Override
    public Locale pageLocale(long targetId, Locale reader) {
        return reader;
    }

    @Override
    public void block(long targetId) {
        setMeasure(targetId, MemberPostMeasure.BLOCKED, MemberPostMeasure.REMOVED);
    }

    @Override
    public void unblock(long targetId) {
        repository.unblock(targetId);
    }

    /** 다른 회원의 목록과 상세에 내용이 나오는 글: 조치하지 않았고, 지우거나 잠가 두지 않았고, 보호자 동의 대기나 개인정보 노출로 가리지 않았다. */
    @Override
    public boolean visibleToOthers(long targetId) {
        return findRow(targetId).filter(row -> row.measure() == null && !row.veiled())
                .isPresent();
    }

    /** 삭제: 내용과 파일을 지우고 자리에는 삭제한 사실만 남긴다. */
    @Override
    public void remove(long targetId) {
        files.unlinkAll(owner(targetId));
        purges.purged(owner(targetId));
        repository.markRemoved(targetId);
    }

    /** 다시 적용: 아직 막히지 않은 글만 막는다. 이미 막혔거나 지운 글, 없는 글이면 바뀐 것이 없다고 알린다. */
    @Override
    public boolean blockForReplay(long targetId) {
        return repository.blockIfOpen(targetId);
    }

    /** 다시 적용: 아직 지우지 않은 글만 지운다. */
    @Override
    public boolean removeForReplay(long targetId) {
        if (!exists(targetId)) {
            return false;
        }
        remove(targetId);
        return true;
    }

    private void setMeasure(long id, MemberPostMeasure measure, MemberPostMeasure unless) {
        repository.setMeasure(id, measure, unless);
    }

    private Optional<Row> findRow(long id) {
        return repository.findRow(id);
    }
}

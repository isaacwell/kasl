package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentAudience;
import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.CommentReview;
import dev.isaacwell.kasl.comment.CommentTarget;
import dev.isaacwell.kasl.comment.CommentableView;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentAuthor;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentPage;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentPolicyView;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentReceipt;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentTargets;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentView;
import dev.isaacwell.kasl.comment.internal.CommentDtos.DeleteLinkRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.EditRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.EmailCodeExtension;
import dev.isaacwell.kasl.comment.internal.CommentDtos.EmailCodeState;
import dev.isaacwell.kasl.comment.internal.CommentDtos.FormToken;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestCreateRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestEditRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestEmailCodeRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestState;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestStateRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestStateView;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestStates;
import dev.isaacwell.kasl.comment.internal.CommentDtos.GuestStatesRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.HiddenNoticeView;
import dev.isaacwell.kasl.comment.internal.CommentDtos.MemberCreateRequest;
import dev.isaacwell.kasl.comment.internal.CommentDtos.MyComment;
import dev.isaacwell.kasl.comment.internal.CommentDtos.MyCommentPage;
import dev.isaacwell.kasl.comment.internal.CommentDtos.MyCommentTarget;
import dev.isaacwell.kasl.comment.internal.CommentDtos.OwnComment;
import dev.isaacwell.kasl.comment.internal.CommentDtos.PageNotice;
import dev.isaacwell.kasl.comment.internal.CommentGuards.Verdict;
import dev.isaacwell.kasl.comment.internal.CommentMemberLinks.MemberAuthor;
import dev.isaacwell.kasl.comment.internal.CommentRepository.CommentRow;
import dev.isaacwell.kasl.comment.internal.CommentRepository.NewComment;
import dev.isaacwell.kasl.comment.internal.CommentRepository.ThreadRow;
import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.exposure.Exposures;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.mail.EmailAddresses;
import dev.isaacwell.kasl.moderation.ReportEdits;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.policy.PrivacyPolicyRequiredException;
import dev.isaacwell.kasl.policy.TermsRequiredException;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.IpHasher;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.web.ReservedNames;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 댓글의 공개·회원·비회원 쪽. 공개 글에만 받고(그 언어의 공개 글이 아니면 404), 댓글을 쓸 수 있는 사람과 검토 방식은 {@link CommentSettings}가 정한다.
 *
 * <ul>
 * <li>회원만 보는 콘텐츠: 읽기·쓰기·고치기·지우기 모두 로그인한 회원이고 그 글을 볼 수 있을 때만 된다({@link CommentTarget#viewableBy}). 아니면 없는 글과 같은 404다.
 * 비회원 쪽 메소드는 보는 회원이 없으므로 늘 404다. 다만 회원이 자기 댓글을 지우는 일과 "내가 작성한 댓글" 목록은 그 글을 볼 수 없어도 된다(목록은 글의 제목·경로를 내지 않는다).
 * <li>비회원: 닉네임과 비밀번호(Argon2id 해시를 마스터 키로 암호화해 둔다)로 쓰고, 같은 비밀번호로 고치고 지운다. 비밀번호를 잊으면 남긴 통지용 이메일로 받는 삭제 확인 링크로만 지운다.
 * <li>비회원의 이메일(선택): 메일로 받은 인증 코드로 확인한 주소만 저장한다({@link CommentEmailCodes}). 확인하지 않은 주소로는 등록할 수 없다.
 * <li>도배 방지: IP·세션 횟수 제한, 봇 함정, 최소 작성 시간, 금지어, 링크 수, 개인정보 패턴, 막은 방문자. 애매하면 승인 대기로 받는다.
 * <li>지우면 그 자리에서 내용·닉네임·해시·이메일을 비운다(행만 남아 답글 구조를 지킨다). 처리 중인 신고가 있는 댓글을 작성자가 지우면 똑같이 지운 것으로 보이지만 내용은 신고 처리가 끝날 때까지 잠가
 * 둔다({@link #softDelete}).
 * </ul>
 */
public class Comments {

    /** 다시 적용 기록의 종류: 댓글을 닫는 변경(작성자·관리자·정보주체 요구의 삭제, 관리자 숨김, 묶음 파기). */
    public static final String REPLAY_CLOSE = "comment.close";

    /** 비회원 작성의 하루 한도(IP). */
    static final RateLimitPolicy GUEST_DAY = RateLimitPolicy.of("comment-guest-day", 30, Duration.ofDays(1));

    /** 비회원 작성의 브라우저 세션 한도. */
    static final RateLimitPolicy GUEST_SESSION = RateLimitPolicy.of("comment-guest-session", 5, Duration.ofMinutes(
            10));

    /** 회원 작성의 한도(회원). */
    static final RateLimitPolicy MEMBER_WRITE = RateLimitPolicy.of("comment-member", 10, Duration.ofMinutes(10));

    /** 비회원 비밀번호 확인의 IP 한도(댓글을 바꿔 가며 맞혀 보기). 해시를 계산하기 전에 본다. */
    static final RateLimitPolicy PASSWORD = RateLimitPolicy.of("comment-password", 20, Duration.ofMinutes(10));

    /** 이메일 인증 코드 메일의 하루 한도(IP). 비회원 작성의 하루 한도와 같다. 메일을 실제로 보낼 때만 센다. */
    static final RateLimitPolicy EMAIL_CODE_DAY = RateLimitPolicy.of("comment-email-code-day", 30, Duration.ofDays(1));

    /** 이메일 인증 코드 메일의 주소별 한 시간 한도. */
    static final RateLimitPolicy EMAIL_CODE_ADDRESS = RateLimitPolicy.of("comment-email-code-address", 5, Duration
            .ofHours(1));

    /** 이메일 인증 코드 메일의 주소별 하루 한도. */
    static final RateLimitPolicy EMAIL_CODE_ADDRESS_DAY = RateLimitPolicy.of("comment-email-code-address-day", 10,
            Duration.ofDays(1));

    /** 삭제 확인 링크의 기한. */
    static final Duration DELETE_LINK_VALIDITY = Duration.ofHours(24);

    /** 비회원이 승인 대기인 자기 댓글의 상태를 확인하는 값의 기한. */
    static final Duration GUEST_STATE_VALIDITY = Duration.ofDays(30);

    private final CommentSettings settings;

    private final Supplier<@Nullable String> privacyPolicyVersion;

    private final BooleanSupplier termsCoverGuests;

    private final Supplier<@Nullable Exposures> exposures;

    private final CommentRepository repository;

    private final Supplier<CommentMemberLinks> members;

    private final CommentGuards guards;

    private final CommentKeys keys;

    private final IpHasher ipHasher;

    private final Sealer sealer;

    private final ReportLookup reports;

    private final ReportEdits reportEdits;

    private final ReportTarget reportTarget;

    private final RateLimiter rateLimiter;

    private final CommentMails mails;

    private final CommentNotices notices;

    private final CommentEmailCodes emailCodes;

    private final ReplayLog replayLog;

    private final CommentProperties properties;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final ReservedNames reservedNames;

    private final RateLimitPolicy deleteLinkAddressHour;

    private final RateLimitPolicy deleteLinkAddressDay;

    private final RateLimitPolicy deleteLinkComment;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param settings
     *            대상과 설정
     * @param repository
     *            댓글 테이블
     * @param members
     *            회원 연결(회원 모듈이 없으면 {@link CommentMemberLinks#NONE})
     * @param guards
     *            도배 방지
     * @param keys
     *            비밀번호 해시와 작성 표의 서명
     * @param ipHasher
     *            작성자 IP 해시({@code kasl.comment.ip-hash})
     * @param sealer
     *            통지용 이메일의 암호화({@code kasl.comment.seal})
     * @param reports
     *            처리 중인 신고 조회
     * @param reportEdits
     *            신고가 처리 중인 동안 고치기를 막는 확인
     * @param reportTarget
     *            댓글의 신고 대상
     * @param rateLimiter
     *            횟수 제한
     * @param mails
     *            메일
     * @param notices
     *            알림 메일(공개된 댓글을 알림에 더하고, 비회원이 남긴 이메일로 등록 안내를 보낸다)
     * @param emailCodes
     *            비회원이 댓글에 남길 이메일의 인증 코드
     * @param replayLog
     *            다시 적용 기록
     * @param properties
     *            설정
     * @param jdbcClient
     *            DB 연결(삭제 링크 토큰)
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     * @param reservedNames
     *            닉네임으로 쓸 수 없는 낱말
     * @param privacyPolicyVersion
     *            시행 중인 처리방침의 버전 번호(없으면 {@code null}). 처리방침을 시행하기 전에는 비회원 댓글을 받지 않는다
     * @param termsCoverGuests
     *            시행 중인 이용약관이 비회원이 쓴 댓글도 다루는지. 아니면 비회원 댓글을 받지 않는다
     * @param exposures
     *            개인정보 노출 점검(가린 댓글의 이유와 작성자의 고침). 없으면 {@code null}이고 가린 댓글은 고칠 수 없다
     */
    public Comments(CommentSettings settings, CommentRepository repository, Supplier<CommentMemberLinks> members,
            CommentGuards guards, CommentKeys keys, IpHasher ipHasher, Sealer sealer, ReportLookup reports,
            ReportEdits reportEdits, ReportTarget reportTarget, RateLimiter rateLimiter, CommentMails mails,
            CommentNotices notices, CommentEmailCodes emailCodes, ReplayLog replayLog, CommentProperties properties,
            JdbcClient jdbcClient, TransactionTemplate transaction, Clock clock, ReservedNames reservedNames,
            Supplier<@Nullable String> privacyPolicyVersion, BooleanSupplier termsCoverGuests,
            Supplier<@Nullable Exposures> exposures) {
        this.privacyPolicyVersion = privacyPolicyVersion;
        this.termsCoverGuests = termsCoverGuests;
        this.exposures = exposures;
        this.settings = settings;
        this.repository = repository;
        this.members = members;
        this.guards = guards;
        this.keys = keys;
        this.ipHasher = ipHasher;
        this.sealer = sealer;
        this.reports = reports;
        this.reportEdits = reportEdits;
        this.reportTarget = reportTarget;
        this.rateLimiter = rateLimiter;
        this.mails = mails;
        this.notices = notices;
        this.emailCodes = emailCodes;
        this.replayLog = replayLog;
        this.properties = properties;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
        this.clock = clock;
        this.reservedNames = reservedNames;
        this.deleteLinkAddressHour = RateLimitPolicy.of("comment-delete-link-address", properties
                .deleteLinkPerAddressHour(), Duration.ofHours(1));
        this.deleteLinkAddressDay = RateLimitPolicy.of("comment-delete-link-address-day", properties
                .deleteLinkPerAddressDay(), Duration.ofDays(1));
        this.deleteLinkComment = RateLimitPolicy.of("comment-delete-link-comment", properties
                .deleteLinkPerCommentHour(), Duration.ofHours(1));
    }

    /**
     * 그 댓글을 지금 고칠 수 없게 하는 처리 중인 신고의 id. 없으면 빈 값이다. 관리자 화면이 고치기 단추를 누르기 전에 알리고 신고 상세로 잇는 데 쓴다.
     */
    Optional<Long> editBlockingReportId(long id) {
        return reportEdits.blockingReportId(reportTarget, id);
    }

    // ---- 공개 목록 ----

    /**
     * 댓글 대상의 공개 범위: 회원만 보는 대상의 종류. 등록된 대상에서 읽으므로 DB를 읽지 않는다.
     */
    public CommentTargets targets() {
        return new CommentTargets(settings.targets()
                .stream()
                .filter(CommentTarget::membersOnly)
                .map(CommentTarget::type)
                .sorted()
                .toList());
    }

    /**
     * 공개 목록 한 쪽. 댓글을 받지 않게 한 글이면 규칙의 {@code audience}가 {@code OFF}인 빈 쪽을 준다: 공개된 글이라 오류가 아니고, 화면은 이것을 보고 아무것도 그리지 않는다.
     *
     * @param commentId
     *            링크가 가리키는 댓글. 이 글의 댓글이면 {@code page} 대신 그 댓글이 있는 쪽을 준다. 지워졌거나 숨겨진 댓글이면 있던 자리의 쪽이고, 목록에는 나오지 않으므로 화면이
     *            까닭을 알린다. 다른 글의 댓글이거나 없는 번호면 {@code page} 그대로다
     * @param viewerMemberId
     *            회원 API로 부르면 그 회원(내 댓글 표시). 공개 API는 {@code null}
     * @throws NotFoundException
     *             등록되지 않은 종류, 그 언어의 공개 글이 아님, 회원만 보는 글인데 보는 사람이 그 글을 볼 수 없음(비회원 포함)
     */
    public CommentPage list(String type, long ownerId, Locale locale, int page, @Nullable Long commentId,
            @Nullable Long viewerMemberId) {
        Context context = view(type, ownerId, locale, viewerMemberId);
        if (context.policy()
                .audience() == CommentAudience.OFF) {
            return new CommentPage(policyView(context, CommentClosedMode.OPEN), 0, 1, 1, List.of(), null,
                    viewerMemberId);
        }
        CommentPage result = transaction.execute(status -> {
            Optional<ThreadRow> thread = repository.findThread(type, ownerId);
            CommentPolicyView policy = policyView(context, thread.map(ThreadRow::closedMode)
                    .orElse(CommentClosedMode.OPEN));
            PageNotice notice = viewerMemberId == null ? null : pageNotice(context, thread, viewerMemberId);
            // 기존 댓글도 숨긴 글은 목록을 비운다. 댓글은 지우지 않는다(다시 열면 그대로 보인다)
            if (thread.isEmpty() || thread.get()
                    .hidesAll()) {
                return new CommentPage(policy, 0, 1, 1, List.of(), notice, viewerMemberId);
            }
            long threadId = thread.get()
                    .id();
            int roots = repository.countListedRoots(threadId);
            int pageCount = Math.max(1, (roots + CommentFeature.PAGE_SIZE - 1) / CommentFeature.PAGE_SIZE);
            int current = Math.max(1, Math.min(pageOf(threadId, commentId).orElse(page), pageCount));
            List<CommentRow> rootRows = repository.listedRoots(threadId,
                    (long) (current - 1) * CommentFeature.PAGE_SIZE,
                    CommentFeature.PAGE_SIZE);
            List<Long> rootIds = rootRows.stream()
                    .map(CommentRow::id)
                    .toList();
            List<CommentRow> replyRows = repository.replies(rootIds);
            List<Long> all = new ArrayList<>(rootIds);
            replyRows.forEach(row -> all.add(row.id()));
            Map<Long, MemberAuthor> authors = members.get()
                    .authors(all);
            List<CommentView> items = new ArrayList<>();
            for (CommentRow root : rootRows) {
                List<CommentView> replies = new ArrayList<>();
                for (CommentRow reply : replyRows) {
                    if (reply.parentId() != null && reply.parentId() == root.id() && reply.visible()) {
                        replies.add(view(reply, authors, viewerMemberId, List.of()));
                    }
                }
                items.add(view(root, authors, viewerMemberId, replies));
            }
            return new CommentPage(policy, thread.get()
                    .publicCount(), current, pageCount, items, notice, viewerMemberId);
        });
        if (result == null) {
            throw new IllegalStateException("댓글을 읽지 못했습니다");
        }
        return result;
    }

    /** 그 댓글(답글이면 그 원 댓글)이 있는 쪽. 이 글의 댓글이 아니면 비어 있다. */
    private OptionalInt pageOf(long threadId, @Nullable Long commentId) {
        CommentRow row = commentId == null
                ? null
                : repository.find(commentId)
                        .filter(found -> found.threadId() == threadId)
                        .orElse(null);
        if (row == null) {
            return OptionalInt.empty();
        }
        Long parentId = row.parentId();
        int before = repository.countListedRootsBefore(threadId, parentId == null ? row.id() : parentId);
        return OptionalInt.of(before / CommentFeature.PAGE_SIZE + 1);
    }

    /** 보는 회원의 댓글 알림: 내 정보의 전체 설정과, 이 글의 글쓴이면 이 글의 설정. */
    private PageNotice pageNotice(Context context, Optional<ThreadRow> thread, long viewerMemberId) {
        boolean author = context.target()
                .noticeTo(context.ownerId())
                .filter(memberId -> memberId == viewerMemberId)
                .isPresent();
        return new PageNotice(members.get()
                .noticeWanted(viewerMemberId),
                author
                        ? thread.map(ThreadRow::authorNotice)
                                .orElse(Boolean.TRUE)
                        : null);
    }

    /**
     * 작성 표를 준다(비회원 쓰기 화면을 열 때). 발급 시각을 서명한다. 회원만 보는 글에는 주지 않는다(404).
     */
    public FormToken formToken(String type, long ownerId, Locale locale) {
        open(type, ownerId, locale, null);
        return new FormToken(keys.formToken(type, ownerId, clock.instant()));
    }

    /** 그 회원이 이 글에 쓴 승인 대기 댓글(목록에 "승인 대기"로 끼워 보인다). */
    public List<CommentView> pendingOf(long memberId, String type, long ownerId, Locale locale) {
        open(type, ownerId, locale, memberId);
        List<CommentView> result = transaction.execute(status -> {
            Optional<ThreadRow> thread = repository.findThread(type, ownerId);
            if (thread.isEmpty() || thread.get()
                    .hidesAll()) {
                return List.<CommentView>of();
            }
            List<CommentView> views = new ArrayList<>();
            List<Long> ids = members.get()
                    .pendingOf(thread.get()
                            .id(), memberId);
            Map<Long, MemberAuthor> authors = members.get()
                    .authors(ids);
            for (Long id : ids) {
                repository.find(id)
                        .ifPresent(row -> views.add(view(row, authors, memberId, List.of())));
            }
            return views;
        });
        return result == null ? List.of() : result;
    }

    // ---- 비회원 ----

    /**
     * 비회원 작성. 봇 함정에 걸리면 저장하지 않고 승인 대기처럼 답한다(칸의 뜻을 알려 주지 않는다). 이메일을 적었으면 이 브라우저가 인증 코드로 확인한 주소여야 한다.
     *
     * @param ip
     *            방문자 IP
     * @param sessionKey
     *            브라우저 세션(CSRF 토큰을 받을 때 생긴다). 없으면 {@code null}
     * @param emailBinding
     *            이메일 인증을 묶은 브라우저 세션의 값({@link CommentEmailCodes#existingBinding}). 없으면 {@code null}
     */
    public CommentReceipt createGuest(GuestCreateRequest request, Locale locale, String ip,
            @Nullable String sessionKey, @Nullable String emailBinding) {
        if (trapped(request)) {
            return new CommentReceipt(null, "PENDING", null, 0, null);
        }
        GuestOpened opened = openGuest(request, locale);
        hit(GUEST_DAY, IpHasher.unit(ip));
        if (sessionKey != null) {
            hit(GUEST_SESSION, sessionKey);
        }
        GuestChecked checked = checkGuest(opened, request, ip);
        String email = checked.email();
        // 막은 방문자에게도 똑같이 답한다: 직접 부른 요청으로 막혔는지 가리지 못한다. 비밀번호 해시를 계산하기 전에 본다
        if (email != null && (emailBinding == null || !emailCodes.verified(emailBinding, keys.addressKey(email)))) {
            throw CommentException.emailUnverified();
        }
        // 막은 방문자는 메일을 일으키지 못한다: 인증해 둔 뒤 막혔으면 주소를 저장하지 않는다. 응답은 같다
        GuestContact contact = email == null || checked.blocked()
                ? null
                : new GuestContact(email, checked.replyNotice(), locale.toLanguageTag());
        String passwordHash = keys.hashPassword(request.password());
        return write(opened.context(), request.parentId(), "GUEST", checked.nickname(), passwordHash, contact,
                checked.ipHash(), checked.body(), checked.verdict(), opened.context()
                        .policy()
                        .guestReview(),
                null);
    }

    private static boolean trapped(GuestCreateRequest request) {
        return request.website() != null && !request.website()
                .isBlank();
    }

    /** 비회원이 이 글에 쓸 수 있는지 본다: 글(404), 쓸 수 있는 사람(403), 처리방침 시행(409), 작성 표(400). */
    private GuestOpened openGuest(GuestCreateRequest request, Locale locale) {
        // 회원만 보는 글은 여기서 404다: 비회원에게는 없는 글이다
        Context context = open(request.type(), request.id(), locale, null);
        if (!context.policy()
                .audience()
                .guests()) {
            throw CommentException.audience();
        }
        // 비회원 댓글의 닉네임·비밀번호·접속 정보는 동의 없이 처리하므로 그 근거를 처리방침으로 공개해야 한다(보호법 제22조 ③·제30조). 시행 전에는 받지 않고,
        // 시행 중인 처리방침이 비회원 댓글을 다루지 않을 때(비회원 댓글을 끈 채 시행한 처리방침)도 받지 않는다
        PrivacyPolicyRequiredException.requireVersion(privacyPolicyVersion.get());
        // 비회원 댓글도 신고·임시조치의 대상이라, 조치의 내용과 절차를 미리 약관에 밝힌 뒤에 받는다(정보통신망법 제44조의2 ⑤). 회원은 가입할 때 막힌다
        // 시행 중인 약관이 비회원이 쓴 댓글을 다루지 않을 때(비회원 댓글을 끈 채 시행한 회원용 약관)도 같다
        if (!termsCoverGuests.getAsBoolean()) {
            throw new TermsRequiredException("kasl.comment.error.terms-required");
        }
        Instant issuedAt = keys.readFormToken(request.token(), request.type(), request.id())
                .orElseThrow(() -> InvalidInputException.of("token", "kasl.comment.error.token"));
        return new GuestOpened(context, issuedAt);
    }

    /** 비회원이 쓴 값을 검사한다. 등록과 인증 코드 요청이 함께 써서, 등록할 수 없는 댓글에는 인증 코드를 보내지 않는다. */
    private GuestChecked checkGuest(GuestOpened opened, GuestCreateRequest request, String ip) {
        String nickname = nickname(request.nickname());
        String password = request.password();
        // 회원 비밀번호와 같은 길이 규칙. 글자는 가리지 않는다
        int passwordLength = password.codePointCount(0, password.length());
        if (passwordLength < SecurityBaseline.GUEST_COMMENT_PASSWORD_MIN_LENGTH
                || passwordLength > SecurityBaseline.PASSWORD_MAX_LENGTH) {
            throw InvalidInputException.of("password", "kasl.comment.error.password-length",
                    SecurityBaseline.GUEST_COMMENT_PASSWORD_MIN_LENGTH, SecurityBaseline.PASSWORD_MAX_LENGTH);
        }
        String body = body(request.body());
        // 통지 메일의 받는 사람은 코어의 주소 검사를 거친 주소 하나다
        String email = request.email() == null || request.email()
                .isBlank()
                        ? null
                        : EmailAddresses.normalize(request.email())
                                .orElseThrow(
                                        () -> InvalidInputException.of("email", "kasl.comment.error.email-invalid"))
                                .toLowerCase(Locale.ROOT);
        if (email != null && !Boolean.TRUE.equals(request.emailConsent())) {
            throw InvalidInputException.of("emailConsent", "kasl.comment.error.email-consent");
        }
        // 답글에는 답글이 달리지 않는다: 답글 폼에서 온 값은 보지 않는다
        boolean replyNotice = Boolean.TRUE.equals(request.replyNotice()) && request.parentId() == null;
        if (replyNotice && email == null) {
            throw InvalidInputException.of("email", "kasl.comment.error.reply-notice-email");
        }
        String ipHash = ipHasher.hashVisitor(ip);
        Verdict verdict = guards.check(body, nickname, ipHash, opened.issuedAt(), Boolean.TRUE.equals(request
                .personalDataConfirmed()));
        return new GuestChecked(nickname, body, email, replyNotice, ipHash, verdict);
    }

    // ---- 비회원의 이메일 인증 ----

    /**
     * 비회원이 댓글에 남길 이메일로 인증 코드를 보낸다. 등록할 수 없는 댓글이면 등록할 때와 같은 오류로 답하고 보내지 않는다. 이미 인증한 주소면 보내지 않고, 쓸 수 있는 코드가 있으면 다시 받겠다고 할
     * 때만 새로 보낸다. 댓글과 주소는 저장하지 않는다.
     *
     * @param ip
     *            방문자 IP
     * @param bindingHash
     *            코드를 묶을 브라우저 세션의 값({@link CommentEmailCodes#binding})
     */
    public EmailCodeState requestEmailCode(GuestEmailCodeRequest codeRequest, Locale locale, String ip,
            String bindingHash) {
        GuestCreateRequest request = codeRequest.comment();
        EmailCodeState sent = new EmailCodeState(false, true, CommentEmailCodes.CODE_VALIDITY.toSeconds(),
                CommentEmailCodes.MAX_EXTENSIONS);
        if (trapped(request)) {
            return sent;
        }
        GuestOpened opened = openGuest(request, locale);
        // 닫힌 글이거나 답글을 달 수 없는 댓글이면 코드를 받게 한 뒤에야 거절하지 않고 여기서 알린다
        ThreadRow thread = repository.findThread(request.type(), request.id())
                .orElse(null);
        if (thread != null && thread.closedAt() != null) {
            throw CommentException.closed();
        }
        if (request.parentId() != null) {
            if (thread == null) {
                throw InvalidInputException.of("parentId", "kasl.comment.error.parent");
            }
            requireReplyable(request.parentId(), thread.id());
        }
        GuestChecked checked = checkGuest(opened, request, ip);
        String email = checked.email();
        if (email == null) {
            throw InvalidInputException.of("email", "kasl.comment.error.email-invalid");
        }
        String addressKey = keys.addressKey(email);
        if (emailCodes.verified(bindingHash, addressKey)) {
            return new EmailCodeState(true, false, null, null);
        }
        if (!Boolean.TRUE.equals(codeRequest.resend())) {
            Optional<EmailCodeExtension> live = emailCodes.live(bindingHash, addressKey)
                    .map(this::clockOf);
            if (live.isPresent()) {
                return new EmailCodeState(false, false, live.get()
                        .expiresInSeconds(),
                        live.get()
                                .extensionsLeft());
            }
        }
        if (checked.blocked()) {
            // 막은 방문자는 메일을 일으키지 못한다. 맞힐 수 없는 행을 두어 그 뒤의 확인·연장도 같게 답한다
            transaction.executeWithoutResult(status -> emailCodes.issueUnmatchable(bindingHash, addressKey));
            return sent;
        }
        requireEmailCodeAllowed(IpHasher.unit(ip), addressKey);
        transaction.executeWithoutResult(status -> {
            CommentEmailCodes.Issued issued = emailCodes.issue(bindingHash, addressKey);
            mails.emailCode(email, locale.toLanguageTag(), issued, delivered -> {
                if (!delivered) {
                    emailCodes.discard(issued);
                }
            });
        });
        return sent;
    }

    /**
     * 이메일 인증 코드를 확인한다. 맞으면 이 브라우저가 {@link CommentEmailCodes#VERIFIED_VALIDITY} 동안 그 주소로 댓글을 등록할 수 있다.
     *
     * @param bindingHash
     *            브라우저 세션의 값. 코드를 요청한 적이 없는 세션이면 {@code null}
     * @throws CommentException
     *             틀렸거나(400 {@code code-invalid}) 쓸 수 있는 코드가 없을 때(400 {@code code-expired})
     */
    public void verifyEmailCode(@Nullable String bindingHash, String code) {
        // 틀린 입력을 센 것이 되돌려지지 않게 오류는 트랜잭션 밖에서 던진다
        CommentEmailCodes.Check check = bindingHash == null
                ? null
                : transaction.execute(status -> emailCodes.check(bindingHash, code));
        if (check == null || check.outcome() == CommentEmailCodes.Outcome.EXPIRED) {
            throw CommentException.codeExpired();
        }
        if (check.outcome() == CommentEmailCodes.Outcome.WRONG) {
            throw CommentException.codeInvalid(check.attemptsLeft());
        }
    }

    /**
     * 이메일 인증 코드의 기한을 늘린다.
     *
     * @param bindingHash
     *            브라우저 세션의 값. 코드를 요청한 적이 없는 세션이면 {@code null}
     * @throws CommentException
     *             쓸 수 있는 코드가 없거나(400 {@code code-expired}) 더 늘릴 수 없을 때(409 {@code code-extension-limit})
     */
    public EmailCodeExtension extendEmailCode(@Nullable String bindingHash) {
        CommentEmailCodes.Extension extension = bindingHash == null
                ? null
                : transaction.execute(status -> emailCodes.extend(bindingHash));
        if (extension == null || extension.outcome() == CommentEmailCodes.ExtendOutcome.EXPIRED) {
            throw CommentException.codeExpired();
        }
        if (extension.outcome() == CommentEmailCodes.ExtendOutcome.LIMIT) {
            throw CommentException.codeExtensionLimit(CommentEmailCodes.MAX_EXTENSIONS);
        }
        return clockOf(extension);
    }

    private EmailCodeExtension clockOf(CommentEmailCodes.Extension extension) {
        Instant now = clock.instant();
        Instant expiresAt = extension.expiresAt() == null ? now : extension.expiresAt();
        return new EmailCodeExtension(expiresAt, Math.max(0, Duration.between(now, expiresAt)
                .toSeconds()), extension.extensionsLeft());
    }

    /**
     * 인증 코드 메일의 한도를 센다. 하루 한도는 먼저 보기만 하고 한 시간 한도를 지난 요청만 센다: 한 시간 한도에 걸린 요청이 하루 몫을, 자기 하루 몫을 다 쓴 방문자의 요청이 남의 주소의 몫을 쓰지
     * 않게 한다.
     */
    private void requireEmailCodeAllowed(String visitor, String addressKey) {
        requireRemaining(rateLimiter.peek(EMAIL_CODE_DAY, visitor));
        requireRemaining(rateLimiter.peek(EMAIL_CODE_ADDRESS_DAY, addressKey));
        hit(EMAIL_CODE_ADDRESS, addressKey);
        hit(EMAIL_CODE_DAY, visitor);
        hit(EMAIL_CODE_ADDRESS_DAY, addressKey);
    }

    /**
     * 비회원 수정. 비밀번호를 함께 받는다. 승인 뒤 방식의 공개 댓글을 고치면 다시 승인 대기로 간다(바꿔 치기 막기).
     */
    public CommentReceipt editGuest(long id, GuestEditRequest request, String ip) {
        CommentRow row = guestComment(id);
        Context context = openOwnerFor(row, null);
        verifyPassword(row, request.password(), ip);
        String body = body(request.body());
        Verdict verdict = guards.check(body, row.nickname(), row.ipHash(), null, Boolean.TRUE.equals(request
                .personalDataConfirmed()));
        return edit(id, context, body, verdict, context.policy()
                .guestReview(), request.version(), null, ReportEdits.Editor.AUTHOR);
    }

    /** 승인 대기인 비회원 댓글이면 그 상태를 확인하는 값. 공개 목록에 없는 댓글이라 쓴 사람의 화면이 이 값으로 물어 표시를 맞춘다. */
    private @Nullable String stateToken(CommentRow row) {
        return row.authorKind()
                .equals("GUEST")
                && row.status()
                        .equals("PENDING")
                                ? keys.guestStateToken(row.id(), clock.instant()
                                        .plus(GUEST_STATE_VALIDITY))
                                : null;
    }

    /**
     * 비회원이 승인 대기로 쓴 자기 댓글들의 상태. 본문·닉네임과 숨긴 까닭은 내지 않는다. 값이 맞지 않으면 댓글을 찾지 않고 없는 댓글과 같은 답을 한다: 번호만으로는 댓글이 있는지, 승인 대기인지 알 수
     * 없다.
     */
    public GuestStates guestStates(GuestStatesRequest request) {
        Instant now = clock.instant();
        return new GuestStates(request.comments()
                .stream()
                .map(one -> new GuestStateView(one.id(), guestState(one, now)))
                .toList());
    }

    private GuestState guestState(GuestStateRequest request, Instant now) {
        if (!keys.matchesGuestState(request.token(), request.id(), now)) {
            return GuestState.UNKNOWN;
        }
        CommentRow row = repository.find(request.id())
                .orElse(null);
        if (row == null) {
            // 값이 맞으니 있던 댓글이다: 자리 행까지 정리됐다
            return GuestState.DELETED;
        }
        try {
            openOwnerFor(row, null);
        } catch (NotFoundException e) {
            // 글이 내려갔거나 댓글을 받지 않게 됐다: 공개 목록도 없는 글이다
            return GuestState.UNKNOWN;
        }
        return switch (state(row)) {
            case "PENDING" -> GuestState.PENDING;
            case "PUBLISHED" -> GuestState.PUBLISHED;
            case "DELETED" -> GuestState.DELETED;
            case "HIDDEN" -> listed(row) ? GuestState.LISTED : GuestState.HIDDEN;
            default -> GuestState.LISTED;
        };
    }

    /** 공개 목록에 자리가 있는지: 스스로 보이거나 보이는 답글이 있다. */
    private boolean listed(CommentRow row) {
        return row.visible() || repository.replies(List.of(row.id()))
                .stream()
                .anyMatch(CommentRow::visible);
    }

    /**
     * 비회원 삭제. 비밀번호를 받는다. 닫힌 글이어도 지울 수 있다.
     */
    public void deleteGuest(long id, String password, String ip) {
        CommentRow row = guestComment(id);
        openOwnerFor(row, null);
        verifyPassword(row, password, ip);
        transaction.executeWithoutResult(status -> softDelete(id, "author"));
    }

    /**
     * 삭제 확인 링크를 보낸다. 그 댓글에 같은 통지용 이메일이 남아 있을 때만 보내고, 응답은 늘 같다(주소가 맞는지 드러내지 않는다). 주소별(한 시간·하루)과 댓글별(한 시간) 한도를 댓글을 찾고 주소를
     * 비교하기 전에 센다: 넘으면 보내지 않고 응답은 같다(남의 주소로 메일을 쏟지 못하게, 누가 요청하는지 알리지 않게).
     *
     * <p>
     * 댓글을 찾고 링크를 만드는 일은 요청 처리 밖에서 한다: 주소가 맞을 때만 DB에 쓰므로 요청 안에서 하면 응답 시간으로 주소가 맞는지 짐작할 수 있다.
     */
    public void requestDeleteLink(long id, DeleteLinkRequest request) {
        if (!deleteLinkAllowed(id, request.email())) {
            return;
        }
        mails.outsideRequest("comment.delete-link", () -> sendDeleteLink(id, request));
    }

    private void sendDeleteLink(long id, DeleteLinkRequest request) {
        Optional<CommentRow> found = repository.find(id)
                .filter(row -> row.authorKind()
                        .equals("GUEST")
                        && !row.status()
                                .equals("DELETED")
                        && row.guestEmail() != null)
                // 회원만 보는 글에 남아 있는 비회원 댓글(공개 범위를 바꾸기 전에 쓴 것)에는 보내지 않는다
                .filter(row -> settings.target(row.ownerType())
                        .filter(target -> !target.membersOnly())
                        .isPresent());
        if (found.isEmpty()) {
            return;
        }
        CommentRow row = found.get();
        String guestEmail = row.guestEmail();
        Optional<String> stored = guestEmail == null ? Optional.empty() : sealer.open(emailContext(id), guestEmail);
        if (stored.isEmpty() || !stored.get()
                .equalsIgnoreCase(request.email()
                        .strip())) {
            return;
        }
        String token = newToken();
        String hash = CommentKeys.sha256(token);
        Instant now = clock.instant();
        String localeTag = request.locale() == null ? "" : request.locale();
        transaction.executeWithoutResult(status -> {
            jdbcClient.sql("DELETE FROM kasl.comment_delete_token WHERE comment_id = :id")
                    .param("id", id)
                    .update();
            jdbcClient.sql("""
                    INSERT INTO kasl.comment_delete_token (comment_id, token_hash, expires_at, created_at)
                    VALUES (:id, :hash, :expires, :now)
                    """)
                    .param("id", id)
                    .param("hash", hash)
                    .param("expires", Timestamp.from(now.plus(DELETE_LINK_VALIDITY)))
                    .param("now", Timestamp.from(now))
                    .update();
            mails.deleteLink(stored.get(), localeTag, token, sent -> {
                if (!sent) {
                    jdbcClient.sql("DELETE FROM kasl.comment_delete_token WHERE token_hash = :hash")
                            .param("hash", hash)
                            .update();
                }
            });
        });
    }

    /**
     * 삭제 확인 링크 요청의 한도를 센다. 하루 한도는 처음에 세지 않고 보기만 하고 맨 끝에 센다: 한 시간 한도에 걸린 요청이 하루 한도를 쓰지 않게 한다.
     */
    private boolean deleteLinkAllowed(long id, String email) {
        String address = keys.addressKey(email);
        return rateLimiter.peek(deleteLinkAddressDay, address)
                .allowed()
                && rateLimiter.hit(deleteLinkAddressHour, address)
                        .allowed()
                && rateLimiter.hit(deleteLinkComment, "comment:" + id)
                        .allowed()
                && rateLimiter.hit(deleteLinkAddressDay, address)
                        .allowed();
    }

    /**
     * 메일의 삭제 확인 링크로 지운다.
     *
     * @throws InvalidInputException
     *             링크가 맞지 않거나 기한이 지났을 때(필드 {@code token})
     */
    public void deleteByLink(String token) {
        String hash = CommentKeys.sha256(token);
        transaction.executeWithoutResult(status -> {
            Optional<Long> id = jdbcClient.sql("""
                    SELECT comment_id FROM kasl.comment_delete_token WHERE token_hash = :hash AND expires_at > :now
                    """)
                    .param("hash", hash)
                    .param("now", Timestamp.from(clock.instant()))
                    .query(Long.class)
                    .optional();
            if (id.isEmpty()) {
                throw InvalidInputException.of("token", "kasl.comment.error.delete-link");
            }
            // 여기서 댓글을 잠그지 않는다: 지우는 쪽이 신고 → 묶음 → 댓글 순서로 잠근다
            CommentRow row = repository.find(id.get())
                    .orElseThrow(() -> InvalidInputException.of("token", "kasl.comment.error.delete-link"));
            softDelete(row.id(), "author");
        });
    }

    // ---- 회원 ----

    /**
     * 회원 작성.
     *
     * @param ip
     *            방문자 IP(IP 해시로 같은 방문자를 묶는다)
     * @throws CommentException
     *             댓글을 쓴 회원과 지금 로그인한 회원이 다를 때(409). 한 탭에서 쓰는 사이 다른 탭에서 다른 회원이 로그인하면, 막지 않을 때 앞 회원의 글이 뒤 회원의 이름으로 올라간다
     */
    public CommentReceipt createMember(long memberId, MemberCreateRequest request, Locale locale,
            @Nullable String ip) {
        if (request.writerId() != memberId) {
            throw CommentException.writerChanged();
        }
        Context context = open(request.type(), request.id(), locale, memberId);
        if (!context.policy()
                .audience()
                .members()) {
            throw new NotFoundException();
        }
        hit(MEMBER_WRITE, "member:" + memberId);
        String body = body(request.body());
        String ipHash = ip == null ? null : ipHasher.hashVisitor(ip);
        Verdict verdict = guards.check(body, null, null, null, Boolean.TRUE.equals(request.personalDataConfirmed()));
        return write(context, request.parentId(), "MEMBER", null, null, null, ipHash, body, verdict, context
                .policy()
                .memberReview(), memberId);
    }

    /** 회원 수정. 자기 댓글만(남의 것, 비회원·관리자 댓글은 404). 회원만 보는 글은 지금도 그 글을 볼 수 있어야 한다. */
    public CommentReceipt editMember(long memberId, long id, EditRequest request) {
        CommentRow row = memberComment(memberId, id);
        Context context = openOwnerFor(row, memberId);
        String body = body(request.body());
        Verdict verdict = guards.check(body, null, null, null, Boolean.TRUE.equals(request.personalDataConfirmed()));
        return edit(id, context, body, verdict, context.policy()
                .memberReview(), request.version(), memberId, ReportEdits.Editor.AUTHOR);
    }

    /**
     * 회원 삭제. 자기 댓글만(남의 것, 비회원·관리자 댓글은 404). 글이 내려가거나 닫혀도, 회원만 보는 글을 볼 권한을 잃었어도 지울 수 있다(자기가 쓴 글을 지우는 일은 그 글을 지금 볼 수 있는지와
     * 관계없다. 응답으로 드러나는 것은 자기가 쓴 댓글이 있다는 것뿐이다). 목록·쓰기·고치기는 지금도 그 글을 볼 수 있어야 한다.
     */
    public void deleteMember(long memberId, long id) {
        memberComment(memberId, id);
        transaction.executeWithoutResult(status -> softDelete(id, "author"));
    }

    /**
     * 회원의 "내가 작성한 댓글" 한 쪽. 지운 댓글은 빼고 최근 것부터 낸다. 글의 제목과 경로는 <b>지금 그 회원이 그 글을 볼 수 있을 때만</b> 낸다: 댓글 대상이 등록돼 있고, 글이 지금 보이는
     * 상태이고({@code lookup}), 회원만 보는 글이면 그 회원이 볼 수 있을 때({@code MemberAccess.canView}). 아니면 {@code target}이 {@code null}이고
     * 화면은 "볼 수 없는 글"이라고만 그린다(지우기는 된다). 남의 댓글은 어느 경우에도 없다.
     *
     * @param page
     *            쪽(1부터). 범위를 벗어나면 가장 가까운 쪽
     */
    public MyCommentPage mine(long memberId, int page) {
        MyCommentPage result = transaction.execute(status -> {
            int total = members.get()
                    .ownCount(memberId);
            int pageCount = Math.max(1, (total + CommentFeature.PAGE_SIZE - 1) / CommentFeature.PAGE_SIZE);
            int current = Math.max(1, Math.min(page, pageCount));
            List<MyComment> items = new ArrayList<>();
            for (Long id : members.get()
                    .ownIds(memberId, (long) (current - 1) * CommentFeature.PAGE_SIZE, CommentFeature.PAGE_SIZE)) {
                repository.find(id)
                        .filter(row -> row.body() != null)
                        .ifPresent(row -> items.add(mine(row, memberId)));
            }
            return new MyCommentPage(total, current, pageCount, items, properties.bodyMaxLength());
        });
        if (result == null) {
            throw new IllegalStateException("댓글을 읽지 못했습니다");
        }
        return result;
    }

    private MyComment mine(CommentRow row, long memberId) {
        MyCommentTarget target = settings.target(row.ownerType())
                .flatMap(found -> found.lookup(row.ownerId())
                        .filter(view -> found.viewableBy(row.ownerId(), memberId)))
                .map(view -> new MyCommentTarget(view.title(), view.publicPath() + "#comment-" + row.id(), view
                        .locale()))
                .orElse(null);
        // 내 목록의 상태: 신고 조치(임시조치)가 앞서고, 그 밖에는 저장된 상태다. 보호자 동의 숨김(author_hidden)은 따로 표시하지 않는다
        String state = row.reportBlocked() ? "BLOCKED" : row.status();
        HiddenNoticeView exposureHidden = state.equals("HIDDEN")
                ? exposureNotice(row.id()).map(
                        CommentDtos::hiddenNotice)
                        .orElse(null)
                : null;
        return new MyComment(row.id(), row.parentId() != null, String.valueOf(row.body()), state, row.createdAt(),
                row.editedAt() != null, target, blockBasis(row), exposureHidden, row.bodyVersion());
    }

    // ---- 쓰기 공통 ----

    /**
     * 새 댓글을 넣는다. 승인 뒤 방식이거나 검사에 걸리면 승인 대기다.
     *
     * @param contact
     *            비회원이 남긴 이메일(인증한 주소). 남겼으면 등록 안내 메일을 보낸다
     * @param memberId
     *            회원 댓글이면 작성자(관리자 답글은 검토 없이 공개한다)
     */
    CommentReceipt write(Context context, @Nullable Long parentId, String authorKind, @Nullable String nickname,
            @Nullable String passwordHash, @Nullable GuestContact contact, @Nullable String ipHash, String body,
            Verdict verdict, CommentReview review, @Nullable Long memberId) {
        List<String> reasons = new ArrayList<>(verdict.reasons());
        if (review == CommentReview.APPROVAL && !authorKind.equals("ADMIN")) {
            reasons.addFirst(CommentGuards.REVIEW);
        }
        String status = reasons.isEmpty() ? "PUBLISHED" : "PENDING";
        Instant now = clock.instant();
        CommentReceipt receipt = transaction.execute(tx -> {
            ThreadRow thread = repository.lockOrCreateThread(context.target()
                    .type(), context.ownerId(), now);
            // 원글이 지워져도 보류가 걸린 댓글 쪽에 원글의 주소가 남게 적어 둔다
            repository.rememberOwnerPath(thread.id(), context.view()
                    .publicPath());
            if (thread.closedAt() != null && !authorKind.equals("ADMIN")) {
                throw CommentException.closed();
            }
            if (parentId != null) {
                requireReplyable(parentId, thread.id());
            }
            long id = repository.insert(
                    new NewComment(thread.id(), parentId, authorKind, nickname, passwordHash == null ? null : "",
                            null, ipHash, body, status, reasons, verdict.bannedWord(),
                            memberId != null && parentId == null,
                            now));
            // 비밀번호 해시와 이메일은 댓글 id를 자리로 넣어 잠그므로 넣은 뒤에 적는다
            if (passwordHash != null) {
                jdbcClient.sql("UPDATE kasl.comment SET password_hash = :sealed WHERE id = :id")
                        .param("sealed", keys.sealPassword(id, passwordHash))
                        .param("id", id)
                        .update();
            }
            if (contact != null) {
                jdbcClient.sql("""
                        UPDATE kasl.comment SET guest_email = :sealed, reply_notice = :replyNotice WHERE id = :id
                        """)
                        .param("sealed", sealer.seal(CommentKeys.EMAIL_COLUMN, emailContext(id), contact.email()))
                        .param("replyNotice", contact.replyNotice())
                        .param("id", id)
                        .update();
                notices.sendEmailSaved(id, contact.email(), contact.localeTag(), contact.replyNotice());
            }
            if (memberId != null) {
                members.get()
                        .link(id, memberId);
            }
            repository.recount(thread.id());
            CommentRow row = repository.find(id)
                    .orElseThrow();
            if (status.equals("PUBLISHED")) {
                notices.published(row);
            }
            return new CommentReceipt(id, status, status.equals("PUBLISHED")
                    ? view(row, members.get()
                            .authors(List.of(id)), memberId, List.of())
                    : null, row.bodyVersion(), stateToken(row));
        });
        if (receipt == null) {
            throw new IllegalStateException("댓글을 저장하지 못했습니다");
        }
        return receipt;
    }

    /** 그 댓글에 답글을 달 수 있는지 본다: 같은 글의 보이는 원 댓글이고 답글이 상한에 닿지 않았다. */
    private void requireReplyable(long parentId, long threadId) {
        CommentRow parent = repository.find(parentId)
                .filter(row -> row.threadId() == threadId)
                .orElseThrow(() -> InvalidInputException.of("parentId", "kasl.comment.error.parent"));
        if (parent.depth() != 0 || !parent.shownInFull()) {
            throw InvalidInputException.of("parentId", "kasl.comment.error.parent");
        }
        if (repository.replyCount(parentId) >= CommentFeature.REPLY_LIMIT) {
            throw CommentException.replyLimit(CommentFeature.REPLY_LIMIT);
        }
    }

    /**
     * 고친다. 처리 중인 신고가 있으면 고치는 사람이 누구든 409다({@link ReportEdits#check}): 댓글을 잠근 뒤, 본문을 덮어쓰기 전에 본다. 화면이 읽은 버전이 지금과 다르거나 오지
     * 않았으면 409다: 다른 탭이나 기기에서 먼저 고친 내용을 모르고 덮어쓰지 않는다. 작성자의 화면이 읽는 버전은 본문의 버전이고({@code bodyVersion}), 관리자의 화면이 읽는 버전은 상태를
     * 바꿀 때도 오르는 행의 버전이다.
     */
    CommentReceipt edit(long id, Context context, String body, Verdict verdict, CommentReview review,
            @Nullable Long version, @Nullable Long memberId, ReportEdits.Editor editor) {
        CommentReceipt receipt = transaction.execute(tx -> {
            repository.lockThread(context.threadId());
            CommentRow row = repository.lock(id)
                    .orElseThrow(NotFoundException::new);
            if (row.status()
                    .equals("DELETED")) {
                throw new NotFoundException();
            }
            // 개인정보 노출로 가린 댓글은 작성자가 고칠 수 있다: 가린 채로 두고 다시 검사해 관리자의 확인을 기다린다
            Optional<Exposures.HiddenNotice> exposureHidden = Optional.empty();
            if (row.status()
                    .equals("HIDDEN")) {
                exposureHidden = editor == ReportEdits.Editor.AUTHOR ? exposureNotice(id) : Optional.empty();
                if (exposureHidden.isEmpty()) {
                    throw new ConflictException("kasl.comment.error.hidden");
                }
            }
            reportEdits.check(reportTarget, id, editor);
            if (row.reportBlocked()) {
                // 신고 처리가 끝났는데 가려 둔 채인 댓글(처리 중인 신고는 위에서 걸린다). 기관 요청으로 가렸으면 그렇다고 알린다
                throw new ConflictException(blockBasis(row) == null
                        ? "kasl.comment.error.blocked"
                        : "kasl.comment.error.legal-blocked");
            }
            // 가림·신고처럼 고칠 수 없는 까닭이 따로 있으면 그것을 먼저 알리려고 버전은 마지막에 본다
            long current = editor == ReportEdits.Editor.ADMIN ? row.version() : row.bodyVersion();
            if (version == null || version != current) {
                throw new ConflictException();
            }
            List<String> reasons = new ArrayList<>(verdict.reasons());
            boolean wasPublished = exposureHidden.isPresent()
                    ? hiddenBefore(exposureHidden.get()).equals("PUBLISHED")
                    : row.status()
                            .equals("PUBLISHED");
            if (!row.authorKind()
                    .equals("ADMIN") && review == CommentReview.APPROVAL) {
                reasons.addFirst(CommentGuards.REVIEW);
            }
            if (!wasPublished && reasons.isEmpty()) {
                // 아직 승인 대기인 댓글은 고쳐도 대기 그대로다(까닭도 그대로 둔다).
                reasons.addAll(row.flagReasons());
            }
            String status = wasPublished && reasons.isEmpty() ? "PUBLISHED" : "PENDING";
            if (exposureHidden.isPresent()) {
                // 숨김을 해제하면 돌아갈 상태는 고친 뒤의 규칙대로(승인 뒤 방식이면 승인 대기) 정하고, 고친 뒤의 버전을 함께 적는다
                repository.updateBody(id, body, "HIDDEN", reasons, verdict.bannedWord(), clock.instant());
                CommentRow updated = repository.find(id)
                        .orElseThrow();
                Exposures found = exposures.get();
                if (found == null) {
                    throw new ConflictException("kasl.comment.error.hidden");
                }
                found.recordAuthorEdit(Owner.of(CommentFeature.TYPE, id), Map.of("body", body), status + ":"
                        + updated.version());
                return new CommentReceipt(id, "HIDDEN", null, updated.bodyVersion(), null);
            }
            repository.updateBody(id, body, status, reasons, verdict.bannedWord(), clock.instant());
            repository.recount(row.threadId());
            CommentRow updated = repository.find(id)
                    .orElseThrow();
            return new CommentReceipt(id, status, status.equals("PUBLISHED")
                    ? view(updated, members.get()
                            .authors(List.of(id)), memberId, List.of())
                    : null, updated.bodyVersion(), stateToken(updated));
        });
        if (receipt == null) {
            throw new IllegalStateException("댓글을 고치지 못했습니다");
        }
        return receipt;
    }

    /** 개인정보 노출로 가린 댓글이면 그 이유. 노출 점검이 없거나 다른 까닭으로 숨긴 댓글이면 빈 값. */
    private Optional<Exposures.HiddenNotice> exposureNotice(long id) {
        Exposures found = exposures.get();
        return found == null ? Optional.empty() : found.hiddenNotice(Owner.of(CommentFeature.TYPE, id));
    }

    /** 가리기 전 댓글의 상태({@code CommentAdmin.hideForExposure}가 적은 "상태:버전"의 앞). 모르면 공개. */
    private static String hiddenBefore(Exposures.HiddenNotice notice) {
        String state = notice.hiddenState();
        return state == null ? "PUBLISHED" : state.split(":", 2)[0];
    }

    /**
     * 비회원이 비밀번호로 자기 댓글을 연다: 개인정보 노출로 가린 댓글의 본문과 이유를 작성자에게만 보인다(고칠 수 있게). 비밀번호 확인은 고치기·지우기와 같다(틀린 횟수를 세고 잠근다).
     *
     * @throws ConflictException
     *             개인정보 노출로 가린 댓글이 아닐 때
     */
    public OwnComment ownGuest(long id, String password, String ip) {
        CommentRow row = guestComment(id);
        openOwnerFor(row, null);
        verifyPassword(row, password, ip);
        CommentRow current = repository.find(id)
                .orElseThrow(NotFoundException::new);
        // 개인정보 노출로 가린 댓글만 연다: 다른 까닭으로 숨기거나 지운 댓글의 본문(신고 처리 중 잠가 둔 것 등)은 작성자에게도 내보내지 않는다
        Exposures.HiddenNotice notice = current.status()
                .equals("HIDDEN") ? exposureNotice(id).orElse(null) : null;
        if (notice == null) {
            throw new ConflictException("kasl.comment.error.hidden");
        }
        return new OwnComment(id, String.valueOf(current.body()), state(current), current.bodyVersion(),
                CommentDtos.hiddenNotice(notice));
    }

    /**
     * 지운다(같은 트랜잭션 안에서 부른다): 내용을 비우고, 묶음의 수를 다시 세고, 다시 적용 기록을 남긴다. 이미 지운 댓글이면 아무것도 하지 않는다.
     *
     * <p>
     * 작성자가 지울 때 처리 중인 신고가 있으면 내용을 비우지 않고 잠가 둔다: 상태는 {@code DELETED}라 응답과 화면은 일반 삭제와 같고(작성자에게 신고 중임이 드러나지 않는다), 본문과 작성자
     * 정보는 관리자 신고 상세에서만 보인다. 신고 처리가 끝나면 {@link CommentReportTarget#finishDeletion}이 비운다. 관리자 삭제는 신고가 있어도 바로 비운다. 탈퇴한 회원이
     * 남긴 댓글을 정보주체 요구로 지울 때({@code privacy})는 작성자 쪽의 삭제처럼 처리 중인 신고가 있으면 잠가 둔다(자동 삭제 보류는 부르는 쪽이 관리자 삭제의 규칙으로 먼저 확인한다).
     *
     * @param action
     *            다시 적용 기록의 까닭({@code author}, {@code admin}, {@code privacy})
     * @return 내용을 잠가 뒀으면 참
     */
    boolean softDelete(long id, String action) {
        CommentRow found = repository.find(id)
                .orElseThrow(NotFoundException::new);
        if (found.status()
                .equals("DELETED")) {
            return false;
        }
        boolean authorSide = action.equals("author") || action.equals("privacy");
        // 신고 기능의 행을 먼저 잠근다(신고 처리와 같은 순서: 신고 → 묶음 → 댓글)
        boolean hold = authorSide && reports.holdDeletion(CommentFeature.TYPE, id,
                ReportLookup.DeletionCause.AUTHOR);
        // 자동 삭제 보류는 보지 않는다: 영장·법령 근거의 보류는 걸 때 사본을 떠 두었고, "기타" 근거는 본인의 삭제를 막지 않는다
        // 쓰기와 같은 순서(묶음 → 댓글)로 잠가 서로 기다리지 않게 한다.
        repository.lockThread(found.threadId());
        CommentRow row = repository.lock(id)
                .orElseThrow(NotFoundException::new);
        if (hold) {
            repository.holdDelete(id, authorSide, clock.instant());
        } else {
            repository.softDelete(id, false, clock.instant());
        }
        repository.recount(row.threadId());
        // 지운 댓글의 노출 점검 행도 지운다(가린 채 고친 댓글의 알림 건수가 바로 맞는다). 다른 삭제 경로는 밤마다의 점검이 맞춘다
        Exposures exposureChecks = exposures.get();
        if (exposureChecks != null) {
            exposureChecks.targetDeleted(Owner.of(CommentFeature.TYPE, id));
        }
        replayLog.record(REPLAY_CLOSE, ReplayTarget.of(CommentFeature.TYPE, id), Map.of("action", "delete", "by",
                action));
        return hold;
    }

    /**
     * 숨긴 댓글이 다시 보이게 됐다고 노출 점검에 알린다(같은 트랜잭션 안에서 부른다): 노출로 숨겼던 댓글이면 밤을 기다리지 않고 다시 검사해 점검 목록과 기한 알림을 맞춘다. 노출 점검 화면에서 해제한
     * 것이면 점검이 행을 이미 돌려 두어 아무 일도 없다.
     */
    void shown(long id) {
        Exposures exposureChecks = exposures.get();
        if (exposureChecks != null) {
            exposureChecks.targetShown(Owner.of(CommentFeature.TYPE, id));
        }
    }

    // ---- 확인 ----

    /**
     * 글이 그 언어의 공개 글이고 댓글을 받는지, 보는 사람이 그 글을 볼 수 있는지 본다. 회원만 보는 글은 글을 찾기 전에 보는 사람부터 본다: 비회원에게는 있는 글과 없는 글이 같은 404다.
     *
     * @param viewerMemberId
     *            로그인한 회원. 공개 API(비회원)는 {@code null}
     */
    Context open(String type, long ownerId, Locale locale, @Nullable Long viewerMemberId) {
        Context context = view(type, ownerId, locale, viewerMemberId);
        if (context.policy()
                .audience() == CommentAudience.OFF) {
            throw new NotFoundException();
        }
        return context;
    }

    /**
     * {@link #open}과 같되 댓글을 받지 않게 한 글도 준다(공개 목록). 댓글을 받는지는 부르는 쪽이 규칙의 {@code audience}로 본다.
     */
    private Context view(String type, long ownerId, Locale locale, @Nullable Long viewerMemberId) {
        CommentTarget target = settings.target(type)
                .orElseThrow(NotFoundException::new);
        if (target.membersOnly() && viewerMemberId == null) {
            throw new NotFoundException();
        }
        CommentableView view = target.lookup(ownerId)
                .orElseThrow(NotFoundException::new);
        if (!target.viewableBy(ownerId, viewerMemberId)) {
            throw new NotFoundException();
        }
        if (!view.locale()
                .isEmpty()
                && !Locale.forLanguageTag(view.locale())
                        .getLanguage()
                        .equals(locale.getLanguage())) {
            throw new NotFoundException();
        }
        CommentSettings.Policy policy = settings.effective(target, view.scope());
        return new Context(target, ownerId, view, policy, 0);
    }

    /**
     * 방문자의 수정·삭제: {@link #openOwner}에 더해 보는 사람이 그 글을 볼 수 있는지 본다(회원만 보는 글).
     *
     * @param viewerMemberId
     *            로그인한 회원. 비회원이면 {@code null}
     */
    Context openOwnerFor(CommentRow row, @Nullable Long viewerMemberId) {
        Context context = openOwner(row);
        if (!context.target()
                .viewableBy(row.ownerId(), viewerMemberId)) {
            throw new NotFoundException();
        }
        return context;
    }

    /**
     * 댓글이 달린 글이 아직 공개이고 댓글을 받는지 본다(관리자 답글). 언어도 보는 사람도 보지 않는다.
     */
    Context openOwner(CommentRow row) {
        CommentTarget target = settings.target(row.ownerType())
                .orElseThrow(NotFoundException::new);
        CommentableView view = target.lookup(row.ownerId())
                .orElseThrow(NotFoundException::new);
        CommentSettings.Policy policy = settings.effective(target, view.scope());
        if (policy.audience() == CommentAudience.OFF) {
            throw new NotFoundException();
        }
        return new Context(target, row.ownerId(), view, policy, row.threadId());
    }

    private CommentRow guestComment(long id) {
        return repository.find(id)
                .filter(row -> row.authorKind()
                        .equals("GUEST")
                        && !row.status()
                                .equals("DELETED"))
                .orElseThrow(NotFoundException::new);
    }

    private CommentRow memberComment(long memberId, long id) {
        CommentRow row = repository.find(id)
                .filter(found -> found.authorKind()
                        .equals("MEMBER")
                        && !found.status()
                                .equals("DELETED"))
                .orElseThrow(NotFoundException::new);
        Optional<Long> author = members.get()
                .memberOf(id);
        if (author.isEmpty() || author.get() != memberId) {
            throw new NotFoundException();
        }
        return row;
    }

    /**
     * 비회원 비밀번호를 확인한다. IP 한도는 해시를 계산하기 전에 보고, 댓글 하나는 5번 틀리면 30분 잠근다. 해시를 비교하기 전에 시도를 예약해 따로 커밋한다(동시 요청이 잠금을 지나치지 못하게, 오류
     * 응답과 함께 사라지지 않게). 맞으면 센 것을 지운다.
     */
    private void verifyPassword(CommentRow row, String password, String ip) {
        Instant now = clock.instant();
        Instant lockedUntil = row.passwordLockedUntil();
        if (lockedUntil != null && lockedUntil.isAfter(now)) {
            throw CommentException.passwordLocked(lockedUntil);
        }
        hit(PASSWORD, IpHasher.unit(ip));
        Instant lockUntil = now.plus(SecurityBaseline.LOGIN_LOCK_DURATION);
        OptionalInt attempt = transaction.execute(status -> repository.reservePasswordAttempt(row.id(),
                SecurityBaseline.LOGIN_FAILURE_LIMIT, now, lockUntil));
        if (attempt == null || attempt.isEmpty()) {
            Instant current = repository.find(row.id())
                    .map(CommentRow::passwordLockedUntil)
                    .orElse(null);
            if (current == null || !current.isAfter(now)) {
                throw new NotFoundException();
            }
            throw CommentException.passwordLocked(current);
        }
        if (keys.matchesPassword(row.id(), password, row.passwordHash())) {
            transaction.executeWithoutResult(status -> repository.clearPasswordFailures(row.id()));
            return;
        }
        int remaining = SecurityBaseline.LOGIN_FAILURE_LIMIT - attempt.getAsInt();
        if (remaining <= 0) {
            throw CommentException.passwordLocked(lockUntil);
        }
        throw CommentException.password(remaining);
    }

    private void hit(RateLimitPolicy policy, String key) {
        requireRemaining(rateLimiter.hit(policy, key));
    }

    private static void requireRemaining(RateLimitResult result) {
        if (!result.allowed()) {
            throw new RateLimitExceededException(result);
        }
    }

    private String nickname(String raw) {
        String nickname = CommentTexts.nickname(raw);
        int length = nickname.codePointCount(0, nickname.length());
        if (length < 2 || length > 20) {
            throw InvalidInputException.of("nickname", "kasl.comment.error.nickname-length", 2, 20);
        }
        String reservedWord = reservedNames.reservedWord(nickname);
        if (reservedWord != null) {
            throw InvalidInputException.of("nickname", "kasl.comment.error.nickname-reserved", reservedWord);
        }
        return nickname;
    }

    /** 본문을 정규화하고 길이를 본다. */
    String body(String raw) {
        String body = CommentTexts.body(raw);
        int length = body.codePointCount(0, body.length());
        if (length < 1 || length > properties.bodyMaxLength()) {
            throw InvalidInputException.of("body", "kasl.comment.error.body-length", properties.bodyMaxLength());
        }
        return body;
    }

    private CommentPolicyView policyView(Context context, CommentClosedMode closedMode) {
        boolean closed = closedMode != CommentClosedMode.OPEN;
        return new CommentPolicyView(context.policy()
                .audience(),
                context.policy()
                        .memberReview(),
                context.policy()
                        .guestReview(),
                closed, closedMode, properties.bodyMaxLength(), properties.illegalFilmingNotice(),
                properties.ipHashRetention()
                        .toDays(),
                settings.membersAvailable(),
                SecurityBaseline.GUEST_COMMENT_PASSWORD_MIN_LENGTH, SecurityBaseline.PASSWORD_MAX_LENGTH,
                privacyPolicyVersion.get() == null, !termsCoverGuests.getAsBoolean());
    }

    /**
     * 공개 목록의 모양으로 바꾼다. 자리만 남은 댓글은 본문과 이름을 내지 않는다. 승인 대기 댓글은 보는 회원 자신의 것일 때만 본문과 이름을 내고, 그 밖에는(보이는 답글이 있어 목록에 남은 원 댓글)
     * 자리만 낸다(검토 전 본문이 공개되지 않게).
     */
    CommentView view(CommentRow row, Map<Long, MemberAuthor> authors, @Nullable Long viewerMemberId,
            List<CommentView> replies) {
        String state = state(row);
        MemberAuthor member = authors.get(row.id());
        boolean ownedByViewer = viewerMemberId != null && member != null && member.memberId() == viewerMemberId;
        // 개인정보 노출로 가린 댓글은 작성자 본인에게만 본문과 이유를 보인다(고칠 수 있게)
        HiddenNoticeView exposureHidden = state.equals("HIDDEN") && ownedByViewer
                ? exposureNotice(row.id()).map(CommentDtos::hiddenNotice)
                        .orElse(null)
                : null;
        boolean placeholder = !state.equals("PUBLISHED") && !(state.equals("PENDING") && ownedByViewer)
                && exposureHidden == null;
        String name = placeholder ? null : switch (row.authorKind()) {
            case "GUEST" -> row.nickname();
            case "MEMBER" -> member == null ? null : member.nickname();
            default -> properties.adminDisplayName();
        };
        Boolean mine = viewerMemberId == null ? null : ownedByViewer;
        // 고칠 수 있는 화면에만 준다: 회원은 자기 댓글, 비회원 댓글은 비밀번호로 누구나 고치기 폼을 연다
        Long version = !placeholder && (ownedByViewer || row.authorKind()
                .equals("GUEST")) ? row.bodyVersion() : null;
        boolean listening = state.equals("PUBLISHED") || state.equals("PENDING");
        Boolean replyNotice = (ownedByViewer && listening && row.parentId() == null) ? row.replyNotice() : null;
        return new CommentView(row.id(), row.parentId(), new CommentAuthor(row.authorKind(), name), placeholder
                ? null
                : row.body(), state, row.createdAt(), row.editedAt() != null, mine, replies,
                state.equals("BLOCKED")
                        ? blockBasis(row)
                        : null,
                exposureHidden, version, replyNotice);
    }

    /** 기관 등의 요청으로 가린 댓글이면 그 근거. 가린 댓글은 드물어 그때만 묻는다. */
    private @Nullable String blockBasis(CommentRow row) {
        if (!row.reportBlocked()) {
            return null;
        }
        return reports.legalBlockBasis(CommentFeature.TYPE, row.id())
                .orElse(null);
    }

    /** 공개 목록의 상태. 신고 조치가 숨김·삭제보다 앞선다(공시). */
    static String state(CommentRow row) {
        if (row.reportRemoved()) {
            return "REMOVED";
        }
        if (row.reportBlocked()) {
            return "BLOCKED";
        }
        if (row.status()
                .equals("DELETED") || row.authorHidden() || row.detached()) {
            return "DELETED";
        }
        return row.status();
    }

    /** 통지용 이메일을 잠글 때의 자리. 다시 잠글 때는 행에서 읽은 댓글 id를 그대로 준다. */
    public static String emailContext(@Nullable Object id) {
        return "comment-email:" + id;
    }

    private String newToken() {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw);
    }

    /** 비회원이 쓸 수 있는 글과, 작성 표를 받은 시각. */
    private record GuestOpened(Context context, Instant issuedAt) {
    }

    /**
     * 검사를 거친 비회원의 댓글.
     *
     * @param email
     *            형식 검사를 거친 소문자 주소. 적지 않았으면 {@code null}
     */
    private record GuestChecked(String nickname, String body, @Nullable String email, boolean replyNotice,
            String ipHash, Verdict verdict) {

        /** 막은 방문자인지. */
        boolean blocked() {
            return verdict.reasons()
                    .contains(CommentGuards.BLOCKED_VISITOR);
        }

        /** 주소와 글이 로그에 찍히지 않게 가린다. */
        @Override
        public String toString() {
            return "GuestChecked[****]";
        }
    }

    /**
     * 비회원이 남긴 연락처.
     *
     * @param email
     *            인증 코드로 확인한 소문자 주소
     * @param replyNotice
     *            답글 알림에 이용하는 데 동의했는지
     * @param localeTag
     *            쓴 화면의 언어(등록 안내 메일의 언어)
     */
    record GuestContact(String email, boolean replyNotice, String localeTag) {

        /** 주소가 로그에 찍히지 않게 가린다. */
        @Override
        public String toString() {
            return "GuestContact[****]";
        }
    }

    /**
     * 확인한 글.
     *
     * @param target
     *            댓글 대상
     * @param ownerId
     *            글 id
     * @param view
     *            글의 정보
     * @param policy
     *            적용할 설정
     * @param threadId
     *            묶음 id(모르면 0)
     */
    record Context(CommentTarget target, long ownerId, CommentableView view, CommentSettings.Policy policy,
            long threadId) {
    }
}

package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.CommentTarget;
import dev.isaacwell.kasl.comment.CommentableView;
import dev.isaacwell.kasl.comment.internal.CommentDtos.NoticeSettings;
import dev.isaacwell.kasl.comment.internal.CommentKeys.NoticeOff;
import dev.isaacwell.kasl.comment.internal.CommentMails.ModeratedComment;
import dev.isaacwell.kasl.comment.internal.CommentMails.Moderation;
import dev.isaacwell.kasl.comment.internal.CommentMemberLinks.NoticeRecipient;
import dev.isaacwell.kasl.comment.internal.CommentRepository.CommentRow;
import dev.isaacwell.kasl.comment.internal.CommentRepository.ThreadRow;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.Sealer;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 댓글의 알림 메일과, 비회원이 남긴 이메일의 등록 안내·지우기.
 *
 * <ul>
 * <li><b>답글 알림</b>: 원 댓글에 남의 답글이 공개되면 그 댓글의 작성자에게. 회원은 기본으로 받고, 비회원은 쓸 때 따로 동의했을 때만 받는다(주소는 쓸 때 인증한 것이다).
 * <li><b>글의 댓글 알림</b>: 회원의 글에 남의 원 댓글이 공개되면 글쓴이({@link CommentTarget#noticeTo})에게. 답글은 글쓴이에게 알리지 않는다.
 * <li>댓글이나 글마다 한 묶음에 모으고, 첫 건 뒤 {@link #BUNDLE}이 지나면 한 통으로 보낸다. 받는 사람은 보낼 때 찾는다: 묶음에 회원 번호와 이메일을 두지 않는다. 글과 댓글이 지금
 * 보이는지, 받는 사람이 그 글을 볼 수 있는지도 보낼 때 다시 본다.
 * <li>받는 사람마다 24시간에 {@link #DAILY_LIMIT}통까지(두 알림을 합쳐 센다). 넘는 묶음은 보내지 않고 건너뛴다(쌓아 두었다가 몰아 보내지 않는다).
 * <li>끄기: 메일의 링크(그 댓글이나 그 글만), 회원은 댓글·글의 화면과 내 정보(전체).
 * <li><b>숨김·공개·삭제 알림</b>: 관리자가 댓글을 직접 숨기거나 지우면 글쓴이에게 사실과 이유를 알리고, 숨긴 것을 알린 댓글을 공개하면 그 사실도 알린다. 조치 사실의 통지라 알림 설정을 보지
 * 않는다.
 * <li>메일에는 댓글·답글의 내용과 남의 이름을 넣지 않는다.
 * </ul>
 */
public class CommentNotices {

    /** 다시 적용 기록의 동작: 비회원이 남긴 이메일을 지웠다. */
    static final String REPLAY_REMOVE_EMAIL = "remove-email";

    /** 다시 적용 기록의 동작: 메일의 링크로 댓글 하나의 답글 알림을 껐다. */
    static final String REPLAY_REPLY_NOTICE_OFF = "reply-notice-off";

    /** 묶는 시간. */
    static final Duration BUNDLE = Duration.ofHours(1);

    /** 받는 사람마다 24시간에 보내는 알림의 상한. */
    static final int DAILY_LIMIT = 10;

    /** 보낸 묶음을 남겨 두는 기간(하루 상한을 센 뒤 지운다). */
    static final Duration KEEP_SENT = Duration.ofDays(2);

    private static final String REPLY = "REPLY";

    private static final String POST = "POST";

    private final JdbcClient jdbcClient;

    private final CommentRepository repository;

    private final CommentSettings settings;

    private final Supplier<CommentMemberLinks> members;

    private final CommentKeys keys;

    private final Sealer sealer;

    private final CommentMails mails;

    private final ReplayLog replayLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param repository
     *            댓글 테이블
     * @param settings
     *            대상(글의 공개 경로와 글쓴이)
     * @param members
     *            회원 연결(회원 모듈이 없으면 {@link CommentMemberLinks#NONE})
     * @param keys
     *            링크의 서명과 한도의 키
     * @param sealer
     *            비회원이 남긴 이메일의 암호화
     * @param mails
     *            메일
     * @param replayLog
     *            다시 적용 기록(이메일 지우기, 답글 알림 끄기)
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public CommentNotices(JdbcClient jdbcClient, CommentRepository repository, CommentSettings settings,
            Supplier<CommentMemberLinks> members, CommentKeys keys, Sealer sealer, CommentMails mails,
            ReplayLog replayLog, TransactionTemplate transaction, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.repository = repository;
        this.settings = settings;
        this.members = members;
        this.keys = keys;
        this.sealer = sealer;
        this.mails = mails;
        this.replayLog = replayLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    // ---- 묶기 ----

    /**
     * 댓글이 공개됐다(바로 공개, 또는 승인). 공개한 트랜잭션 안에서 부른다. 받을 사람이 있으면 알림 묶음에 더한다. 한 댓글은 한 번만 센다: 고친 뒤 다시 승인되어도 두 번 알리지 않는다. 숨김을
     * 해제한 것은 부르지 않는다.
     */
    void published(CommentRow row) {
        if (!repository.markNoticed(row.id())) {
            return;
        }
        // 비어 있으면 비회원이나 관리자가 썼다
        Optional<Long> writer = members.get()
                .memberOf(row.id());
        Long parentId = row.parentId();
        if (parentId == null) {
            Optional<Long> author = settings.target(row.ownerType())
                    .flatMap(target -> target.noticeTo(row.ownerId()));
            if (author.isPresent() && !author.equals(writer)) {
                bundle(POST, row, null);
            }
            return;
        }
        Optional<CommentRow> parent = repository.find(parentId)
                .filter(CommentRow::replyNotice);
        if (parent.isEmpty()) {
            return;
        }
        if (parent.get()
                .authorKind()
                .equals("MEMBER")) {
            Optional<Long> parentAuthor = members.get()
                    .memberOf(parentId);
            if (parentAuthor.isEmpty() || parentAuthor.equals(writer)) {
                return;
            }
        } else if (sameGuest(parent.get(), row)) {
            return;
        }
        bundle(REPLY, row, parentId);
    }

    /**
     * 비회원이 자기 댓글에 단 답글인지: 두 댓글에 저장한 주소가 같다. 저장한 주소는 모두 쓸 때 인증한 것이라 같은 사람이다. 이메일 없이 쓴 자기 답글은 가려내지 못한다: IP는 여럿이 함께 쓰므로
     * 같아도 남의 답글일 수 있다.
     */
    private boolean sameGuest(CommentRow parent, CommentRow reply) {
        Optional<String> parentEmail = guestEmail(parent);
        return parentEmail.isPresent() && guestEmail(reply).filter(parentEmail.get()::equalsIgnoreCase)
                .isPresent();
    }

    private void bundle(String kind, CommentRow row, @Nullable Long parentId) {
        String conflict = kind.equals(REPLY)
                ? "(parent_id) WHERE sent_at IS NULL AND kind = 'REPLY'"
                : "(thread_id) WHERE sent_at IS NULL AND kind = 'POST'";
        // 이미 있는 묶음이면 값은 그대로 두고 번호만 받는다(DO NOTHING은 번호를 주지 않는다)
        long id = jdbcClient.sql("""
                INSERT INTO kasl.comment_notice (kind, thread_id, parent_id, first_at)
                VALUES (:kind, :thread, :parent, :now)
                ON CONFLICT %s
                DO UPDATE SET first_at = kasl.comment_notice.first_at
                RETURNING id
                """.formatted(conflict))
                .param("kind", kind)
                .param("thread", row.threadId())
                .param("parent", parentId, Types.BIGINT)
                .param("now", Timestamp.from(clock.instant()))
                .query(Long.class)
                .single();
        jdbcClient.sql("INSERT INTO kasl.comment_notice_item (comment_id, notice_id) VALUES (:comment, :notice)")
                .param("comment", row.id())
                .param("notice", id)
                .update();
    }

    // ---- 보내기 ----

    /** 예약 실행(10분마다). */
    @Scheduled(cron = "0 */10 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.comment.notice", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void runSend() {
        send();
    }

    /**
     * 때가 된 묶음을 보낸다.
     *
     * @return 보낸 메일 수
     */
    public int send() {
        Instant now = clock.instant();
        List<Due> due = jdbcClient.sql("""
                SELECT id, thread_id, parent_id FROM kasl.comment_notice
                 WHERE sent_at IS NULL AND first_at <= :due
                 ORDER BY first_at, id
                """)
                .param("due", Timestamp.from(now.minus(BUNDLE)))
                .query((result, rowNumber) -> {
                    long parent = result.getLong(3);
                    Long parentId = result.wasNull() ? null : parent;
                    return new Due(result.getLong(1), result.getLong(2), parentId);
                })
                .list();
        int sent = 0;
        for (Due notice : due) {
            Boolean mailed = transaction.execute(status -> deliver(notice, now));
            if (Boolean.TRUE.equals(mailed)) {
                sent++;
            }
        }
        transaction.executeWithoutResult(status -> jdbcClient.sql(
                "DELETE FROM kasl.comment_notice WHERE sent_at IS NOT NULL AND sent_at <= :before")
                .param("before", Timestamp.from(now.minus(KEEP_SENT)))
                .update());
        return sent;
    }

    private boolean deliver(Due notice, Instant now) {
        int count = countShown(notice.id());
        Optional<Delivery> found = count == 0 ? Optional.empty() : delivery(notice);
        String key = found.map(delivery -> keys.noticeRecipientKey(delivery.who()))
                .orElse(null);
        Delivery delivery = key == null || sentToday(key, now) >= DAILY_LIMIT ? null : found.orElse(null);
        int updated = jdbcClient.sql("""
                UPDATE kasl.comment_notice SET sent_at = :now, skipped = :skipped, recipient_key = :key
                 WHERE id = :id AND sent_at IS NULL
                """)
                .param("now", Timestamp.from(now))
                .param("skipped", delivery == null)
                .param("key", delivery == null ? null : key, Types.VARCHAR)
                .param("id", notice.id())
                .update();
        if (updated == 0 || delivery == null) {
            return false;
        }
        Locale locale = mails.locale(delivery.localeTag());
        Long parentId = notice.parentId();
        if (parentId == null) {
            mails.postNotice(delivery.email(), delivery.localeTag(), count, delivery.title(), delivery
                    .postUrl(),
                    mails.pageUrl(
                            CommentMails.POST_NOTICE_OFF_PAGE, locale) + "#"
                            + keys.postNoticeOffToken(notice.threadId()));
        } else {
            mails.replyNotice(delivery.email(), delivery.localeTag(), delivery.member(), count, delivery
                    .title(), delivery.postUrl() + "#comment-" + parentId,
                    mails.pageUrl(CommentMails.NOTICE_OFF_PAGE, locale) + "#"
                            + keys.commentNoticeOffToken(parentId));
        }
        return true;
    }

    /** 묶음에 든 댓글 가운데 지금 내용이 보이는 것의 수. 공개된 뒤 지우거나 숨긴 댓글(광고 댓글 등)은 알리지 않는다. */
    private int countShown(long noticeId) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.comment_notice_item i JOIN kasl.comment c ON c.id = i.comment_id
                 WHERE i.notice_id = :notice AND %s
                """.formatted(CommentRepository.COUNTED.formatted("c")))
                .param("notice", noticeId)
                .query(Integer.class)
                .single();
    }

    private int sentToday(String key, Instant now) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.comment_notice WHERE recipient_key = :key AND sent_at > :since AND NOT skipped
                """)
                .param("key", key)
                .param("since", Timestamp.from(now.minus(Duration.ofDays(1))))
                .query(Integer.class)
                .single();
    }

    /** 이 묶음을 지금 받을 사람과 글의 주소. 보내지 말아야 하면 비어 있다. */
    private Optional<Delivery> delivery(Due notice) {
        ThreadRow thread = repository.findThread(notice.threadId())
                .filter(found -> !found.hidesAll())
                .orElse(null);
        CommentTarget target = thread == null
                ? null
                : settings.target(thread.ownerType())
                        .orElse(null);
        if (thread == null || target == null) {
            return Optional.empty();
        }
        long ownerId = thread.ownerId();
        CommentableView view = target.lookup(ownerId)
                .orElse(null);
        if (view == null) {
            return Optional.empty();
        }
        Long parentId = notice.parentId();
        if (parentId == null) {
            return thread.authorNotice()
                    ? target.noticeTo(ownerId)
                            .flatMap(memberId -> toMember(memberId, target, ownerId, view))
                    : Optional.empty();
        }
        CommentRow parent = repository.find(parentId)
                .filter(row -> row.shownInFull() && row.replyNotice())
                .orElse(null);
        if (parent == null) {
            return Optional.empty();
        }
        if (parent.authorKind()
                .equals("MEMBER")) {
            return members.get()
                    .memberOf(parentId)
                    .flatMap(memberId -> toMember(memberId, target, ownerId, view));
        }
        if (!target.viewableBy(ownerId, null)) {
            return Optional.empty();
        }
        return guestEmail(parent).map(email -> new Delivery("guest:" + email.toLowerCase(Locale.ROOT), email, view
                .locale(), false, titleOf(view), postUrl(view, view.locale())));
    }

    private Optional<Delivery> toMember(long memberId, CommentTarget target, long ownerId, CommentableView view) {
        // 회원만 보는 글은 받는 회원이 지금도 그 글을 볼 수 있을 때만 알린다
        if (!target.viewableBy(ownerId, memberId)) {
            return Optional.empty();
        }
        return members.get()
                .noticeRecipient(memberId)
                .filter(recipient -> recipient.active() && recipient.wanted())
                .map(recipient -> new Delivery("member:" + memberId, recipient.email(), recipient.locale(), true,
                        titleOf(view), postUrl(view, recipient.locale())));
    }

    /** 메일에 실을 글의 제목. 제목이 없는 글이면 {@code null} */
    private static @Nullable String titleOf(CommentableView view) {
        return view.title()
                .isBlank() ? null : view.title();
    }

    /** 언어가 없는 글({@link CommentableView#ofAnyLocale})은 받는 사람의 언어로 연다. */
    private String postUrl(CommentableView view, String readerLocale) {
        Locale locale = view.locale()
                .isEmpty() ? mails.locale(readerLocale) : Locale.forLanguageTag(view.locale());
        return mails.pageUrl(view.publicPath(), locale);
    }

    private Optional<String> guestEmail(CommentRow row) {
        String sealed = row.guestEmail();
        return sealed == null ? Optional.empty() : sealer.open(Comments.emailContext(row.id()), sealed);
    }

    // ---- 켜고 끄기 ----

    /** 회원의 댓글 알림 설정(내 정보). 설정한 적이 없으면 받는다. */
    public NoticeSettings settingsOf(long memberId) {
        return new NoticeSettings(members.get()
                .noticeWanted(memberId));
    }

    /** 회원의 댓글 알림 설정을 바꾼다. */
    public NoticeSettings update(long memberId, boolean notice) {
        transaction.executeWithoutResult(status -> members.get()
                .setNoticeWanted(memberId, notice));
        return new NoticeSettings(notice);
    }

    /**
     * 내 원 댓글 하나의 답글 알림을 켜거나 끈다. 삭제처럼 지금 그 글을 볼 수 없어도 된다.
     *
     * @throws NotFoundException
     *             내 댓글이 아니거나, 답글이거나, 지운 댓글일 때
     */
    public void setCommentNotice(long memberId, long commentId, boolean enabled) {
        boolean mine = members.get()
                .memberOf(commentId)
                .filter(author -> author == memberId)
                .isPresent();
        boolean changed = mine && Boolean.TRUE.equals(transaction.execute(status -> repository.setReplyNotice(
                commentId, enabled)));
        if (!changed) {
            throw new NotFoundException();
        }
    }

    /**
     * 내가 쓴 글 하나의 새 댓글 알림을 켜거나 끈다.
     *
     * @throws NotFoundException
     *             등록되지 않은 종류이거나 그 회원이 쓴 글이 아닐 때
     */
    public void setPostNotice(long memberId, String type, long ownerId, boolean enabled) {
        boolean mine = settings.target(type)
                .flatMap(target -> target.noticeTo(ownerId))
                .filter(author -> author == memberId)
                .isPresent();
        if (!mine) {
            throw new NotFoundException();
        }
        transaction.executeWithoutResult(status -> repository.setAuthorNotice(repository.lockOrCreateThread(type,
                ownerId, clock.instant())
                .id(), enabled));
    }

    /**
     * 메일의 "알림 끄기" 링크로 끈다: 그 댓글의 답글 알림이나 그 글의 댓글 알림 하나만. 로그인하지 않아도 된다(링크의 서명이 댓글이나 글을 가리킨다). 이미 껐거나 지운 댓글이어도 끝난 것으로 답한다.
     *
     * @throws InvalidInputException
     *             서명이 맞지 않을 때(필드 {@code token})
     */
    public void turnOff(String token) {
        NoticeOff off = keys.readNoticeOffToken(token)
                .orElseThrow(() -> InvalidInputException.of("token", "kasl.comment.error.notice-off"));
        transaction.executeWithoutResult(status -> {
            if (off.post()) {
                repository.setAuthorNotice(off.id(), false);
            } else if (repository.setReplyNotice(off.id(), false)) {
                // 비회원에게는 동의 철회다: 백업에서 복원한 뒤에도 꺼진 채여야 한다
                record(off.id(), REPLAY_REPLY_NOTICE_OFF);
            }
        });
    }

    private void record(long commentId, String action) {
        replayLog.record(Comments.REPLAY_CLOSE, ReplayTarget.of(CommentFeature.TYPE, commentId), Map.of("action",
                action));
    }

    // ---- 비회원의 이메일 ----

    /** 인증한 주소를 댓글에 저장했다고 그 주소로 알린다(댓글을 넣은 트랜잭션 안에서). */
    void sendEmailSaved(long commentId, String email, String localeTag, boolean replyNotice) {
        Locale locale = mails.locale(localeTag);
        mails.emailSaved(email, localeTag, mails.pageUrl(CommentMails.EMAIL_REMOVE_PAGE, locale) + "#" + keys
                .emailRemoveToken(commentId), replyNotice
                        ? mails.pageUrl(CommentMails.NOTICE_OFF_PAGE, locale) + "#" + keys.commentNoticeOffToken(
                                commentId)
                        : null);
    }

    /**
     * 메일의 링크로 비회원의 이메일을 지운다: 주소를 비우고 답글 알림을 끈다. 이미 지웠거나 없는 댓글이어도 끝난 것으로 답한다.
     *
     * @throws InvalidInputException
     *             서명이 맞지 않을 때(필드 {@code token})
     */
    public void removeEmail(String token) {
        long commentId = keys.readEmailRemoveToken(token)
                .orElseThrow(CommentNotices::emailLink);
        transaction.executeWithoutResult(status -> {
            repository.removeGuestEmail(commentId);
            record(commentId, REPLAY_REMOVE_EMAIL);
        });
    }

    private static InvalidInputException emailLink() {
        return InvalidInputException.of("token", "kasl.comment.error.email-link");
    }

    // ---- 관리자의 숨김·삭제 ----

    /**
     * 관리자가 숨기거나 지우거나 숨김을 풀려는 댓글의 글쓴이에게 알릴 것. 내용을 비우기 전에 읽는다. 회원은 계정 주소(정지한 계정도 받는다: 조치 사실의 통지다), 비회원은 남긴 주소(쓸 때 인증한
     * 주소다)다. 주소가 없거나 관리자가 쓴 답글이면 비어 있다.
     */
    Optional<ModerationNotice> moderationNotice(CommentRow row) {
        Optional<CommentTarget> target = settings.target(row.ownerType());
        Optional<CommentableView> view = target.flatMap(found -> found.lookup(row.ownerId()));
        if (row.authorKind()
                .equals("MEMBER")) {
            Optional<Long> memberId = members.get()
                    .memberOf(row.id());
            // 지금 볼 수 없는 글의 제목은 알리지 않는다
            String title = title(view.filter(found -> memberId.isPresent() && target.get()
                    .viewableBy(row.ownerId(), memberId.get())));
            return memberId.flatMap(id -> members.get()
                    .noticeRecipient(id)
                    .map(recipient -> notice("member:" + id, recipient, title, row)));
        }
        String title = title(view.filter(found -> target.get()
                .viewableBy(row.ownerId(), null)));
        return guestEmail(row).map(email -> new ModerationNotice("guest:" + email.toLowerCase(Locale.ROOT), email,
                view.map(CommentableView::locale)
                        .orElse(""),
                new ModeratedComment(title, KstTime.toDate(row.createdAt()))));
    }

    private static ModerationNotice notice(String who, NoticeRecipient recipient, @Nullable String title,
            CommentRow row) {
        return new ModerationNotice(who, recipient.email(), recipient.locale(), new ModeratedComment(title, KstTime
                .toDate(row.createdAt())));
    }

    private static @Nullable String title(Optional<CommentableView> view) {
        return view.map(CommentableView::title)
                .filter(title -> !title.isBlank())
                .orElse(null);
    }

    /**
     * 숨기거나 지운 사실과 이유, 숨김을 푼 사실을 글쓴이마다 한 통으로 알린다.
     *
     * @param moderation
     *            한 일
     * @param reason
     *            사유의 이름({@code CommentAdmin.Reason}). 숨김을 풀었으면 {@code null}
     * @param notices
     *            {@link #moderationNotice}가 돌려준 것
     */
    void sendModerated(Moderation moderation, @Nullable String reason, List<ModerationNotice> notices) {
        Map<String, List<ModerationNotice>> byAuthor = new LinkedHashMap<>();
        for (ModerationNotice notice : notices) {
            byAuthor.computeIfAbsent(notice.who(), who -> new ArrayList<>())
                    .add(notice);
        }
        if (byAuthor.isEmpty()) {
            return;
        }
        transaction.executeWithoutResult(status -> byAuthor.values()
                .forEach(own -> mails.moderated(own.getFirst()
                        .email(),
                        own.getFirst()
                                .localeTag(),
                        moderation, reason, own.stream()
                                .map(ModerationNotice::comment)
                                .toList())));
    }

    /**
     * 숨기거나 지우거나 숨김을 푼 댓글 하나의 알림.
     *
     * @param who
     *            받는 사람({@code member:<id>}, {@code guest:<주소>}). 일괄 처리에서 한 통으로 묶는다
     * @param email
     *            받는 주소
     * @param localeTag
     *            메일의 언어
     * @param comment
     *            댓글이 달린 글과 쓴 날
     */
    record ModerationNotice(String who, String email, String localeTag, ModeratedComment comment) {

        /** 주소가 로그에 찍히지 않게 가린다. */
        @Override
        public String toString() {
            return "ModerationNotice[****]";
        }
    }

    private record Due(long id, long threadId, @Nullable Long parentId) {
    }

    /**
     * 보낼 메일 한 통.
     *
     * @param who
     *            하루 상한을 세는 받는 사람
     * @param member
     *            회원인지(비회원이면 내 정보를 안내하지 않는다)
     * @param title
     *            글의 제목. 제목이 없는 글이면 {@code null}
     */
    private record Delivery(String who, String email, String localeTag, boolean member, @Nullable String title,
            String postUrl) {

        /** 주소가 로그에 찍히지 않게 가린다. */
        @Override
        public String toString() {
            return "Delivery[****]";
        }
    }
}

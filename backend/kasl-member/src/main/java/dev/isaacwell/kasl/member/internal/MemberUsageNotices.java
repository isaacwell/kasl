package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.exposure.ExposureDetector;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailPreview;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.mail.MailTestSends;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PrivacyPolicyExcerpt;
import dev.isaacwell.kasl.privacy.NoticeRecipientsChangedException;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeRecord;
import dev.isaacwell.kasl.review.UsageNoticeChannel;
import dev.isaacwell.kasl.review.UsageNotices;
import dev.isaacwell.kasl.security.ServerKeys;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.privacy.ProvisionLedger;
import java.time.LocalDate;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회원에게 보내는 개인정보 이용·제공 내역 통지 (개인정보 보호법 제20조의2, 시행령 제15조의3). 코어의 이행 점검이 "통지 대상"으로 답한 사이트에서만 쓴다.
 *
 * <p>
 * 최고관리자가 처리방침에서 미리 채운 문안(수집·이용 목적과 항목, 제3자 제공)을 확인·고친 뒤 보낸다. 통지를 거부한 회원(시행령 제15조의3 ② 1호)은 빼고 모든 회원(정지된 회원과 승인을 기다리는 가입
 * 신청 포함)에게 메일을 발송 대기에 넣는다. 통지는 코어의 통지 기록({@code kasl_audit.usage_notice}, 경로 {@code member-mail})으로 남고, 받은 회원은 감사 로그
 * {@code member.usage-notice.send}의 정보주체 참조(100명씩)로 남는다. 메일의 링크는 "이 통지를 받지 않기"(거부·다시 받기만 하는 화면)와, 관리자가 넣기로 고르면 내 정보의
 * 주소다. 둘 다 로그인시켜 주는 링크가 아니다.
 *
 * <p>
 * 거부({@code kasl.member_usage_notice_refusal}, 밝힌 시각과 받은 방법)는 세 가지로 받는다. 거부의 방법은 법에 정해져 있지 않아 어떤 방법으로 받은 것도 따른다(시행령
 * 제15조의3 ② 1호).
 * <ul>
 * <li>회원이 로그인해 내 정보에서 고른다({@link #choose}).
 * <li>통지 메일의 링크로 고른다({@link #chooseByLink}): 링크의 토큰은 회원 id·목적·기한을 서버 키에서 파생한 키로 서명한 값이다. DB에 두지 않으므로 같은 링크를 여러 번 써도
 * 된다(결과가 같다).
 * <li>전화·서면·메일 답장·방문 등으로 받은 거부를 관리자가 회원 상세에서 대신 적는다({@link #chooseByAdmin}). 받은 방법과 날을 꼭 받는다.
 * </ul>
 * 다시 받겠다고 하면 행을 지운다(바뀐 사실은 감사 로그에 남는다).
 *
 * <p>
 * 거부와 그 철회는 다시 적용 기록에도 남긴다: 백업에서 복원하면 백업 뒤에 거부한 회원이 다시 통지 대상이 되기 때문이다. 기록에는 회원의 id, 받은 방법, 대신 적은 것이면 받은 날만 두고 관리자가 적은
 * 설명({@code methodNote})은 넣지 않는다.
 */
public class MemberUsageNotices implements UsageNoticeChannel {

    /** 다시 적용 기록의 종류: 통지 거부. 값은 받은 방법({@code method})과 대신 적은 것이면 받은 날({@code receivedOn}). */
    public static final String REPLAY_REFUSE = "member.usage-notice.refuse";

    /** 다시 적용 기록의 종류: 통지 거부의 철회(다시 받기). 값은 받은 방법({@code method}). */
    public static final String REPLAY_ACCEPT = "member.usage-notice.accept";

    /** 경로 이름. */
    public static final String KEY = "member-mail";

    /**
     * 메일 속 "받지 않기" 링크의 유효 기간. 통지는 연 1회 이상이라(시행령 제15조의3 ④) 다음 통지 메일이 늦어도 1년 안에 온다. 그 사이 어느 때든 지난 메일의 링크로 거부할 수 있게 1년에 한
     * 달을 더한다. 법정 값이 아니라 링크 설계의 값이라 {@code ComplianceDefaults}에 두지 않는다. 기한이 지난 링크를 연 사람은 화면의 안내대로 로그인해 내 정보에서 고른다.
     */
    public static final Duration LINK_VALIDITY = Duration.ofDays(395);

    /** 링크 토큰의 목적. 서명에 들어가 다른 목적의 서명과 섞이지 않는다. */
    static final String LINK_PURPOSE = "usage-notice-refusal";

    /** 링크 토큰의 키 용도({@code ServerKeys}). 다른 기능의 키와 다르다. */
    static final String LINK_KEY_PURPOSE = "kasl.member.usage-notice-link";

    private static final String HMAC = "HmacSHA256";

    private static final int MAX_TOKEN_LENGTH = 200;

    private static final int METHOD_NOTE_MAX = 200;

    /** 미리 채우는 처리방침의 항목: 수집·이용 목적과 항목, 제3자 제공. */
    static final List<String> POLICY_SECTIONS = List.of("processing", "third-party");

    private static final String MAIL = "kasl.member.mail.usage-notice.";

    private static final String OUTBOX_KIND = "privacy.usage-notice.member";

    private static final String TEST_OUTBOX_KIND = "privacy.usage-notice.test";

    /** 받는 사람이 정해지기 전에 메일을 만들 때의 주소. 제목과 본문은 주소에 따라 달라지지 않는다. */
    private static final String NO_ADDRESS = "preview@example.invalid";

    private final JdbcClient jdbcClient;

    private final Supplier<@Nullable UsageNotices> usageNotices;

    private final PolicyDocuments documents;

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final Supplier<@Nullable MailTestSends> testSends;

    private final KaslLocales locales;

    private final AuditLog auditLog;

    private final MessageSource messages;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final MemberMails mails;

    private final byte[] linkKey;

    private final ReplayLog replayLog;

    private final Supplier<@Nullable ProvisionLedger> ledger;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param usageNotices
     *            이행 점검(통지 대상인지와 통지 기록). 회원 자동 설정이 이행 점검보다 먼저 만들어지므로 쓸 때 찾는다. 없으면 통지 대상이 아닌 것으로 본다
     * @param documents
     *            처리방침(문안을 미리 채운다)
     * @param composer
     *            메일 만들기
     * @param outbox
     *            발송 대기
     * @param testSends
     *            미리보기와 테스트 발송
     * @param locales
     *            사이트의 언어
     * @param auditLog
     *            감사 로그
     * @param messages
     *            통지 기록의 요약 문구
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     * @param mails
     *            회원 메일(링크 주소를 만든다)
     * @param keys
     *            서버 키(링크 토큰의 키를 파생한다)
     * @param replayLog
     *            다시 적용 기록(거부와 그 철회를 남긴다)
     */
    public MemberUsageNotices(JdbcClient jdbcClient, Supplier<@Nullable UsageNotices> usageNotices,
            PolicyDocuments documents,
            MailComposer composer, MailOutbox outbox, Supplier<@Nullable MailTestSends> testSends, KaslLocales locales,
            AuditLog auditLog, MessageSource messages, TransactionTemplate transaction, Clock clock, MemberMails mails,
            ServerKeys keys, ReplayLog replayLog, Supplier<@Nullable ProvisionLedger> ledger) {
        this.ledger = ledger;
        this.replayLog = replayLog;
        this.mails = mails;
        this.linkKey = keys.derive(LINK_KEY_PURPOSE);
        this.messages = messages;
        this.jdbcClient = jdbcClient;
        this.usageNotices = usageNotices;
        this.documents = documents;
        this.composer = composer;
        this.outbox = outbox;
        this.testSends = testSends;
        this.locales = locales;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public String labelKey() {
        return "kasl.member.usage-notice-channel.member-mail";
    }

    @Override
    public String path() {
        return KEY;
    }

    /** 사이트가 통지 대상인지: 이용·제공 내역 통지 화면의 가장 최근 답. 답이 없으면 아니다 */
    private boolean target() {
        UsageNotices found = usageNotices.get();
        return found != null && found.target();
    }

    private UsageNotices records() {
        UsageNotices found = usageNotices.get();
        if (found == null) {
            throw new ConflictException("kasl.member.error.usage-notice-not-target");
        }
        return found;
    }

    // ---- 회원 본인 ----

    /**
     * 내 정보의 "이용·제공 내역 통지" 구역: 사이트가 통지 대상인지와 이 회원이 거부했는지.
     */
    public MemberUsageNoticeState state(MemberPrincipal member) {
        return new MemberUsageNoticeState(target(), refusedAt(member.id()));
    }

    /**
     * 통지를 받지 않겠다고(또는 다시 받겠다고) 밝힌다. 감사 로그 {@code member.usage-notice.refuse}·{@code accept}에 남는다.
     *
     * @throws ConflictException
     *             사이트가 통지 대상이 아닐 때(409 {@code usage-notice-not-target}): 받을 통지가 없어 거부를 적을 근거가 없다
     */
    public MemberUsageNoticeState choose(MemberPrincipal member, boolean refuse) {
        requireTarget();
        transaction.executeWithoutResult(status -> apply(member.id(), refuse, MemberUsageNoticeRefusalMethod.SELF,
                null, null, null));
        return state(member);
    }

    // ---- 메일 속 링크 ----

    /**
     * 통지 메일에 넣을 링크 토큰: {@code <회원 id>-<기한(초)>-<서명(16진수)>}. 서명은 목적·회원 id·기한을 링크 키로 만든 HMAC-SHA256이다. 토큰은 DB에 두지 않는다. 메일
     * 프로그램이 링크를 자르지 않게 영문자·숫자·{@code -}만 쓴다.
     */
    String linkToken(long memberId) {
        long expires = clock.instant()
                .plus(LINK_VALIDITY)
                .getEpochSecond();
        return memberId + "-" + expires + "-" + HexFormat.of()
                .formatHex(sign(memberId, expires));
    }

    /**
     * 링크를 연 화면의 상태: 그 링크의 받는 사람이 지금 통지를 거부했는지만 준다(이름·이메일은 내지 않는다).
     *
     * @throws NotFoundException
     *             쓸 수 없는 링크(형식이 틀림, 서명이 맞지 않음, 기한 지남, 회원이 탈퇴했거나 없음). 까닭과 관계없이 같은 응답이다
     * @throws ConflictException
     *             사이트가 통지 대상이 아닐 때(409 {@code usage-notice-not-target})
     */
    public MemberUsageNoticeLinkState linkState(@Nullable String token) {
        long memberId = linkMember(token);
        requireTarget();
        return new MemberUsageNoticeLinkState(refusal(memberId).isPresent());
    }

    /**
     * 메일 링크로 통지를 받지 않겠다고(또는 다시 받겠다고) 밝힌다. 정보주체 본인의 행위로 감사 로그에 남는다(받은 방법 {@code MAIL_LINK}). 같은 링크로 같은 선택을 다시 해도 바뀌는 것이
     * 없다.
     *
     * @throws NotFoundException
     *             쓸 수 없는 링크({@link #linkState}와 같다)
     * @throws ConflictException
     *             사이트가 통지 대상이 아닐 때
     */
    public MemberUsageNoticeLinkState chooseByLink(@Nullable String token, boolean refuse) {
        long memberId = linkMember(token);
        requireTarget();
        transaction.executeWithoutResult(status -> apply(memberId, refuse, MemberUsageNoticeRefusalMethod.MAIL_LINK,
                null, null, AuditActor.member(memberId, null)));
        return new MemberUsageNoticeLinkState(refusal(memberId).isPresent());
    }

    /** 링크 토큰을 확인해 회원 id를 돌려준다. 서명은 상수 시간으로 비교하고, 목적·기한을 확인하고, 회원이 있는지 본다. */
    private long linkMember(@Nullable String token) {
        if (token == null || token.length() > MAX_TOKEN_LENGTH) {
            throw new NotFoundException();
        }
        String[] parts = token.split("-", -1);
        if (parts.length != 3) {
            throw new NotFoundException();
        }
        long memberId;
        long expires;
        byte[] signature;
        try {
            memberId = Long.parseLong(parts[0]);
            expires = Long.parseLong(parts[1]);
            signature = HexFormat.of()
                    .parseHex(parts[2]);
        } catch (IllegalArgumentException e) {
            throw new NotFoundException();
        }
        boolean signed = MessageDigest.isEqual(sign(memberId, expires), signature);
        if (!signed || expires <= clock.instant()
                .getEpochSecond()) {
            throw new NotFoundException();
        }
        boolean exists = jdbcClient.sql("SELECT EXISTS (SELECT 1 FROM kasl.member WHERE id = :id)")
                .param("id", memberId)
                .query(Boolean.class)
                .single();
        if (!exists) {
            throw new NotFoundException();
        }
        return memberId;
    }

    private byte[] sign(long memberId, long expires) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(linkKey, HMAC));
            return mac.doFinal((LINK_PURPOSE + ":" + memberId + ":" + expires).getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256을 쓸 수 없습니다", e);
        }
    }

    // ---- 관리자의 대리 입력 ----

    /**
     * 회원 상세의 "이용·제공 내역 통지" 구역: 사이트가 통지 대상인지와 그 회원의 거부 상태.
     *
     * @throws NotFoundException
     *             회원이 없을 때
     */
    public MemberUsageNoticeAdminState adminState(long memberId) {
        requireMember(memberId);
        return adminView(memberId);
    }

    /**
     * 정보주체가 전화·서면·메일 답장·방문 등으로 밝힌 거부(또는 다시 받겠다는 뜻)를 관리자가 대신 적는다. 받은 방법과 받은 날은 꼭 있어야 하고, 감사 로그에 관리자의 행위로 함께 남는다.
     *
     * @throws NotFoundException
     *             회원이 없을 때
     * @throws ConflictException
     *             사이트가 통지 대상이 아닐 때
     * @throws InvalidInputException
     *             받은 방법·설명·받은 날이 비었거나 맞지 않거나, 설명에 신분증의 번호가 있을 때(400
     *             {@code method}·{@code methodNote}·{@code receivedOn})
     */
    public MemberUsageNoticeAdminState chooseByAdmin(long memberId, MemberUsageNoticeProxyRequest request) {
        Instant createdAt = requireMember(memberId);
        requireTarget();
        Boolean refuse = request.refuse();
        if (refuse == null) {
            throw InvalidInputException.of("refuse", "kasl.member.error.usage-notice-refuse");
        }
        MemberUsageNoticeRefusalMethod method = request.method();
        if (method == null || !method.proxy()) {
            throw InvalidInputException.of("method", "kasl.member.error.usage-notice-method");
        }
        String note = strip(request.methodNote());
        if (method == MemberUsageNoticeRefusalMethod.OTHER && note == null) {
            throw InvalidInputException.of("methodNote", "kasl.member.error.usage-notice-method-note");
        }
        if (note != null && note.length() > METHOD_NOTE_MAX) {
            throw InvalidInputException.of("methodNote", "kasl.member.error.usage-notice-method-note");
        }
        new ExposureDetector(clock).refuseIdNumber("methodNote", note);
        LocalDate receivedOn = request.receivedOn();
        if (receivedOn == null || receivedOn.isAfter(KstTime.today(clock))
                || receivedOn.isBefore(KstTime.toDate(createdAt))) {
            throw InvalidInputException.of("receivedOn", "kasl.member.error.usage-notice-received-on");
        }
        transaction.executeWithoutResult(status -> apply(memberId, refuse, method, note, receivedOn, null));
        return adminView(memberId);
    }

    private Instant requireMember(long memberId) {
        return jdbcClient.sql("SELECT created_at FROM kasl.member WHERE id = :id")
                .param("id", memberId)
                .query(Timestamp.class)
                .optional()
                .map(Timestamp::toInstant)
                .orElseThrow(NotFoundException::new);
    }

    private MemberUsageNoticeAdminState adminView(long memberId) {
        Optional<Refusal> refusal = refusal(memberId);
        return new MemberUsageNoticeAdminState(memberId, target(), refusal.map(Refusal::refusedAt)
                .orElse(null),
                refusal.map(Refusal::method)
                        .orElse(null),
                refusal.map(Refusal::receivedOn)
                        .orElse(null));
    }

    // ---- 공통 ----

    private void requireTarget() {
        if (!target()) {
            throw new ConflictException("kasl.member.error.usage-notice-not-target");
        }
    }

    /**
     * 거부를 적거나 지운다. 이미 그 상태면 아무것도 하지 않는다(같은 링크를 다시 눌러도 기록이 늘지 않는다). 부른 쪽의 트랜잭션 안에서 쓴다.
     *
     * @param actor
     *            감사 로그의 행위자. {@code null}이면 요청의 행위자(로그인한 회원이나 관리자)
     */
    private void apply(long memberId, boolean refuse, MemberUsageNoticeRefusalMethod method, @Nullable String note,
            @Nullable LocalDate receivedOn, @Nullable AuditActor actor) {
        // 회원 행을 잠가 같은 회원의 두 고르기가 겹쳐 기본 키 충돌이 나지 않게 하고, 그사이 탈퇴했으면 404로 끝낸다
        if (!lockMember(memberId)) {
            throw new NotFoundException();
        }
        if (refuse == refusal(memberId).isPresent()) {
            return;
        }
        if (refuse) {
            jdbcClient.sql("""
                    INSERT INTO kasl.member_usage_notice_refusal (member_id, refused_at, method, received_on)
                    VALUES (:memberId, :now, :method, :receivedOn)
                    """)
                    .param("memberId", memberId)
                    .param("now", Timestamp.from(clock.instant()))
                    .param("method", method.name())
                    .param("receivedOn", receivedOn)
                    .update();
        } else {
            jdbcClient.sql("DELETE FROM kasl.member_usage_notice_refusal WHERE member_id = :memberId")
                    .param("memberId", memberId)
                    .update();
        }
        AuditEntry.Builder entry = AuditEntry.builder(
                refuse ? MemberAuditAction.USAGE_NOTICE_REFUSE : MemberAuditAction.USAGE_NOTICE_ACCEPT)
                .target(MemberFeature.MEMBER_TYPE, memberId)
                .subjectRef(MemberFeature.subjectRef(memberId))
                .detail("method", method.name())
                .detail("proxy", method.proxy());
        if (method.proxy()) {
            entry.detail("receivedOn", String.valueOf(receivedOn))
                    .detail("methodNote", note);
        }
        if (actor != null) {
            entry.actor(actor);
        }
        auditLog.record(entry.build());
        // 복원 뒤에 거부한 회원에게 통지가 다시 가지 않게(또는 철회가 사라지지 않게) 다시 적용 기록에 남긴다. 설명은 사람이 적은 글이라 넣지 않는다
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("method", method.name());
        if (refuse && receivedOn != null) {
            payload.put("receivedOn", receivedOn.toString());
        }
        replayLog.record(refuse ? REPLAY_REFUSE : REPLAY_ACCEPT, ReplayTarget.of(MemberFeature.MEMBER_TYPE,
                memberId), payload);
    }

    // ---- 다시 적용 ----

    /**
     * 다시 적용: 통지 거부. 거부한 시각은 기록의 시각으로 둔다. 여러 번 실행해도 결과가 같다.
     *
     * @return 거부를 새로 적었으면 참. 회원이 없거나 이미 거부한 상태면 거짓
     */
    public boolean refuseForReplay(long memberId, MemberUsageNoticeRefusalMethod method,
            @Nullable LocalDate receivedOn, Instant at) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            if (!lockMember(memberId) || refusal(memberId).isPresent()) {
                return false;
            }
            jdbcClient.sql("""
                    INSERT INTO kasl.member_usage_notice_refusal (member_id, refused_at, method, received_on)
                    VALUES (:memberId, :at, :method, :receivedOn)
                    """)
                    .param("memberId", memberId)
                    .param("at", Timestamp.from(at))
                    .param("method", method.name())
                    .param("receivedOn", method.proxy() ? receivedOn : null)
                    .update();
            return true;
        }));
    }

    /**
     * 다시 적용: 통지 거부의 철회. 여러 번 실행해도 결과가 같다.
     *
     * @return 거부를 지웠으면 참. 회원이 없거나 거부하지 않은 상태면 거짓
     */
    public boolean acceptForReplay(long memberId) {
        return Boolean.TRUE.equals(transaction.execute(status -> lockMember(memberId) && jdbcClient.sql(
                "DELETE FROM kasl.member_usage_notice_refusal WHERE member_id = :memberId")
                .param("memberId", memberId)
                .update() > 0));
    }

    private boolean lockMember(long memberId) {
        return jdbcClient.sql("SELECT id FROM kasl.member WHERE id = :id FOR UPDATE")
                .param("id", memberId)
                .query(Long.class)
                .optional()
                .isPresent();
    }

    private Optional<Instant> refusedAt(long memberId) {
        return refusal(memberId).map(Refusal::refusedAt);
    }

    private Optional<Refusal> refusal(long memberId) {
        return jdbcClient.sql("""
                SELECT refused_at, method, received_on FROM kasl.member_usage_notice_refusal WHERE member_id = :memberId
                """)
                .param("memberId", memberId)
                .query((result, rowNumber) -> {
                    Date received = result.getDate(3);
                    return new Refusal(result.getTimestamp(1)
                            .toInstant(), MemberUsageNoticeRefusalMethod.valueOf(result.getString(2)),
                            received == null ? null : received.toLocalDate());
                })
                .optional();
    }

    private record Refusal(Instant refusedAt, MemberUsageNoticeRefusalMethod method, @Nullable LocalDate receivedOn) {
    }

    // ---- 최고관리자 ----

    /**
     * 보내기 화면: 대상 수, 거부해 빠지는 수, 처리방침에서 미리 채운 문안. 주소는 내지 않는다.
     */
    public MemberUsageNoticePreview preview() {
        Counts counts = counts();
        Optional<PrivacyPolicyExcerpt> excerpt = documents.privacyPolicyExcerpt(POLICY_SECTIONS);
        MemberUsageNoticeItems items = new MemberUsageNoticeItems(excerpt.map(found -> found.sections()
                .getOrDefault("processing", ""))
                .orElse(""),
                excerpt.map(found -> found.sections()
                        .getOrDefault("third-party", ""))
                        .orElse(""),
                null);
        ProvisionLedger found = ledger.get();
        return new MemberUsageNoticePreview(target(), counts.recipients(), counts.refused(),
                excerpt.map(PrivacyPolicyExcerpt::version)
                        .orElse(null),
                items, found == null ? null : review(found), lastNotice());
    }

    private @Nullable UsageNoticeRecord lastNotice() {
        UsageNotices found = usageNotices.get();
        return found == null
                ? null
                : found.lastSent(KEY)
                        .orElse(null);
    }

    /** 점검 표의 기간: 오늘까지 지난 1년(통지는 연 1회 이상, 시행령 제15조의3 ④). */
    private ProvisionLedger.NoticeReview review(ProvisionLedger found) {
        LocalDate today = KstTime.today(clock);
        return found.noticeReview(today.minusYears(1), today);
    }

    /**
     * 통지를 보낸다: 거부하지 않은 모든 회원에게 메일을 발송 대기에 넣고, 코어의 통지 기록을 남기고, 감사 로그에 받은 회원의 참조를 100명씩 남긴다.
     *
     * @throws ConflictException
     *             사이트가 통지 대상이 아닐 때(409 {@code usage-notice-not-target}). 통지 대상인지는 이행 점검에서 먼저 답한다. 확인한 뒤에 통지가 이미
     *             나갔거나(409 {@code usage-notice-already-sent}) 받는 회원의 수가 바뀌었을 때(409 {@code recipients-changed})도 아무에게도
     *             보내지 않는다
     * @throws InvalidInputException
     *             필수 문안이 비었거나 받을 회원이 없을 때(400)
     */
    public UsageNoticeRecord send(AdminPrincipal admin, MemberUsageNoticeRequest request) {
        if (!target()) {
            throw new ConflictException("kasl.member.error.usage-notice-not-target");
        }
        Texts texts = check(request.items());
        // 점검 표의 후보마다 넣을지와 사유, 내 정보 링크를 넣을지를 기본값 없이 받는다
        ProvisionLedger found = ledger.get();
        List<ProvisionLedger.NoticeDecision> decisions = found == null
                ? List.of()
                : ProvisionLedger.checkNoticeDecisions(review(found), request.provisionChecks());
        Boolean myPageLink = request.myPageLink();
        if (myPageLink == null) {
            throw InvalidInputException.of("myPageLink", "kasl.member.error.usage-notice-my-page-link");
        }
        if (!mails(texts, myPageLink).previewHash()
                .equals(request.previewHash())) {
            throw new UsageNoticePreviewStaleException();
        }
        return Optional.ofNullable(transaction.execute(status -> {
            List<Recipient> recipients = recipients();
            if (recipients.isEmpty()) {
                throw InvalidInputException.of("items", "kasl.member.error.usage-notice-no-recipient");
            }
            int refused = refusedCount();
            long batch = outbox.openBatch(recipients.size());
            UsageNoticeRecord record = records().recordSent(admin, KEY, request.lastNoticeId(), recipients.size(),
                    messages.getMessage("kasl.member.usage-notice.summary", new Object[]{recipients.size(), refused},
                            KaslLocales.ADMIN_LOCALE),
                    batch);
            // 이미 나간 통지를 먼저 알리려고 수는 그다음에 대조한다. 다르면 방금 남긴 기록도 함께 취소된다
            if (!Objects.equals(request.expectedRecipientCount(), recipients.size())) {
                throw new NoticeRecipientsChangedException();
            }
            List<String> subjects = new ArrayList<>();
            for (Recipient recipient : recipients) {
                enqueue(batch, recipient, texts, myPageLink);
                subjects.add(MemberFeature.subjectRef(recipient.id()));
                if (subjects.size() == PrivacyFeature.SUBJECTS_PER_RECORD) {
                    audit(record.id(), recipients.size(), refused, subjects, decisions, myPageLink);
                    subjects.clear();
                }
            }
            if (!subjects.isEmpty()) {
                audit(record.id(), recipients.size(), refused, subjects, decisions, myPageLink);
            }
            return record;
        }))
                .orElseThrow();
    }

    private static Texts check(@Nullable MemberUsageNoticeItems items) {
        String purposes = items == null ? null : strip(items.purposes());
        if (items == null || purposes == null) {
            throw InvalidInputException.of("items.purposes", "kasl.member.error.usage-notice-item");
        }
        String provisions = strip(items.provisions());
        if (provisions == null) {
            throw InvalidInputException.of("items.provisions", "kasl.member.error.usage-notice-item");
        }
        return new Texts(purposes, provisions, strip(items.more()));
    }

    /**
     * 받는 회원이 보게 될 메일을 사이트의 언어마다 만든다. 실제로 보내는 메일과 같은 코드가 만들고, 회원마다 다른 "받지 않기" 링크의 토큰 자리만 안내로 바꾼다.
     *
     * @throws InvalidInputException
     *             필수 문안이 비었거나 내 정보 링크를 넣을지 고르지 않았을 때(400)
     */
    public MemberUsageNoticeMails previewMails(MemberUsageNoticeMailRequest request) {
        return mails(check(request.items()), requireChoice(request.myPageLink()));
    }

    /**
     * 화면의 문안으로 만든 메일을 로그인한 관리자 자신에게 보낸다. 통지 기록을 만들지 않는다. "받지 않기" 링크에는 누구의 토큰도 들어 있지 않다. 감사 로그
     * {@code member.usage-notice.test-send}.
     *
     * @throws ConflictException
     *             내 계정에 확인된 이메일이 없을 때(409)
     */
    public void testSend(AdminPrincipal admin, MemberUsageNoticeMailRequest request) {
        Texts texts = check(request.items());
        boolean myPageLink = requireChoice(request.myPageLink());
        Locale locale = locales.find(request.locale())
                .orElse(locales.defaultLocale());
        transaction.executeWithoutResult(status -> {
            MailPreview sent = testSends().send(admin, TEST_OUTBOX_KIND, address -> compose(address, locale,
                    sampleToken(locale), texts, myPageLink));
            auditLog.record(AuditEntry.builder(MemberAuditAction.USAGE_NOTICE_TEST_SEND)
                    .detail("locale", locale.toLanguageTag())
                    .detail("content_hash", sent.hash())
                    .build());
        });
    }

    private static boolean requireChoice(@Nullable Boolean myPageLink) {
        if (myPageLink == null) {
            throw InvalidInputException.of("myPageLink", "kasl.member.error.usage-notice-my-page-link");
        }
        return myPageLink;
    }

    private MailTestSends testSends() {
        MailTestSends found = testSends.get();
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    private MemberUsageNoticeMails mails(Texts texts, boolean myPageLink) {
        List<Locale> all = new ArrayList<>(List.of(locales.defaultLocale()));
        locales.locales()
                .stream()
                .filter(locale -> !locale.equals(locales.defaultLocale()))
                .forEach(all::add);
        List<UsageNoticeLocaleMail> found = all.stream()
                .map(locale -> new UsageNoticeLocaleMail(locale.toLanguageTag(),
                        testSends().preview(compose(NO_ADDRESS, locale,
                                sampleToken(locale), texts, myPageLink))))
                .toList();
        return new MemberUsageNoticeMails(found, MailPreview.combinedHash(found.stream()
                .map(UsageNoticeLocaleMail::preview)
                .toList()));
    }

    /** 미리보기와 테스트 발송에서 회원마다 다른 토큰의 자리. */
    private String sampleToken(Locale locale) {
        String key = MAIL + "sample-token";
        return Objects.requireNonNullElse(messages.getMessage(key, null, key, locale), key);
    }

    private void enqueue(long batch, Recipient recipient, Texts texts, boolean myPageLink) {
        Locale locale = locales.find(recipient.locale())
                .orElse(locales.defaultLocale());
        outbox.enqueueInBatch(batch, OUTBOX_KIND, compose(recipient.email(), locale, linkToken(recipient.id()), texts,
                myPageLink));
    }

    private MailMessage compose(String address, Locale locale, String token, Texts texts, boolean myPageLink) {
        MailTemplate.Builder builder = MailTemplate.builder(MAIL + "subject")
                .paragraph(MAIL + "intro", composer.siteLabel(locale))
                .paragraph(MAIL + "purposes")
                .paragraph(MAIL + "text", texts.purposes())
                .paragraph(MAIL + "provisions")
                .paragraph(MAIL + "text", texts.provisions());
        String more = texts.more();
        if (more != null) {
            builder.paragraph(MAIL + "more")
                    .paragraph(MAIL + "text", more);
        }
        if (myPageLink) {
            // 법 제20조의2 ①의 "내역을 확인할 수 있는 정보시스템에 접속하는 방법": 내 정보의 제공 기록(로그인해서 본다). 로그인 토큰은 넣지 않는다
            builder.paragraph(MAIL + "my-page")
                    .link(MAIL + "my-page-link", mails.page(MemberFeature.ME_RECORDS_PAGE, locale));
        }
        builder.paragraph(MAIL + "refuse")
                .link(MAIL + "refuse-link", mails.link(MemberFeature.USAGE_NOTICE_PAGE, locale, token))
                .paragraph(MAIL + "refuse-me")
                .paragraph(MAIL + "link-warning");
        return composer.compose(address, locale, builder.build());
    }

    /** 검사를 마친 문안. */
    private record Texts(String purposes, String provisions, @Nullable String more) {
    }

    private void audit(long noticeId, int total, int refused, List<String> subjects,
            List<ProvisionLedger.NoticeDecision> decisions, boolean myPageLink) {
        auditLog.record(AuditEntry.builder(MemberAuditAction.USAGE_NOTICE_SEND)
                .target("usage-notice", noticeId)
                .subjectRef(String.join(",", subjects))
                .detail("recipients", total)
                .detail("refused", refused)
                .detail("my_page_link", myPageLink)
                .detail("provision_checks", decisions.stream()
                        .map(decision -> Map.of("key", decision.key(), "include", Boolean.TRUE.equals(decision
                                .include()), "reason", String.valueOf(decision.reason())))
                        .toList())
                .build());
    }

    private List<Recipient> recipients() {
        return jdbcClient.sql("""
                SELECT m.id, m.email, m.locale
                  FROM kasl.member m
                 WHERE NOT EXISTS (SELECT 1 FROM kasl.member_usage_notice_refusal r WHERE r.member_id = m.id)
                 ORDER BY m.id
                """)
                .query((result, rowNumber) -> new Recipient(result.getLong(1), String.valueOf(result.getString(2)),
                        result.getString(3)))
                .list();
    }

    private int refusedCount() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.member_usage_notice_refusal")
                .query(Integer.class)
                .single();
    }

    private Counts counts() {
        return jdbcClient.sql("""
                SELECT count(*) FILTER (WHERE r.member_id IS NULL),
                       count(*) FILTER (WHERE r.member_id IS NOT NULL)
                  FROM kasl.member m
                  LEFT JOIN kasl.member_usage_notice_refusal r ON r.member_id = m.id
                """)
                .query((result, rowNumber) -> new Counts(result.getInt(1), result.getInt(2)))
                .single();
    }

    private static @Nullable String strip(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private record Counts(int recipients, int refused) {
    }

    private record Recipient(long id, String email, @Nullable String locale) {

        @Override
        public String toString() {
            return "Recipient[id=" + id + "]";
        }
    }

    /**
     * 내 정보의 "이용·제공 내역 통지" 상태.
     *
     * @param applies
     *            사이트가 통지 대상인지(이행 점검의 가장 최근 답). 거짓이면 화면이 구역을 보이지 않는다
     * @param refusedAt
     *            통지를 받지 않겠다고 밝힌 시각. 받는 중이면 {@code null}
     */
    public record MemberUsageNoticeState(boolean applies, @Nullable Instant refusedAt) {

        MemberUsageNoticeState(boolean applies, Optional<Instant> refusedAt) {
            this(applies, refusedAt.orElse(null));
        }
    }

    /**
     * 통지를 받을지 정하는 요청.
     *
     * @param refuse
     *            참이면 받지 않는다, 거짓이면 다시 받는다
     */
    public record MemberUsageNoticeChoice(boolean refuse) {
    }

    /**
     * 메일 링크 화면의 상태. 링크가 누구의 것인지(이름·이메일)는 내지 않는다.
     *
     * @param refused
     *            이 메일 주소로 보낸 통지를 지금 거부한 상태인지
     */
    public record MemberUsageNoticeLinkState(boolean refused) {
    }

    /**
     * 메일 링크로 고르는 요청.
     *
     * @param token
     *            링크의 {@code #} 뒤에 있던 값
     * @param refuse
     *            참이면 받지 않는다, 거짓이면 다시 받는다
     */
    public record MemberUsageNoticeLinkChoice(@NotBlank @Size(max = MAX_TOKEN_LENGTH) String token, boolean refuse) {

        /** 토큰이 로그에 찍히지 않게 가린다. */
        @Override
        public String toString() {
            return "MemberUsageNoticeLinkChoice[refuse=" + refuse + "]";
        }
    }

    /**
     * 관리자가 대신 적는 요청.
     *
     * @param refuse
     *            참이면 받지 않는다는 뜻을, 거짓이면 다시 받겠다는 뜻을 적는다
     * @param method
     *            정보주체가 뜻을 밝힌 방법(전화, 서면, 전자우편 답장, 방문, 기타)
     * @param methodNote
     *            방법이 기타일 때의 설명(그 밖에는 선택)
     * @param receivedOn
     *            정보주체가 뜻을 밝힌 날(가입한 날부터 오늘까지)
     */
    public record MemberUsageNoticeProxyRequest(@Nullable Boolean refuse,
            @Nullable MemberUsageNoticeRefusalMethod method,
            @Size(max = METHOD_NOTE_MAX) @Nullable String methodNote, @Nullable LocalDate receivedOn) {
    }

    /**
     * 관리자 회원 상세의 "이용·제공 내역 통지" 구역.
     *
     * @param memberId
     *            회원 id
     * @param applies
     *            사이트가 통지 대상인지. 거짓이면 화면이 구역을 보이지 않는다
     * @param refusedAt
     *            거부를 적은 시각. 받는 중이면 {@code null}
     * @param method
     *            거부를 받은 방법. 받는 중이면 {@code null}
     * @param receivedOn
     *            관리자가 대신 적은 거부에서 정보주체가 뜻을 밝힌 날. 본인이 고른 것이면 {@code null}
     */
    public record MemberUsageNoticeAdminState(long memberId, boolean applies, @Nullable Instant refusedAt,
            @Nullable MemberUsageNoticeRefusalMethod method, @Nullable LocalDate receivedOn)
            implements
                PersonalDataView {

        @Override
        public String subjectRef() {
            return MemberFeature.subjectRef(memberId);
        }
    }

    /**
     * 통지의 문안. 법정 항목(시행령 제15조의3 ③) 둘은 꼭 있다.
     *
     * @param purposes
     *            개인정보의 수집·이용 목적과 수집한 개인정보의 항목(1호)
     * @param provisions
     *            개인정보를 제공받은 제3자와 그 제공 목적, 제공한 항목(2호). 제공하지 않았으면 그렇다고 적는다
     * @param more
     *            더 알릴 것(선택: 처리방침을 보는 곳, 문의처 등)
     */
    public record MemberUsageNoticeItems(@Size(max = 8000) @Nullable String purposes,
            @Size(max = 8000) @Nullable String provisions, @Size(max = 4000) @Nullable String more) {
    }

    /**
     * 보내기 요청.
     *
     * @param items
     *            관리자가 확인한 문안
     * @param provisionChecks
     *            점검 표의 후보마다 통지에 넣었는지와 사유. 후보가 있으면 꼭 있다
     * @param myPageLink
     *            메일에 내 정보(제공 기록을 보는 곳)의 링크를 넣을지(법 제20조의2 ①). 기본값 없이 고른다
     * @param previewHash
     *            미리보기로 확인한 메일의 해시. 지금 보낼 글과 다르면 보내지 않는다
     * @param expectedRecipientCount
     *            관리자가 확인한 받는 회원의 수. 지금 보낼 수와 다르면 보내지 않는다
     * @param lastNoticeId
     *            관리자가 확인할 때 가장 최근 통지였던 기록의 id({@link MemberUsageNoticePreview#lastNotice}). 보낸 적이 없었으면 {@code null}. 그
     *            뒤에 나간 통지가 있으면 보내지 않는다
     */
    public record MemberUsageNoticeRequest(@Nullable MemberUsageNoticeItems items,
            @Nullable List<ProvisionLedger.NoticeDecision> provisionChecks, @Nullable Boolean myPageLink,
            @Nullable String previewHash, @Nullable Integer expectedRecipientCount, @Nullable Long lastNoticeId) {
    }

    /**
     * 메일의 미리보기와 테스트 발송 요청. 받는 주소는 없다: 테스트 발송은 늘 로그인한 관리자 자신에게 간다.
     *
     * @param items
     *            화면의 문안
     * @param myPageLink
     *            메일에 내 정보의 링크를 넣을지
     * @param locale
     *            테스트 발송할 언어. 미리보기는 언어마다 모두 만든다
     */
    public record MemberUsageNoticeMailRequest(@Nullable MemberUsageNoticeItems items, @Nullable Boolean myPageLink,
            @Nullable String locale) {
    }

    /**
     * 받는 회원이 보게 될 메일.
     *
     * @param mail
     *            언어마다의 메일(기본 언어가 맨 앞)
     * @param previewHash
     *            이 메일들의 해시. 보내는 요청에 담는다
     */
    public record MemberUsageNoticeMails(List<UsageNoticeLocaleMail> mail, String previewHash) {
    }

    /**
     * 한 언어의 메일.
     *
     * @param locale
     *            언어
     * @param preview
     *            메일
     */
    public record UsageNoticeLocaleMail(String locale, MailPreview preview) {
    }

    /**
     * 보내기 화면의 자료.
     *
     * @param target
     *            사이트가 통지 대상인지. 거짓이면 보낼 수 없다(이행 점검에서 먼저 답한다)
     * @param recipientCount
     *            보낼 회원 수(거부한 회원을 뺀 모든 회원)
     * @param refusedCount
     *            통지를 거부해 빠지는 회원 수
     * @param policyVersion
     *            문안을 채운 처리방침의 버전. 시행 중인 처리방침이 없으면 {@code null}이고 문안이 비어 있다
     * @param items
     *            처리방침에서 미리 채운 문안
     * @param provisionReview
     *            지난 1년 제공 대장의 점검 표(근거별 건수와 통지에서 뺄 수 있는 후보). 대장이 없으면 {@code null}
     * @param lastNotice
     *            회원에게 이메일로 보낸 가장 최근 통지. 보낸 적이 없으면 {@code null}
     */
    public record MemberUsageNoticePreview(boolean target, int recipientCount, int refusedCount,
            @Nullable Integer policyVersion, MemberUsageNoticeItems items,
            ProvisionLedger.@Nullable NoticeReview provisionReview, @Nullable UsageNoticeRecord lastNotice) {
    }
}

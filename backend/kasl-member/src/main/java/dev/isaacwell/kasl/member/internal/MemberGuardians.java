package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.IdentityVerifier;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.VerifiedIdentity;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberIdentityStart;
import dev.isaacwell.kasl.member.internal.MemberExceptions.SignupClosedException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.Under14Exception;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.GuardianConsentStage;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.GuardianPurpose;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.MemberChildState;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.MemberGuardianResult;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.MemberGuardianState;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 만 14세 미만의 법정대리인 동의를 그 자리에서 받는다 (개인정보 보호법 제22조의2).
 *
 * <ul>
 * <li><b>가입</b>: 가입 화면에서 "만 14세 미만"을 고르면 아동의 정보를 받기 전에 보호자가 확인 문구를 직접 체크하고 휴대폰 본인인증(시행령 제17조의2 ① 3호)을 한다. 결과가 성인이면 동의를
 * 이 브라우저 세션에 {@link #CONSENT_VALIDITY} 동안 묶어 두고, 그 안에 아동이 이메일 확인과 정보 입력을 마치면 계정을 만들며 동의 기록을 남긴다. 동의 전에는 아동의 정보를 저장하지
 * 않는다. 이름은 대조하지 않는다(보호자 이름을 받지 않는다).
 * <li><b>만 14세가 되기 전의 새 동의</b>: 아동 회원이 선택 항목에 동의하려면 같은 방식으로 보호자의 본인인증을 받는다. 동의 행에 보호자 확인 결과를 함께 둔다. 본인이 "만 14세가 되었습니다"로
 * 바꾼 뒤에는 본인이 동의한다.
 * <li><b>만 14세 미만 확인됨</b>: 관리자가 표시하면 계정은 {@link MemberStatus#GUARDIAN_REQUIRED}가 되고, 비밀번호로 로그인하면 세션 대신 이 브라우저에 되살리기 티켓을
 * 둔다. 그 티켓으로 같은 방식의 보호자 동의를 마치면 {@link MemberStatus#ACTIVE}로 돌아온다. 기한이 지나면 예약 작업이 계정째 파기한다.
 * <li>본인인증 결과는 시작한 요청에 묶는다(요청 번호를 그 세션에 하나만 두고 꺼내는 순간 지운다).
 * <li>동의 기록은 동의 일시, 업체, 보호자 DI의 HMAC({@code member_identity}와 같은 키), 확인 문구의 버전만이다. 아동이 탈퇴할 때까지 둔다.
 * <li>사이트가 본인인증 업체 연동을 등록하지 않았으면 이 흐름을 쓸 수 없고 만 14세 미만 가입을 받지 않는다({@link #available()}).
 * </ul>
 */
public class MemberGuardians {

    /**
     * 보호자가 체크하는 확인 문구의 버전. 이 버전으로 시작한 요청은 화면의 문구를 모두 체크했다는 뜻이다. 문구는 화면의 메시지로, 가입·되살리기는
     * {@code guardian.statement.contract}(가입 계약)와 {@code guardian.statement.privacy}(개인정보 처리) 둘, 선택 항목은
     * {@code guardian.statement} 하나다. 하나라도 바꾸면 올린다. 동의 기록에 남는다.
     */
    public static final String STATEMENT_VERSION = "3";

    /** 가입: 보호자의 동의를 받은 뒤 이 브라우저에서 아동의 가입을 마쳐야 하는 시간. */
    public static final Duration CONSENT_VALIDITY = Duration.ofMinutes(30);

    /** 되살리기 티켓: "만 14세 미만 확인됨" 계정이 로그인한 뒤 보호자 동의를 마쳐야 하는 시간. */
    public static final Duration RESTORE_VALIDITY = Duration.ofMinutes(30);

    /** 본인인증을 시작한 뒤 결과를 기다리는 시간(회원의 본인인증과 같다). */
    static final Duration REQUEST_VALIDITY = MemberIdentities.REQUEST_VALIDITY;

    /** 확인 방법의 이름(처리방침 사실 {@code member.under-14.guardian}의 값과 같다). */
    static final String METHOD = "phone-identity";

    private static final String START_ATTRIBUTE = "kasl.member.guardian.start";

    private static final String SIGNUP_ATTRIBUTE = "kasl.member.guardian.signup";

    private static final String RESTORE_ATTRIBUTE = "kasl.member.guardian.restore";

    private static final String CONSENT_PURPOSE = "CONSENT";

    private static final int REQUEST_ID_BYTES = 32;

    private final MemberIdentities identities;

    private final MemberConsents consents;

    private final MemberRepository members;

    private final MemberWithdrawals withdrawals;

    private final AuditLog auditLog;

    private final MemberProperties properties;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final MemberPolicyVersions policyVersions;

    private final MemberTermsAgreements termsAgreements;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param identities
     *            본인인증 업체 연동과 DI의 HMAC
     * @param consents
     *            선택 항목의 동의
     * @param members
     *            회원 저장소
     * @param withdrawals
     *            회원 콘텐츠를 가진 기능(되살린 회원의 글을 다시 보인다)
     * @param auditLog
     *            감사 로그
     * @param properties
     *            설정
     * @param jdbcClient
     *            DB 접근
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     * @param policyVersions
     *            처리방침의 버전(시행 전에는 가입을 위한 보호자 동의도 받지 않는다)
     */
    public MemberGuardians(MemberIdentities identities, MemberConsents consents, MemberRepository members,
            MemberWithdrawals withdrawals, AuditLog auditLog, MemberProperties properties, JdbcClient jdbcClient,
            TransactionTemplate transaction, Clock clock, MemberPolicyVersions policyVersions,
            MemberTermsAgreements termsAgreements) {
        this.policyVersions = policyVersions;
        this.termsAgreements = termsAgreements;
        this.identities = identities;
        this.consents = consents;
        this.members = members;
        this.withdrawals = withdrawals;
        this.auditLog = auditLog;
        this.properties = properties;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 만 14세 미만의 보호자 동의를 받을 수 있는지: 설정이 {@code guardian-consent}이고 본인인증 업체 연동이 하나라도 있을 때다. 가입과 "만 14세 미만 확인됨" 계정의 되살리기가
     * 같은 조건이다.
     */
    public boolean available() {
        return properties.under14() == Under14Policy.GUARDIAN_CONSENT && !identities.providers()
                .isEmpty();
    }

    /**
     * 보호자 본인인증에 쓸 수 있는 업체. 보호자 동의를 받을 수 없는 사이트면 비어 있다.
     */
    public List<String> providers() {
        return available() ? identities.providers() : List.of();
    }

    /**
     * 만 14세 미만 가입을 받을 수 없으면 막는다.
     *
     * @throws Under14Exception
     *             {@code block}이거나 본인인증 업체 연동이 없을 때
     */
    void requireAvailable() {
        if (properties.under14() == Under14Policy.BLOCK) {
            throw new Under14Exception();
        }
        if (!available()) {
            // 법정대리인 동의를 켰지만 본인인증 업체 연동이 없다: 동의를 확인할 수 없으니 받지 않는다
            throw new Under14Exception("kasl.member.error.under-14-unavailable");
        }
    }

    // ---- 그 자리 동의: 가입과 되살리기 ----

    /**
     * 보호자의 휴대폰 본인인증을 시작한다(가입이나 되살리기). 요청 번호는 이 브라우저 세션에 하나만 둔다. 다시 시작하면 앞 요청은 쓸 수 없다.
     *
     * @throws Under14Exception
     *             만 14세 미만의 동의를 받을 수 없는 사이트일 때
     * @throws InvalidInputException
     *             확인 문구의 버전이 지금 버전이 아닐 때, 되살리기인데 이 브라우저에서 로그인하지 않았거나 그 뒤 기한이 지났을 때
     * @throws NotFoundException
     *             그런 업체 연동이 없을 때
     */
    public MemberIdentityStart start(GuardianPurpose purpose, String provider, String statementVersion,
            HttpServletRequest request) {
        long memberId = 0;
        if (purpose == GuardianPurpose.SIGNUP) {
            SignupMode mode = properties.signupMode();
            if (mode != SignupMode.OPEN && mode != SignupMode.APPROVAL) {
                throw new SignupClosedException();
            }
            // 처리방침과 이용약관을 시행하기 전에는 가입을 받지 않으므로 그 앞 단계인 보호자 본인인증도 시작하지 않는다
            policyVersions.require();
            termsAgreements.requireCurrent();
            requireAvailable();
        } else {
            requireAvailable();
            memberId = restoreTicket(request).orElseThrow(MemberGuardians::loginAgain);
            if (!required(memberId)) {
                throw loginAgain();
            }
        }
        return begin(purpose.name(), memberId, null, provider, statementVersion, request);
    }

    /**
     * 보호자의 본인인증 결과를 받는다. 이 세션에서 같은 까닭으로 시작한 요청의 결과여야 하고, 성인이어야 한다.
     *
     * <ul>
     * <li>가입: 동의를 이 세션에 {@link #CONSENT_VALIDITY} 동안 묶어 둔다. 아직 아무것도 저장하지 않는다.
     * <li>되살리기: 동의를 기록하고 계정을 {@link MemberStatus#ACTIVE}로 돌린다.
     * </ul>
     *
     * @throws InvalidInputException
     *             시작한 요청이 없거나 기한이 지났을 때({@code request}), 결과를 검증하지 못했거나 성인이 아닐 때({@code response})
     * @throws NotFoundException
     *             그런 업체 연동이 없거나, 되살리기 사이에 계정의 상태가 바뀌었을 때
     */
    public MemberGuardianResult verify(GuardianPurpose purpose, String provider, Map<String, String> response,
            HttpServletRequest request) {
        requireAvailable();
        long memberId = purpose == GuardianPurpose.RESTORE
                ? restoreTicket(request).orElseThrow(MemberGuardians::loginAgain)
                : 0;
        Started started = consume(request, purpose.name(), provider, memberId);
        GuardianProof proof = confirm(provider, started, response);
        Instant now = clock.instant();
        if (purpose == GuardianPurpose.SIGNUP) {
            request.getSession()
                    .setAttribute(SIGNUP_ATTRIBUTE, new Consented(proof.provider(), proof.diHmac(), proof
                            .statementVersion(),
                            now.plus(CONSENT_VALIDITY)
                                    .toEpochMilli()));
            return new MemberGuardianResult(purpose, now.plus(CONSENT_VALIDITY), null);
        }
        Boolean restored = transaction.execute(status -> {
            int updated = jdbcClient.sql("""
                    UPDATE kasl.member_guardian
                       SET consented_at = :now, expires_at = NULL, provider = :provider, di_hmac = :diHmac,
                           statement_version = :statementVersion, basis = 'restore', notice_due = false
                     WHERE member_id = :memberId AND consented_at IS NULL AND expires_at > :now
                    """)
                    .param("now", Timestamp.from(now))
                    .param("provider", proof.provider())
                    .param("diHmac", proof.diHmac())
                    .param("statementVersion", proof.statementVersion())
                    .param("memberId", memberId)
                    .update();
            // 그사이 관리자가 표시를 되돌렸거나 파기 작업이 지웠다
            if (updated != 1 || !members.changeStatus(memberId, MemberStatus.GUARDIAN_REQUIRED, MemberStatus.ACTIVE,
                    null, now)) {
                status.setRollbackOnly();
                return Boolean.FALSE;
            }
            recordConsent(memberId, "restore", proof, null);
            // 멈췄던 글 노출을 다시 연다
            withdrawals.showContent(memberId);
            return Boolean.TRUE;
        });
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(RESTORE_ATTRIBUTE);
        }
        if (!Boolean.TRUE.equals(restored)) {
            throw new NotFoundException();
        }
        return new MemberGuardianResult(purpose, null, MemberStatus.ACTIVE);
    }

    /**
     * 이 브라우저 세션에 묶인 가입용 보호자 동의. 기한이 지났으면 비어 있다. 꺼내지 않는다: 가입이 끝난 뒤 {@link #clearSignupConsent}로 지운다(입력이 틀려 가입이 실패해도 다시
     * 받지 않게).
     */
    Optional<GuardianProof> signupConsent(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object stored = session == null ? null : session.getAttribute(SIGNUP_ATTRIBUTE);
        if (stored instanceof Consented consented && Instant.ofEpochMilli(consented.validUntilMillis)
                .isAfter(clock.instant())) {
            return Optional.of(new GuardianProof(consented.provider, consented.diHmac, consented.statementVersion));
        }
        return Optional.empty();
    }

    /**
     * 가입의 확인된 상태를 늘릴 때 이 세션의 가입용 보호자 동의도 같은 때까지 쓸 수 있게 한다. 동의가 없거나 이미 지났으면 아무것도 하지 않는다(지난 동의를 되살리지 않는다). 늘린 기한이 더 이르면
     * 줄이지 않는다.
     */
    void extendSignupConsent(HttpServletRequest request, Instant until) {
        HttpSession session = request.getSession(false);
        Object stored = session == null ? null : session.getAttribute(SIGNUP_ATTRIBUTE);
        if (session == null || !(stored instanceof Consented consented) || !Instant.ofEpochMilli(
                consented.validUntilMillis)
                .isAfter(clock.instant()) || consented.validUntilMillis >= until.toEpochMilli()) {
            return;
        }
        session.setAttribute(SIGNUP_ATTRIBUTE, new Consented(consented.provider, consented.diHmac,
                consented.statementVersion, until.toEpochMilli()));
    }

    /** 가입을 마친 세션의 보호자 동의를 지운다: 한 번의 동의로 계정 하나만 만든다. */
    void clearSignupConsent(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(SIGNUP_ATTRIBUTE);
        }
    }

    /**
     * 가입한 아동 계정의 동의 기록을 남긴다. 가입하는 트랜잭션 안에서 부른다.
     */
    void recordSignup(long memberId, GuardianProof proof, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.member_guardian (member_id, requested_at, consented_at, provider, di_hmac,
                        statement_version, basis)
                VALUES (:memberId, :now, :now, :provider, :diHmac, :statementVersion, 'signup')
                """)
                .param("memberId", memberId)
                .param("now", Timestamp.from(now))
                .param("provider", proof.provider())
                .param("diHmac", proof.diHmac())
                .param("statementVersion", proof.statementVersion())
                .update();
        recordConsent(memberId, "signup", proof, null);
    }

    /**
     * "만 14세 미만 확인됨" 계정이 비밀번호를 맞혔다: 세션 대신 이 브라우저에 되살리기 티켓을 둔다. 티켓으로는 보호자 동의 화면만 쓸 수 있다.
     */
    void allowRestore(long memberId, HttpServletRequest request) {
        request.getSession()
                .setAttribute(RESTORE_ATTRIBUTE, new RestoreTicket(memberId, clock.instant()
                        .toEpochMilli()));
    }

    /**
     * 되살리기 티켓을 지운다: 이 브라우저에서 다른 회원이 로그인을 시작했을 때.
     */
    void clearRestore(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(RESTORE_ATTRIBUTE);
        }
    }

    // ---- 만 14세가 되기 전의 새 동의 ----

    /**
     * 아동 회원이 선택 항목에 동의하려고 보호자의 본인인증을 시작한다. 요청은 그 회원, 그 항목과 이 세션에 묶인다.
     *
     * @throws ConflictException
     *             보호자 동의가 필요한 회원이 아닐 때(아동 가입이 아니거나 만 14세가 됐다)
     * @throws NotFoundException
     *             모르는 항목이거나 그런 업체 연동이 없을 때
     */
    public MemberIdentityStart startConsent(MemberPrincipal principal, String item, String provider,
            String statementVersion, HttpServletRequest request) {
        if (!consents.known(item)) {
            throw new NotFoundException();
        }
        if (!needsGuardian(principal.id())) {
            throw new ConflictException("kasl.member.error.guardian-not-needed");
        }
        return begin(CONSENT_PURPOSE, principal.id(), item, provider, statementVersion, request);
    }

    /**
     * 보호자의 본인인증 결과로 그 항목에 동의한다. 동의 행에 보호자 확인 결과를 둔다.
     *
     * @throws InvalidInputException
     *             시작한 요청이 없거나 결과가 맞지 않거나 성인이 아닐 때
     */
    public void verifyConsent(MemberPrincipal principal, String provider, Map<String, String> response,
            HttpServletRequest request) {
        Started started = consume(request, CONSENT_PURPOSE, provider, principal.id());
        GuardianProof proof = confirm(provider, started, response);
        String item = started.item;
        if (item == null) {
            throw InvalidInputException.of("request", "kasl.member.error.identity-not-started");
        }
        transaction.executeWithoutResult(status -> {
            consents.agree(principal.id(), item, proof);
            auditLog.record(AuditEntry.builder(MemberAuditAction.CONSENT_AGREE)
                    .actor(AuditActor.member(principal.id(), null))
                    .target(MemberFeature.MEMBER_TYPE, principal.id())
                    .subjectRef(MemberFeature.subjectRef(principal.id()))
                    .detail("item", item)
                    .detail("guardian", true)
                    .build());
            recordConsent(principal.id(), "consent", proof, item);
        });
    }

    /**
     * 그 회원의 선택 항목 동의에 보호자가 함께해야 하는지: 아동 가입이고 아직 "만 14세가 되었습니다"로 바꾸지 않았을 때다.
     */
    public boolean needsGuardian(long memberId) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.member_guardian
                 WHERE member_id = :memberId AND consented_at IS NOT NULL AND turned_14_at IS NULL
                """)
                .param("memberId", memberId)
                .query(Integer.class)
                .single() > 0;
    }

    /**
     * 본인이 "만 14세가 되었습니다"로 바꾼다. 그 시각을 남기고, 그 뒤의 동의는 본인이 한다.
     *
     * @throws ConflictException
     *             아동 가입이 아니거나 이미 바꿨을 때
     */
    public void turned14(MemberPrincipal principal) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            int updated = jdbcClient.sql("""
                    UPDATE kasl.member_guardian SET turned_14_at = :now
                     WHERE member_id = :memberId AND consented_at IS NOT NULL AND turned_14_at IS NULL
                    """)
                    .param("now", Timestamp.from(now))
                    .param("memberId", principal.id())
                    .update();
            if (updated != 1) {
                throw new ConflictException("kasl.member.error.guardian-not-needed");
            }
            auditLog.record(AuditEntry.builder(MemberAuditAction.TURNED_14)
                    .actor(AuditActor.member(principal.id(), null))
                    .target(MemberFeature.MEMBER_TYPE, principal.id())
                    .subjectRef(MemberFeature.subjectRef(principal.id()))
                    .build());
        });
    }

    /**
     * 내 정보의 "아동 가입" 표시. 아동 가입이 아니면 빈 값.
     */
    public Optional<MemberChildState> child(long memberId) {
        return jdbcClient.sql("""
                SELECT consented_at, turned_14_at FROM kasl.member_guardian
                 WHERE member_id = :memberId AND consented_at IS NOT NULL
                """)
                .param("memberId", memberId)
                .query((result, rowNumber) -> new MemberChildState(result.getTimestamp("consented_at")
                        .toInstant(), instant(result.getTimestamp("turned_14_at"))))
                .optional();
    }

    // ---- 만 14세 미만 확인됨 ----

    /**
     * 표시한 계정의 기한. 설정({@code kasl.member.guardian-required-deadline}, 5일 이하)만큼 지금부터 잰다.
     */
    Instant requiredDeadline(Instant now) {
        return now.plus(properties.guardianRequiredDeadline());
    }

    /**
     * "만 14세 미만 확인됨" 행을 둔다. 관리자 서비스가 계정의 상태를 바꾸는 트랜잭션 안에서 부른다.
     *
     * @throws ConflictException
     *             이미 동의 기록이 있는 회원(아동 가입)일 때
     */
    void markRequired(long memberId, Instant now, Instant deadline) {
        if (state(memberId).isPresent()) {
            throw new ConflictException("kasl.member.error.under-14-already-child");
        }
        jdbcClient.sql("""
                INSERT INTO kasl.member_guardian (member_id, requested_at, expires_at)
                VALUES (:memberId, :now, :deadline)
                """)
                .param("memberId", memberId)
                .param("now", Timestamp.from(now))
                .param("deadline", Timestamp.from(deadline))
                .update();
    }

    /**
     * "만 14세 미만 확인됨" 표시를 지운다(기한 안에 관리자가 되돌릴 때).
     *
     * @return 지웠으면 참. 기한이 지났거나 표시가 없으면 거짓
     */
    boolean clearRequired(long memberId, Instant now) {
        return jdbcClient.sql("""
                DELETE FROM kasl.member_guardian
                 WHERE member_id = :memberId AND consented_at IS NULL AND expires_at > :now
                """)
                .param("memberId", memberId)
                .param("now", Timestamp.from(now))
                .update() == 1;
    }

    /**
     * 다시 적용: "만 14세 미만 확인됨" 표시를 지운다. 기한은 보지 않는다(되돌린 때는 기한 안이었다).
     *
     * @return 지웠으면 참. 표시가 없으면 거짓
     */
    boolean clearRequiredForReplay(long memberId) {
        return jdbcClient.sql("DELETE FROM kasl.member_guardian WHERE member_id = :memberId AND consented_at IS NULL")
                .param("memberId", memberId)
                .update() == 1;
    }

    /**
     * 복원 뒤: 동의가 없는 "만 14세 미만 확인됨" 계정의 기한을 모두 지금부터 새로 잡고, 회원에게 알릴 때까지 파기하지 않게 표시한다. 백업 뒤에 보호자가 동의했더라도 그 기록은 복원으로 사라지고 다시
     * 적용 기록에도 없다(여는 변경은 남기지 않는다). 옛 기한을 그대로 쓰면 동의를 받은 회원의 계정과 글을 되돌릴 수 없게 지운다.
     *
     * @return 새로 잡은 계정의 수
     */
    public int renewRequiredAfterRestore() {
        return jdbcClient.sql("""
                UPDATE kasl.member_guardian g SET expires_at = :deadline, notice_due = true
                  FROM kasl.member m
                 WHERE m.id = g.member_id AND m.status = 'GUARDIAN_REQUIRED' AND g.consented_at IS NULL
                """)
                .param("deadline", Timestamp.from(requiredDeadline(clock.instant())))
                .update();
    }

    /** 새 기한을 아직 알리지 않은 "만 14세 미만 확인됨" 계정. */
    List<Long> dueNotices(int limit) {
        return jdbcClient.sql("""
                SELECT member_id FROM kasl.member_guardian WHERE notice_due ORDER BY member_id LIMIT :limit
                """)
                .param("limit", limit)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /**
     * 새 기한을 알리는 트랜잭션 안에서 표시를 지우고 기한을 알리는 때부터 다시 잰다(사이트를 다시 여는 데 걸린 시간을 회원의 기한에서 빼지 않는다).
     *
     * @return 알려야 하는 계정이면 참. 그사이 되돌렸거나 동의했으면 거짓
     */
    boolean takeNotice(long memberId, Instant deadline) {
        return jdbcClient.sql("""
                UPDATE kasl.member_guardian SET expires_at = :deadline, notice_due = false
                 WHERE member_id = :memberId AND notice_due
                """)
                .param("memberId", memberId)
                .param("deadline", Timestamp.from(deadline))
                .update() == 1;
    }

    /** 기한이 지난 "만 14세 미만 확인됨" 계정(오래된 차례). 복원 뒤 새 기한을 아직 알리지 않은 계정은 넣지 않는다. 파기 작업이 쓴다. */
    List<Long> expiredRequired(Instant now, int limit) {
        return jdbcClient.sql("""
                SELECT g.member_id FROM kasl.member_guardian g
                  JOIN kasl.member m ON m.id = g.member_id
                 WHERE g.consented_at IS NULL AND NOT g.notice_due AND g.expires_at <= :now
                   AND m.status = 'GUARDIAN_REQUIRED'
                 ORDER BY g.expires_at
                 LIMIT :limit
                """)
                .param("now", Timestamp.from(now))
                .param("limit", limit)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /** 파기하는 트랜잭션 안에서 조건(아직 동의가 없고 기한이 지났다)을 다시 보고 회원 행을 잠근다. */
    boolean lockExpiredRequired(long memberId, Instant now) {
        return jdbcClient.sql("""
                SELECT m.id FROM kasl.member m
                  JOIN kasl.member_guardian g ON g.member_id = m.id
                 WHERE m.id = :memberId AND m.status = 'GUARDIAN_REQUIRED' AND g.consented_at IS NULL
                   AND NOT g.notice_due AND g.expires_at <= :now
                   FOR UPDATE OF m
                """)
                .param("memberId", memberId)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .optional()
                .isPresent();
    }

    /**
     * 관리자 화면의 동의 상태. 아동 가입도 "만 14세 미만 확인됨"도 아니면 빈 값.
     */
    public Optional<MemberGuardianState> state(long memberId) {
        return jdbcClient.sql("""
                SELECT requested_at, expires_at, consented_at, provider, basis, statement_version, turned_14_at
                  FROM kasl.member_guardian
                 WHERE member_id = :memberId
                """)
                .param("memberId", memberId)
                .query((result, rowNumber) -> {
                    Instant consentedAt = instant(result.getTimestamp("consented_at"));
                    return new MemberGuardianState(consentedAt == null
                            ? GuardianConsentStage.REQUIRED
                            : GuardianConsentStage.CONSENTED,
                            result.getTimestamp("requested_at")
                                    .toInstant(),
                            instant(result.getTimestamp("expires_at")), consentedAt, result.getString("provider"),
                            result.getString("basis"), result.getString("statement_version"), instant(result
                                    .getTimestamp("turned_14_at")));
                })
                .optional();
    }

    // ---- 공통 ----

    private boolean required(long memberId) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.member_guardian g
                  JOIN kasl.member m ON m.id = g.member_id
                 WHERE g.member_id = :memberId AND g.consented_at IS NULL AND g.expires_at > :now
                   AND m.status = 'GUARDIAN_REQUIRED'
                """)
                .param("memberId", memberId)
                .param("now", Timestamp.from(clock.instant()))
                .query(Integer.class)
                .single() > 0;
    }

    private MemberIdentityStart begin(String purpose, long memberId, @Nullable String item, String provider,
            String statementVersion, HttpServletRequest request) {
        if (!STATEMENT_VERSION.equals(statementVersion)) {
            // 보호자가 본 문구가 지금 버전이 아니다(문구가 바뀌기 전에 연 화면): 화면을 새로 읽고 다시 체크하게 한다
            throw InvalidInputException.of("statementVersion", "kasl.member.error.guardian-statement");
        }
        IdentityVerifier verifier = identities.verifier(provider)
                .orElseThrow(NotFoundException::new);
        byte[] bytes = new byte[REQUEST_ID_BYTES];
        random.nextBytes(bytes);
        String requestId = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
        Instant now = clock.instant();
        request.getSession()
                .setAttribute(START_ATTRIBUTE, new Started(purpose, provider, memberId, item, statementVersion,
                        requestId, now.toEpochMilli()));
        return new MemberIdentityStart(provider, requestId, now.plus(REQUEST_VALIDITY), Map.copyOf(verifier
                .startParameters(requestId)));
    }

    /** 세션의 진행 중인 요청을 꺼내 지운다. 검증의 성패와 관계없이 한 번만 쓸 수 있다. */
    private Started consume(HttpServletRequest request, String purpose, String provider, long memberId) {
        HttpSession session = request.getSession(false);
        Object stored = session == null ? null : session.getAttribute(START_ATTRIBUTE);
        if (session != null) {
            session.removeAttribute(START_ATTRIBUTE);
        }
        if (stored instanceof Started started && started.purpose.equals(purpose) && started.provider.equals(provider)
                && started.memberId == memberId && !Instant.ofEpochMilli(started.startedAtMillis)
                        .plus(REQUEST_VALIDITY)
                        .isBefore(clock.instant())) {
            return started;
        }
        throw InvalidInputException.of("request", "kasl.member.error.identity-not-started");
    }

    /** 업체의 결과를 검증하고 성인인지 본다. 보호자 이름을 따로 받지 않으므로 이름은 대조하지 않는다. */
    private GuardianProof confirm(String provider, Started started, Map<String, String> response) {
        IdentityVerifier verifier = identities.verifier(provider)
                .orElseThrow(NotFoundException::new);
        VerifiedIdentity identity = verifier.verify(started.requestId, response)
                .orElseThrow(() -> InvalidInputException.of("response", "kasl.member.error.identity-invalid"));
        if (!Boolean.TRUE.equals(identity.adult())) {
            throw InvalidInputException.of("response", "kasl.member.error.guardian-not-adult");
        }
        return new GuardianProof(provider, identities.hmac(identity.di()), started.statementVersion);
    }

    private void recordConsent(long memberId, String purpose, GuardianProof proof, @Nullable String item) {
        AuditEntry.Builder entry = AuditEntry.builder(MemberAuditAction.GUARDIAN_CONSENT)
                .actor(AuditActor.member(memberId, null))
                .target(MemberFeature.MEMBER_TYPE, memberId)
                .subjectRef(MemberFeature.subjectRef(memberId))
                .detail("purpose", purpose)
                .detail("method", METHOD)
                .detail("provider", proof.provider())
                .detail("statementVersion", proof.statementVersion());
        if (item != null) {
            entry.detail("item", item);
        }
        auditLog.record(entry.build());
    }

    /** 이 세션의 되살리기 티켓. 기한이 지났으면 비어 있다. */
    private Optional<Long> restoreTicket(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object stored = session == null ? null : session.getAttribute(RESTORE_ATTRIBUTE);
        if (stored instanceof RestoreTicket ticket && Instant.ofEpochMilli(ticket.issuedAtMillis)
                .plus(RESTORE_VALIDITY)
                .isAfter(clock.instant())) {
            return Optional.of(ticket.memberId);
        }
        return Optional.empty();
    }

    private static InvalidInputException loginAgain() {
        return InvalidInputException.of("login", "kasl.member.error.guardian-login-again");
    }

    private static @Nullable Instant instant(@Nullable Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    /**
     * 보호자 확인 결과: 본인인증 업체, 보호자 DI의 HMAC, 보호자가 체크한 확인 문구의 버전.
     *
     * @param provider
     *            업체
     * @param diHmac
     *            DI의 HMAC
     * @param statementVersion
     *            확인 문구의 버전
     */
    public record GuardianProof(String provider, String diHmac, String statementVersion) {

        /**
         * DI의 HMAC이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "GuardianProof[provider=" + provider + ", statementVersion=" + statementVersion + "]";
        }
    }

    /**
     * 세션에 둔 진행 중인 보호자 본인인증.
     */
    static final class Started implements Serializable {

        private static final long serialVersionUID = 2L;

        private final String purpose;

        private final String provider;

        private final long memberId;

        private final @Nullable String item;

        private final String statementVersion;

        private final String requestId;

        private final long startedAtMillis;

        Started(String purpose, String provider, long memberId, @Nullable String item, String statementVersion,
                String requestId, long startedAtMillis) {
            this.purpose = purpose;
            this.provider = provider;
            this.memberId = memberId;
            this.item = item;
            this.statementVersion = statementVersion;
            this.requestId = requestId;
            this.startedAtMillis = startedAtMillis;
        }
    }

    /**
     * 세션에 둔 가입용 보호자 동의.
     */
    static final class Consented implements Serializable {

        private static final long serialVersionUID = 2L;

        private final String provider;

        private final String diHmac;

        private final String statementVersion;

        /** 이 동의로 가입할 수 있는 기한. 처음에는 동의한 때부터 {@link #CONSENT_VALIDITY}, 가입의 확인된 상태를 늘리면 함께 늘어난다. */
        private final long validUntilMillis;

        Consented(String provider, String diHmac, String statementVersion, long validUntilMillis) {
            this.provider = provider;
            this.diHmac = diHmac;
            this.statementVersion = statementVersion;
            this.validUntilMillis = validUntilMillis;
        }
    }

    /**
     * 세션에 둔 되살리기 티켓.
     */
    static final class RestoreTicket implements Serializable {

        private static final long serialVersionUID = 1L;

        private final long memberId;

        private final long issuedAtMillis;

        RestoreTicket(long memberId, long issuedAtMillis) {
            this.memberId = memberId;
            this.issuedAtMillis = issuedAtMillis;
        }
    }
}

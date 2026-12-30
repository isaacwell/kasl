package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.IdentityVerifier;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.VerifiedIdentity;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberIdentityStart;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberIdentityView;
import dev.isaacwell.kasl.member.internal.MemberProperties.IdentityItem;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 본인인증 결과의 보관.
 *
 * <p>
 * 업체 연동({@link IdentityVerifier})이 푼 결과에서 사이트가 설정으로 고른 항목만 {@code kasl.member_identity}에 남긴다.
 *
 * <ul>
 * <li>DI는 사이트의 비밀 키로 만든 HMAC-SHA256만 둔다. 같은 값이 다른 회원에게 있으면 중복 가입으로 보고 거부한다.
 * <li>생년월일은 받지도 보관하지도 않는다. 업체 연동이 판정한 "성인 확인됨"과 확인한 날짜만 남긴다.
 * <li>성명은 고른 사이트만 보관한다. CI는 업체가 주어도 보관하지 않는다.
 * <li>감사 로그에는 어느 항목을 보관했는지만 남긴다(값은 남기지 않는다).
 * <li><b>결과는 시작한 요청에 묶는다</b>: {@link #start}가 만든 요청 번호를 그 회원과 세션에 하나만 두고(10분), 결과를 받는 순간 지운다. 시작하지 않은 결과, 다른 회원이나 다른
 * 세션이 시작한 요청의 결과, 한 번 쓴 결과는 거부한다. 요청 번호는 업체 연동에 넘겨 결과 안의 번호와 대조하게 한다.
 * </ul>
 */
public class MemberIdentities {

    /** 인증을 시작한 뒤 결과를 기다리는 시간. 업체의 인증 창에서 인증을 마치는 데 드는 시간이다. */
    static final Duration REQUEST_VALIDITY = Duration.ofMinutes(10);

    private static final String SESSION_ATTRIBUTE = "kasl.member.identity";

    private static final int REQUEST_ID_BYTES = 32;

    private static final String HMAC = "HmacSHA256";

    private final Map<String, IdentityVerifier> verifiers = new LinkedHashMap<>();

    private final Set<IdentityItem> store;

    private final byte[] diHmacKey;

    private final JdbcClient jdbcClient;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param verifiers
     *            사이트가 등록한 업체 연동
     * @param store
     *            보관할 항목
     * @param diHmacKey
     *            DI의 HMAC 키(사이트별 비밀 값)
     * @param jdbcClient
     *            DB 접근
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public MemberIdentities(List<IdentityVerifier> verifiers, Set<IdentityItem> store, String diHmacKey,
            JdbcClient jdbcClient, AuditLog auditLog, TransactionTemplate transaction, Clock clock) {
        for (IdentityVerifier verifier : verifiers) {
            if (!verifier.provider()
                    .matches("[a-z][a-z0-9-]{0,29}")) {
                throw new IllegalStateException(
                        "본인인증 업체의 이름(provider)은 소문자로 시작하고 소문자, 숫자, 붙임표만 30자까지 사용할 수 있습니다: " + verifier.provider());
            }
            if (this.verifiers.put(verifier.provider(), verifier) != null) {
                throw new IllegalStateException("같은 이름의 본인인증 업체가 두 번 등록됐습니다: " + verifier.provider());
            }
        }
        this.store = Set.copyOf(store);
        this.diHmacKey = diHmacKey.getBytes(StandardCharsets.UTF_8);
        this.jdbcClient = jdbcClient;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 그 이름의 업체 연동. 법정대리인 동의가 같은 연동으로 법정대리인의 휴대폰 본인인증을 받는다.
     */
    Optional<IdentityVerifier> verifier(String provider) {
        return Optional.ofNullable(verifiers.get(provider));
    }

    /**
     * 등록된 업체의 이름들.
     */
    public List<String> providers() {
        return List.copyOf(verifiers.keySet());
    }

    /**
     * 본인인증을 시작한다: 요청 번호를 만들어 이 회원과 세션에 묶어 둔다. 다시 시작하면 앞 요청은 쓸 수 없다(진행 중인 요청은 하나뿐이다).
     *
     * @return 요청 번호, 기한, 업체의 인증 창을 띄울 값
     * @throws NotFoundException
     *             그런 업체 연동이 없을 때(본인인증을 쓰지 않는 사이트 포함)
     */
    public MemberIdentityStart start(MemberPrincipal principal, String provider, HttpServletRequest request) {
        IdentityVerifier verifier = verifiers.get(provider);
        if (verifier == null) {
            throw new NotFoundException();
        }
        byte[] bytes = new byte[REQUEST_ID_BYTES];
        random.nextBytes(bytes);
        String requestId = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
        Instant now = clock.instant();
        request.getSession()
                .setAttribute(SESSION_ATTRIBUTE, new Pending(provider, principal.id(), requestId, now.toEpochMilli()));
        return new MemberIdentityStart(provider, requestId, now.plus(REQUEST_VALIDITY), Map.copyOf(verifier
                .startParameters(requestId)));
    }

    /**
     * 업체가 돌려준 결과를 검증하고 고른 항목을 보관한다. 이미 인증한 회원이 다시 하면 새 결과로 바꾼다.
     *
     * @throws NotFoundException
     *             그런 업체 연동이 없을 때(본인인증을 쓰지 않는 사이트 포함)
     * @throws InvalidInputException
     *             이 회원이 이 세션에서 시작한 요청이 없거나 기한이 지났을 때({@code request}), 결과를 검증하지 못했을 때({@code response})
     * @throws ConflictException
     *             같은 사람이 다른 계정으로 이미 인증했을 때({@code identity-duplicate})
     */
    public MemberIdentityView verify(MemberPrincipal principal, String provider, Map<String, String> response,
            HttpServletRequest request) {
        IdentityVerifier verifier = verifiers.get(provider);
        if (verifier == null) {
            throw new NotFoundException();
        }
        String requestId = consumeRequest(request, provider, principal.id());
        VerifiedIdentity identity = verifier.verify(requestId, response)
                .orElseThrow(() -> InvalidInputException.of("response", "kasl.member.error.identity-invalid"));
        Instant now = clock.instant();
        LocalDate today = KstTime.today(clock);
        String diHmac = store.contains(IdentityItem.DI) ? hmac(identity.di()) : null;
        boolean adult = store.contains(IdentityItem.ADULT) && Boolean.TRUE.equals(identity.adult());
        String name = store.contains(IdentityItem.NAME) ? identity.name() : null;
        transaction.executeWithoutResult(status -> {
            if (diHmac != null) {
                Optional<Long> other = jdbcClient
                        .sql("SELECT member_id FROM kasl.member_identity WHERE di_hmac = :diHmac AND member_id <> :id")
                        .param("diHmac", diHmac)
                        .param("id", principal.id())
                        .query((result, rowNumber) -> result.getLong(1))
                        .optional();
                if (other.isPresent()) {
                    throw new MemberExceptions.IdentityDuplicateException();
                }
            }
            jdbcClient.sql("""
                    INSERT INTO kasl.member_identity (member_id, provider, di_hmac, adult_verified_on, name,
                            verified_at)
                    VALUES (:memberId, :provider, :diHmac, :adultOn, :name, :now)
                    ON CONFLICT (member_id) DO UPDATE
                       SET provider = EXCLUDED.provider, di_hmac = EXCLUDED.di_hmac,
                           adult_verified_on = EXCLUDED.adult_verified_on, name = EXCLUDED.name,
                           verified_at = EXCLUDED.verified_at
                    """)
                    .param("memberId", principal.id())
                    .param("provider", provider)
                    .param("diHmac", diHmac)
                    .param("adultOn", adult ? Date.valueOf(today) : null)
                    .param("name", name)
                    .param("now", Timestamp.from(now))
                    .update();
            auditLog.record(AuditEntry.builder(MemberAuditAction.IDENTITY_VERIFY)
                    .target(MemberFeature.MEMBER_TYPE, principal.id())
                    .subjectRef(MemberFeature.subjectRef(principal.id()))
                    .detail("provider", provider)
                    .detail("stored", store.stream()
                            .map(IdentityItem::name)
                            .sorted()
                            .toList())
                    .build());
        });
        return find(principal.id()).orElseThrow(NotFoundException::new);
    }

    /**
     * 회원의 본인인증 상태. 인증한 적이 없으면 빈 값.
     */
    public Optional<MemberIdentityView> find(long memberId) {
        return jdbcClient
                .sql("""
                        SELECT provider, adult_verified_on, name, verified_at FROM kasl.member_identity
                         WHERE member_id = :memberId
                        """)
                .param("memberId", memberId)
                .query((result, rowNumber) -> {
                    Date adultOn = result.getDate("adult_verified_on");
                    return new MemberIdentityView(String.valueOf(result.getString("provider")), result.getTimestamp(
                            "verified_at")
                            .toInstant(), adultOn != null, adultOn == null ? null : adultOn.toLocalDate(),
                            result
                                    .getString("name"));
                })
                .optional();
    }

    /** 세션의 진행 중인 요청을 꺼내 지우고 요청 번호를 돌려준다. 검증의 성패와 관계없이 한 번만 쓸 수 있다. */
    private String consumeRequest(HttpServletRequest request, String provider, long memberId) {
        HttpSession session = request.getSession(false);
        Object stored = session == null ? null : session.getAttribute(SESSION_ATTRIBUTE);
        if (session != null) {
            session.removeAttribute(SESSION_ATTRIBUTE);
        }
        if (stored instanceof Pending pending && pending.provider.equals(provider) && pending.memberId == memberId
                && !Instant.ofEpochMilli(pending.startedAtMillis)
                        .plus(REQUEST_VALIDITY)
                        .isBefore(clock.instant())) {
            return pending.requestId;
        }
        throw InvalidInputException.of("request", "kasl.member.error.identity-not-started");
    }

    /**
     * 세션에 둔 진행 중인 요청.
     */
    static final class Pending implements Serializable {

        private static final long serialVersionUID = 1L;

        private final String provider;

        private final long memberId;

        private final String requestId;

        private final long startedAtMillis;

        Pending(String provider, long memberId, String requestId, long startedAtMillis) {
            this.provider = provider;
            this.memberId = memberId;
            this.requestId = requestId;
            this.startedAtMillis = startedAtMillis;
        }
    }

    /** DI의 HMAC-SHA256(16진수). 회원의 본인인증과 법정대리인의 동의 기록이 같은 키를 쓴다. */
    String hmac(String di) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(diHmacKey, HMAC));
            return HexFormat.of()
                    .formatHex(mac.doFinal(di.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("DI의 HMAC을 계산할 수 없습니다", e);
        }
    }
}

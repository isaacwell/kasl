package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.SocialIdentity;
import dev.isaacwell.kasl.member.SocialLoginProvider;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberMe;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSocialLink;
import dev.isaacwell.kasl.member.internal.MemberExceptions.SocialAlreadyLinkedException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.SocialNotLinkedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 소셜 로그인의 흐름: 인가 주소 만들기, state 대조, 계정 연결, 연결된 계정의 로그인.
 *
 * <ul>
 * <li><b>같은 이메일이라도 자동으로 잇지 않는다.</b> 연결은 로그인한 회원이 직접 시작한 흐름에서만 생긴다. 제공자의 이메일은 받지 않는다.
 * <li>연결되지 않은 소셜 계정으로 로그인하면 404 {@code social-not-linked}다(계정을 만들지 않는다). 소셜 계정만으로는 가입할 수 없다.
 * <li>state는 코어의 세션에 하나만 두고 꺼내는 순간 지운다. 제공자, 용도, 대상 회원을 함께 적어 로그인용 state로 연결을 하거나 남의 state를 쓰지 못하게 한다.
 * <li>기록에는 제공자의 이름만 남기고 식별자는 남기지 않는다.
 * <li><b>연결의 시작은 지금 비밀번호를 다시 받는다</b>(패스키 등록과 같다): 켜 둔 세션을 훔친 사람이 자기 소셜 계정을 붙여 계정을 계속 쓰지 못하게 한다. 연결과 해제는 본인에게 메일로 알린다.
 * </ul>
 */
public class MemberSocials {

    /** 인가 주소를 내준 뒤 돌아오기를 기다리는 시간. */
    static final Duration STATE_VALIDITY = Duration.ofMinutes(10);

    private static final String SESSION_ATTRIBUTE = "kasl.member.social";

    private static final String PURPOSE_LOGIN = "login";

    private static final String PURPOSE_LINK = "link";

    private static final int STATE_BYTES = 32;

    private final Map<String, SocialLoginProvider> providers = new LinkedHashMap<>();

    private final MemberAccounts accounts;

    private final JdbcClient jdbcClient;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final String baseUrl;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param providers
     *            사이트가 등록한 제공자
     * @param accounts
     *            회원 서비스(세션 시작)
     * @param jdbcClient
     *            DB 접근
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     * @param baseUrl
     *            사이트의 주소(끝의 빗금 없음). 제공자가 돌려보낼 주소를 만든다
     */
    public MemberSocials(List<SocialLoginProvider> providers, MemberAccounts accounts, JdbcClient jdbcClient,
            AuditLog auditLog, TransactionTemplate transaction, Clock clock, String baseUrl) {
        for (SocialLoginProvider provider : providers) {
            if (!provider.key()
                    .matches("[a-z][a-z0-9-]{0,29}")) {
                throw new IllegalStateException(
                        "소셜 로그인 제공자의 이름(key)은 소문자로 시작하고 소문자, 숫자, 붙임표만 30자까지 사용할 수 있습니다: " + provider.key());
            }
            if (this.providers.put(provider.key(), provider) != null) {
                throw new IllegalStateException("같은 이름의 소셜 로그인 제공자가 두 번 등록됐습니다: " + provider.key());
            }
        }
        this.accounts = accounts;
        this.jdbcClient = jdbcClient;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
        this.baseUrl = baseUrl;
    }

    /**
     * 등록된 제공자의 이름들(등록한 순서).
     */
    public List<String> providers() {
        return List.copyOf(providers.keySet());
    }

    /**
     * 로그인을 시작한다: 사용자를 보낼 제공자의 인가 주소.
     *
     * @param keepLogin
     *            "로그인 유지"를 골랐는지. 돌아온 로그인에 쓴다
     * @throws NotFoundException
     *             그런 제공자가 없을 때
     */
    public String startLogin(String provider, boolean keepLogin, HttpServletRequest request) {
        return start(require(provider), PURPOSE_LOGIN, null, keepLogin, request);
    }

    /**
     * 로그인한 회원의 계정 연결을 시작한다. 지금 비밀번호가 맞아야 한다(틀리면 이 세션의 본인 확인 시도로 센다).
     *
     * @throws InvalidInputException
     *             비밀번호가 틀릴 때({@code currentPassword})
     * @throws MemberExceptions.SelfCheckLimitException
     *             이 세션에서 지금 비밀번호를 한도만큼 틀려 세션을 끝냈을 때
     */
    public String startLink(MemberPrincipal principal, String provider, String currentPassword,
            HttpServletRequest request, @Nullable String ip) {
        SocialLoginProvider found = require(provider);
        accounts.requireWithPassword(principal, currentPassword, ip);
        return start(found, PURPOSE_LINK, principal.id(), false, request);
    }

    /**
     * 제공자에서 돌아온 로그인을 마친다.
     *
     * @throws InvalidInputException
     *             state가 맞지 않거나({@code state}) 제공자가 코드를 받아 주지 않을 때({@code code})
     * @throws SocialNotLinkedException
     *             그 소셜 계정에 연결된 회원이 없을 때
     */
    public MemberMe finishLogin(String provider, String code, String state, HttpServletRequest request,
            HttpServletResponse response, @Nullable String ip) {
        SocialLoginProvider found = require(provider);
        boolean keepLogin = requireState(request, PURPOSE_LOGIN, provider, null, state);
        SocialIdentity identity = exchange(found, code);
        Long memberId = jdbcClient
                .sql("SELECT member_id FROM kasl.member_social WHERE provider = :provider AND provider_user_id = :userId")
                .param("provider", provider)
                .param("userId", identity.providerUserId())
                .query((result, rowNumber) -> result.getLong(1))
                .optional()
                .orElse(null);
        if (memberId == null) {
            accounts.recordLoginFailure(null, "social-not-linked");
            throw new SocialNotLinkedException();
        }
        return accounts.loginVerified(memberId, MemberAccounts.METHOD_SOCIAL_PREFIX + provider,
                MemberTokens.hash(identity
                        .providerUserId()),
                () -> stillLinked(memberId, provider, identity), keepLogin, request, response, ip);
    }

    /** 이 소셜 계정이 아직 이 회원에게 연결돼 있는지. 진행 중인 해제가 있으면 끝나기를 기다린다 */
    private boolean stillLinked(long memberId, String provider, SocialIdentity identity) {
        return jdbcClient.sql("""
                SELECT 1 FROM kasl.member_social
                 WHERE member_id = :memberId AND provider = :provider AND provider_user_id = :userId
                   FOR SHARE
                """)
                .param("memberId", memberId)
                .param("provider", provider)
                .param("userId", identity.providerUserId())
                .query(Integer.class)
                .optional()
                .isPresent();
    }

    /**
     * 제공자에서 돌아온 계정 연결을 마친다.
     *
     * @throws SocialAlreadyLinkedException
     *             그 소셜 계정이 다른 회원에게 연결돼 있거나, 이 회원이 그 제공자의 다른 계정을 이미 연결했을 때
     */
    public List<MemberSocialLink> finishLink(MemberPrincipal principal, String provider, String code, String state,
            HttpServletRequest request, @Nullable String ip) {
        SocialLoginProvider found = require(provider);
        requireState(request, PURPOSE_LINK, provider, principal.id(), state);
        SocialIdentity identity = exchange(found, code);
        try {
            transaction.executeWithoutResult(status -> {
                jdbcClient.sql("""
                        INSERT INTO kasl.member_social (member_id, provider, provider_user_id, linked_at)
                        VALUES (:memberId, :provider, :userId, :now)
                        """)
                        .param("memberId", principal.id())
                        .param("provider", provider)
                        .param("userId", identity.providerUserId())
                        .param("now", Timestamp.from(clock.instant()))
                        .update();
                auditLog.record(entry(MemberAuditAction.SOCIAL_LINK, principal.id()).detail("provider", provider)
                        .build());
                accounts.notifyLoginMethodChanged(principal.id(), "social-linked", provider, ip);
            });
        } catch (DuplicateKeyException e) {
            throw new SocialAlreadyLinkedException();
        }
        return links(principal);
    }

    /**
     * 연결한 소셜 계정(연결한 순서). 식별자는 내지 않는다.
     */
    public List<MemberSocialLink> links(MemberPrincipal principal) {
        return jdbcClient
                .sql("SELECT provider, linked_at FROM kasl.member_social WHERE member_id = :memberId ORDER BY id")
                .param("memberId", principal.id())
                .query((result, rowNumber) -> new MemberSocialLink(String.valueOf(result.getString(1)), result
                        .getTimestamp(2)
                        .toInstant()))
                .list();
    }

    /**
     * 연결을 푼다.
     *
     * @throws NotFoundException
     *             그 제공자의 계정을 연결하지 않았을 때
     */
    public void unlink(MemberPrincipal principal, String provider, @Nullable String ip) {
        transaction.executeWithoutResult(status -> {
            int deleted = jdbcClient
                    .sql("DELETE FROM kasl.member_social WHERE member_id = :memberId AND provider = :provider")
                    .param("memberId", principal.id())
                    .param("provider", provider)
                    .update();
            if (deleted == 0) {
                throw new NotFoundException();
            }
            auditLog.record(entry(MemberAuditAction.SOCIAL_UNLINK, principal.id()).detail("provider", provider)
                    .build());
            accounts.recordCredentialClose(principal.id(), MemberAccounts.CredentialClose.SOCIAL_UNLINK,
                    Map.of("provider", provider));
            accounts.notifyLoginMethodChanged(principal.id(), "social-unlinked", provider, ip);
        });
    }

    // ---- 내부 ----

    private SocialLoginProvider require(String provider) {
        SocialLoginProvider found = providers.get(provider);
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    private URI redirectUri(String provider) {
        return URI.create(baseUrl + MemberFeature.SOCIAL_CALLBACK_PAGE + "/" + provider);
    }

    private String start(SocialLoginProvider provider, String purpose, @Nullable Long memberId, boolean keepLogin,
            HttpServletRequest request) {
        byte[] bytes = new byte[STATE_BYTES];
        random.nextBytes(bytes);
        String state = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
        request.getSession()
                .setAttribute(SESSION_ATTRIBUTE, new Pending(purpose, provider.key(), memberId, state, clock.instant()
                        .toEpochMilli(), keepLogin));
        return provider.authorizationUri(state, redirectUri(provider.key()))
                .toString();
    }

    /**
     * 세션의 state를 꺼내 지우고 요청의 값과 비교한다. 한 번 쓴 state는 다시 쓸 수 없다.
     *
     * @return 시작할 때 "로그인 유지"를 골랐는지
     */
    private boolean requireState(HttpServletRequest request, String purpose, String provider, @Nullable Long memberId,
            String state) {
        HttpSession session = request.getSession(false);
        Object stored = session == null ? null : session.getAttribute(SESSION_ATTRIBUTE);
        if (session != null) {
            session.removeAttribute(SESSION_ATTRIBUTE);
        }
        boolean valid = stored instanceof Pending pending && pending.purpose.equals(purpose)
                && pending.provider.equals(provider) && Objects.equals(pending.memberId, memberId)
                && !Instant.ofEpochMilli(pending.startedAtMillis)
                        .plus(STATE_VALIDITY)
                        .isBefore(clock.instant())
                && MessageDigest.isEqual(pending.state.getBytes(StandardCharsets.UTF_8), state.getBytes(
                        StandardCharsets.UTF_8));
        if (!valid || !(stored instanceof Pending found)) {
            throw InvalidInputException.of("state", "kasl.member.error.social-state");
        }
        return found.keepLogin;
    }

    private SocialIdentity exchange(SocialLoginProvider provider, String code) {
        Optional<SocialIdentity> identity = provider.exchange(code, redirectUri(provider.key()));
        return identity.filter(found -> !found.providerUserId()
                .isBlank())
                .orElseThrow(() -> InvalidInputException.of("code", "kasl.member.error.social-code"));
    }

    private static AuditEntry.Builder entry(MemberAuditAction action, long memberId) {
        return AuditEntry.builder(action)
                .actor(AuditActor.member(memberId, null))
                .target(MemberFeature.MEMBER_TYPE, memberId)
                .subjectRef(MemberFeature.subjectRef(memberId));
    }

    /**
     * 세션에 둔 진행 중인 요청.
     */
    static final class Pending implements Serializable {

        private static final long serialVersionUID = 1L;

        private final String purpose;

        private final String provider;

        private final @Nullable Long memberId;

        private final String state;

        private final long startedAtMillis;

        /** 로그인 유지를 골랐는지. 계정 연결이면 늘 거짓이다. */
        private final boolean keepLogin;

        Pending(String purpose, String provider, @Nullable Long memberId, String state, long startedAtMillis,
                boolean keepLogin) {
            this.purpose = purpose;
            this.provider = provider;
            this.memberId = memberId;
            this.state = state;
            this.startedAtMillis = startedAtMillis;
            this.keepLogin = keepLogin;
        }
    }
}

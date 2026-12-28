package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminLink;
import dev.isaacwell.kasl.auth.AdminLinkMailStatus;
import dev.isaacwell.kasl.auth.AdminTokenKind;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 관리자 인증의 메일: 링크가 든 메일(초대, 재설정, 이메일 확인, 복구 확인)과 보안 알림 메일.
 *
 * <ul>
 * <li><b>링크가 든 메일</b>은 본인이 방금 요청한 것(이메일 확인, 복구 확인)과 다른 관리자가 보낸 것(초대, 재설정)뿐이다. 앞의 것에는 요청한 시각과 IP, "방금 요청하지 않았다면 링크를 누르지
 * 마세요"를 넣고, 받는 사람이 요청한 적 없는 뒤의 것에는 보낸 관리자와 보낸 시각, 기다리던 메일이 아닐 때 할 일을 넣는다. 저장하지 않고 요청 처리 밖에서 바로 보내며, 보내지 못하면 그 토큰을 버린다.
 * <li><b>알림 메일</b>은 {@link AdminSecurityEvent}를 받아 발송 대기에 넣는다. 로그인 링크를 넣지 않고 "본인이 아니면 다른 관리자나 운영자에게 알리세요"를 넣는다(피싱 메일과
 * 구별되게). 확인된 이메일 주소로만 보낸다. 이벤트를 낸 업무 트랜잭션 안에서 넣으므로 작업이 되돌려지면 메일도 나가지 않는다.
 * </ul>
 *
 * <p>
 * 알림을 넣다가 난 오류는 인증 동작을 막지 않는다(로그만 남긴다). 메일의 언어는 관리자 화면의 언어다.
 */
public class AdminMails {

    private static final Locale LOCALE = KaslLocales.ADMIN_LOCALE;

    private static final String KEY = "kasl.mail.auth.";

    private static final Logger log = LoggerFactory.getLogger(AdminMails.class);

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final AdminUserRepository users;

    private final AdminRoleRepository roles;

    private final AdminTokens tokens;

    private final AdminRecoveryCodes recoveryCodes;

    private final AdminLoginIps loginIps;

    private final ReplayLog replayLog;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    /**
     * @param composer
     *            메일을 만드는 곳
     * @param outbox
     *            메일을 내보내는 곳
     * @param users
     *            계정 저장소
     * @param roles
     *            역할 저장소
     * @param tokens
     *            링크 토큰(메일을 못 보내면 버린다)
     * @param recoveryCodes
     *            복구 코드(남은 수를 알린다)
     * @param loginIps
     *            로그인한 적 있는 IP
     * @param replayLog
     *            다시 적용 기록
     * @param jdbcClient
     *            DB 연결
     * @param transactionManager
     *            발송 결과를 적는 데 쓴다
     */
    public AdminMails(MailComposer composer, MailOutbox outbox, AdminUserRepository users, AdminRoleRepository roles,
            AdminTokens tokens, AdminRecoveryCodes recoveryCodes, AdminLoginIps loginIps, ReplayLog replayLog,
            JdbcClient jdbcClient, PlatformTransactionManager transactionManager) {
        this.composer = composer;
        this.outbox = outbox;
        this.users = users;
        this.roles = roles;
        this.tokens = tokens;
        this.recoveryCodes = recoveryCodes;
        this.loginIps = loginIps;
        this.replayLog = replayLog;
        this.jdbcClient = jdbcClient;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    // ---- 링크가 든 메일 ----

    /**
     * 초대 링크나 재설정 링크를 그 계정의 이메일로 보낸다. 결과는 계정의 {@code link_mail_status}에 남고, 보내지 못하면 그 링크의 토큰만 버린다. 그사이 새 링크를 발급했으면 새 링크와
     * 그 결과는 그대로 둔다.
     *
     * @param link
     *            방금 발급한 링크
     * @param sentBy
     *            보낸 관리자의 표시 이름. 받는 사람이 누구에게 확인할지 알게 메일에 적는다
     * @param ip
     *            보낸 관리자의 IP. 모르면 {@code null}
     * @param at
     *            보낸 시각
     */
    public void sendSetupLink(AdminLink link, String sentBy, @Nullable String ip, Instant at) {
        long userId = link.adminUserId();
        AdminUserEntity user = users.findById(userId)
                .orElse(null);
        String address = user == null ? null : user.getEmail();
        if (user == null || address == null) {
            finishSetupLink(link, false);
            return;
        }
        boolean invite = link.kind() == AdminTokenKind.INVITE;
        String name = invite ? "invite" : "reset";
        MailTemplate template = MailTemplate.builder(KEY + name + ".subject")
                .paragraph(KEY + name + ".body", user.getDisplayName(), user.getUsername(), composer.siteLabel(LOCALE))
                .link(KEY + name + ".link", link.url())
                .paragraph(KEY + "common.expires", KstTime.format(link.expiresAt(), LOCALE))
                .fact(KEY + "common.sent-by", sentBy)
                .fact(KEY + "common.sent-at", KstTime.format(at, LOCALE))
                .fact(KEY + "common.ip", ip)
                .paragraph(KEY + name + ".expected")
                .build();
        MailMessage message = composer.compose(address, LOCALE, template);
        setLinkMailStatus(link, AdminLinkMailStatus.SENDING);
        outbox.sendLink("admin." + name, message, sent -> finishSetupLink(link, sent));
    }

    /**
     * 이메일 확인 링크를 확인할 주소로 보낸다. 보내지 못하면 그 토큰을 버린다(다시 요청한다).
     */
    public void sendEmailVerification(EmailVerification verification, @Nullable String ip, Instant at) {
        MailTemplate template = MailTemplate.builder(KEY + "email-verify.subject")
                .paragraph(KEY + "email-verify.body", verification.username(), composer.siteLabel(LOCALE))
                .link(KEY + "email-verify.link", verification.url())
                .paragraph(KEY + "common.expires", KstTime.format(verification.expiresAt(), LOCALE))
                .fact(KEY + "common.requested-at", KstTime.format(at, LOCALE))
                .fact(KEY + "common.ip", ip)
                .paragraph(KEY + "common.link-warning")
                .build();
        outbox.sendLink("admin.email-verify", composer.compose(verification.address(), LOCALE, template), sent -> {
            if (!sent) {
                discard(verification.token());
            }
        });
    }

    /**
     * 복구 확인 링크를 등록된 이메일로 보낸다. 복구 코드가 입력됐다는 알림을 겸한다. 보내지 못하면 그 토큰을 버린다.
     */
    public void sendRecoveryConfirm(String username, String address, String url, AdminTokens.Issued issued,
            @Nullable String ip, Instant at) {
        MailTemplate template = MailTemplate.builder(KEY + "recovery-confirm.subject")
                .paragraph(KEY + "recovery-confirm.body", username, composer.siteLabel(LOCALE))
                .link(KEY + "recovery-confirm.link", url)
                .paragraph(KEY + "common.expires", KstTime.format(issued.expiresAt(), LOCALE))
                .fact(KEY + "common.requested-at", KstTime.format(at, LOCALE))
                .fact(KEY + "common.ip", ip)
                .paragraph(KEY + "common.link-warning")
                .paragraph(KEY + "recovery-confirm.not-you")
                .build();
        outbox.sendLink("admin.recovery-confirm", composer.compose(address, LOCALE, template), sent -> {
            if (!sent) {
                discard(issued.token());
            }
        });
    }

    // ---- 알림 메일 ----

    /**
     * 이메일 주소가 바뀌었음을 옛 주소와 새 주소에 알린다. 부른 쪽의 트랜잭션 안에서 발송 대기에 넣는다.
     *
     * @param previousAddress
     *            바뀌기 전의 주소. 없었으면 {@code null}
     * @param previousVerified
     *            옛 주소가 확인된 주소였는지. 확인되지 않은 주소에는 알리지 않는다
     */
    public void emailChanged(String username, @Nullable String previousAddress, boolean previousVerified,
            String newAddress, Instant at, @Nullable String ip) {
        if (previousAddress != null && previousVerified) {
            enqueue("email-changed-old", previousAddress, username, at, ip, null);
        }
        enqueue("email-changed-new", newAddress, username, at, ip, null);
    }

    /**
     * 보안 알림을 보낼 만한 일을 받아 받는 사람마다 알림 메일을 발송 대기에 넣는다. Java 오류는 삼키고 로그만 남겨 부른 쪽의 일을 막지 않는다.
     *
     * <p>
     * 부른 쪽의 트랜잭션 안에서 돌면 DB 오류는 예외를 삼켜도 되돌릴 수 없다. PostgreSQL이 그 트랜잭션을 못 쓰게 해서 부른 쪽의 일(계정 정지 등)도 함께 롤백된다. 알림을 넣지 못한 채 그
     * 일만 남기지는 않는다.
     */
    @EventListener
    public void onSecurityEvent(AdminSecurityEvent event) {
        try {
            handle(event);
        } catch (RuntimeException e) {
            log.error("보안 알림 메일을 넣지 못했습니다: type={}, admin={}", event.type(), event.adminUserId(), e);
        }
    }

    private void handle(AdminSecurityEvent event) {
        AdminUserEntity user = users.findById(event.adminUserId())
                .orElse(null);
        if (user == null) {
            return;
        }
        switch (event.type()) {
            case LOGIN -> {
                String ip = event.ip();
                if (ip != null && loginIps.record(event.adminUserId(), ip)) {
                    notifySelf("new-ip-login", user, event, null);
                }
            }
            case ACCOUNT_LOCKED -> notifySelf("account-locked", user, event, null);
            case PASSKEY_REGISTERED -> notifySelf("passkey-registered", user, event, null);
            case PASSKEY_DELETED -> notifySelf("passkey-deleted", user, event, null);
            case PASSKEY_SUSPENDED -> notifySelf("passkey-suspended", user, event, null);
            case PASSKEY_ANOMALY -> notifySelf("passkey-anomaly", user, event, null);
            case ROLE_CHANGED -> notifySelf("role-changed", user, event, null);
            case RESET_LINK_ISSUED -> {
                notifySelf("reset-link-issued", user, event, null);
                notifySuperAdmins("reset-link-issued-admins", user, event);
            }
            case ACCOUNT_SUSPENDED -> {
                notifySelf("account-suspended", user, event, null);
                notifySuperAdmins("account-suspended-admins", user, event);
            }
            case RECOVERY_CODE_USED -> notifySelf("recovery-code-used", user, event,
                    recoveryCodes.remaining(event.adminUserId()));
            case RECOVERY_COMPLETED -> {
                notifySelf("recovery-completed", user, event, null);
                notifySuperAdmins("recovery-completed-admins", user, event);
            }
            case RECOVERY_CODES_REGENERATED -> notifySelf("recovery-codes-regenerated", user, event, null);
        }
    }

    private void notifySelf(String name, AdminUserEntity user, AdminSecurityEvent event, @Nullable Integer remaining) {
        String address = verifiedAddress(user);
        if (address != null) {
            enqueue(name, address, user.getUsername(), event.at(), event.ip(), remaining);
        }
    }

    /** 대상 계정을 뺀, 중지되지 않은 최고관리자 전체에 알린다. */
    private void notifySuperAdmins(String name, AdminUserEntity subject, AdminSecurityEvent event) {
        for (String address : superAdminAddresses(subject.requiredId())) {
            enqueue(name, address, subject.getUsername(), event.at(), event.ip(), null);
        }
    }

    private List<String> superAdminAddresses(long exceptUserId) {
        List<String> addresses = new ArrayList<>();
        AdminRoleEntity superAdmin = roles.findBySystemTrue()
                .orElse(null);
        if (superAdmin == null) {
            return addresses;
        }
        for (AdminUserEntity admin : users.findByAdminRoleId(superAdmin.requiredId())) {
            String address = verifiedAddress(admin);
            if (admin.requiredId() != exceptUserId && admin.getStatus() != AdminAccountStatus.DISABLED
                    && address != null && !addresses.contains(address)) {
                addresses.add(address);
            }
        }
        return addresses;
    }

    private void enqueue(String name, String address, String username, Instant at, @Nullable String ip,
            @Nullable Integer remaining) {
        MailTemplate template = MailTemplate.builder(KEY + name + ".subject")
                .paragraph(KEY + name + ".body", username, composer.siteLabel(LOCALE))
                .fact(KEY + "common.account", username)
                .fact(KEY + "common.at", KstTime.format(at, LOCALE))
                .fact(KEY + "common.ip", ip)
                .fact(KEY + "common.recovery-codes-remaining", remaining == null ? null : remaining.toString())
                .paragraph(KEY + "common.not-you")
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("admin." + name, composer.compose(address, LOCALE, template));
    }

    private static @Nullable String verifiedAddress(AdminUserEntity user) {
        return user.getEmailVerifiedAt() == null ? null : user.getEmail();
    }

    private void finishSetupLink(AdminLink link, boolean sent) {
        if (sent) {
            setLinkMailStatus(link, AdminLinkMailStatus.SENT);
            return;
        }
        transaction.executeWithoutResult(status -> {
            // 이미 취소된 링크면 적을 것이 없다. 다시 적용은 그 계정의 링크를 모두 취소하므로, 여기서 또 적으면 복원 뒤에 새 링크까지 취소된다
            if (tokens.revoke(link.token())) {
                replayLog.record(AuthSupport.REPLAY_TOKEN_REVOKE,
                        ReplayTarget.of(AuthSupport.TARGET_ADMIN, link.adminUserId()), Map.of());
            }
        });
        setLinkMailStatus(link, AdminLinkMailStatus.FAILED);
    }

    /** 메일로 보내지 못한 그 토큰만 버린다. 실패가 늦게 돌아올 수 있으므로 그사이 새로 발급한 토큰은 남긴다. */
    private void discard(String token) {
        transaction.executeWithoutResult(status -> tokens.revoke(token));
    }

    /**
     * 초대·재설정 링크 메일의 발송 결과를 계정에 적는다. 그 뒤에 새 초대·재설정 링크를 발급했으면 적지 않는다: 계정 관리 화면은 가장 최근 링크의 결과를 보여 준다.
     */
    private void setLinkMailStatus(AdminLink link, AdminLinkMailStatus status) {
        jdbcClient.sql("""
                UPDATE kasl.admin_user SET link_mail_status = :status
                 WHERE id = :id
                   AND NOT EXISTS (
                       SELECT 1 FROM kasl.admin_token newer
                        WHERE newer.admin_user_id = :id AND newer.kind IN ('INVITE', 'RESET')
                          AND newer.id > (SELECT sent.id FROM kasl.admin_token sent WHERE sent.token_hash = :hash))
                """)
                .param("status", status.name(), Types.VARCHAR)
                .param("id", link.adminUserId())
                .param("hash", AdminTokens.hash(link.token()))
                .update();
    }
}

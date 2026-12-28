package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.retention.RetentionNoticeRecipient;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.context.MessageSource;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보류 대상 본인에게 보내는 통지. 비밀유지 요청이 없다고 고르고 "수사기관이 통지해도 된다고 확인함"을 표시한 보류(영장·법원 명령, 법령상 보존 의무)에서만 보낼 수 있다. 받는 사람은 대상 종류의
 * {@link RetentionNoticeRecipient}가 찾는다(회원의 이메일, 보류를 건 뒤 탈퇴한 회원은 보류 시점 사본의 이메일).
 *
 * <p>
 * 메일의 글은 메시지 키로 고정돼 있고 관리자가 고치지 않는다(사이트 이름, 보관 근거의 종류, 보관 기한만 들어간다. 사건 번호나 수사기관은 넣지 않는다). 화면은 보내기 전에 같은 글을 미리 본다. 보내면
 * 보낸 시각과 관리자가 보류에 적히고 감사 로그 {@code retention.hold.notice-send}에 남는다. 메일은 발송 대기(outbox)를 거친다.
 */
public class RetentionHoldNotices {

    /** 메일의 종류(발송 대기의 kind). */
    public static final String MAIL_KIND = "retention.hold-notice";

    private static final String KEY = "kasl.mail.retention-notice.";

    private final RetentionHoldOperations holds;

    private final Supplier<List<RetentionNoticeRecipient>> recipients;

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final KaslLocales locales;

    private final MessageSource messages;

    private final AuditLog auditLog;

    /**
     * @param holds
     *            자동 삭제 보류
     * @param recipients
     *            받는 사람을 찾는 쪽. 쓸 때마다 꺼낸다
     * @param composer
     *            메일을 만드는 곳
     * @param outbox
     *            발송 대기
     * @param locales
     *            켠 언어
     * @param messages
     *            문구(보관 근거의 이름)
     * @param auditLog
     *            감사 로그
     */
    public RetentionHoldNotices(RetentionHoldOperations holds, Supplier<List<RetentionNoticeRecipient>> recipients,
            MailComposer composer, MailOutbox outbox, KaslLocales locales, MessageSource messages, AuditLog auditLog) {
        this.holds = holds;
        this.recipients = recipients;
        this.composer = composer;
        this.outbox = outbox;
        this.locales = locales;
        this.messages = messages;
        this.auditLog = auditLog;
    }

    /**
     * 그 보류에서 통지를 보낼 수 있는지(받는 사람을 찾지 않고 보류만 본다): 살아 있고, 비밀유지 요청이 없고, 수사기관이 통지해도 된다고 확인했다.
     */
    public static boolean allowed(RetentionHold hold, LocalDate today) {
        return hold.activeOn(today) && Boolean.FALSE.equals(hold.legal()
                .secrecy()) && hold.notice()
                        .permitted();
    }

    /**
     * 그 종류의 보류에 받는 사람을 찾는 쪽이 있는지. 화면이 단추를 보일지 정한다.
     */
    public boolean supports(String targetType) {
        return recipientOf(targetType).isPresent();
    }

    /**
     * 보낼 메일을 미리 본다. 받는 주소, 제목, 글.
     *
     * @throws NotFoundException
     *             없는 보류이거나 받는 사람을 찾지 못할 때(404)
     * @throws ConflictException
     *             보낼 수 없는 보류일 때(409)
     */
    public MailMessage preview(long id) {
        RetentionHold hold = holds.find(id)
                .orElseThrow(NotFoundException::new);
        return compose(hold);
    }

    /**
     * 통지를 보낸다: 발송 대기에 넣고, 보낸 시각과 관리자를 보류에 적고, 감사 로그에 남긴다.
     *
     * @param version
     *            화면이 읽었을 때의 버전(미리 본 뒤 보류가 바뀌었으면 409)
     * @throws NotFoundException
     *             없는 보류이거나 받는 사람을 찾지 못할 때(404)
     * @throws ConflictException
     *             보낼 수 없는 보류이거나 버전이 맞지 않을 때(409)
     */
    @Transactional
    public RetentionHold send(long id, long version) {
        RetentionHold hold = holds.find(id)
                .orElseThrow(NotFoundException::new);
        if (hold.version() != version) {
            throw new ConflictException();
        }
        MailMessage message = compose(hold);
        RetentionHold updated = holds.markNoticeSent(hold);
        outbox.enqueue(MAIL_KIND, message);
        // 받는 주소와 글은 남기지 않는다: 어느 보류에서 누가 보냈는지만 남긴다
        auditLog.record(AuditEntry.builder(RetentionHoldAuditAction.NOTICE_SEND)
                .target(RetentionHoldOperations.TARGET, updated.id(), updated.targetType() + ":" + updated.targetId())
                .detail("target_type", updated.targetType())
                .detail("target_id", updated.targetId())
                .build());
        return updated;
    }

    private MailMessage compose(RetentionHold hold) {
        if (!allowed(hold, holds.today())) {
            throw new ConflictException("kasl.retention.error.notice-not-allowed");
        }
        RetentionNoticeRecipient.Recipient recipient = recipientOf(hold.targetType()).flatMap(found -> found
                .recipient(hold.targetId()))
                .orElseThrow(NotFoundException::new);
        Locale locale = locales.find(recipient.locale())
                .orElse(locales.defaultLocale());
        String basis = messages.getMessage(hold.basis()
                .labelKey(), null,
                hold.basis()
                        .labelKey(),
                locale);
        MailTemplate template = MailTemplate.builder(KEY + "subject")
                .paragraph(KEY + "body", composer.siteLabel(locale))
                .fact(KEY + "basis", basis)
                .fact(KEY + "until", KstTime.formatDate(hold.expiresOn(), locale))
                .paragraph(KEY + "purpose")
                .paragraph(KEY + "contact")
                .build();
        return composer.compose(recipient.email(), locale, template);
    }

    private Optional<RetentionNoticeRecipient> recipientOf(String targetType) {
        return recipients.get()
                .stream()
                .filter(found -> found.type()
                        .equals(targetType))
                .findFirst();
    }
}

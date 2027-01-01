package dev.isaacwell.kasl.commerce.internal.document;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.commerce.internal.ContractDocuments;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.ContractDocumentView;
import dev.isaacwell.kasl.commerce.internal.OrderLifecycleStep;
import dev.isaacwell.kasl.commerce.internal.OrderNotices;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailDelivery;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.sales.BusinessInfoLookup;
import dev.isaacwell.kasl.sales.PublicBusinessInfo;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 계약 내용을 적은 문서(전자상거래법 제13조 제2항). 주문을 확인하는 트랜잭션에서 사본을 저장하고 구매자에게 메일로 보낸다. 주문 접수의 안내를 겸한다. 처음 발송된 때가 청약철회 기간을 계산하는
 * 기준이다(제17조 제1항).
 *
 * <p>
 * 판매자의 주소가 없는 문서를 받으면 청약철회 기간이 시작하지 않는다(제17조 제1항 제2호). 그 문서를 다시 보낼 때는 판매자의 정보를 추가한 새 문서를 작성하고, 이미 보낸 문서는 이력으로 보존한다.
 */
public class ContractDocumentService implements ContractDocuments, OrderLifecycleStep {

    private static final String MAIL_KIND = "commerce.contract";

    private static final String KEY = "kasl.commerce.mail.contract.";

    private static final int BATCH = 200;

    private final ContractDocumentStore store;

    private final OrderStore orders;

    private final ContractText texts;

    private final Supplier<@Nullable BusinessInfoLookup> businessInfo;

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final BiFunction<String, Locale, String> url;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB
     * @param orders
     *            주문
     * @param messages
     *            문구
     * @param notices
     *            구매자가 주문할 때 확인한 안내
     * @param businessInfo
     *            판매자의 정보
     * @param composer
     *            메일의 작성
     * @param outbox
     *            발송함
     * @param url
     *            공개 화면의 경로와 언어로 주소를 만드는 방법
     * @param auditLog
     *            감사 기록
     * @param transactionManager
     *            다시 보내기의 트랜잭션
     * @param clock
     *            시각
     */
    public ContractDocumentService(JdbcClient jdbcClient, OrderStore orders, MessageSource messages,
            OrderNotices notices, Supplier<@Nullable BusinessInfoLookup> businessInfo, MailComposer composer,
            MailOutbox outbox, BiFunction<String, Locale, String> url, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.store = new ContractDocumentStore(jdbcClient);
        this.orders = orders;
        this.texts = new ContractText(messages, notices, (version, locale) -> url.apply("/terms/" + version, locale));
        this.businessInfo = businessInfo;
        this.composer = composer;
        this.outbox = outbox;
        this.url = url;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Override
    public void confirmed(StoredOrder order) {
        write(order, texts.template(order, store.paidAt(order.id())), seller(), null);
    }

    private @Nullable PublicBusinessInfo seller() {
        BusinessInfoLookup lookup = businessInfo.get();
        return lookup == null
                ? null
                : lookup.find()
                        .orElse(null);
    }

    private static boolean hasAddress(@Nullable PublicBusinessInfo seller) {
        return seller != null && !seller.address()
                .isBlank();
    }

    /**
     * 문서를 작성해 보내고 사본을 저장한다.
     *
     * @param rewrittenAt
     *            판매자의 정보를 추가해 다시 작성하는 때. 주문을 확인할 때 작성하면 {@code null}
     */
    private void write(StoredOrder order, String template, @Nullable PublicBusinessInfo seller,
            @Nullable Instant rewrittenAt) {
        String text = texts.fill(template, order.locale(), seller, rewrittenAt);
        // 복원한 뒤 반영한 결제는 주문 번호가 새로 부여되어 문서를 다시 발송한다. 추가로 결제되지 않았음을 먼저 알리며, 이 안내는 문서의 본문에 포함하지 않는다
        long mailId = rewrittenAt == null
                ? send(order, text, "subject", store.restoredPayment(order.id()) ? "restored-lead" : "lead")
                : send(order, text, "rewritten-subject", "rewritten-lead", KstTime.format(rewrittenAt, order.locale()));
        store.insert(new ContractDocumentStore.Added(order.id(), text, hasAddress(seller) ? null : template, hash(text),
                order.locale()
                        .toLanguageTag(),
                mailId), rewrittenAt == null ? clock.instant() : rewrittenAt);
    }

    private static String hash(String text) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다", e);
        }
    }

    private long send(StoredOrder order, String text, String subject, String lead, Object... arguments) {
        String to = Objects.requireNonNull(order.person()
                .buyerEmail(), "구매자의 전자우편주소");
        MailTemplate.Builder mail = MailTemplate.builder(KEY + subject, order.orderNumber())
                .paragraph(KEY + lead, arguments);
        if (order.memberIdOrNull() != null) {
            mail.link("kasl.commerce.mail.order-link", url.apply(CommerceFeature.PAGES + "/" + order.orderNumber(),
                    order.locale()));
        }
        mail.paragraph(KEY + "body", text);
        return outbox.enqueue(MAIL_KIND, composer.compose(to, order.locale(), mail.build()));
    }

    @Override
    public Optional<ContractDocumentView> find(long orderId) {
        return store.latest(orderId)
                .map(ContractDocumentStore.Stored::view);
    }

    @Override
    public void resend(long orderId) {
        transaction.executeWithoutResult(status -> {
            StoredOrder order = orders.lock(orderId);
            if (order.person()
                    .buyerEmail() == null) {
                throw CommerceErrors.conflict("contract-no-address");
            }
            // 주문을 잠근 뒤에 조회하므로, 동시에 요청하면 나중의 요청은 먼저 작성한 새 문서를 다시 보낸다
            ContractDocumentStore.Stored document = store.latest(orderId)
                    .orElseThrow(NotFoundException::new);
            ContractDocumentAuditAction action = ContractDocumentAuditAction.RESEND;
            if (document.template() != null) {
                PublicBusinessInfo seller = seller();
                if (!hasAddress(seller)) {
                    throw CommerceErrors.conflict("contract-no-seller-address");
                }
                write(order, document.template(), seller, clock.instant());
                action = ContractDocumentAuditAction.REWRITE;
            } else {
                resend(order, document);
            }
            auditLog.record(AuditEntry.builder(action)
                    .target(CommerceAuditAction.ORDER, orderId, order.orderNumber())
                    .build());
        });
    }

    private void resend(StoredOrder order, ContractDocumentStore.Stored document) {
        ContractDocumentView view = document.view();
        store.resent(document.id(), view.rewritten()
                ? send(order, view.text(), "resend-subject", "resend-rewritten-lead", KstTime.format(view.createdAt(),
                        order.locale()))
                : send(order, view.text(), "resend-subject", "resend-lead"));
    }

    /** 발송 결과를 문서에 반영한다. 발송함은 결과를 30일 동안만 보관한다. */
    public void applyDeliveries() {
        for (ContractDocumentStore.Unsent document : store.unsent(BATCH)) {
            MailDelivery delivery = outbox.delivery(document.mailId())
                    .orElse(null);
            // 결과가 삭제된 뒤이면 받았는지 알 수 없다. 받지 못한 것으로 처리해 구매자의 청약철회 기간이 시작하지 않게 한다
            if (delivery == null || delivery.status() == MailDelivery.Status.FAILED) {
                store.failed(document, clock.instant());
            } else if (delivery.status() == MailDelivery.Status.SENT) {
                store.sent(document, delivery.sentAt() == null ? clock.instant() : delivery.sentAt());
            }
        }
    }

    /** 구매자가 받지 못한 문서의 알림. */
    public List<ReviewAlert> alerts() {
        int count = store.countUndelivered();
        return count == 0
                ? List.of()
                : List.of(ReviewAlert.counted(ContractAlertType.UNDELIVERED, "failed", count));
    }
}

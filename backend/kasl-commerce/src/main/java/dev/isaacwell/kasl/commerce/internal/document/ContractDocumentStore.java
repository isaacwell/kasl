package dev.isaacwell.kasl.commerce.internal.document;

import dev.isaacwell.kasl.commerce.internal.OrderDtos.ContractDocumentView;
import dev.isaacwell.kasl.commerce.internal.Rows;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 계약 문서의 저장. */
class ContractDocumentStore {

    private final JdbcClient jdbcClient;

    ContractDocumentStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 발송 결과를 확인할 문서.
     *
     * @param id
     *            문서
     * @param mailId
     *            발송함의 번호
     */
    record Unsent(long id, long mailId) {
    }

    /**
     * 저장된 문서.
     *
     * @param id
     *            번호
     * @param template
     *            판매자의 정보가 들어갈 자리를 비워 둔 본문. 판매자의 주소가 있는 문서이면 {@code null}
     * @param sellerAddress
     *            판매자의 주소가 있는지
     * @param view
     *            구매자에게 보낸 내용
     */
    record Stored(long id, @Nullable String template, boolean sellerAddress, ContractDocumentView view) {
    }

    /**
     * 추가할 문서.
     *
     * @param orderId
     *            주문
     * @param text
     *            본문
     * @param template
     *            판매자의 정보가 들어갈 자리를 비워 둔 본문. 판매자의 주소가 있는 문서이면 {@code null}
     * @param hash
     *            본문의 해시
     * @param locale
     *            작성한 언어
     * @param mailId
     *            발송함의 번호
     */
    record Added(long orderId, String text, @Nullable String template, String hash, String locale, long mailId) {
    }

    void insert(Added document, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.commerce_contract_document (order_id, body_text, body_template, body_hash, locale,
                    seller_address_included, mail_id, created_at)
                VALUES (:order, :text, :template, :hash, :locale, :address, :mail, :now)
                """)
                .param("order", document.orderId())
                .param("text", document.text())
                .param("template", document.template())
                .param("hash", document.hash())
                .param("locale", document.locale())
                .param("address", document.template() == null)
                .param("mail", document.mailId())
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 최신 문서. 거래 기록을 분리 보관한 주문의 본문은 분리한 기록에만 있어 비어 있다. */
    Optional<Stored> latest(long orderId) {
        return jdbcClient.sql("""
                SELECT d.*, EXISTS (SELECT 1 FROM kasl.commerce_contract_document e
                                     WHERE e.order_id = d.order_id AND e.id < d.id) AS rewritten
                  FROM kasl.commerce_contract_document d
                 WHERE d.order_id = :order AND d.body_text IS NOT NULL ORDER BY d.id DESC LIMIT 1
                """)
                .param("order", orderId)
                .query((result, rowNumber) -> new Stored(result.getLong("id"), result.getString("body_template"),
                        result.getBoolean("seller_address_included"), new ContractDocumentView(result.getString(
                                "body_text"), result.getString("locale"), Rows.instant(result, "created_at"),
                                Rows
                                        .optionalInstant(result, "sent_at"),
                                Rows.optionalInstant(result,
                                        "delivery_failed_at"),
                                result.getBoolean("rewritten"))))
                .optional();
    }

    @Nullable
    Instant paidAt(long orderId) {
        return jdbcClient.sql("""
                SELECT coalesce(approved_at, created_at) AS paid_at FROM kasl.commerce_payment
                 WHERE order_id = :order AND status = 'PAID'
                """)
                .param("order", orderId)
                .query((result, rowNumber) -> Rows.instant(result, "paid_at"))
                .optional()
                .orElse(null);
    }

    /** 백업에서 복원한 뒤 업체에서 발견해 반영한 결제의 주문인지. */
    boolean restoredPayment(long orderId) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.commerce_payment
                                WHERE order_id = :order AND status = 'PAID' AND restored_at IS NOT NULL)
                """)
                .param("order", orderId)
                .query(Boolean.class)
                .single();
    }

    void resent(long id, long mailId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_contract_document SET mail_id = :mail, delivery_failed_at = NULL
                 WHERE id = :id
                """)
                .param("id", id)
                .param("mail", mailId)
                .update();
    }

    List<Unsent> unsent(int limit) {
        return jdbcClient.sql("""
                SELECT id, mail_id FROM kasl.commerce_contract_document
                 WHERE sent_at IS NULL AND delivery_failed_at IS NULL AND mail_id IS NOT NULL
                 ORDER BY created_at LIMIT :limit
                """)
                .param("limit", limit)
                .query((result, rowNumber) -> new Unsent(result.getLong(1), result.getLong(2)))
                .list();
    }

    void sent(Unsent document, Instant at) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_contract_document SET sent_at = :at, delivery_failed_at = NULL
                 WHERE id = :id AND mail_id = :mail AND sent_at IS NULL
                """)
                .param("id", document.id())
                .param("mail", document.mailId())
                .param("at", Rows.timestamp(at))
                .update();
    }

    void failed(Unsent document, Instant at) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_contract_document SET delivery_failed_at = :at
                 WHERE id = :id AND mail_id = :mail AND sent_at IS NULL
                """)
                .param("id", document.id())
                .param("mail", document.mailId())
                .param("at", Rows.timestamp(at))
                .update();
    }

    /** 구매자가 최신 문서를 한 번도 받지 못한 주문의 수. 받는 주소가 남아 있는 주문만 센다. */
    int countUndelivered() {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.commerce_contract_document d JOIN kasl.commerce_order o ON o.id = d.order_id
                 WHERE d.sent_at IS NULL AND d.delivery_failed_at IS NOT NULL AND o.buyer_email IS NOT NULL
                   AND NOT EXISTS (SELECT 1 FROM kasl.commerce_contract_document n
                                    WHERE n.order_id = d.order_id AND n.id > d.id)
                """)
                .query(Integer.class)
                .single();
    }
}

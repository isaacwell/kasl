package dev.isaacwell.kasl.commerce.internal;

import java.util.Collection;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 주문과 회원의 연결({@code kasl.commerce_order_member}). 이 테이블은 회원 모듈이 있을 때만 있으므로 빈도 그때만 등록한다. 회원이 탈퇴하면 회원의 행과 함께 연결이 삭제된다.
 */
public class OrderMembers {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB
     */
    public OrderMembers(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 회원의 행을 잠그고 있는지 확인한다. 주문을 만드는 동안 그 회원이 탈퇴하면 주문이 연결 없이 남는 것을 방지한다.
     *
     * @return 그 회원이 있는지
     */
    public boolean lockMember(long memberId) {
        return jdbcClient.sql("SELECT id FROM kasl.member WHERE id = :member FOR KEY SHARE")
                .param("member", memberId)
                .query(Long.class)
                .optional()
                .isPresent();
    }

    /** 주문에 회원을 연결한다. */
    public void link(long orderId, long memberId) {
        jdbcClient.sql("INSERT INTO kasl.commerce_order_member (order_id, member_id) VALUES (:order, :member)")
                .param("order", orderId)
                .param("member", memberId)
                .update();
    }

    /** 회원의 주문 가운데 계약이 성립했던 주문의 수. 확인하기 전에 끝난 주문은 거래가 아니므로 제외한다. */
    long contractsOf(long memberId) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.commerce_order_member m JOIN kasl.commerce_order o ON o.id = m.order_id
                 WHERE m.member_id = :member AND o.status IN ('CONFIRMED', 'COMPLETED', 'CANCELLED')
                """)
                .param("member", memberId)
                .query(Long.class)
                .single();
    }

    /** 주문마다 연결된 회원. 연결이 없는 주문은 제외한다. */
    public Map<Long, Long> membersOf(Collection<Long> orderIds) {
        if (orderIds.isEmpty()) {
            return Map.of();
        }
        return jdbcClient.sql("SELECT order_id, member_id FROM kasl.commerce_order_member WHERE order_id IN (:orders)")
                .param("orders", orderIds)
                .query((result, rowNumber) -> Map.entry(result.getLong("order_id"), result.getLong("member_id")))
                .list()
                .stream()
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }
}

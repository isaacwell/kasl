package dev.isaacwell.kasl.sales;

import dev.isaacwell.kasl.retention.RetainedField;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 분리 보관한 거래 기록 한 건.
 *
 * @param id
 *            분리 보관 표의 번호
 * @param sourceKey
 *            기록을 넘긴 {@link TradeRecordSource#key()}
 * @param sourceId
 *            원래 표의 번호
 * @param kinds
 *            담은 종류
 * @param reference
 *            주문 번호 등
 * @param completedAt
 *            거래가 끝난 때
 * @param expiresOn
 *            파기하는 날(그날 새벽의 작업이 지운다)
 * @param separatedAt
 *            분리한 때
 * @param name
 *            구매자의 이름. 받지 않았으면 {@code null}
 * @param email
 *            전자우편주소
 * @param phone
 *            전화번호
 * @param address
 *            주소
 * @param fields
 *            거래의 내용
 */
public record StoredTradeRecord(long id, String sourceKey, long sourceId, Set<TradeRecordKind> kinds,
        String reference, Instant completedAt, LocalDate expiresOn, Instant separatedAt, @Nullable String name,
        @Nullable String email, @Nullable String phone, @Nullable String address, List<RetainedField> fields) {

    /**
     * 목록을 고칠 수 없게 한다.
     */
    public StoredTradeRecord {
        kinds = Set.copyOf(kinds);
        fields = List.copyOf(fields);
    }
}

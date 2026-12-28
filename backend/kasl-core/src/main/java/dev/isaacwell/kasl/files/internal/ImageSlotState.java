package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.ImageSlot;
import dev.isaacwell.kasl.files.ImageSlots;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 직전 실행의 이미지 슬롯 설정을 기억해, 달라진 슬롯을 알린다 ({@code kasl.image_slot_state}).
 *
 * <p>
 * 슬롯의 보관 크기나 사본 목록을 바꾸면 이미 올린 이미지의 사본은 옛 설정대로 남는다. 앱이 시작할 때 지금 설정을 직전 값과 비교해 달라진 슬롯을 로그로 알리고, 대시보드가 물어볼 수 있게 적어
 * 둔다({@link #changed()}). 운영자가 {@code regenerate-images --slot=<이름>}을 실행해 끝나면 그 슬롯의 알림이 풀린다. 새로 생긴 슬롯과 없앤 슬롯은 알리지
 * 않는다(다시 만들 사본이 없다).
 */
public class ImageSlotState {

    private static final Logger log = LoggerFactory.getLogger(ImageSlotState.class);

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    private final ImageSlots slots;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     * @param transactionManager
     *            앱의 트랜잭션 관리자
     * @param slots
     *            지금 설정의 이미지 슬롯
     * @param clock
     *            현재 시각의 출처
     */
    public ImageSlotState(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, ImageSlots slots,
            Clock clock) {
        this.jdbcClient = jdbcClient;
        this.transaction = new TransactionTemplate(transactionManager);
        this.slots = slots;
        this.clock = clock;
    }

    /**
     * 설정이 달라진 슬롯 하나.
     *
     * @param slot
     *            슬롯 이름
     * @param changedAt
     *            달라진 것을 알아챈 시각(앱이 시작한 시각)
     */
    public record ChangedSlot(String slot, Instant changedAt) {
    }

    /**
     * 지금 설정을 직전 값과 비교해 적는다. 앱이 시작할 때 한 번 부른다. 앱 여러 개가 함께 시작해도 결과가 같다.
     *
     * @return 이번에 새로 달라진 것으로 적은 슬롯의 이름
     */
    public List<String> sync() {
        List<String> result = transaction.execute(status -> {
            // 앱 여러 개가 함께 시작할 때 순서를 맞춘다.
            jdbcClient.sql("LOCK TABLE kasl.image_slot_state IN SHARE ROW EXCLUSIVE MODE")
                    .update();
            Map<String, String> stored = new HashMap<>();
            jdbcClient.sql("SELECT name, definition FROM kasl.image_slot_state")
                    .query((row, rowNumber) -> stored.put(Objects.requireNonNull(row.getString(1)),
                            Objects.requireNonNull(row.getString(2))))
                    .list();
            Timestamp now = Timestamp.from(clock.instant());
            List<String> changed = new ArrayList<>();
            for (ImageSlot slot : slots.all()) {
                String definition = slot.storageDefinition();
                String previous = stored.remove(slot.name());
                if (previous == null) {
                    jdbcClient.sql("INSERT INTO kasl.image_slot_state (name, definition) VALUES (:name, :definition)")
                            .param("name", slot.name())
                            .param("definition", definition)
                            .update();
                } else if (!previous.equals(definition)) {
                    jdbcClient.sql("""
                            UPDATE kasl.image_slot_state
                               SET definition = :definition,
                                   previous_definition = coalesce(previous_definition, :previous),
                                   changed_at = coalesce(changed_at, :now)
                             WHERE name = :name
                            """)
                            .param("definition", definition)
                            .param("previous", previous)
                            .param("now", now)
                            .param("name", slot.name())
                            .update();
                    changed.add(slot.name());
                }
            }
            for (String removed : stored.keySet()) {
                jdbcClient.sql("DELETE FROM kasl.image_slot_state WHERE name = :name")
                        .param("name", removed)
                        .update();
            }
            return changed;
        });
        List<String> changed = result == null ? List.of() : result;
        if (!changed.isEmpty()) {
            log.warn("이미지 슬롯 설정이 직전 실행과 달라졌습니다: {}. 이미 올린 이미지의 사본은 이전 설정대로 남아 있습니다. "
                    + "점검 시간에 --kasl.ops=regenerate-images --slot=<이름> 으로 사본을 다시 만드세요", changed);
        }
        return changed;
    }

    /**
     * 설정이 달라진 뒤 사본을 아직 다시 만들지 않은 슬롯. 대시보드의 알림이 쓴다. 없으면 빈 목록이다.
     */
    public List<ChangedSlot> changed() {
        return jdbcClient.sql("""
                SELECT name, changed_at FROM kasl.image_slot_state
                 WHERE changed_at IS NOT NULL
                 ORDER BY name
                """)
                .query((row, rowNumber) -> new ChangedSlot(Objects.requireNonNull(row.getString(1)), row.getTimestamp(2)
                        .toInstant()))
                .list();
    }

    /**
     * 그 슬롯의 알림을 푼다. 사본 다시 만들기가 끝났을 때 부른다.
     */
    public void resolve(String slot) {
        jdbcClient.sql("""
                UPDATE kasl.image_slot_state SET changed_at = NULL, previous_definition = NULL
                 WHERE name = :name
                """)
                .param("name", slot)
                .update();
    }
}

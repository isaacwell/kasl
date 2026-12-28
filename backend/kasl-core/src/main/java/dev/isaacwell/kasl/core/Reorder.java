package dev.isaacwell.kasl.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * 순서 바꾸기: 화면이 보낸 id 목록의 순서대로 {@code sort_order}를 0부터 다시 매긴다.
 *
 * <pre>
 * &#64;Transactional
 * public void reorder(List&lt;Long&gt; ids) {
 *     Reorder.apply(repository.findAll(), ids);
 * }
 * </pre>
 *
 * <p>
 * 목록은 지금 있는 항목 전부를 빠짐없이, 한 번씩만 담아야 한다. 화면이 목록을 읽은 뒤 다른 사람이 항목을 더하거나 지웠으면 어긋나므로 거부한다(일부만 다시 매기면 순서가 겹친다).
 */
public final class Reorder {

    /** 목록이 지금의 항목과 맞지 않을 때의 메시지 키. */
    public static final String MISMATCH_KEY = "kasl.error.reorder-mismatch";

    private Reorder() {
    }

    /**
     * 순서를 다시 매긴다. 바뀐 엔티티만 저장된다(JPA의 변경 감지).
     *
     * @param entities
     *            지금 있는 항목 전부
     * @param ids
     *            새 순서의 id 목록
     * @throws InvalidInputException
     *             목록이 항목 전부를 한 번씩 담고 있지 않을 때(필드 {@code ids})
     */
    public static <T extends Sortable> void apply(List<T> entities, List<Long> ids) {
        Map<Long, T> byId = new HashMap<>();
        for (T entity : entities) {
            Long id = entity.getId();
            if (id != null) {
                byId.put(id, entity);
            }
        }
        if (ids.size() != byId.size() || new HashSet<>(ids).size() != ids.size() || !byId.keySet()
                .containsAll(ids)) {
            throw InvalidInputException.of("ids", MISMATCH_KEY);
        }
        for (int index = 0; index < ids.size(); index++) {
            T entity = byId.get(ids.get(index));
            if (entity != null && entity.getSortOrder() != index) {
                entity.changeSortOrder(index);
            }
        }
    }
}

package dev.isaacwell.kasl.core;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/**
 * 목록 API의 응답 모양. 모든 목록이 같은 모양이라 프론트의 표와 쪽 번호 부품을 그대로 쓴다.
 *
 * @param items
 *            이 쪽의 항목
 * @param page
 *            쪽 번호(1부터)
 * @param size
 *            한 쪽의 크기
 * @param totalItems
 *            전체 항목 수
 * @param totalPages
 *            전체 쪽 수. 항목이 없으면 0
 * @param <T>
 *            항목의 타입
 */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    /**
     * 목록을 바뀌지 않게 복사한다.
     */
    public PageResponse {
        items = List.copyOf(items);
    }

    /**
     * Spring Data의 조회 결과로 만든다.
     */
    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber() + 1, page.getSize(), page.getTotalElements(),
                page.getTotalPages());
    }

    /**
     * 직접 조회한 항목과 전체 수로 만든다({@code JdbcClient}로 읽은 목록).
     */
    public static <T> PageResponse<T> of(List<T> items, PageRequestParams params, long totalItems) {
        int totalPages = (int) Math.min(Integer.MAX_VALUE, (totalItems + params.size() - 1) / params.size());
        return new PageResponse<>(items, params.page(), params.size(), totalItems, totalPages);
    }

    /**
     * 항목을 다른 타입으로 바꾼다.
     */
    public <R> PageResponse<R> map(Function<? super T, ? extends R> mapper) {
        List<R> mapped = items.stream()
                .<R>map(mapper)
                .toList();
        return new PageResponse<>(mapped, page, size, totalItems, totalPages);
    }
}

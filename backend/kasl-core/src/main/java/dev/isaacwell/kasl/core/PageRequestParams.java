package dev.isaacwell.kasl.core;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * 목록 API의 쪽 번호와 크기. 컨트롤러 메소드의 인자로 받으면 쿼리 {@code page}, {@code size}가 채워진다.
 *
 * <pre>
 * &#64;GetMapping("/api/public/notices")
 * PageResponse&lt;NoticeSummary&gt; list(PageRequestParams page) {
 *     return PageResponse.of(repository.findAll(page.toPageable(Sort.by("publishedAt").descending()))
 *             .map(NoticeSummary::from));
 * }
 * </pre>
 *
 * <p>
 * 쪽 번호는 화면에 보이는 그대로 <b>1부터</b> 센다. 숫자가 아닌 값은 400이다. 범위를 벗어난 값은 오류로 답하지 않고 범위 안으로 맞춘다. 봇이 만든 주소 때문에 오류 응답이 쌓이지 않게 하기
 * 위해서다.
 * <ul>
 * <li>번호: 1~{@value #MAX_PAGE}. 상한은 뒤쪽을 계속 요청해 DB가 큰 OFFSET을 처리하게 만드는 것을 막는다.
 * <li>크기: 1~{@value #MAX_SIZE}. 없거나 0 이하면 {@value #DEFAULT_SIZE}이다. 상한은 한 번의 요청으로 테이블 전체를 읽어 가지 못하게 한다.
 * </ul>
 *
 * @param page
 *            쪽 번호(1부터)
 * @param size
 *            한 쪽의 크기
 */
public record PageRequestParams(int page, int size) {

    /** 크기를 주지 않았을 때의 값. */
    public static final int DEFAULT_SIZE = 20;

    /** 크기 상한. */
    public static final int MAX_SIZE = 100;

    /** 쪽 번호 상한. */
    public static final int MAX_PAGE = 10_000;

    /**
     * 범위를 벗어난 값을 맞춘다. 0 이하의 번호는 1로, 0 이하의 크기는 기본 크기로 본다.
     */
    public PageRequestParams {
        page = Math.max(1, Math.min(MAX_PAGE, page));
        size = size < 1 ? DEFAULT_SIZE : Math.min(MAX_SIZE, size);
    }

    /**
     * 첫 쪽, 기본 크기.
     */
    public static PageRequestParams first() {
        return new PageRequestParams(1, DEFAULT_SIZE);
    }

    /**
     * 건너뛸 행 수(SQL {@code OFFSET}).
     */
    public long offset() {
        return (long) (page - 1) * size;
    }

    /**
     * Spring Data의 {@link Pageable}로 바꾼다(0부터 세는 쪽 번호로 바뀐다). 정렬은 기능이 정한다. 요청이 정렬 열을 마음대로 고르게 두지 않는다.
     */
    public Pageable toPageable(Sort sort) {
        return PageRequest.of(page - 1, size, sort);
    }
}

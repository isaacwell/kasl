package dev.isaacwell.kasl.web;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 공개 주소 하나의 첫 HTML에 들어갈 데이터. {@link PublicPageProvider}가 돌려준다.
 *
 * <p>
 * 코어는 이 값 하나로 세 가지를 만든다: {@code <head>}(제목, 설명, og, canonical, hreflang, JSON-LD), 서버 본문, 초기 데이터.
 *
 * @param meta
 *            {@code <head>}에 넣을 값
 * @param body
 *            서버 본문. 고정 페이지에 DB 부분만 섞는 "섞인 페이지"는 본문을 만들지 않으므로 {@code null}이다
 * @param initialData
 *            초기 데이터(공개 API의 응답과 같은 객체)
 */
public record PublicPage(PageMeta meta, @Nullable PageBody body, List<InitialData> initialData) {

    /**
     * 목록을 바뀌지 않게 복사한다.
     */
    public PublicPage {
        initialData = List.copyOf(initialData);
    }

    /**
     * 메타와 본문이 있는 데이터 페이지.
     */
    public static PublicPage of(PageMeta meta, PageBody body) {
        return new PublicPage(meta, body, List.of());
    }

    /**
     * 초기 데이터만 넘기는 섞인 페이지(본문은 빌드할 때 만든 HTML이다).
     */
    public static PublicPage dataOnly() {
        return new PublicPage(PageMeta.ofRoute(), null, List.of());
    }

    /**
     * 초기 데이터 한 건을 더한다.
     *
     * @param apiUrl
     *            {@link PublicPageRequest#apiUrl}로 만든 공개 API 주소
     * @param data
     *            그 API의 응답과 같은 객체
     */
    public PublicPage withData(String apiUrl, Object data) {
        List<InitialData> added = new ArrayList<>(initialData);
        added.add(new InitialData(apiUrl, data));
        return new PublicPage(meta, body, added);
    }
}

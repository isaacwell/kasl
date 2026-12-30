package dev.isaacwell.kasl.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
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
 * @param flags
 *            이 HTML을 만든 시각의 상태를 스타일에 알리는 표시. {@link #withFlag}로 추가한다
 */
public record PublicPage(PageMeta meta, @Nullable PageBody body, List<InitialData> initialData, Set<String> flags) {

    /** 한 페이지에 둘 수 있는 표시의 수. */
    private static final int MAX_FLAGS = 8;

    private static final Pattern FLAG = Pattern.compile("[a-z][a-z0-9-]{0,31}");

    /**
     * 목록을 바뀌지 않게 복사하고 표시를 확인한다.
     *
     * @throws IllegalArgumentException
     *             표시의 형식이나 수가 {@link #withFlag}의 조건에 맞지 않을 때
     */
    public PublicPage {
        initialData = List.copyOf(initialData);
        flags = Collections.unmodifiableSet(new LinkedHashSet<>(flags));
        if (!flags.stream()
                .allMatch(flag -> FLAG.matcher(flag)
                        .matches())) {
            throw new IllegalArgumentException(
                    "첫 HTML의 표시는 영문 소문자로 시작하고 영문 소문자, 숫자, 붙임표만 사용해 32자까지 적습니다. 방문자가 보낸 값이나 글의 제목을 넣지 마세요.");
        }
        if (flags.size() > MAX_FLAGS) {
            throw new IllegalArgumentException("첫 HTML의 표시는 한 페이지에 " + MAX_FLAGS + "개까지 추가할 수 있습니다.");
        }
    }

    /**
     * 메타와 본문이 있는 데이터 페이지.
     */
    public static PublicPage of(PageMeta meta, PageBody body) {
        return new PublicPage(meta, body, List.of(), Set.of());
    }

    /**
     * 초기 데이터만 넘기는 섞인 페이지(본문은 빌드할 때 만든 HTML이다).
     */
    public static PublicPage dataOnly() {
        return new PublicPage(PageMeta.ofRoute(), null, List.of(), Set.of());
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
        return new PublicPage(meta, body, added, flags);
    }

    /**
     * 첫 HTML의 {@code <html data-kasl-page-flags="…">}에 표시 하나를 추가한다. 프리렌더한 본문은 빌드할 때의 모양이라 지금 공지가 있는지 같은 것을 모른다. 표시가 있으면
     * 스크립트가 준비되기 전에도 스타일이 {@code html[data-kasl-page-flags~='표시']}로 자리를 미리 확보할 수 있다.
     *
     * <p>
     * 표시는 이 HTML을 만든 시각의 상태다. 화면이 데이터를 다시 받아도 바뀌지 않고, 방문자가 화면 안에서 다른 페이지로 이동하면 속성을 삭제한다.
     *
     * @param flag
     *            영문 소문자로 시작하고 영문 소문자, 숫자, 붙임표로 된 32자까지의 이름. 이미 있는 표시이면 그대로다
     * @throws IllegalArgumentException
     *             형식이 어긋나거나 표시가 8개를 넘을 때
     */
    public PublicPage withFlag(String flag) {
        Set<String> added = new LinkedHashSet<>(flags);
        added.add(flag);
        return new PublicPage(meta, body, initialData, added);
    }
}
